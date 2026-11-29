package com.gravol.hermesclone.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** vc86: Execution sheet uptime formatting. */
class ExecutionUptimeTest {

    @Test fun underOneMinute() {
        assertEquals("up 0s", humanizeUptime(0.0))
        assertEquals("up 7s", humanizeUptime(7.4))
        assertEquals("up 59s", humanizeUptime(59.9))
    }

    @Test fun minutes() {
        assertEquals("up 1m00s", humanizeUptime(60.0))
        assertEquals("up 2m14s", humanizeUptime(134.0))
        assertEquals("up 59m59s", humanizeUptime(3599.0))
    }

    @Test fun hours() {
        assertEquals("up 1h00m", humanizeUptime(3600.0))
        assertEquals("up 1h05m", humanizeUptime(3900.0))
    }

    @Test fun negativeClampsToZero() {
        assertEquals("up 0s", humanizeUptime(-12.0))
    }

    @Test fun snapshotEmptiness() {
        assertEquals(true, ExecutionSnapshot().isEmpty)
        assertEquals(false, ExecutionSnapshot(tasks = listOf(ExecTask("x", "pending"))).isEmpty)
        assertEquals(false, ExecutionSnapshot(
            goal = ExecGoal("g", "active", 0, null, emptyList())).isEmpty)
    }
}
