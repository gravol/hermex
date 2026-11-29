package com.gravol.hermesclone.ntfy

import com.gravol.hermesclone.net.rpcParamSummary
import com.gravol.hermesclone.util.DebugLog
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AuditRegressionTest {
    @Test fun rpcExportOmitsValues() {
        val params = buildJsonObject { put("text", "Q4private"); put("nested", buildJsonObject { put("hidden", "private2") }) }
        val summary = rpcParamSummary(params)
        DebugLog.log(DebugLog.RPC, "prompt.submit ($summary)")
        val export = DebugLog.dump(DebugLog.RPC)
        assertTrue(export.contains("prompt.submit (text(11 chars),nested("))
        for (value in listOf("Q4private", "hidden", "private2")) assertFalse(export.contains(value))
    }
    @Test fun onlyExplicitCompleteMayPreviewText() {
        assertNull(ReplyCorrelation.completionNotice("complete"))
        assertTrue(ReplyCorrelation.completionNotice("interrupted")!!.contains("interrupted"))
        for (status in listOf(null, "", "error", "future-state")) assertNotNull(ReplyCorrelation.completionNotice(status))
    }
}
