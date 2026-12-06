package com.gravol.hermesclone.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Test

/**
 * vc101: the watched-chat guard behind quiet-while-watching (ntfy turn cards).
 * The notification path reads [WatchedChat] at post time, so the claim matrix
 * is the whole contract: watched id + foreground → silent; anything else loud.
 */
class WatchedChatTest {

    @After fun reset() {
        // Singleton across tests in one JVM — never leak state between cases.
        WatchedChat.onChatClose(null)
        WatchedChat.appForeground = false
    }

    @Test fun `defaults watch nothing`() {
        assertEquals("", WatchedChat.sessionId)
        assertFalse(WatchedChat.isWatching("20261202_060655_f10b55"))
    }

    @Test fun `watched id while foregrounded is silent`() {
        WatchedChat.onChatOpen("sessA")
        WatchedChat.appForeground = true
        assertTrue(WatchedChat.isWatching("sessA"))
    }

    @Test fun `other session stays loud even while watched chat is open`() {
        WatchedChat.onChatOpen("sessA")
        WatchedChat.appForeground = true
        assertFalse(WatchedChat.isWatching("sessB"))
    }

    @Test fun `backgrounded app makes the watched chat loud too`() {
        WatchedChat.onChatOpen("sessA")
        WatchedChat.appForeground = false
        assertFalse(WatchedChat.isWatching("sessA"))
    }

    @Test fun `no open chat watches nothing`() {
        WatchedChat.appForeground = true
        assertFalse(WatchedChat.isWatching("sessA"))
    }

    @Test fun `close clears only the matching claim`() {
        WatchedChat.onChatOpen("sessA")
        WatchedChat.onChatClose("sessB") // a different chat closing must not wipe it
        assertEquals("sessA", WatchedChat.sessionId)
        WatchedChat.onChatClose("sessA")
        assertEquals("", WatchedChat.sessionId)
    }

    @Test fun `blank opens are ignored`() {
        WatchedChat.onChatOpen("")
        WatchedChat.onChatOpen("   ")
        assertEquals("", WatchedChat.sessionId)
    }

    @Test fun `null or empty ids never match`() {
        WatchedChat.onChatOpen("sessA")
        WatchedChat.appForeground = true
        assertFalse(WatchedChat.isWatching(null))
        assertFalse(WatchedChat.isWatching(""))
    }

    @Test fun `reopen after close re-claims`() {
        WatchedChat.onChatOpen("sessA")
        WatchedChat.appForeground = true
        WatchedChat.onChatClose("sessA")
        WatchedChat.onChatOpen("sessB")
        assertTrue(WatchedChat.isWatching("sessB"))
        assertFalse(WatchedChat.isWatching("sessA"))
    }
}