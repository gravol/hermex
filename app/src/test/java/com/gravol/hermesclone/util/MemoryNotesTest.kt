package com.gravol.hermesclone.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vc83 "Memory updates" consumer tests. FIXTURES ARE THE REAL PRODUCER CONTRACT,
 * not invented payloads — each shape below was read from the gateway source on this
 * host (2026-11-29):
 *  - tui_gateway/session_registry.py:131  _emit("review.summary", sid, {"text": str(msg)})
 *  - agent/background_review.py           text = locales/en.yaml display.review.summary_callback
 *                                          = "💾 Self-improvement review: {summary}"
 *  - ui-tui/src/__tests__/createGatewayEventHandler.test.ts:498-511 — the official TUI's
 *    own fixtures for empty/blank/missing text (we mirror its ignore rule).
 */
class MemoryNotesTest {

    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun realProducerPayloadParses() {
        // exact shape session_registry.py emits (verbose mode example from
        // background_review._action_lines output joined with " · ")
        val p = obj("""{"text":"💾 Self-improvement review: Memory updated · Skill created: foo"}""")
        assertEquals("💾 Self-improvement review: Memory updated · Skill created: foo", MemoryNotes.parseText(p))
    }

    @Test fun genericOnModePayloadParses() {
        val p = obj("""{"text":"💾 Memory updated"}""")
        assertEquals("💾 Memory updated", MemoryNotes.parseText(p))
    }

    @Test fun blankMissingAndWrongShapesDrawNothing() {
        // mirrors the official TUI test cases (createGatewayEventHandler.test.ts:504-511)
        assertNull(MemoryNotes.parseText(obj("""{"text":""}""")))
        assertNull(MemoryNotes.parseText(obj("""{"text":"   "}""")))
        assertNull(MemoryNotes.parseText(obj("""{"other":"x"}""")))
        assertNull(MemoryNotes.parseText(null))
        assertNull(MemoryNotes.parseText(Json.parseToJsonElement("42")))
        assertNull(MemoryNotes.parseText(Json.parseToJsonElement("null")))
    }

    @Test fun seqKeyDedupesDuplicateDelivery() {
        val k1 = MemoryNotes.noteKey("20261129_065839_5245aa", 42L)
        val k2 = MemoryNotes.noteKey("20261129_065839_5245aa", 42L)
        val k3 = MemoryNotes.noteKey("20261129_065839_5245aa", 43L)
        assertEquals("same event, same key", k1, k2)
        assertTrue("different seq, different key", k1 != k3)
        // AppViewModel dedupe rule: a delivery whose key already exists appends nothing
        val keys = setOf(k1)
        assertTrue("duplicate key is detected (skipped on append)", keys.contains(k2))
        assertFalse("a new event key is not skipped", keys.contains(k3))
    }

    @Test fun noteRoleNeverCollidesWithUserAssistant() {
        assertEquals("system", MemoryNotes.ROLE)
        assertEquals("review.summary", MemoryNotes.EVENT)
    }

    @Test fun renderGateFollowsGlobalDefaultPlusPerChatOverride() {
        // ChatScreen gate: role=="system" renders iff effPrefs.memoryUpdates,
        // where effPrefs = global ChatPrefs + this chat's override map.
        val global = com.gravol.hermesclone.state.ChatPrefs() // memoryUpdates default true
        assertTrue(global.withOverrides(emptyMap()).memoryUpdates)
        assertFalse("per-chat OFF wins over global ON",
            global.withOverrides(mapOf("memory_updates" to false)).memoryUpdates)
        val globalOff = com.gravol.hermesclone.state.ChatPrefs(memoryUpdates = false)
        assertFalse(globalOff.withOverrides(emptyMap()).memoryUpdates)
        assertTrue("per-chat ON wins over global OFF",
            globalOff.withOverrides(mapOf("memory_updates" to true)).memoryUpdates)
    }
}
