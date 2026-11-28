package com.gravol.hermesclone.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * vc71: in-app debug ring buffers (Jeff: "add a debug menu … selectable export
 * options"). One ring per section; the Debug screen exports any subset as a single
 * plain-text file. Caps keep memory bounded (~2k lines/section). NEVER log raw
 * payloads — param KEYS + sizes only, no tickets/passwords/audio bytes.
 */
object DebugLog {
    const val WS = "WS"
    const val RPC = "RPC"
    const val DICT = "DICT"
    const val APP = "APP"

    private const val CAP = 2000
    private val rings = HashMap<String, ArrayDeque<String>>()
    private val lock = Any()
    private val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun log(section: String, line: String) {
        synchronized(lock) {
            val ring = rings.getOrPut(section) { ArrayDeque() }
            if (ring.size >= CAP) ring.removeFirst()
            ring.addLast("${ts.format(Date())} $line")
        }
    }

    fun dump(section: String): String = synchronized(lock) {
        rings[section]?.joinToString("\n") ?: "(empty)"
    }

    fun size(section: String): Int = synchronized(lock) { rings[section]?.size ?: 0 }

    fun clear() = synchronized(lock) { rings.values.forEach { it.clear() } }
}
