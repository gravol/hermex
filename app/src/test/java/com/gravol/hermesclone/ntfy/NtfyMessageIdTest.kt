package com.gravol.hermesclone.ntfy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vc77 fix pass regression: the OLD id formula was
 *   MSG_ID_BASE + (id.hashCode() % 900)
 * and Java's `%` returns a NEGATIVE remainder for negative hashCodes, so the result
 * could be as low as 7710-899 = 6811 — and specifically EXACTLY ONGOING_ID (7701),
 * which would REPLACE the foreground-service Stop/status card with a message.
 * messageNotificationId() uses floorMod: the range [7710, 8610) is provably disjoint
 * from 7701.
 */
class NtfyMessageIdTest {

    @Test fun `brute-forced adversarial ids never hit the ongoing card`() {
        // Find every single-char-prefix string whose raw remainder would have produced
        // the ongoing id under the old formula, then prove the new one never does.
        var found = 0
        for (i in 0..200_000) {
            val s = "m$i"
            val old = NtfyNotifications.MSG_ID_BASE + (s.hashCode() % NtfyNotifications.MSG_ID_SPAN)
            if (old == NtfyNotifications.ONGOING_ID) {
                found++
                val now = NtfyNotifications.messageNotificationId(s)
                assertNotEquals(NtfyNotifications.ONGOING_ID, now)
                assertTrue(now >= NtfyNotifications.MSG_ID_BASE)
                assertTrue(now < NtfyNotifications.MSG_ID_BASE + NtfyNotifications.MSG_ID_SPAN)
            }
        }
        // The brute force MUST find the adversarial case, otherwise this test proves
        // nothing (old formula hits 7701 for some input in this range).
        assertTrue("adversarial collision not found by brute force", found > 0)
    }

    @Test fun `id range is provably disjoint from ongoing id for any string`() {
        val samples = listOf(
            "", "a", "zzzzzzzz", "0", "Aa", "BB", // classic hash-collision pairs
            "polysemous", "browbeat", "hello world",
            "\u0000", "\ud83d\ude00", // control + surrogate pair
            "very-long-id-".repeat(30),
        ) + (0..10_000).map { "f$it" } // includes negative-hashCode strings
        samples.forEach { s ->
            val id = NtfyNotifications.messageNotificationId(s)
            assertTrue("id=$id for '$s'",
                id in NtfyNotifications.MSG_ID_BASE until
                    NtfyNotifications.MSG_ID_BASE + NtfyNotifications.MSG_ID_SPAN)
            assertNotEquals(NtfyNotifications.ONGOING_ID, id)
        }
        // null id (topic-name fallback path) also stays in range
        assertTrue(NtfyNotifications.messageNotificationId(null) >=
            NtfyNotifications.MSG_ID_BASE)
    }

    @Test fun `same message id maps to the same notification id (dedupe-friendly)`() {
        assertEquals(NtfyNotifications.messageNotificationId("abc123"),
            NtfyNotifications.messageNotificationId("abc123"))
    }
}
