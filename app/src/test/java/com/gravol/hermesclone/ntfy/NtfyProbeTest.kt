package com.gravol.hermesclone.ntfy

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * vc77 fix pass: Test-Connection probe bounds, verified against a tiny LOCAL raw
 * ServerSocket fixture (android.jar-safe: no com.sun.net.httpserver on the Android
 * unit-test classpath). No real infrastructure involved.
 */
class NtfyProbeTest {

    private val shortClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .callTimeout(2, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private class FixtureServer(val onHeaders: (PrintWriter, String) -> Unit) {
        val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port get() = socket.localPort
        @Volatile var lastAuth: String? = null

        init {
            Thread {
                while (!socket.isClosed) {
                    val s = try { socket.accept() } catch (e: Exception) { break }
                    Thread {
                        s.use {
                            val r = BufferedReader(InputStreamReader(it.getInputStream()))
                            val sb = StringBuilder()
                            while (true) {
                                val line = r.readLine() ?: break
                                if (line.isEmpty()) break
                                sb.append(line).append("\n")
                            }
                            lastAuth = Regex("(?i)authorization: (.*)")
                                .find(sb.toString())?.groupValues?.get(1)?.trim()
                            runCatching {
                                onHeaders(PrintWriter(BufferedOutputStream(it.getOutputStream()), true),
                                    lastAuth ?: "")
                            }
                        }
                    }.apply { isDaemon = true }.start()
                }
            }.apply { isDaemon = true }.start()
        }

        fun stop() = runCatching { socket.close() }
    }

    private fun http(out: PrintWriter, code: Int, status: String, extra: String, body: String) {
        out.print("HTTP/1.1 $code $status\r\n$extra Content-Length: ${body.length}\r\n\r\n$body")
        out.flush()
    }

    @Test fun `successful read reports message lines`() {
        val fx = FixtureServer { out, _ -> http(out, 200, "OK", "", "{\"id\":\"a\"}\n{\"id\":\"b\"}\n") }
        try {
            val (ok, detail) = NtfyProbe.readProbe(
                shortClient, "http://127.0.0.1:${fx.port}/t/json?poll=1", "")
            assertTrue(ok); assertTrue(detail, detail.contains("read 2"))
        } finally { fx.stop() }
    }

    @Test fun `empty topic returns ok with zero messages not an error`() {
        val fx = FixtureServer { out, _ -> http(out, 200, "OK", "", "") }
        try {
            val (ok, detail) = NtfyProbe.readProbe(
                shortClient, "http://127.0.0.1:${fx.port}/empty/json?poll=1", "")
            assertTrue(ok); assertTrue(detail, detail.contains("read 0"))
        } finally { fx.stop() }
    }

    @Test fun `bearer token is sent as Authorization header`() {
        val fx = FixtureServer { out, _ -> http(out, 200, "OK", "", "") }
        try {
            NtfyProbe.readProbe(shortClient, "http://127.0.0.1:${fx.port}/t/json?poll=1",
                "SYNTHETIC-FIXTURE-TOKEN")
            assertEquals("Bearer SYNTHETIC-FIXTURE-TOKEN", fx.lastAuth)
        } finally { fx.stop() }
    }

    @Test fun `redirect is reported not followed`() {
        val fx = FixtureServer { out, _ ->
            http(out, 302, "Found", "Location: http://evil.example/t", "")
        }
        try {
            val (ok, detail) = NtfyProbe.readProbe(
                shortClient, "http://127.0.0.1:${fx.port}/t/json?poll=1", "ZQX9151TOKENFIX")
            assertFalse(ok)
            assertTrue(detail, detail.contains("redirect"))
            assertFalse("detail must not echo the token: $detail",
                detail.contains("ZQX9151TOKENFIX"))
        } finally { fx.stop() }
    }

    @Test fun `http error reported`() {
        val fx = FixtureServer { out, _ -> http(out, 404, "Not Found", "", "not found") }
        try {
            val (ok, detail) = NtfyProbe.readProbe(
                shortClient, "http://127.0.0.1:${fx.port}/t/json?poll=1", "")
            assertFalse(ok); assertTrue(detail, detail.contains("404"))
        } finally { fx.stop() }
    }

    @Test fun `nonclosing hanging endpoint is bounded by callTimeout`() {
        // Never completes the response: the OLD shared client (readTimeout=0) would
        // have hung forever here. The probe client must return within its call bound.
        val fx = FixtureServer { _, _ -> Thread.sleep(30_000) }
        try {
            val t0 = System.currentTimeMillis()
            val (ok, _) = NtfyProbe.readProbe(
                shortClient, "http://127.0.0.1:${fx.port}/t/json?poll=1", "")
            val elapsed = System.currentTimeMillis() - t0
            assertFalse(ok)
            assertTrue("must return within the 2s call bound, took ${elapsed}ms",
                elapsed < 8_000)
        } finally { fx.stop() }
    }

    @Test fun `huge body is consumed with a bound not memory`() {
        val big = "x\n".repeat(200_000) // ~400KB
        val fx = FixtureServer { out, _ -> http(out, 200, "OK", "", big) }
        try {
            val (ok, detail) = NtfyProbe.readProbe(
                shortClient, "http://127.0.0.1:${fx.port}/t/json?poll=1", "")
            assertTrue(ok)
            // Bounded at 64KiB chars => ~32K lines, NOT 200K.
            val lines = Regex("read (\\d+)").find(detail)!!.groupValues[1].toInt()
            assertTrue("lines=$lines", lines in 30_000..32_768)
        } finally { fx.stop() }
    }

    @Test fun `watermark gate drops pre-connection history`() {
        // Fresh topic + open-frame watermark: old messages must be dropped, new kept.
        assertFalse(NtfyCursorStore.isBeforeWatermark(100L, null))       // no watermark
        assertTrue(NtfyCursorStore.isBeforeWatermark(99L, 100L))         // retained
        assertFalse(NtfyCursorStore.isBeforeWatermark(100L, 100L))       // boundary kept
        assertFalse(NtfyCursorStore.isBeforeWatermark(101L, 100L))       // live
        assertTrue(NtfyCursorStore.isBeforeWatermark(null, 100L))        // unknown = old
    }
}
