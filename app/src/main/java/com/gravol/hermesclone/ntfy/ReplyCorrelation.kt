package com.gravol.hermesclone.ntfy

/**
 * vc78 review-fix: honest outcome classification for an inline reply.
 *
 * VERIFIED against the gateway source (tui_gateway/methods_prompt.py +
 * session_auto_continue.py, checkout 56e3db2b16d):
 *  - `prompt.submit` on an IDLE session claims the turn and returns
 *    {status:"streaming"} — the first `message.complete` for that session after
 *    this point IS our turn (message.complete fires at TURN end, after all tool
 *    round trips; the payload carries no turn id, so this submit-status →
 *    first-completion rule is the only correlation the contract offers).
 *  - on a BUSY session the prompt is folded into the running turn
 *    ({status:"steered"|"redirected"}) or deferred ({status:"queued"}). The
 *    first `message.complete` we would see belongs to the OTHER turn — claiming
 *    it as "your answer" would be a lie, so we report accepted/queued honestly
 *    and never preview an unrelated completion.
 *  - a JSON-RPC error answer is a KNOWN refusal (nothing accepted) — retry-safe.
 *  - a transport death after the frame was written is AMBIGUOUS — the prompt may
 *    or may not have been admitted; never auto-retry, never claim failure.
 */
object ReplyCorrelation {
    /** Only an explicitly completed turn may expose answer text in a notification. */
    fun completionNotice(status: String?): String? = when (status) {
        "complete" -> null
        "interrupted" -> "The turn was interrupted — open the session to check."
        "error" -> "The turn ended with an error — open the session to check."
        else -> "Completion status was not confirmed — open the session to check."
    }

    enum class Submit { ANSWERABLE, INJECTED, QUEUED, UNKNOWN }

    /** Map a prompt.submit result status to what we may honestly claim. */
    fun fromStatus(status: String?): Submit = when (status) {
        "streaming" -> Submit.ANSWERABLE
        "steered", "redirected" -> Submit.INJECTED
        "queued" -> Submit.QUEUED
        else -> Submit.UNKNOWN
    }

    /**
     * Sanitize an exception/gateway message for a NOTIFICATION (public surface):
     * strip URLs and any user:pass@ credentials, flatten newlines, hard-cap length.
     */
    fun sanitizeReason(raw: String?, fallback: String = "The reply could not be sent"): String {
        val s = raw ?: return fallback
        var out = s.replace(Regex("\\s+"), " ").trim()
        out = out.replace(Regex("https?://\\S*"), "[url]")
        out = out.replace(Regex("//[^/\\s]*:[^@/\\s]*@"), "//[credential]@")
        if (out.isBlank()) out = fallback
        return out.take(120)
    }
}
