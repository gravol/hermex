package com.gravol.hermesclone.ntfy

import com.gravol.hermesclone.model.NtfyTopicEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** vc77: cursor + dedupe semantics — replay-safe across restart, per server+topic. */
class NtfyCursorStoreTest {

    private class FakeStore : NtfyPrefStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun set(key: String, value: String) { map[key] = value }
    }

    private val server = "https://ntfy.example.com"
    private val topic = NtfyTopicEntry("qa", null)

    @Test fun `first connect has no cursor (caller must pin since=now)`() {
        val store = NtfyCursorStore(FakeStore())
        assertNull(store.cursor(server, topic))
        assertNull(store.reconnectSince(server, topic))
    }

    @Test fun `topic names case-sensitive - foo and Foo fully independent`() {
        val foo = NtfyTopicEntry("foo", null)
        val Foo = NtfyTopicEntry("Foo", null)
        val backing = FakeStore()          // ONE shared store = one process restart
        val store = NtfyCursorStore(backing)
        assertTrue(store.accept(server, foo, "id1", 1000L))
        // same id on the DIFFERENT-case topic is a different topic -> must be accepted
        assertTrue(store.accept(server, Foo, "id1", 900L))
        // and a repeat on the SAME topic is still a duplicate
        assertFalse(store.accept(server, foo, "id1", 1001L))
        assertEquals(1000L, store.cursor(server, foo))  // cursors never cross
        assertEquals(900L, store.cursor(server, Foo))
        // a second store over the same prefs (process restart) sees the same split
        val restarted = NtfyCursorStore(backing)
        assertEquals(1000L, restarted.cursor(server, foo))
        assertFalse(restarted.accept(server, Foo, "id1", 901L))
    }

    @Test fun `recorded message advances the time cursor`() {
        val store = NtfyCursorStore(FakeStore())
        assertTrue(store.accept(server, topic, "abc123", 1000L))
        assertEquals(1000L, store.cursor(server, topic))
        // older message must not move the cursor backwards
        store.accept(server, topic, "def456", 900L)
        assertEquals(1000L, store.cursor(server, topic))
    }

    @Test fun `reconnect since applies overlap for at-least-once redelivery`() {
        val store = NtfyCursorStore(FakeStore())
        store.accept(server, topic, "a", 1000L)
        assertEquals(1000L - NtfyCursorStore.OVERLAP_SEC, store.reconnectSince(server, topic))
    }

    @Test fun `duplicate id is rejected even with a newer time`() {
        val store = NtfyCursorStore(FakeStore())
        assertTrue(store.accept(server, topic, "same", 1000L))
        assertFalse(store.accept(server, topic, "same", 1001L))
    }

    @Test fun `unordered ids within the same second all pass`() {
        // ids are base64 snowflakes, NOT order-comparable (measured 2026-11-28):
        // three messages at the same time with descending-ish ids must all be accepted.
        val store = NtfyCursorStore(FakeStore())
        assertTrue(store.accept(server, topic, "zz", 1000L))
        assertTrue(store.accept(server, topic, "aa", 1000L))
        assertTrue(store.accept(server, topic, "mm", 1000L))
    }

    @Test fun `dedupe and cursor survive process restart`() {
        val backing = FakeStore()
        val first = NtfyCursorStore(backing)
        first.accept(server, topic, "id1", 1000L)
        // "new process": a fresh store instance over the same persisted map
        val second = NtfyCursorStore(backing)
        assertEquals(1000L, second.cursor(server, topic))
        assertFalse(second.accept(server, topic, "id1", 1000L)) // replay after restart: dropped
        assertTrue(second.accept(server, topic, "id2", 1002L))
    }

    @Test fun `identity is per server AND topic - no cross-server or cross-topic loss`() {
        val store = NtfyCursorStore(FakeStore())
        val other = "https://other.example.com"
        val otherTopic = NtfyTopicEntry("qa", null)
        assertTrue(store.accept(server, topic, "shared-id", 1000L))
        // same id on a different server must NOT be swallowed
        assertTrue(store.accept(other, topic, "shared-id", 1000L))
        // same id on a different topic of the same server must NOT be swallowed
        assertTrue(store.accept(server, otherTopic.copy(name = "qa2"), "shared-id", 1000L))
        assertEquals(1000L, store.cursor(other, topic))
        assertNull(store.cursor(server, NtfyTopicEntry("never-seen", null)))
    }

    @Test fun `seen set is bounded`() {
        val store = NtfyCursorStore(FakeStore())
        repeat(NtfyCursorStore.SEEN_CAP + 50) { store.accept(server, topic, "id$it", 1000L + it) }
        // oldest ids may be evicted (bounded memory); recent ones must still dedupe
        assertFalse(store.accept(server, topic, "id${NtfyCursorStore.SEEN_CAP + 49}", 2000L))
        assertTrue(store.accept(server, topic, "id0", 3000L)) // evicted -> allowed (documented bound)
    }

    // ---- review pass B: persisted initial cursor for zero-message fresh topics ----

    @Test fun `fresh topic with no messages keeps its first offline message`() {
        val backing = FakeStore()
        val store = NtfyCursorStore(backing)
        // connect #1: genuinely new -> open frame seeds the initial cursor (server time)
        assertNull(store.cursor(server, topic))
        store.initCursor(server, topic, 1000L)
        assertEquals(1000L, store.cursor(server, topic))
        assertTrue(store.isFreshUntilFirstMessage(server, topic)) // history-guarded
        // later opens must NEVER overwrite the initial cursor forward
        store.initCursor(server, topic, 2000L)
        assertEquals(1000L, store.cursor(server, topic))
        // disconnect with ZERO messages delivered; a message is published while offline
        // -> reconnect must request the OLD initial cursor minus overlap...
        assertEquals(1000L - NtfyCursorStore.OVERLAP_SEC, store.reconnectSince(server, topic))
        // ...and the first offline message (time >= initial cursor) must be ACCEPTED
        val wm = store.cursor(server, topic) // guarded watermark = persisted seed
        assertFalse(NtfyCursorStore.isBeforeWatermark(1500L, wm)) // not dropped
        assertTrue(store.accept(server, topic, "offline1", 1500L))
        // exactly once: the overlap replay of the same id is deduped
        assertFalse(store.accept(server, topic, "offline1", 1500L))
        // first accepted message ends the history guard
        assertFalse(store.isFreshUntilFirstMessage(server, topic))
    }

    @Test fun `history guard survives reconnect and restart and invents no seen ids`() {
        val backing = FakeStore()
        val store = NtfyCursorStore(backing)
        // topic added to an existing config while retained history sits on the server:
        // open frame (server time 2000) seeds the seed; retained msg@100 is DROPPED
        // by the guard (service drops it before accept — here we simply never accept).
        store.initCursor(server, topic, 2000L)
        assertTrue(NtfyCursorStore.isBeforeWatermark(100L, store.cursor(server, topic)))
        // dropping must NOT invent a seen id nor move the cursor:
        assertEquals(2000L, store.cursor(server, topic))
        // process restart: still guarded with the SAME persisted watermark...
        val restarted = NtfyCursorStore(backing)
        assertTrue(restarted.isFreshUntilFirstMessage(server, topic))
        assertEquals(2000L, restarted.cursor(server, topic))
        // ...and a post-seed message after the restart is accepted exactly once
        assertTrue(restarted.accept(server, topic, "live1", 2500L))
        assertFalse(restarted.accept(server, topic, "live1", 2500L)) // overlap replay deduped
        assertFalse(restarted.isFreshUntilFirstMessage(server, topic))
    }

    @Test fun `initCursor only ever applies to genuinely new server-topic identities`() {
        val store = NtfyCursorStore(FakeStore())
        store.accept(server, topic, "m1", 5000L) // established topic (cursor + seen)
        store.initCursor(server, topic, 9000L)   // open frame must not touch it
        assertEquals(5000L, store.cursor(server, topic))
        // different server, same topic name: genuinely new identity -> seeds
        store.initCursor("https://other.example", topic, 7000L)
        assertEquals(7000L, store.cursor("https://other.example", topic))
        assertEquals(5000L, store.cursor(server, topic)) // untouched
    }
}

