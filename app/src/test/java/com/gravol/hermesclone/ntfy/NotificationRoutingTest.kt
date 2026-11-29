package com.gravol.hermesclone.ntfy

import com.gravol.hermesclone.model.NotificationRouting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vc78: the ONLY accepted click URI shape is hermex://session/<id>.
 * Everything else must fall back to plain app-open — these are the gate tests.
 */
class NotificationRoutingTest {

    @Test fun `valid durable session key`() {
        val l = NotificationRouting.parseSessionClick("hermex://session/20261129_042844_2bb7d5")
        assertNotNull(l)
        assertEquals("20261129_042844_2bb7d5", l!!.sessionId)
    }

    @Test fun `valid cron session key`() {
        val l = NotificationRouting.parseSessionClick("hermex://session/cron_4778dfbd3e46_20261125_070000")
        assertEquals("cron_4778dfbd3e46_20261125_070000", l!!.sessionId)
    }

    @Test fun `null and blank clicks are rejected`() {
        assertNull(NotificationRouting.parseSessionClick(null))
        assertNull(NotificationRouting.parseSessionClick(""))
        assertNull(NotificationRouting.parseSessionClick("   "))
    }

    @Test fun `other schemes rejected - no external hand-off`() {
        listOf(
            "http://evil.example/session/abc",
            "https://evil.example/session/abc",
            "intent://session/abc#Intent;scheme=hermex;end",
            "file:///session/abc",
            "content://provider/session/abc",
            "tel:12345",
            "hermex2://session/abc",
        ).forEach { assertNull("must reject: $it", NotificationRouting.parseSessionClick(it)) }
    }

    @Test fun `scheme case sensitive`() {
        assertNull(NotificationRouting.parseSessionClick("HERMEX://session/abc"))
        assertNull(NotificationRouting.parseSessionClick("Hermex://session/abc"))
    }

    @Test fun `host must be exactly session - open-redirect gate`() {
        listOf(
            "hermex://evil/session/abc",
            "hermex://Session/abc",
            "hermex:///session/abc",
            "hermex://session.evil/abc",
            "hermex://session.evil.example/abc",
        ).forEach { assertNull("must reject: $it", NotificationRouting.parseSessionClick(it)) }
    }

    @Test fun `path shape must be exactly one segment`() {
        listOf(
            "hermex://session/",
            "hermex://session",
            "hermex://session/abc/def",
            "hermex://session/abc/",
            "hermex://session//abc",
            "hermex://session/../etc/passwd",
            "hermex://session/a%2Fb",
        ).forEach { assertNull("must reject: $it", NotificationRouting.parseSessionClick(it)) }
    }

    @Test fun `query fragment userinfo port are credential smuggling - rejected`() {
        listOf(
            "hermex://session/abc?token=secret",
            "hermex://session/abc#frag",
            "hermex://user:pass@session/abc",
            "hermex://session:8080/abc",
            "hermex://session/abc:8080", // colon IS allowed in ids (time-ish keys), port is not
        ).forEach {
            if (it == "hermex://session/abc:8080") return@forEach // id charset covers this
            assertNull("must reject: $it", NotificationRouting.parseSessionClick(it))
        }
    }

    @Test fun `opaque and whitespace variants rejected`() {
        assertNull(NotificationRouting.parseSessionClick("hermex:session/abc"))
        assertNull(NotificationRouting.parseSessionClick("hermex://session/abc def"))
        assertNull(NotificationRouting.parseSessionClick(" hermex://session/abc"))
        assertNull(NotificationRouting.parseSessionClick("hermex://session/abc\n"))
    }

    @Test fun `id charset and length bounds`() {
        assertFalse(NotificationRouting.isValidSessionId(""))
        assertFalse(NotificationRouting.isValidSessionId("_starts_bad"))   // must start alnum
        assertFalse(NotificationRouting.isValidSessionId("a b"))
        assertFalse(NotificationRouting.isValidSessionId("a/b"))
        assertFalse(NotificationRouting.isValidSessionId("a?b"))
        assertFalse(NotificationRouting.isValidSessionId("a..b"))
        assertFalse(NotificationRouting.isValidSessionId("a".repeat(129)))
        assertTrue(NotificationRouting.isValidSessionId("a".repeat(128)))
        assertTrue(NotificationRouting.isValidSessionId("20261129_042844_2bb7d5"))
        assertTrue(NotificationRouting.isValidSessionId("a-b.c:d9"))
    }

    @Test fun `oversized click is rejected before parsing`() {
        val big = "hermex://session/" + "a".repeat(300)
        assertNull(NotificationRouting.parseSessionClick(big))
    }
}
