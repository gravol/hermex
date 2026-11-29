package com.gravol.hermesclone.model

/**
 * vc78: validated deep-link routing for ntfy push notifications.
 *
 * The ONLY click URI this app ever acts on is exactly
 *     hermex://session/<session-id>
 * — the scheme the hermes-ops turnwatch publisher emits as the ntfy `X-Click`
 * header (verified against the live publisher: title "Turn finished | <title>",
 * body = answer preview, click = hermex://session/<durable DB key>).
 *
 * Everything else (other schemes, other hosts, extra path segments, query,
 * fragment, userinfo, port, encoded traversal, oversized ids) is REJECTED and
 * the notification falls back to the plain "open this app" content intent.
 * A publisher-supplied URI is never handed to an external intent resolver and
 * never used to navigate by message-text matching.
 *
 * Gateway/profile identity is NOT carried by the link. It comes from the
 * user's explicit association (Settings ▸ Notifications ▸ Session links),
 * stored in hm_local (`ntfy_link_gw`, `ntfy_link_profile`). With no
 * association the app fails closed: the tap opens the app with an honest
 * toast and opens NO session.
 */
object NotificationRouting {
    const val SCHEME = "hermex"
    const val HOST = "session"

    /** Durable session keys observed on the wire: 20261129_042844_2bb7d5,
     *  cron_4778dfbd3e46_20261125_070000, plus legacy hex forms. ASCII, no
     *  separators that could smuggle a path/query/host, bounded length. */
    private val SESSION_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_\\-.:]{0,127}$")

    data class SessionLink(val sessionId: String)

    /** Strict parse; null = not a supported link (caller must fall back). */
    fun parseSessionClick(click: String?): SessionLink? {
        if (click.isNullOrBlank() || click.length > 256) return null
        // No whitespace anywhere (would hide fragments/second URIs).
        if (click.any { it.isWhitespace() }) return null
        val uri = runCatching { java.net.URI(click) }.getOrNull() ?: return null
        if (uri.scheme != SCHEME) return null            // case-sensitive on purpose
        if (uri.host != HOST) return null                // rejects hermex://evil/session/a
        if (uri.port != -1 || uri.userInfo != null || uri.query != null || uri.fragment != null)
            return null
        if (uri.isOpaque) return null                    // hermex:session/a has no authority
        val segments = uri.path.split('/')
        // path must be exactly "/<id>" — one non-empty segment, no trailing slash,
        // no empty/dot segments (URI keeps %2F encoded in getPath, but be explicit).
        if (segments.size != 2 || segments[0] != "" ) return null
        val id = segments[1]
        if (!isValidSessionId(id)) return null
        return SessionLink(id)
    }

    /** Defense in depth: MainActivity re-validates the extra even though only our
     *  own code builds the PendingIntent. */
    fun isValidSessionId(id: String): Boolean =
        id.matches(SESSION_ID) && !id.contains("..")
}
