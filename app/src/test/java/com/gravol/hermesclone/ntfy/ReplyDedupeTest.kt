package com.gravol.hermesclone.ntfy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/** In-memory NtfyPrefStore for JVM tests. */
private class MapStore : NtfyPrefStore {
    val map = HashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun set(key: String, value: String) { map[key] = value }
}

/**
 * vc78 review-fix: durable claim state machine semantics.
 * The guard RETAINS CLAIMED/SUBMITTED/UNKNOWN through the window — a redelivery
 * after the submit ACK can never re-send. Release happens ONLY on known-rejected
 * pre-submit failures. Identity is a SHA-256 digest incl. profile (no hashCode
 * collisions, profile-scoped).
 */
class ReplyDedupeTest {

    private fun k(d: ReplyDedupe, gw: String = "gw1", prof: String = "",
                  sess: String = "s1", text: String = "hello") =
        d.claimKeyOf(gw, prof, sess, text)

    private fun ReplyDedupe.claimKeyOf(gw: String, prof: String, sess: String, text: String) =
        ReplyDedupe.claimKey(gw, prof, sess, text)

    @Test fun `first claim wins and duplicate inside window is refused`() {
        val d = ReplyDedupe(MapStore())
        val key = k(d)
        assertTrue(d.tryClaim(key, 1_000L))
        assertFalse(d.tryClaim(key, 1_000L + 1_000))
        assertFalse(d.tryClaim(key, 1_000L + ReplyDedupe.GUARD_WINDOW_MS - 1))
        assertEquals(ReplyDedupe.State.CLAIMED, d.stateOf(key))
    }

    @Test fun `delayed redelivery after submit ACK is refused (claim retained)`() {
        val d = ReplyDedupe(MapStore())
        val key = k(d)
        val base = 10_000L
        assertTrue(d.tryClaim(key, base))
        d.markSubmitted(key, base + 500)          // gateway ACKed prompt.submit
        // The SAME PendingIntent lands late (system re-delivery / double action tap):
        assertFalse(d.tryClaim(key, base + 1_000))
        assertFalse(d.tryClaim(key, base + ReplyDedupe.GUARD_WINDOW_MS - 1))
        assertEquals(ReplyDedupe.State.SUBMITTED, d.stateOf(key))
    }

    @Test fun `ambiguous transport death stays UNKNOWN and blocks redelivery`() {
        val d = ReplyDedupe(MapStore())
        val key = k(d)
        val base = 10_000L
        assertTrue(d.tryClaim(key, base))
        d.markUnknown(key, base + 800)            // frame written, no answer
        assertFalse(d.tryClaim(key, base + 1_500))
        assertEquals(ReplyDedupe.State.UNKNOWN, d.stateOf(key))
    }

    @Test fun `truly failed retry - known-rejected pre-submit release re-opens the claim`() {
        val d = ReplyDedupe(MapStore())
        val key = k(d)
        val base = 10_000L
        assertTrue(d.tryClaim(key, base))
        d.release(key)                             // login refused / session not found
        assertNull(d.stateOf(key))
        assertTrue(d.tryClaim(key, base + 1_000))  // deliberate user retry goes through
    }

    @Test fun `identical text later intent allowed after the guard window expires`() {
        val d = ReplyDedupe(MapStore())
        val key = k(d)
        val base = 10_000L
        assertTrue(d.tryClaim(key, base))
        d.markSubmitted(key, base + 10)
        assertFalse(d.tryClaim(key, base + 10 + ReplyDedupe.GUARD_WINDOW_MS - 1))
        // A genuinely new send of the same text after the window: allowed.
        assertTrue(d.tryClaim(key, base + 10 + ReplyDedupe.GUARD_WINDOW_MS))
    }

