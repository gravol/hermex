package com.gravol.hermesclone.ntfy

import com.gravol.hermesclone.model.NtfyConfig
import com.gravol.hermesclone.model.NtfyTopicEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * vc77: ntfy frame model + parser. Server->client frames carry `event` (NOT `type`):
 * open / message / keepalive / poll_request (measured live against the BigRed ntfy 2.x
 * server 2026-11-28 — see work/ntfy-vc77/probe-output.txt). Unknown events are ignored.
 */

@Serializable
data class NtfyFrame(
    val event: String,
    val id: String? = null,
    val time: Long? = null,
    val topic: String? = null,
    val title: String? = null,
    val message: String? = null,
    val priority: Int? = null,
    val click: String? = null,
)

object NtfyFrames {
    private val json = Json { ignoreUnknownKeys = true }

    /** Returns null for malformed frames — a parse failure must never crash the loop. */
    fun parse(raw: String): NtfyFrame? = runCatching {
        val obj = json.parseToJsonElement(raw) as? JsonObject ?: return@runCatching null
        // time may arrive as a number or a string depending on endpoint
        val timeVal = obj["time"]?.jsonPrimitive?.content?.toLongOrNull()
        val f = json.decodeFromJsonElement(NtfyFrame.serializer(), obj)
        f.copy(time = f.time ?: timeVal)
    }.getOrNull()

    /** Message frames only; everything else (open/keepalive/poll_request) is control. */
    fun isMessage(f: NtfyFrame) = f.event == "message"
}

/**
 * Minimal key/value persistence seam so the cursor/dedupe store is JVM-testable
 * (the Android impl is a plain SharedPreferences-backed map).
 */
interface NtfyPrefStore {
    fun get(key: String): String?
    fun set(key: String, value: String)
}

/**
 * Per server+topic catch-up cursor + id dedupe, persisted so replay survives process
 * restart and different servers never share state.
 *
 * Measured protocol facts this encodes (probe 2026-11-28):
 *  - message ids are base64 snowflakes with a random component — NOT order-comparable,
 *    so `id <= lastId` would DROP messages. The sortable field is `time` (unix seconds).
 *  - reconnect catch-up uses `?since=<cursor - overlap>`; the overlap can re-deliver
 *    messages, hence the persisted id dedupe.
 *  - first connect has NO cursor: the caller pins `since=<now>` (see NtfyConfig) —
 *    `since=latest` was MEASURED to replay the newest retained message on ntfy 2.x.
 *  - topic names are CASE-SENSITIVE (ntfy treats them as opaque ids): identity keys
 *    must not lowercase them or `foo`/`Foo` would share cursor and dedupe state.
 */
class NtfyCursorStore(private val store: NtfyPrefStore) {
    companion object {
        private const val VERSION = "ntfy_c3"
        private const val SEEN_VERSION = "ntfy_s3"
        internal const val SEEN_CAP = 256
        /** Reconnect overlap: re-fetch a few seconds and dedupe, never miss a boundary. */
        const val OVERLAP_SEC = 5L

        /** Fresh-topic history gate: drop frames older than the connection watermark. */
        fun isBeforeWatermark(time: Long?, watermark: Long?): Boolean =
            watermark != null && (time ?: 0L) < watermark
    }

    private fun cursorKey(server: String, topic: NtfyTopicEntry) =
        "${VERSION}_${NtfyConfig.serverId(server)}_${topic.name}"

    private fun seenKey(server: String, topic: NtfyTopicEntry) =
        "${SEEN_VERSION}_${NtfyConfig.serverId(server)}_${topic.name}"

    /** null = never connected for this server+topic -> fresh watermark applies. */
    fun cursor(server: String, topic: NtfyTopicEntry): Long? =
        store.get(cursorKey(server, topic))?.toLongOrNull()

    /** since= param for a REconnect (cursor minus overlap); null on first connect. */
    fun reconnectSince(server: String, topic: NtfyTopicEntry): Long? =
        cursor(server, topic)?.minus(OVERLAP_SEC)

    /**
     * Persist the INITIAL server-time cursor for a genuinely fresh topic, from the
     * `open` frame — setIfAbsent, so later opens never overwrite it forward. This is
     * what closes the "fresh topic, zero messages, outage, first message while
     * offline" hole: without a persisted cursor, reconnect would treat the topic as
     * brand-new again (since=now) and DROP that first offline message. No seen-ids
     * are invented here — only the time cursor is seeded.
     */
    fun initCursor(server: String, topic: NtfyTopicEntry, serverTimeSec: Long) {
        if (store.get(cursorKey(server, topic)) == null)
            store.set(cursorKey(server, topic), serverTimeSec.toString())
    }

    /**
     * A topic stays history-guarded (frames older than its initial cursor are
     * dropped) until its FIRST accepted message. Identity of "guarded":
     * cursor exists (seeded at open) AND no seen ids yet. Survives reconnect and
     * process restart because both parts are persisted.
     */
    fun isFreshUntilFirstMessage(server: String, topic: NtfyTopicEntry): Boolean =
        cursor(server, topic) != null && (store.get(seenKey(server, topic)) ?: "").isEmpty()

    /**
     * Record one message. Returns false (and posts nothing) when the id was already
     * seen for this server+topic — dedupe is by id, independent of `time` ordering.
     */
    fun accept(server: String, topic: NtfyTopicEntry, id: String, time: Long?): Boolean {
        val sKey = seenKey(server, topic)
        val seen = (store.get(sKey) ?: "").split(',').filter { it.isNotEmpty() }.toMutableList()
        if (seen.contains(id)) return false
        seen.add(id)
        while (seen.size > SEEN_CAP) seen.removeAt(0)
        store.set(sKey, seen.joinToString(","))
        val prev = cursor(server, topic) ?: 0L
        val t = time ?: System.currentTimeMillis() / 1000
        if (t > prev) store.set(cursorKey(server, topic), t.toString())
        return true
    }
}
