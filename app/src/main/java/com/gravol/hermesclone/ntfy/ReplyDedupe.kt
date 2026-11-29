package com.gravol.hermesclone.ntfy

import android.content.Context
import java.security.MessageDigest

/** hm_local-backed [NtfyPrefStore] usable from any component (service, receiver). */
class LocalPrefStore(ctx: Context) : NtfyPrefStore {
    private val p = ctx.getSharedPreferences("hm_local", Context.MODE_PRIVATE)
    override fun get(key: String): String? = p.getString(key, null)
    override fun set(key: String, value: String) = p.edit().putString(key, value).apply()

    /** Drop the obsolete v1 per-claim keys (weak text-hash identity, this rewrite). */
    fun clearLegacy(prefix: String) {
        val drop = p.all.keys.filter { it.startsWith(prefix) }
        if (drop.isNotEmpty()) p.edit().apply { drop.forEach { remove(it) } }.apply()
    }
}

/**
 * vc78 review-fix: durable per-submission claim state machine for inline replies.
 *
 * Identity is a SHA-256 digest over (gateway, profile, session, text) — the old
 * `text.hashCode()|length` key collided (two different texts with equal hashCode and
 * length share a key) and carried no profile. Only the digest is ever stored: never
 * the reply text itself.
 *
 * States (persisted under ONE prefs key as a pruned digest→"state|ts" map):
 *   CLAIMED   — intent accepted, submission not yet resolved
 *   SUBMITTED — gateway RPC answered with a result (accepted, or busy-accepted)
 *   UNKNOWN   — send attempted, outcome ambiguous (transport died mid-flight)
 * A claim is RETAINED through the guard window in all three states, so a delayed
 * redelivery of the same PendingIntent after the submit ACK can never re-send.
 * It is RELEASED only on a KNOWN-REJECTED, PRE-SUBMIT failure (login refused,
 * session not found, JSON-RPC error answer, socket that never sent) — the only
 * class of failure where a retry provably cannot duplicate.
 *
 * Atomicity: the read-modify-write happens under a process-wide lock. The reply
 * service is non-exported and runs in the app process, so this is the whole
 * story; a second process would need a file lock (documented, not silently
 * assumed).
 *
 * This is best effort, not exactly-once: the gateway's prompt.submit has no
 * idempotency key, so "delivered exactly once" is beyond the backend contract.
 * What this guarantees: no AUTOMATIC re-send of an identical submission inside
 * the guard window, and honest outcome states for everything else.
 */
class ReplyDedupe(private val store: NtfyPrefStore) {

    enum class State { CLAIMED, SUBMITTED, UNKNOWN }

    companion object {
        /** v2 = single-key JSON map of digest→"state|ts" (v1 was per-claim keys
         *  keyed by a weak text hash; those keys are cleaned up on first write). */
        const val KEY = "ntfy_reply_claims_v2"
        private const val V1_PREFIX = "ntfy_pending_reply_v1"

        /** Redelivery / double-tap guard window. A deliberate retry after a
         *  VISIBLE known-rejection is released early and not affected. */
        const val GUARD_WINDOW_MS = 90_000L
        /** Expired entries are pruned once past 4× the window (bounded state). */
        const val PRUNE_MS = GUARD_WINDOW_MS * 4

        /** Process-wide lock: the service creates a new ReplyDedupe per intent,
         *  so per-instance synchronization would not serialize claims. */
        private val LOCK = Any()

        /** Strong per-submission identity: gw, profile, session and text, NUL-separated. */
        fun claimKey(gatewayId: String, profile: String, sessionId: String, text: String): String {
            val joined = "v2\u0000$gatewayId\u0000$profile\u0000$sessionId\u0000$text"
            val md = MessageDigest.getInstance("SHA-256").digest(joined.toByteArray())
            return md.joinToString("") { "%02x".format(it) }
        }
    }

    /** Parse the stored map. Malformed lines are dropped (self-healing). */
    private fun load(): HashMap<String, Pair<State, Long>> {
        val out = HashMap<String, Pair<State, Long>>()
        val raw = store.get(KEY) ?: return out
        raw.split('\n').forEach { line ->
            val parts = line.split('|')
            if (parts.size == 3) {
                val st = parts[1].singleOrNull()?.let { c ->
                    when (c) { 'C' -> State.CLAIMED; 'S' -> State.SUBMITTED; 'U' -> State.UNKNOWN; else -> null }
                } ?: return@forEach
                val ts = parts[2].toLongOrNull() ?: return@forEach
                if (ts > 0) out[parts[0]] = st to ts
            }
        }
        return out
    }

    private fun save(map: HashMap<String, Pair<State, Long>>, nowMs: Long) {
        // Prune expired entries so the single key stays bounded.
        val it = map.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (nowMs - e.value.second > PRUNE_MS) it.remove()
        }
        store.set(KEY, map.entries.joinToString("\n") { "${it.key}|${it.value.first.letter()}|${it.value.second}" })
    }

    private fun State.letter() = when (this) {
        State.CLAIMED -> 'C'; State.SUBMITTED -> 'S'; State.UNKNOWN -> 'U'
    }

    /**
     * Returns true when THIS submission was claimed (proceed); false when an identical
     * submission is CLAIMED/SUBMITTED/UNKNOWN inside the guard window (refuse — no re-send).
     */
    fun tryClaim(key: String, nowMs: Long): Boolean = synchronized(LOCK) {
        val map = load()
        map[key]?.let { (st, ts) ->
            if (nowMs - ts < GUARD_WINDOW_MS) return@synchronized false
        }
        map[key] = State.CLAIMED to nowMs
        save(map, nowMs)
        // One-time cleanup of the v1 weak-hash keys this rewrite obsoleted.
        runCatching { (store as? LocalPrefStore)?.clearLegacy(V1_PREFIX) }
        true
    }

    /** The gateway answered the submit RPC (accepted or busy-accepted). RETAINED. */
    fun markSubmitted(key: String, nowMs: Long) = transition(key, State.SUBMITTED, nowMs)

    /** Send attempted, outcome ambiguous (timeout / socket died mid-flight). RETAINED. */
    fun markUnknown(key: String, nowMs: Long) = transition(key, State.UNKNOWN, nowMs)

    private fun transition(key: String, st: State, nowMs: Long) = synchronized(LOCK) {
        val map = load()
        map[key] = st to nowMs
        save(map, nowMs)
    }

    /** Current state, or null when nothing is retained for this identity. */
    fun stateOf(key: String): State? = synchronized(LOCK) { load()[key]?.first }

    /**
     * Release ONLY on a known-rejected pre-submit failure: the request provably never
     * reached (or was provably refused by) the gateway, so a retry cannot duplicate.
     */
    fun release(key: String, nowMs: Long = System.currentTimeMillis()) = synchronized(LOCK) {
        val map = load()
        map.remove(key)
        save(map, nowMs)
    }
}
