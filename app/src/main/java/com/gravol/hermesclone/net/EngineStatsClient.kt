package com.gravol.hermesclone.net

import kotlinx.serialization.json.doubleOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Live engine stats straight from the radiance engine's own /metrics endpoint
 * (the same Prometheus-style endpoint the radiance webui reads). NO gateway
 * involvement — the phone talks to the engine over Tailscale directly.
 *
 * Source of truth for the webui's tiles: Decode (tok/s), Prefill (tok/s),
 * Requests running/waiting. Gauges: `radiance:prefill_tokens_per_second` and
 * `radiance:decode_tokens_per_second`, labeled with {model_name="..."}.
 */
data class EngineStats(
    val prefillTps: Double?,
    val decodeTps: Double?,
    val running: Int?,
    val waiting: Int?,
    val fetchedAtMs: Long,
)

object EngineStatsClient {

    /**
     * Poll one engine's /metrics. [baseUrl] is the engine base (e.g.
     * http://100.80.204.66:18109). Returns null on any failure (offline, port
     * closed) — the UI then falls back to its chars/4 estimate silently.
     *
     * If [modelHint] is set, prefer gauges whose model_name label contains it
     * (the engine can serve multiple models); else take the first match.
     */
    fun fetch(baseUrl: String, modelHint: String? = null): EngineStats? {
        return try {
        val url = URL("${baseUrl.trimEnd('/')}/metrics")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 3_000
            readTimeout = 5_000
            requestMethod = "GET"
        }
        if (conn.responseCode != 200) { conn.disconnect(); return null }
        val text = conn.inputStream.bufferedReader().use(BufferedReader::readText)
        conn.disconnect()
        var prefillTps: Double? = null
        var decodeTps: Double? = null
        var running: Int? = null
        var waiting: Int? = null
        var prefillModel: String? = null
        var decodeModel: String? = null
        for (line in text.lineSequence()) {
            // format: metric_name{label="value",...} 0.123
            val brace = line.indexOf('{')
            val name = if (brace >= 0) line.substring(0, brace) else {
                val sp = line.lastIndexOf(' ')
                if (sp < 0) continue else line.substring(0, sp)
            }
            val vStr = line.substringAfterLast(' ').trim()
            val v = vStr.toDoubleOrNull() ?: continue
            when (name) {
                "radiance:prefill_tokens_per_second" -> {
                    prefillTps = v
                    if (brace >= 0) prefillModel = modelLabel(line)
                }
                "radiance:decode_tokens_per_second" -> {
                    decodeTps = v
                    if (brace >= 0) decodeModel = modelLabel(line)
                }
                "vllm:num_requests_running" -> if (running == null) running = v.toInt()
                "vllm:num_requests_waiting" -> if (waiting == null) waiting = v.toInt()
            }
        }
        // modelHint picks the gauge of the model we're actually chatting with
        fun pick(v: Double?, model: String?): Double? =
            if (modelHint.isNullOrBlank() || model == null) v
            else if (model.contains(modelHint, ignoreCase = true)) v else null
        if (prefillTps == null && decodeTps == null && running == null && waiting == null) null
        else EngineStats(
            prefillTps = pick(prefillTps, prefillModel),
            decodeTps = pick(decodeTps, decodeModel),
            running = running, waiting = waiting,
            fetchedAtMs = System.currentTimeMillis(),
        )
        } catch (_: Exception) {
            null
        }
    }

    /** Extract model_name="..." from a labeled metric line. */
    private fun modelLabel(line: String): String? {
        val m = Regex("model_name=\"([^\"]*)\"").find(line)
        return m?.groupValues?.get(1)?.ifBlank { null }
    }
}