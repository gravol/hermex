package com.gravol.hermesclone.util

import android.util.Log
import android.util.LruCache
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume

/**
 * vc80: "Link previews" — real metadata preview cards for http/https links that appear in
 * COMPLETED assistant message text. All policy lives in [LinkPreviewRules] (pure JVM,
 * unit-tested); [LinkPreviewFetcher] is the Android/OkHttp side.
 *
 * Privacy/safety contract (VERIFIED against the gateway event set, work/chat-settings-vc80):
 *  - fetch is GET-only, ≤64KB body, html-ish content-type, ≤5 redirects;
 *  - SSRF: EVERY hop is validated before its request is issued — the initial URL and
 *    each redirect destination go through normalize() (literal IPs are checked there
 *    because OkHttp bypasses the Dns hook for numeric hosts), and hostname hops are
 *    validated by our Dns, whose returned addresses are the exact sockets OkHttp then
 *    connects to — so a post-validation DNS rebind cannot steer our connection to a
 *    private address. Residual limitation is ordinary DNS semantics only: validation
 *    reflects records at fetch time, and a later fetch re-resolves.
 *  - no CookieJar → OkHttp stores/sends no cookies; no gateway cookie/token is ever
 *    attached; no custom User-Agent (plain okhttp UA, no clone identity leak).
 *  - refused/private pages: fetch never happens, but the USER may still click the link
 *    (opening is the user's authorized action, not our fetch).
 *  - disabled state = zero network code paths run (LaunchedEffect gated on the pref).
 */
object LinkPreviewRules {
    const val TAG = "HMLINK"

    /** Strip fenced ``` blocks then inline `code` spans so links inside code never preview. */
    fun stripCode(text: String): String {
        val noFences = text.split("```").filterIndexed { i, _ -> i % 2 == 0 }.joinToString("```")
        return noFences.replace(Regex("`[^`\n]*`"), " ")
    }

    private val MD_LINK = Regex("\\[[^\\]]*\\]\\((https?://[^)\\s]+)\\)")
    // bare URL run: stop at whitespace and markdown/quote delimiters, then trim trailing punctuation
    private val BARE_URL = Regex("https?://[^\\s<>)\"'\\[\\]]+")
    private val IP_LITERAL = Regex("\\d{1,3}(\\.\\d{1,3}){3}")

    /** Ordered, deduped http/https links from message text (code excluded). */
    fun extractLinks(text: String): List<String> {
        val body = stripCode(text)
        val out = LinkedHashSet<String>()
        MD_LINK.findAll(body).forEach { m ->
            normalize(m.groupValues[1])?.let(out::add)
        }
        BARE_URL.findAll(body).forEach { m ->
            normalize(m.value)?.let(out::add)
        }
        return out.toList()
    }

    /** Bare http(s) URL starting exactly at [at]; returns url + exclusive end index. */
    fun bareUrlAt(line: String, at: Int): Pair<String, Int>? {
        if (at < 0 || at >= line.length || line[at] != 'h') return null
        val m = BARE_URL.find(line, at) ?: return null
        if (m.range.first != at) return null
        return m.value to (m.range.last + 1)
    }

