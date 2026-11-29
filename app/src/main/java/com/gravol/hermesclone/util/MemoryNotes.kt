package com.gravol.hermesclone.util

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * vc83: consumer for the gateway's `review.summary` event — the "Memory updates"
 * chat setting finally has a real producer. Contract VERIFIED against the actual
 * gateway source on this host (2026-11-29), not invented:
 *
 *  - Event name `review.summary` (tui_gateway/contracts/events.py:382).
 *  - Emitted on the SESSION's event stream: session_registry.py:131 wires
 *    `agent.background_review_callback = lambda msg, sid: _emit("review.summary", sid, {"text": str(msg)})`.
 *  - Payload: `{text: string}` ONLY.
 *  - Producer emits it ONLY when the background review actually saved memory/skill
 *    entries (agent/background_review.py: `if actions: _publish_review_summary(...)`),
 *    text = locales/en.yaml `display.review.summary_callback` =
 *    "💾 Self-improvement review: {actions joined by ' · '}".
 *  - Server-side gate `display.memory_notifications` (off|on|verbose): off -> no event at all.
 *  - The official TUI consumer ignores empty/blank text (createGatewayEventHandler.ts
 *    case 'review.summary' + its unit tests).
 *  - The summary is NOT persisted in server history, so like slash rows the note is
 *    ephemeral per process; it survives back-nav/reopen via the in-memory overlay and
 *    dies on app kill.
 *
 * This object holds the pure, JVM-testable pieces; AppViewModel owns the overlay + wiring.
 */
object MemoryNotes {
    const val EVENT = "review.summary"
    /** ChatMsg.role for rendered note rows (not user/assistant — never grouped as a turn). */
    const val ROLE = "system"

    /**
     * Note text the payload actually reports, or null when it reports no change
     * (missing/non-object payload, or blank/whitespace text — same rule as the
     * official TUI consumer).
     */
    fun parseText(payload: JsonElement?): String? {
        val obj = payload as? JsonObject ?: return null
        val text = (obj["text"] as? JsonPrimitive)?.contentOrNull?.trim() ?: return null
        return if (text.isEmpty()) null else text
    }

    /** Stable per-event key: the WS frame seq dedupes replay/live duplicates of one event. */
    fun noteKey(sessionId: String?, seq: Long?): String =
        "rs-${sessionId ?: "s"}-${seq ?: System.nanoTime()}"
}