    @Test fun `hash collision texts are distinct identities (strong digest)`() {
        // "ollpadob" and "qcswcvao" have EQUAL Java String.hashCode AND equal length —
        // exactly the class of pair the old v1 key (hashCode|length) collided on.
        val p = "ollpadob"; val q = "qcswcvao"
        assertEquals("fixture must be a real hashCode+length collision", p.hashCode(), q.hashCode())
        assertEquals(p.length, q.length)
        val d = ReplyDedupe(MapStore())
        val ka = k(d, text = p); val kb = k(d, text = q)
        assertNotEquals(ka, kb)
        val t = 10_000L
        assertTrue(d.tryClaim(ka, t))
        assertTrue(d.tryClaim(kb, t))   // same session+gateway, colliding-hash texts: both claim
        assertEquals(ReplyDedupe.State.CLAIMED, d.stateOf(ka))
        assertEquals(ReplyDedupe.State.CLAIMED, d.stateOf(kb))
    }

    @Test fun `profiles and gateways and sessions never collide`() {
        val d = ReplyDedupe(MapStore())
        val t = 10_000L
        val a = k(d, "gw1", "p1", "s1", "hi")
        val b = k(d, "gw1", "p2", "s1", "hi")   // same text+session, other profile
        val c = k(d, "gw1", "p1", "s2", "hi")
        val e = k(d, "gw2", "p1", "s1", "hi")
        assertNotEquals(a, b); assertNotEquals(a, c); assertNotEquals(a, e)
        assertTrue(d.tryClaim(a, t)); assertTrue(d.tryClaim(b, t))
        assertTrue(d.tryClaim(c, t)); assertTrue(d.tryClaim(e, t))
        // Releasing one identity never opens another.
        d.release(a, t)
        assertFalse(d.tryClaim(b, t + 1))
    }

    @Test fun `claims are atomic across instances sharing one store`() {
        val store = MapStore()
        val d1 = ReplyDedupe(store); val d2 = ReplyDedupe(store)
        val key = d1.claimKeyOf("gw", "", "s", "dup")
        val n = 32
        val latch = CountDownLatch(1)
        val winners = AtomicInteger()
        val threads = (1..n).map {
            Thread {
                val dd = if (it % 2 == 0) d1 else d2
                latch.await()
                if (dd.tryClaim(key, System.currentTimeMillis())) winners.incrementAndGet()
            }
        }
        threads.forEach { it.start() }
        latch.countDown()
        threads.forEach { it.join() }
        assertEquals("exactly one claim may win", 1, winners.get())
    }

    @Test fun `state map is pruned and bounded`() {
        val d = ReplyDedupe(MapStore())
        val base = 10_000L
        // 200 distinct claims, all far past the prune horizon.
        repeat(200) { assertTrue(d.tryClaim(k(d, sess = "s$it"), base)) }
        // A fresh write prunes everything older than PRUNE_MS.
        assertTrue(d.tryClaim(k(d, sess = "fresh"), base + ReplyDedupe.PRUNE_MS + 1))
        assertNull(d.stateOf(k(d, sess = "s0")))
        assertEquals(ReplyDedupe.State.CLAIMED, d.stateOf(k(d, sess = "fresh")))
    }

    @Test fun `reply text never reaches the store`() {
        val secret = "my secret reply content"
        val store = MapStore()
        val d = ReplyDedupe(store)
        assertTrue(d.tryClaim(k(d, text = secret), 10_000L))
        d.markSubmitted(ReplyDedupe.claimKey("gw1", "", "s1", secret), 11_000L)
        assertFalse("raw reply text must never be persisted",
            store.map.values.any { it.contains(secret) })
        assertFalse(store.map.keys.any { it.contains(secret) })
    }

