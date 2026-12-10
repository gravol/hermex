package com.gravol.hermesclone.util

/**
 * vc137: heap ring buffer. The 2026-12-10 11:49 OOM (255MB live heap, fatal 80MB slot-table
 * growth during a reasoning-delta storm) left no way to know WHAT filled the heap — the
 * logcat buffer had rotated and the crash file held only the stack. This samples Java heap
 * + live app state every 30s; the crash handler and the Debug export both dump it, so the
 * next OOM/ANR is self-explaining instead of archaeology.
 */
object HeapTrace {
    private const val CAP = 240 // 240 x 30s = 2h of history
    private val ring = ArrayDeque<String>()
    private val lock = Any()

    fun sample(label: String) {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / 1_048_576
        val maxMb = rt.maxMemory() / 1_048_576
        val line = "t+${android.os.SystemClock.elapsedRealtime() / 1000}s " +
            "heap=${usedMb}/${maxMb}MB $label"
        synchronized(lock) {
            if (ring.size >= CAP) ring.removeFirst()
            ring.addLast(line)
        }
    }

    fun dump(limit: Int = 60): List<String> = synchronized(lock) {
        if (ring.size <= limit) ring.toList() else ring.toList().subList(ring.size - limit, ring.size)
    }

    fun dumpText(limit: Int = 60): String = dump(limit).joinToString("\n")
}
