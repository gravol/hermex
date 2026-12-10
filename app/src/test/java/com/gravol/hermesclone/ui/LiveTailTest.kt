package com.gravol.hermesclone.ui

import com.gravol.hermesclone.model.ChatMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** vc137: live-row tail cap (OOM fix, trace 2026-12-10 11:49). */
class LiveTailTest {
    private fun msg(content: String, reasoning: String = "", streaming: Boolean = true) =
        ChatMsg("k", "assistant", content, reasoning = reasoning, streaming = streaming, ts = 0)

    @Test
    fun shortStreamPassesThrough() {
        val m = msg("hello".repeat(10))
        assertSame(m, m.liveTail(8_000))
    }

    @Test
    fun nonStreamingNeverCapped() {
        val m = msg("x".repeat(20_000), streaming = false)
        assertSame(m, m.liveTail(8_000))
    }

    @Test
    fun longStreamCappedAtLineBoundary() {
        val lines = (1..5_000).joinToString("\n") { "line-$it padding padding padding" }
        val capped = msg(lines).liveTail(8_000)
        // cap respected (<= tail + one trailing line fragment is impossible: cut is at \n)
        assertEquals(true, capped.content.length <= 8_000)
        // starts at a line start, never mid-line
        val cutFrom = lines.length - 8_000
        val nl = lines.indexOf('\n', cutFrom)
        assertEquals(lines.substring(nl + 1), capped.content)
        // tail is a true suffix of the original
        assertEquals(true, lines.endsWith(capped.content))
    }

    @Test
    fun reasoningCappedIndependently() {
        val m = msg("short", reasoning = "r".repeat(30_000))
        val capped = m.liveTail(8_000)
        assertEquals(5, capped.content.length) // content untouched (<= tail)
        assertEquals(8_000, capped.reasoning.length)
    }

    @Test
    fun noNewlineFallsBackToRawCut() {
        val m = msg("z".repeat(20_000))
        val capped = m.liveTail(8_000)
        assertEquals("z".repeat(8_000), capped.content)
    }
}