    @Test fun `notification id ranges are provably disjoint`() {
        val ongoing = NtfyNotifications.ONGOING_ID
        for (i in 0 until 5_000) {
            val msg = NtfyNotifications.messageNotificationId("id-$i")
            val res = NtfyNotifications.replyResultId("sess-$i")
            assertTrue("msg id $msg must stay in range",
                msg in NtfyNotifications.MSG_ID_BASE until
                    (NtfyNotifications.MSG_ID_BASE + NtfyNotifications.MSG_ID_SPAN))
            assertTrue("reply id $res must stay in range",
                res in NtfyNotifications.REPLY_RESULT_BASE until
                    (NtfyNotifications.REPLY_RESULT_BASE + NtfyNotifications.REPLY_RESULT_SPAN))
            assertTrue(msg != ongoing && res != ongoing &&
                msg != NtfyNotifications.REPLY_PROGRESS_ID &&
                res != NtfyNotifications.REPLY_PROGRESS_ID)
        }
        assertEquals(7701, ongoing)
        assertEquals(8610, NtfyNotifications.REPLY_PROGRESS_ID)
    }
}

class ReplyJobLedgerTest {
    @Test fun `first completion while another job is active must not stop the service`() {
        val l = JobLedger()
        l.begin(1); l.begin(2)
        assertNull("job 1 finishing with job 2 active must not stop", l.finish(1))
        assertEquals("last job finishing reports newest start", 2, l.finish(2))
        assertEquals(0, l.activeCount())
    }

    @Test fun `newer outstanding startId blocks an older finish`() {
        val l = JobLedger()
        l.begin(1); l.begin(3)
        assertNull("3 is newer and still active", l.finish(1))
        assertEquals("3 is the newest and now alone", 3, l.finish(3))
    }

    @Test fun `refused newer start is reported by the last running job`() {
        val l = JobLedger()
        l.begin(5)
        assertNull("refusal while job active: not handled yet", l.mayStopAfterRefusal(6))
        // The job from start 5 finishing must report start 6 (the newest START),
        // else the service could never stop after a refused duplicate arrived.
        assertEquals(6, l.finish(5))
    }

    @Test fun `refusal with nothing active is handled immediately`() {
        val l = JobLedger()
        l.begin(5); l.finish(5)
        assertEquals(7, l.mayStopAfterRefusal(7))
    }

    @Test fun `progress id pool is per-job and recycles`() {
        val pool = ProgressIdPool(8610, 10)
        val ids = List(10) { pool.acquire() }
        assertTrue(ids.all { it != null })
        assertEquals("pool exhausted", null, pool.acquire())
        assertEquals("ids are distinct", 10, ids.toSet().size)
        pool.release(ids.first()!!)
        assertEquals(ids.first(), pool.acquire())
    }
}

class ReplyCorrelationTest {
    @Test fun `only the idle-claim status may be answered from the next completion`() {
        assertEquals(ReplyCorrelation.Submit.ANSWERABLE, ReplyCorrelation.fromStatus("streaming"))
        assertEquals(ReplyCorrelation.Submit.INJECTED, ReplyCorrelation.fromStatus("redirected"))
        assertEquals(ReplyCorrelation.Submit.INJECTED, ReplyCorrelation.fromStatus("steered"))
        assertEquals(ReplyCorrelation.Submit.QUEUED, ReplyCorrelation.fromStatus("queued"))
        assertEquals(ReplyCorrelation.Submit.UNKNOWN, ReplyCorrelation.fromStatus(null))
        assertEquals(ReplyCorrelation.Submit.UNKNOWN, ReplyCorrelation.fromStatus("weird"))
    }

    @Test fun `sanitizer strips urls credentials newlines and caps length`() {
        val raw = "connect failed to http://user:pass@example.internal:9119/api/ws?\nsecond line " + "x".repeat(300)
        val s = ReplyCorrelation.sanitizeReason(raw)
        assertTrue(s.length <= 120)
        assertFalse(s.contains("http"))
        assertFalse(s.contains("pass@"))
        assertFalse(s.contains("\n"))
        val cred = ReplyCorrelation.sanitizeReason("wss://secret:cr3d@host/api")
        assertFalse(cred.contains("cr3d"))
        assertEquals("fallback", ReplyCorrelation.sanitizeReason(null, "fallback"))
    }
}