    /** Validate + normalize a candidate link. Only http/https, host present, no userinfo. */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '»', '"', '\'')
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        if (!uri.userInfo.isNullOrBlank()) return null // never forward credentials
        if (uri.port >= 0 && (uri.port < 1 || uri.port > 65535)) return null
        // Literal IPs bypass OkHttp's Dns hook entirely — validate them HERE or the
        // SSRF guard is bypassable with a numeric URL (caught on-device 2026-11-29).
        // InetAddress.getByName on a literal string does NO DNS.
        val host = uri.host!!
        val literalIp = IP_LITERAL.matchEntire(host) != null ||
            (host.startsWith("[") && host.endsWith("]"))
        if (literalIp) {
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return null
            if (!isPubliclyRoutable(addr)) return null
        }
        return uri.toString()
    }

    /**
     * Click-path variant of [normalize]: same structural validation (http/https, host
     * present, no userinfo, sane port) but WITHOUT the routability gate. The gate exists
     * so link-preview FETCHES can't be steered at private/CGNAT hosts (SSRF); a user
     * clicking a link on their own device is an authorized action — Jeff's links are
     * routinely Tailscale IPs (100.64/10, 192.168/16), and gating clicks on them made
     * every such URL unclickable (vc93). Never use this for fetching.
     */
    fun normalizeClickable(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '»', '"', '\'')
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        if (!uri.userInfo.isNullOrBlank()) return null // never forward credentials
        if (uri.port >= 0 && (uri.port < 1 || uri.port > 65535)) return null
        return uri.toString()
    }

    /** SSRF policy: true = safe to FETCH (publicly routable). User clicks are not gated here. */
    fun isPubliclyRoutable(addr: InetAddress): Boolean {
        if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress ||
            addr.isAnyLocalAddress || addr.isMulticastAddress
        ) return false
        val b = addr.address
        if (b.size == 4) {
            // CGNAT 100.64.0.0/10 (Tailscale carrier-grade range) is NOT site-local per JDK
            val o0 = b[0].toInt() and 0xFF; val o1 = b[1].toInt() and 0xFF
            if (o0 == 100 && o1 in 64..127) return false
            // 198.18.0.0/15 benchmark range
            if (o0 == 198 && o1 in 18..19) return false
        } else if (b.size == 16) {
            // IPv6 ULA fc00::/7
            if (b[0].toInt() and 0xFE == 0xFC) return false
        }
        return true
    }

    /** Refuse if the host fails to resolve or ANY result is non-public. */
    fun validatedAddresses(hostname: String): List<InetAddress> {
        val addrs = runCatching { InetAddress.getAllByName(hostname) }.getOrElse {
            throw IOException("dns failed")
        }
        if (addrs.isEmpty() || addrs.any { !isPubliclyRoutable(it) }) {
            throw IOException("blocked non-public host")
        }
        return addrs.toList()
    }

    data class Meta(val title: String?, val description: String?, val siteName: String?)

    private val TITLE = Regex("(?is)<title[^>]*>(.*?)</title>")
    private val META = Regex("(?is)<meta[^>]+>")
    private val CONTENT_ATTR = Regex("(?is)content\\s*=\\s*\"([^\"]*)\"|content\\s*=\\s*'([^']*)'")
    private val NAME_ATTR = Regex("(?is)(?:property|name)\\s*=\\s*\"([^\"]*)\"|(?:property|name)\\s*=\\s*'([^']*)'")

    /**
     * Bounded minimal HTML metadata parse (no HTML library, no JS). Input capped at 256KB.
     * og:title/og:description/og:site_name take precedence over <title>/meta description.
     */
    fun parseMeta(html: String): Meta {
        val src = if (html.length > 262_144) html.substring(0, 262_144) else html
        fun metaContent(key: String): String? =
            META.findAll(src).firstOrNull { m ->
                val name = NAME_ATTR.find(m.value)?.groupValues?.let {
                    if (it[1].isNotEmpty()) it[1] else it[2]
                } ?: return@firstOrNull false
                name.equals(key, ignoreCase = true)
            }?.let { m ->
                CONTENT_ATTR.find(m.value)?.groupValues?.let { if (it[1].isNotEmpty()) it[1] else it[2] }
            }?.let(::unescape)?.takeIf { it.isNotBlank() }

        val title = metaContent("og:title")
            ?: TITLE.find(src)?.groupValues?.get(1)?.let { unescape(it).trim() }?.takeIf { it.isNotBlank() }
        val desc = metaContent("og:description") ?: metaContent("description")
        val site = metaContent("og:site_name")
        return Meta(
            title = title?.let { cap(it, 200) },
            description = desc?.let { cap(it, 300) },
            siteName = site?.let { cap(it, 60) },
        )
    }

    private fun cap(s: String, n: Int) = if (s.length <= n) s else s.take(n - 1) + "…"

    private val ENTITIES = mapOf(
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"",
        "&#39;" to "'", "&apos;" to "'", "&#x27;" to "'", "&#34;" to "\"",
        "&nbsp;" to " ",
    )

    internal fun unescape(s: String): String {
        var out = s
        ENTITIES.forEach { (k, v) -> out = out.replace(k, v) }
        out = Regex("&#(\\d+);").replace(out) { m ->
            m.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }
                ?.let { runCatching { String(Character.toChars(it)) }.getOrDefault("") } ?: ""
        }
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.takeIf { it in 32..0x10FFFF }
                ?.let { runCatching { String(Character.toChars(it)) }.getOrDefault("") } ?: ""
        }
        return out
    }
}

/** Android side: guarded, cached, cancellable fetch. Logcat TAG "HMLINK" (host + outcome only). */
object LinkPreviewFetcher {
    data class Preview(val host: String, val title: String?, val description: String?, val siteName: String?)
    sealed class Outcome {
        data class Ok(val preview: Preview) : Outcome()
        data object Blocked : Outcome()   // SSRF/private host — never retried
        data object Failed : Outcome()    // network/error/non-html — honest absence, no fake card
    }

