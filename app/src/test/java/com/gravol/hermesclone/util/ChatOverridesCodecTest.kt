package com.gravol.hermesclone.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vc83 RETENTION FIX tests. The old AppViewModel.saveChatOverrides trimmed the map to
 * the newest 100 entries — user choices for older chats silently vanished. The codec
 * must round-trip EVERY entry, no matter how many.
 */
class ChatOverridesCodecTest {

    @Test fun overOneHundredUserOverridesRoundTrip() {
        // 150 durable long-id chats (older than the old 100-entry cap), each with
        // distinct per-chat choices across all six store keys
        val keys = listOf(
            "show_tool_calls", "device_actions", "show_thinking",
            "fold_turns", "link_previews", "memory_updates",
        )
        val map = (1..150).associate { i ->
            val sid = "20261129_%06d_chat_$i".format(i)
            sid to keys.mapIndexed { j, k -> k to ((i + j) % 2 == 0) }.toMap()
        }
        val back = ChatOverridesCodec.decode(ChatOverridesCodec.encode(map))
        assertEquals("every chat entry survives", 150, back.size)
        assertEquals("every choice survives", map, back)
        // the OLDEST entry (the one the old trim always killed) is intact
        val oldest = "20261129_000001_chat_1"
        assertEquals(map[oldest], back[oldest])
    }

    @Test fun legacyEntriesAreNeverDroppedOnReEncode() {
        val legacy = """{"old.chat.id":{"memory_updates":false},"new.chat.id":{"link_previews":true}}"""
        val back = ChatOverridesCodec.decode(legacy)
        // re-save after adding a chat: legacy entry must still be there
        val next = back + ("third.chat.id" to mapOf("thinking" to false))
        val again = ChatOverridesCodec.decode(ChatOverridesCodec.encode(next))
        assertEquals(mapOf("memory_updates" to false), again["old.chat.id"])
        assertEquals(3, again.size)
    }

    @Test fun lenientDecodeSkipsGarbageNeverCrashes() {
        val raw = """{"a":{"k":true,"bad":"str","nested":{"x":1}},"b":"not-an-object"}"""
        val back = ChatOverridesCodec.decode(raw)
        assertEquals(mapOf("a" to mapOf("k" to true)), back)
    }

    @Test fun nullAndBlankAndCorruptDecodeToEmpty() {
        assertTrue(ChatOverridesCodec.decode(null).isEmpty())
        assertTrue(ChatOverridesCodec.decode("").isEmpty())
        assertTrue(ChatOverridesCodec.decode("not json").isEmpty())
    }
}
