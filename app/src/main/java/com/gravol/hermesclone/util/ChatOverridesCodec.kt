package com.gravol.hermesclone.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * vc80/vc83: codec for the hm_chat "chat_overrides" JSON —
 * {durableLongSessionId: {storeKey: bool}}. Keyed on the DURABLE LONG id, never
 * the resume shortId (short ids change per resume and silently orphan overrides).
 *
 * vc83 RETENTION FIX: the old AppViewModel.saveChatOverrides silently evicted
 * everything but the newest 100 entries — a user's older per-chat choices vanished
 * with no notice. Entries are tiny JSON booleans, so there is no reason to evict
 * user data: the codec keeps EVERY entry, and none is ever dropped on save.
 * (Decoding is lenient: non-boolean values are skipped, never crash the load.)
 */
object ChatOverridesCodec {
    private val Json_ = Json

    fun decode(raw: String?): Map<String, Map<String, Boolean>> = runCatching {
        if (raw.isNullOrBlank()) return emptyMap()
        val root = Json_.parseToJsonElement(raw) as? JsonObject ?: return emptyMap()
        root.mapNotNull { (sid, el) ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            sid to obj.mapNotNull { (k, v) ->
                val b = (v as? JsonPrimitive)?.booleanOrNull ?: return@mapNotNull null
                k to b
            }.toMap()
        }.toMap()
    }.getOrDefault(emptyMap())

    /** Encodes the FULL map — no trimming, no eviction, no reordering loss. */
    fun encode(map: Map<String, Map<String, Boolean>>): String = buildJsonObject {
        map.forEach { (sid, ov) -> putJsonObject(sid) { ov.forEach { (k, v) -> put(k, v) } } }
    }.toString()
}
