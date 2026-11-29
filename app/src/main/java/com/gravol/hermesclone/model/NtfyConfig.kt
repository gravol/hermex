package com.gravol.hermesclone.model

import java.net.URI

/**
 * vc77: app-native ntfy delivery — configuration + validation (pure JVM, unit-tested).
 *
 * Transport policy (intentional, documented in docs/ntfy-delivery.md):
 *  - This clone lineage NEVER contained Nous/FCM native push (no Firebase deps, no
 *    FirebaseMessagingService, no token registration — see the audit in
 *    work/notification-ntfy-plan.md §1). There is no legacy push path to disable.
 *  - Background delivery is ntfy ONLY: a user-configured self-hosted (or HTTPS) ntfy
 *    server, subscribed to by the app's own foreground service.
 *  - FAIL CLOSED: server, topics and the master switch default EMPTY/OFF. There are no
 *    compiled-in dev-server addresses, no auto-subscribed public topics, and no
 *    fallback rail. An enabled-but-incomplete config never starts the service.
 *  - Cleartext http:// is accepted ONLY for literal private/LAN/tailnet IP hosts
 *    (enforced here at config time — network_security_config cannot scope a runtime
 *    host; the manifest's existing usesCleartextTraffic=true stays as-is, so this
 *    app-side validation is the enforcement point, with the residual limitation
 *    documented in docs/ntfy-delivery.md). Everything else must be https://.
 */

/** One subscribed topic with an OPTIONAL explicit category assignment (`name=category`). */
data class NtfyTopicEntry(val name: String, val category: String?)

object NtfyConfig {
    // hm_local preference keys. PREF_TOKEN is a secret: it is written from the settings
    // field only, never placed in UiState, never logged, and masked in the debug export.
    const val PREF_ENABLED = "ntfy_enabled"
    const val PREF_SERVER = "ntfy_server"
    const val PREF_TOPICS = "ntfy_topics"
    const val PREF_TOKEN = "ntfy_token"
    // Service -> prefs status channel (sanitized; never contains the token).
    const val PREF_STATUS = "ntfy_status_v1"
    const val PREF_LAST_ERROR = "ntfy_last_error_v1"

    /** Categories an explicit `topic=category` assignment may use. These map 1:1 to the
     *  existing cp_notif_* toggles. Classification is ONLY from this explicit user
     *  assignment — topic names are never guessed or magic-matched. */
    val CATEGORIES = setOf("agent", "approvals", "automations", "gateway")

    const val MAX_TOPICS = 20

    /** ntfy topic name charset (server-side rule): [a-zA-Z0-9_-]{1,64}.
     *  Topic NAMES ARE CASE-SENSITIVE (ntfy treats them as opaque ids): `foo` and
     *  `Foo` are different topics with independent cursors/dedupe. */
    private val topicNameRe = Regex("[A-Za-z0-9_-]{1,64}")

    /**
     * Export/log sanitizer: any secret-shaped key (password/token) is masked.
     * Pure + unit-tested with a conspicuously synthetic fixture value.
     */
    fun maskSecret(key: String, value: String): String =
        if (key.contains("password", true) || key.contains("token", true)) "***" else value