/** vc77: frame parsing against the measured live-server shapes. */
class NtfyFrameTest {
    @Test fun `open frame parses`() {
        val f = NtfyFrames.parse("""{"event":"open","id":"abc","time":123,"topic":"t"}""")!!
        assertEquals("open", f.event)
        assertFalse(NtfyFrames.isMessage(f))
    }

    @Test fun `message frame parses all delivery fields`() {
        val f = NtfyFrames.parse(
            """{"event":"message","id":"xyz","time":1700000000,"topic":"qa",""" +
            """"title":"hello","message":"body","priority":4,"click":"https://x"}""")!!
        assertTrue(NtfyFrames.isMessage(f))
        assertEquals("qa", f.topic)
        assertEquals("hello", f.title)
        assertEquals(4, f.priority)
        assertEquals(1700000000L, f.time)
    }

    @Test fun `numeric time is accepted`() {
        val f = NtfyFrames.parse("""{"event":"message","id":"1","time":1700000000,"topic":"qa"}""")!!
        assertEquals(1700000000L, f.time)
    }

    @Test fun `keepalive and unknown events parse without crashing`() {
        assertEquals("keepalive", NtfyFrames.parse("""{"event":"keepalive","time":1}""")?.event)
        assertFalse(NtfyFrames.isMessage(NtfyFrames.parse("""{"event":"poll_request"}""")!!))
    }

    @Test fun `malformed frames yield null never throw`() {
        assertNull(NtfyFrames.parse("not json"))
        assertNull(NtfyFrames.parse("[]"))
        assertNull(NtfyFrames.parse(""))
    }
}
