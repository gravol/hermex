package com.gravol.hermesclone.ntfy

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * vc77 fix pass: bounded, redirect-refusing Test-Connection probe.
 *
 * The subscription client keeps readTimeout=0 (a live WS must not idle-timeout), but
 * that client must NEVER be used for the one-shot poll: a nonclosing endpoint would
 * hang the UI forever. This probe uses a dedicated derived client with:
 *  - callTimeout: hard bound on the whole call (connect+send+read),
 *  - followRedirects(false): an https->http or cross-origin 3xx can NOT silently
 *    carry the Bearer token to another origin or bypass the private-only cleartext
 *    gate; a 3xx is reported, never followed,
 *  - bounded body consumption: at most 64 KiB is read, so a chatty endpoint cannot
 *    exhaust memory.
 *
 * Pure JVM-testable core: readProbe(client, url, token) with an injected client so
 * tests can use a tiny local fixture server with short timeouts.
 */
object NtfyProbe {

    /** Derived from the shared client (connection pool reuse) with hard bounds. */
    val probeClient: OkHttpClient by lazy {
        NtfySubscriptionService.sharedClient.newBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private const val MAX_BODY_CHARS = 65_536

    /**
     * One authenticated, NON-publishing read (poll=1 GET). Returns
     * (ok, sanitizedDetail). Never includes the token or the full URL in output.
     */
    fun readProbe(client: OkHttpClient, url: String, token: String): Pair<Boolean, String> {
        val req = Request.Builder().url(url).apply {
            if (token.isNotEmpty()) addHeader("Authorization", "Bearer $token")
        }.build()
        return try {
            client.newCall(req).execute().use { resp -> consume(resp, token) }
        } catch (t: Throwable) {
            false to sanitize(t, runCatching { url.toHttpUrlOrNull()?.host }.getOrNull() ?: "server", token)
        }
    }

    /** Consume a response with BOUNDED body reads. */
    internal fun consume(resp: Response, token: String): Pair<Boolean, String> {
        if (resp.code in 300..399)
            return false to "Server sent a redirect (HTTP ${resp.code}) — not followed; " +
                "check the server URL (auth token is never forwarded to another origin)."
        if (!resp.isSuccessful)
            return false to "HTTP ${resp.code} from server (read failed)."
        // Bounded read: at most MAX_BODY_CHARS chars are pulled, no matter what the
        // endpoint streams — an unbounded body.string() could exhaust memory.
        val sb = StringBuilder()
        var total = 0
        resp.body?.byteStream()?.bufferedReader()?.use { r ->
            val buf = CharArray(8192)
            while (total < MAX_BODY_CHARS) {
                val n = r.read(buf)
                if (n <= 0) break
                sb.append(buf, 0, n)
                total += n
            }
        }
        if (sb.length > MAX_BODY_CHARS) sb.setLength(MAX_BODY_CHARS)
        val body = sb.toString()
        val lines = body.lineSequence().count { it.isNotBlank() }
        return true to "Server reachable — read $lines recent message(s)."
    }

    /** Same sanitization rules as the service: no token, no stack, short. */
    internal fun sanitize(t: Throwable, host: String, token: String): String {
        val msg = when (t) {
            is java.net.SocketTimeoutException -> "connection timed out"
            is java.net.ConnectException -> "connection refused"
            is java.net.UnknownHostException -> "host not found"
            is IOException -> t.message?.take(160) ?: "network error"
            else -> t.javaClass.simpleName
        }
        return msg.replace(host, "server").let {
            if (token.isNotEmpty()) it.replace(token, "***") else it
        }.take(200)
    }
}