    /**
     * Validate a server URL. Returns null when VALID, or a user-facing error string
     * (callers treat non-null as failure; use normalizedServerUrl for storage form).
     */
    fun validateServerUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Server URL is empty."
        val scheme = trimmed.substringBefore("://", "").lowercase()
        if (scheme != "http" && scheme != "https")
            return "Server must start with http:// or https://"
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return "Server URL could not be parsed."
        val host = uri.host
            ?: return "Server URL has no host."
        if (uri.userInfo != null) return "Server URL must not embed credentials."
        if (!uri.query.isNullOrEmpty()) return "Server URL must not include a query."
        if (uri.fragment != null) return "Server URL must not include a fragment."
        if (uri.port != -1 && (uri.port < 1 || uri.port > 65535)) return "Server port is out of range."
        // Path dot-segments / encoded traversal are ambiguous once joined with the
        // topic path — reject them outright (the topic goes after the base path).
        val rawPath = uri.rawPath ?: ""
        if (rawPath.split('/').any { it == ".." || it == "." })
            return "Server URL path must not contain '.' or '..' segments."
        if (rawPath.contains("%2e", true))
            return "Server URL path must not contain encoded '.' segments."
        if (scheme == "http" && !isPrivateHost(host))
            return "Cleartext http:// is only allowed for private LAN/tailnet IP addresses — use https:// for other servers."
        return null
    }

    /**
     * Canonical storage form: lowercases ONLY the scheme and the host (both
     * case-insensitive per RFC), PRESERVING the raw path case/encoding and the port.
     * (URL paths are case-sensitive; lowercasing them would break a server under a
     * case-sensitive base path like https://host/Ntfy.)
     */
    fun normalizedServerUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        val scheme = trimmed.substringBefore("://", "").lowercase()
        val rest = trimmed.substringAfter("://", "")
        val slash = rest.indexOf('/')
        val authority = if (slash >= 0) rest.substring(0, slash) else rest
        val path = if (slash >= 0) rest.substring(slash) else ""
        val hostEnd = if (authority.startsWith("["))
            authority.indexOf(']').let { if (it >= 0) it + 1 else authority.length }
        else authority.indexOf(':').takeIf { it >= 0 } ?: authority.length
        val host = authority.substring(0, hostEnd).lowercase()
        val port = authority.substring(hostEnd) // ":8080" or ""
        return "$scheme://$host$port$path"
    }

    /**
     * True only for hosts that are PROVABLY private without DNS: loopback names, and
     * literal IPv4 in 127/8, 10/8, 172.16/12, 192.168/16, 169.254/16 (link-local) or
     * 100.64/10 (Tailscale CGNAT range), plus IPv6 ::1. Any hostname that would need a
     * DNS answer to classify is NOT provably private → cleartext is refused for it.
     */
    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase().removeSurrounding("[", "]")
        if (h == "localhost") return true
        if (h == "::1") return true
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) && it.length <= 3 }) {
            val oct = parts.map { it.toInt() }
            if (oct.any { it > 255 }) return false
            return when (oct[0]) {
                10 -> true
                127 -> true
                172 -> oct[1] in 16..31
                192 -> oct[1] == 168
                169 -> oct[1] == 254
                100 -> oct[1] >= 64 && oct[1] <= 127 // CGNAT / Tailscale 100.64.0.0/10
                else -> false
            }
        }
        return false
    }

    /**
     * Parse the topics field: comma-separated `name` or `name=category`.
     * Returns (entries, errors). Entries are kept for the valid ones so partial
     * input still shows in the field; the service refuses to start when errors exist.
     */
    fun parseTopics(raw: String): Pair<List<NtfyTopicEntry>, List<String>> {
        val entries = mutableListOf<NtfyTopicEntry>()
        val errors = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (piece in raw.split(',')) {
            val t = piece.trim()
            if (t.isEmpty()) continue
            val name = t.substringBefore('=', t)
            val cat = if (t.contains('=')) t.substringAfter('=') else null
            if (!topicNameRe.matches(name)) {
                errors.add("\"$name\": topic names are 1–64 chars of A–Z a–z 0–9 - _")
                continue
            }
            if (cat != null && cat.lowercase() !in CATEGORIES) {
                errors.add("\"$t\": category must be one of ${CATEGORIES.joinToString("/")}")
                continue
            }
            if (!seen.add(name)) { // topic names are case-sensitive: foo ≠ Foo
                errors.add("\"$name\": duplicate topic")
                continue
            }
            entries.add(NtfyTopicEntry(name, cat?.lowercase()))
        }
        if (entries.size + errors.size > MAX_TOPICS) errors.add("At most $MAX_TOPICS topics")
        return entries to errors
    }

    /** True when a complete, valid config exists (server + >=1 clean topic). */
    fun isComplete(server: String, topicsRaw: String): Boolean {
        if (server.isBlank()) return false
        if (validateServerUrl(server) != null) return false
        val (entries, errors) = parseTopics(topicsRaw)
        return entries.isNotEmpty() && errors.isEmpty()
    }

    /**
     * WebSocket subscription URL: ws(s)://host/<t1,t2,...>/ws[?since=unixSeconds].
     * ntfy has NO global /ws (SPA catch-all) — the topic list is part of the path,
     * and multiple topics share the ONE connection. Catch-up is a query param;
     * ntfy accepts no client frames. `since` is omitted for the first connect.
     */
    fun wsUrl(server: String, topics: List<NtfyTopicEntry>, sinceEpochSec: Long?): String {
        val base = normalizedServerUrl(server)
            .replace("http://", "ws://")
            .replace("https://", "wss://")
        val joined = topics.joinToString(",") { it.name }
        val since = if (sinceEpochSec != null) "?since=$sinceEpochSec" else ""
        return "$base/$joined/ws$since"
    }

    /** First-connect catch-up. MEASURED on the live server (vc77 QA 2026-11-28):
     *  `since=latest` REPLAYS the newest retained message — so a fresh subscription
     *  must instead pin `since=<now>`: only messages published after we connect. */
    fun wsUrlFresh(server: String, topics: List<NtfyTopicEntry>, nowEpochSec: Long): String {
        val base = normalizedServerUrl(server)
            .replace("http://", "ws://")
            .replace("https://", "wss://")
        return "$base/${topics.joinToString(",") { it.name }}/ws?since=$nowEpochSec"
    }

    /**
     * Test-connection URL: an authenticated, NON-publishing read of the first topic.
     * `poll=1` returns retained messages and closes — proves reachability + read auth,
     * NOT that the phone can be pushed (no subscription is kept).
     */
    fun pollUrl(server: String, firstTopic: NtfyTopicEntry): String =
        "${normalizedServerUrl(server)}/${firstTopic.name}/json?poll=1&since=1m"

    /**
     * One-way server identity for pref keys (never the raw URL, never the token).
     * SHA-256 of the canonical URL (16 hex chars): String.hashCode was collision
     * prone and two different servers sharing a hash would have shared cursors /
     * seen-id sets, silently dropping or replaying messages across servers.
     */
    fun serverId(server: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(normalizedServerUrl(server).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
}
