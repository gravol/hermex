package com.gravol.hermesclone.ntfy

import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Review pass A: the SHARED subscription client must refuse redirects too — a 3xx
 * on the WS handshake could otherwise move the subscription (and the bearer token)
 * to an origin the private-only cleartext gate never approved. Behavior + config
 * are both asserted against a LOCAL raw-socket fixture. No fallback is allowed.
 */
class NtfyWsRedirectTest {

    @Test fun `shared ws client config refuses http and https redirects`() {
        assertFalse(NtfySubscriptionService.sharedClient.followRedirects)
        assertFalse(NtfySubscriptionService.sharedClient.followSslRedirects)
    }

    @Test fun `ws handshake 302 fails and never reaches the redirect target`() {
        // Fixture B = the redirect target: must NEVER receive a request.
        val bSaw = AtomicBoolean(false)
        val b = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        Thread {
            while (!b.isClosed) {
                val s = try { b.accept() } catch (e: Exception) { break }
                Thread { s.use { bSaw.set(true) } }.start()
            }
        }.apply { isDaemon = true }.start()

        // Fixture A = the configured server: answers the WS upgrade with a 302.
        val a = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        Thread {
            while (!a.isClosed) {
                val s = try { a.accept() } catch (e: Exception) { break }
                Thread {
                    s.use {
                        val r = BufferedReader(InputStreamReader(it.getInputStream()))
                        while (true) {
                            val l = r.readLine() ?: break
                            if (l.isEmpty()) break
                        }
                        val out = it.getOutputStream()
                        out.write(
                            ("HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:" +
                                "${b.localPort}/t/ws\r\nContent-Length: 0\r\n\r\n")
                                .toByteArray())
                        out.flush()
                    }
                }.apply { isDaemon = true }.start()
            }
        }.apply { isDaemon = true }.start()

        val latch = CountDownLatch(1)
        var code: Int? = null
        var opened = false
        val ws = NtfySubscriptionService.sharedClient.newWebSocket(
            Request.Builder().url("ws://127.0.0.1:${a.localPort}/t/ws").build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    opened = true
                    latch.countDown()
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    code = response?.code
                    latch.countDown()
                }
            })
        assertTrue("handshake must resolve fast", latch.await(15, TimeUnit.SECONDS))
        assertFalse("redirected handshake must not open", opened)
        assertEquals("3xx must be surfaced as a hard failure", 302, code)
        Thread.sleep(250) // give any (forbidden) follow-up request time to land on B
        assertFalse("redirect target must never be contacted", bSaw.get())
        runCatching { ws.close(1000, null) }
        runCatching { a.close() }; runCatching { b.close() }
    }
}
