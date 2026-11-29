package com.gravol.hermesclone.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * vc79 slash regression tests (Gate 2b). The popup-open condition itself lives in
 * ChatComposer (Compose state); these cover the pure decision logic it depends on:
 * command recognition (path-like tokens must never become commands) and the
 * complete.slash response parser whose empty result used to keep the popup dead.
 */
class SlashCommandsTest {

    @Test fun bareCommandName() {
        assertEquals("help", SlashCommands.commandName("/help"))
    }

    @Test fun commandWithArgs() {
        assertEquals("steer", SlashCommands.commandName("/steer new direction"))
    }

    @Test fun pathLikeTokenIsNotACommand() {
        // "/usr/local" and "/model/foo" ride to the gateway as normal messages.
        assertNull(SlashCommands.commandName("/usr/local"))
        assertNull(SlashCommands.commandName("/model/foo"))
    }

    @Test fun bareSlashIsNotACommandName() {
        // Bare "/" only opens the popup; it must never resolve to a command.
        assertNull(SlashCommands.commandName("/"))
    }

    @Test fun nonSlashAndEmptyAreNotCommands() {
        assertNull(SlashCommands.commandName("hello"))
        assertNull(SlashCommands.commandName(""))
        assertNull(SlashCommands.commandName("123"))
    }

    @Test fun parseCompletionsFullShape() {
        val json = Json.parseToJsonElement(
            """{"items":[
               {"text":"/help","display":"help","meta":"Show commands","kind":"command"},
               {"text":"/omarchy-shell-plugins","meta":"skill","kind":"skill"}],
               "replace_from":0}""".trimIndent()
        ).jsonObject
        val (items, rf) = SlashCommands.parseCompletions(json)
        assertEquals(2, items.size)
        assertEquals("/help", items[0].text)
        assertEquals("command", items[0].kind)
        assertEquals("skill", items[1].kind)
        assertEquals(0, rf)
    }

    @Test fun parseCompletionsMissingFieldsTolerated() {
        val json = Json.parseToJsonElement(
            """{"items":[{"text":"/x"}]}""".trimIndent()
        ).jsonObject
        val (items, rf) = SlashCommands.parseCompletions(json)
        assertEquals(1, items.size)
        assertEquals("", items[0].meta)
        assertEquals("command", items[0].kind) // default per wire contract
        assertNull(rf)
    }

    @Test fun parseCompletionsEmptyAndNullMeanNoPopup() {
        // The composer treats an empty list as "no popup"; a null/absent response must
        // map to that same safe state, never crash (this path runs on every keystroke).
        val (items, rf) = SlashCommands.parseCompletions(null)
        assertEquals(emptyList<SlashItem>(), items)
        assertNull(rf)
        val json = Json.parseToJsonElement("""{"items":[]}""").jsonObject
        assertEquals(0, SlashCommands.parseCompletions(json).first.size)
    }
}
