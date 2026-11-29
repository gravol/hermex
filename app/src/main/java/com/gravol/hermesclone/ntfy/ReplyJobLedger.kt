package com.gravol.hermesclone.ntfy

import java.util.concurrent.ConcurrentHashMap

/**
 * vc78 review-fix: tracks in-flight reply jobs by startId so the service never
 * kills another job's work.
 *
 * The old code called stopSelf() on every duplicate onStartCommand and on every
 * completed runReply — with two replies in flight (distinct sessions, or a real
 * second reply while the first is still waiting for its turn), the first
 * completion tore down the service and cancelled the shared scope, killing the
 * second reply mid-flight.
 *
 * Rule: a job may stop the service ONLY when it is the last active job AND no
 * later startId is outstanding. stopSelfResult(startId) is then used so a late
 * "handled" report for an already-superseded startId cannot stop a newer start.
 */
class JobLedger {
    private val active = ConcurrentHashMap.newKeySet<Int>()
    private var lastStartId = 0

    @Synchronized
    fun begin(startId: Int) {
        active.add(startId)
        if (startId > lastStartId) lastStartId = startId
    }

    /**
     * Returns the startId to report as handled via stopSelfResult, or null when
     * other jobs are still active. When the last job finishes, the newest known
     * startId (including refused ones, which carry no work but still count as a
     * START the system expects handled) is returned so the service can actually
     * stop. stopSelfResult() then refuses to stop if an even newer start arrived
     * meanwhile — the safe race outcome.
     */
    @Synchronized
    fun finish(startId: Int): Int? {
        active.remove(startId)
        return if (active.isEmpty()) maxOf(lastStartId, startId) else null
    }

    /** A duplicate/refused start adds no work: it may be handled (stopping the
     *  service) only when nothing is active; otherwise its id is remembered and
     *  reported by the last job's finish(). */
    @Synchronized
    fun mayStopAfterRefusal(startId: Int): Int? {
        if (startId > lastStartId) lastStartId = startId
        return if (active.isEmpty()) lastStartId else null
    }

    @Synchronized
    fun activeCount(): Int = active.size
}

/**
 * Small pool of notification ids for per-job progress cards. The old code shared
 * ONE progress notification id across all replies: job B's startForeground
 * replaced job A's card and A's completion cancelled B's card. Ids 8610..8619 are
 * disjoint from ONGOING_ID (7701), message ids (7710..8609) and outcome ids
 * (8620..8919).
 */
class ProgressIdPool(private val base: Int, private val size: Int) {
    private val free = (base until base + size).toCollection(ArrayDeque())

    @Synchronized
    fun acquire(): Int? = free.removeFirstOrNull()

    @Synchronized
    fun release(id: Int) {
        if (id in base until base + size && !free.contains(id)) free.addLast(id)
    }
}
