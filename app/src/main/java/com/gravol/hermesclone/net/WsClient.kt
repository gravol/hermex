package com.gravol.hermesclone.net

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** A broken envelope is not a gateway rejection: never infer a submit is retry-safe. */
internal fun decodeRpcReply(frame: JsonObject): JsonElement {
    fun invalid(): Nothing = throw java.net.ProtocolException("Malformed gateway RPC response")
    if (("result" in frame) == ("error" in frame)) invalid()
    frame["result"]?.let { return it } // JsonNull is a legitimate result.
    val error = frame["error"] as? JsonObject ?: invalid()
    val code = (error["code"] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull ?: invalid()
    val message = (error["message"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: invalid()
    throw WsClient.RpcException(code, message)
}

internal fun rpcParamSummary(params: JsonObject): String =
    params.entries.joinToString(",") { (key, value) -> "$key(${value.toString().length} chars)" }

/**
 * JSON-RPC over the gateway WebSocket, per CONTRACT.md:
 *  - connect: GET /api/ws?ticket=<ticket>, subprotocols "hermes-gateway-v1, hermes-gateway-ticket.<sig>"
 *  - request:  {jsonrpc:"2.0", id:<int>, method, params}  → result {jsonrpc, id, result}
 *  - events:   {jsonrpc, method:"event", params:{type, session_id, payload, seq}}
 *  - server→client requests share the channel with string ids "srq-<hex>" and the client
 *    must answer {jsonrpc, id:"srq-...", result:{...}}
 */
class WsClient(
    private val http: OkHttpClient,
    private val wsUrl: String,
    private val subprotocols: String,
) {
    companion object {
        const val SUBPROTOCOL_BASE = "hermes-gateway-v1"        // CONTRACT.md (observed)
        const val SUBPROTOCOL_TICKET_PREFIX = "hermes-gateway-ticket." // CONTRACT.md + DEX Lco6;->W
        /**
         * RPC timeout: official Lco6;->w()J (classes.dex @0x4) = Math.min(0x2710,
         * Ldo6;->f) with f=15000 (fr6.y @00c4 → Ldo6;-><init> @0022) → 10_000 ms.
         * Applied to every session RPC: Lco6;->J/L/O/R/V/q pass w() into g(...,J timeout).
         */
        const val RPC_TIMEOUT_MS = 10_000L

        /**
         * Heartbeat tick: Lco6;->B delays on Ldo6;->i (B @008c/0098 `Lsh;->g0`),
         * i = 15_000 ms (Ldo6;-><init> @005d).
         */
        const val HEARTBEAT_INTERVAL_MS = 15_000L

        /**
         * Miss limit: Lco6;->B @0077-007e threshold = max(1, Ldo6;->j / Ldo6;->i)
         * = 45_000 / 15_000 = 3; at the 3rd un-acked interval Len6.invokeSuspend
         * (classes2 @0075) throws "No frame from Hermes for N heartbeat intervals"
         * → Lco6;->k(...) drops the connection.
         */
        const val HEARTBEAT_MISS_LIMIT = 3

        /** Ping method names: official Lco6;->y negotiates between these two. */
        const val PING_NEGOTIATED = "gateway.ping"
        const val PING_PLAIN = "ping"
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val nextId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JsonElement>>()
    private val opened = CompletableDeferred<Unit>()
    private var socket: WebSocket? = null

    /**
     * Heartbeat frame (official Lco6;->B, classes.dex @0x119):
     *   {jsonrpc:"2.0", id:"heartbeat-<n>", method:<pingMethod>, params:{}}
     * The id is a *string* counter, not an int RPC id, so replies don't collide with
     * rpc() pending entries.
     */
    private val heartbeatCounter = AtomicInteger(0)
    @Volatile var pingMethod: String = PING_NEGOTIATED
        private set

    /**
     * Official Lco6;->F flag: set true in Lco6;->H @0072 once the heartbeat frame's
     * JSON-RPC response arrives; read+cleared by the heartbeat loop Lco6;->B @00a9-00b7
     * (true → miss counter resets to 0 and no frame is sent this tick).
     */
    private val heartbeatAcked = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Set the negotiated ping method from the gateway.ready payload flag (Lco6;->y).
     *  VERIFIED: the official gateway.ready handler reads only session_authority and
     *  replay_epoch — no server-provided interval exists (Lco6;->y const-strings). */
    fun applyReady(supportsGatewayPing: Boolean?) {
        if (supportsGatewayPing != null)
            pingMethod = if (supportsGatewayPing) PING_NEGOTIATED else PING_PLAIN
    }

    /** Consume the ack flag (official B @00a9: `if (F) { F=false; misses=0; no send }`). */
    fun takeHeartbeatAck(): Boolean = heartbeatAcked.getAndSet(false)

    /**
     * Wake-probe addition (resume-liveness PR): NON-DESTRUCTIVE ack timestamp.
     * The ping loop consumes the boolean flag above via takeHeartbeatAck(); a
     * resume probe must be able to OBSERVE heartbeat acks without stealing them
     * from the loop — two consumers on one flag would race and produce false
     * dead-link verdicts.
     */
    @Volatile private var lastHeartbeatAckMs: Long = 0L

    /** True if a heartbeat ack frame arrived at or after [sinceMs]. In-flight acks
     *  for PRE-probe pings count too — an ack that lands proves the round trip,
     *  which is exactly what the resume probe measures. */
    fun heartbeatAckedSince(sinceMs: Long): Boolean = lastHeartbeatAckMs >= sinceMs

    /** Fire one heartbeat frame; returns false if the socket is gone. */
    fun sendHeartbeat(): Boolean {
        val w = socket ?: return false
        val frame = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", "heartbeat-${heartbeatCounter.getAndIncrement()}")
            put("method", pingMethod)
            put("params", buildJsonObject { })
        }
        return w.send(frame.toString())
    }

    @Volatile var lastSeq: Long? = null
        private set
    @Volatile var epoch: String? = null
        private set

    var onOpen: (() -> Unit)? = null
    var onClosed: ((code: Int, reason: String) -> Unit)? = null
    var onEvent: ((type: String, sessionId: String?, payload: JsonElement, seq: Long?) -> Unit)? = null
    // vc78 review-fix: additive fan-out so the inline-reply service can watch events on
    // the APP-OWNED socket (ReplyTransportHub) without clobbering the chat's onEvent.
    // Listeners are invoked after the primary handler; removal is the caller's duty.
    private val eventListeners = java.util.concurrent.CopyOnWriteArrayList<
        (type: String, sessionId: String?, payload: JsonElement, seq: Long?) -> Unit>()

    fun addEventListener(listener: (type: String, sessionId: String?, payload: JsonElement, seq: Long?) -> Unit) {
        eventListeners.add(listener)
    }

    fun removeEventListener(listener: (type: String, sessionId: String?, payload: JsonElement, seq: Long?) -> Unit) {
        eventListeners.remove(listener)
    }
    // vc71: aggregated delta-event counts for the debug ring (flushed on the next
    // non-delta event so token floods don't blow the ring).
    private val deltaCounts = HashMap<String, Long>()
    var onServerRequest: ((id: String, method: String, params: JsonObject) -> Unit)? = null

    val isOpen: Boolean get() = socket != null && opened.isCompleted

    fun connect() {
        val req = Request.Builder()
            .url(wsUrl)
            .header("Sec-WebSocket-Protocol", subprotocols)
            .build()
        socket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!opened.isCompleted) opened.complete(Unit)
                onOpen?.invoke()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleFrame(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                // vc66: a closed socket must not keep isOpen true — the stale flag let
                // callers race straight into send() failures ("websocket not open").
                if (socket === webSocket) socket = null
                failAll("closed $code")
                onClosed?.invoke(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (socket === webSocket) socket = null  // vc66: same as onClosed
                if (!opened.isCompleted) opened.completeExceptionally(t)
                failAll(t.message ?: "ws failure")
                onClosed?.invoke(-1, t.message ?: "websocket failure")
            }
        })
    }

    suspend fun awaitOpen(timeoutMs: Long = 15_000) {
        try {
            withTimeout(timeoutMs) { opened.await() }
        } catch (e: TimeoutCancellationException) {
            error("WebSocket ticket request returned HTTP timeout / gateway did not upgrade")
        }
    }

    fun close() {
        socket?.close(1000, null)
        socket = null
    }

    /** Hard kill: OkHttp cancel() tears the socket down WITHOUT the close
     *  handshake — on a dead/half-open link close(1000) never completes, so
     *  onClosed never fires and the app never reconnects (VERIFIED via
     *  mid-turn relay kill on emulator, 2026-11-27). cancel() forces
     *  onFailure → onClosed(-1) → scheduleReconnect. */
    fun cancel() {
        socket?.cancel()
        socket = null
    }

    /** Send a JSON-RPC request and suspend for its result. */
    /** JSON-RPC error with the gateway's numeric code (4018 = "use command.dispatch"
     *  for skill/plugin commands — VERIFIED gateway behavior, official app falls back
     *  on exactly this code; smali vei.smali). */
    class RpcException(val code: Int, message: String) : RuntimeException(message)

    suspend fun rpc(method: String, params: JsonObject, timeoutMs: Long = RPC_TIMEOUT_MS): JsonElement {
        val id = nextId.getAndIncrement()
        // vc71: debug ring — method + param KEYS + sizes only (never values: tickets,
        // passwords, base64 audio). Delta events are counted, not logged individually.
        com.gravol.hermesclone.util.DebugLog.log(
            com.gravol.hermesclone.util.DebugLog.RPC,
            "→ #$id $method (${rpcParamSummary(params)})",
        )
        val t0 = System.currentTimeMillis()
        val frame = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val deferred = CompletableDeferred<JsonElement>()
        pending[id] = deferred
        val sent = socket?.send(frame.toString()) ?: false
        if (!sent) {
            pending.remove(id)
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.RPC, "← #$id NOT SENT (socket closed)")
            error("websocket not open")
        }
        try {
            val res = withTimeout(timeoutMs) { deferred.await() }
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.RPC,
                "← #$id $method ok ${System.currentTimeMillis() - t0}ms")
            return res
        } catch (e: RpcException) {
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.RPC,
                "← #$id $method ERR ${e.code} ${e.message} ${System.currentTimeMillis() - t0}ms")
            throw e
        } catch (e: Exception) {
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.RPC,
                "← #$id $method FAIL ${e::class.simpleName} ${System.currentTimeMillis() - t0}ms")
            throw e
        } finally {
            pending.remove(id)
        }
    }

    /** Send a C2S request frame without waiting for its result (clarify.lock —
     * VERIFIED: a normal int-id request {request_id, question_id, answer, profile};
     * the reply is irrelevant, the lock claim is what matters). */
    fun sendRequestNoWait(method: String, params: JsonObject): Boolean {
        val frame = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", nextId.getAndIncrement())
            put("method", method)
            put("params", params)
        }
        return socket?.send(frame.toString()) ?: false
    }

    /** Answer a server→client request (id is a string like "srq-<hex>"). */
    fun respondToServerRequest(id: String, result: JsonObject) {
        val frame = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }
        socket?.send(frame.toString())
    }

    fun respondErrorToServerRequest(id: String, message: String) {
        val frame = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("error", buildJsonObject {
                put("code", -32601)
                put("message", message)
            })
        }
        socket?.send(frame.toString())
    }

    /** Record replay state from a session.events.since result. */
    fun noteReplayState(latestSeq: Long?, newEpoch: String?) {
        if (latestSeq != null) lastSeq = latestSeq
        if (!newEpoch.isNullOrBlank()) epoch = newEpoch
    }

    private fun handleFrame(text: String) {
        val el = runCatching { json.parseToJsonElement(text) }.getOrNull()
            ?: return
        if (el !is JsonObject) return

        val method = (el["method"] as? JsonPrimitive)?.jsonPrimitive?.contentOrNullSafe()
        val idEl = el["id"]

        when {
            method == "event" -> {
                val params = el["params"] as? JsonObject ?: return
                val type = (params["type"] as? JsonPrimitive)?.contentOrNullSafe() ?: return
                val sessionId = (params["session_id"] as? JsonPrimitive)?.contentOrNullSafe()
                val payload = params["payload"] ?: JsonObject(emptyMap())
                val seq = (params["seq"] as? JsonPrimitive)?.let {
                    it.content.toLongOrNull()
                }
                if (seq != null && (lastSeq == null || seq > lastSeq!!)) lastSeq = seq
                // vc71: deltas flood (every token) — count them; log everything else verbatim.
                if (type.contains("delta")) {
                    deltaCounts[type] = (deltaCounts[type] ?: 0L) + 1
                } else {
                    val pendingDeltas = deltaCounts.entries.sumOf { it.value }
                    if (pendingDeltas > 0) {
                        com.gravol.hermesclone.util.DebugLog.log(
                            com.gravol.hermesclone.util.DebugLog.WS,
                            "← …${deltaCounts.entries.joinToString(",") { "${it.key}×${it.value}" }}")
                        deltaCounts.clear()
                    }
                    com.gravol.hermesclone.util.DebugLog.log(
                        com.gravol.hermesclone.util.DebugLog.WS, "← event $type sid=${sessionId ?: "-"}")
                }
                onEvent?.invoke(type, sessionId, payload, seq)
                eventListeners.forEach { l -> runCatching { l(type, sessionId, payload, seq) } }
            }

            idEl is JsonPrimitive && idEl.isString -> {
                val sid = idEl.content
                // Heartbeat response: string id "heartbeat-<n>" with a result/error and no
                // method — this is what sets the official Lco6;->F flag (Lco6;->H @0072).
                if (sid.startsWith("heartbeat-") && el["method"] == null) {
                    heartbeatAcked.set(true)
                    lastHeartbeatAckMs = System.currentTimeMillis()
                    return
                }
                // server → client request, id "srq-<hex>", method = capability name
                if (!method.isNullOrBlank()) {
                    onServerRequest?.invoke(sid, method, el["params"] as? JsonObject ?: JsonObject(emptyMap()))
                }
            }

            idEl is JsonPrimitive -> {
                val id = idEl.content.toIntOrNull() ?: return
                val deferred = pending.remove(id) ?: return
                runCatching { decodeRpcReply(el) }.fold(deferred::complete, deferred::completeExceptionally)
            }
        }
    }

    private fun failAll(reason: String) {
        for ((_, d) in pending) d.completeExceptionally(RuntimeException("websocket $reason"))
        pending.clear()
    }

    private fun JsonPrimitive.contentOrNullSafe(): String? =
        if (this.isString) this.content else this.content.takeIf { it != "null" }
}