    /**
     * Per-hop redirect policy (vc81 fix): OkHttp skips the custom Dns for LITERAL IP
     * hosts, so a public→private literal redirect (e.g. Location: http://100.64.0.1/)
     * would otherwise connect unchecked. Every hop destination therefore goes through
     * the same LinkPreviewRules.normalize() policy as the initial URL — literal
     * private/CGNAT/ULA IPs, credentials and non-http(s) schemes are refused BEFORE
     * chain.proceed. Hostname hops stay guarded by the Dns hook at connect time.
     * Extracted as a named interceptor so unit tests drive the REAL client seam.
     */
    internal val redirectGuard = Interceptor { chain ->
        var req = chain.request()
        var hops = 0
        while (true) {
            val resp = chain.proceed(req)
            if (!resp.isRedirect) return@Interceptor resp
            val loc = resp.header("Location")
            resp.close()
            hops++
            if (hops > 5) throw IOException("too many redirects")
            val next = loc?.let { runCatching { req.url.resolve(it) }.getOrNull() }?.toString()
                ?: throw IOException("bad redirect")
            val safe = LinkPreviewRules.normalize(next)
                ?: throw IOException("blocked redirect destination")
            req = req.newBuilder().url(safe).build()
        }
        error("unreachable")
    }

    private val client = OkHttpClient.Builder()
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                LinkPreviewRules.validatedAddresses(hostname)
        })
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        // manual redirect loop so EVERY hop re-resolves through the SSRF-guarded Dns and
        // the hop count is capped at 5 (OkHttp's internal follow would allow 20)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(redirectGuard)
        .build()

    private val cache = LruCache<String, Outcome>(50)

    fun peek(url: String): Outcome? = cache.get(url)

    /** Off the main thread, cancellable via coroutine cancellation (call.cancel()). */
    suspend fun fetch(url: String): Outcome {
        cache.get(url)?.let { return it }
        // vc81: do NOT trust the caller — the initial URL runs through the same
        // normalize() policy as every redirect hop (literal private IPs would bypass
        // the Dns hook, so they must be refused HERE, before any request is issued).
        val safe = LinkPreviewRules.normalize(url)
            ?: return Outcome.Blocked.also { cache.put(url, it) }
        val host = runCatching { URI(safe).host }.getOrNull() ?: "?"
        val outcome = suspendCancellableCoroutine { cont ->
            val call = client.newCall(Request.Builder().url(safe).get().build())
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // OkHttp wraps Dns refusals in RouteException("Failed to connect") —
                    // walk the cause chain for our "blocked non-public host" marker
                    var blocked = false
                    var c: Throwable? = e
                    while (c != null) {
                        if (c.message?.contains("blocked") == true) { blocked = true; break }
                        c = c.cause
                    }
                    if (!cont.isCancelled) cont.resume(if (blocked) Outcome.Blocked else Outcome.Failed)
                }
                override fun onResponse(call: Call, response: Response) {
                    val o = try {
                        val ct = response.header("content-type")?.lowercase() ?: ""
                        if (!response.isSuccessful || !(ct.contains("text/html") || ct.isEmpty())) {
                            Outcome.Failed
                        } else {
                            // bounded read: peekBody never exceeds 64KB regardless of server
                            val html = response.peekBody(64L * 1024).string()
                            val m = LinkPreviewRules.parseMeta(html)
                            if (m.title == null && m.description == null && m.siteName == null)
                                Outcome.Failed
                            else Outcome.Ok(Preview(host, m.title, m.description, m.siteName))
                        }
                    } catch (e: IOException) {
                        if (e.message?.contains("blocked") == true) Outcome.Blocked else Outcome.Failed
                    } finally {
                        response.close()
                    }
                    if (!cont.isCancelled) cont.resume(o)
                }
            })
        }
        cache.put(url, outcome)
        // permanent, bounded, sanitized (host + outcome only — no full URL, no query strings)
        Log.d(LinkPreviewRules.TAG, "preview host=$host -> " + when (outcome) {
            is Outcome.Ok -> "ok"; Outcome.Blocked -> "blocked-ssrf"; Outcome.Failed -> "failed"
        })
        return outcome
    }

    /** Test/QA helper: run fetch on IO (kept out of the UI path). */
    suspend fun fetchOnIo(url: String): Outcome = withContext(Dispatchers.IO) { fetch(url) }
}
