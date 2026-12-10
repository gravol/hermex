package com.gravol.hermesclone.ntfy

import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.RemoteInput
import com.gravol.hermesclone.model.NotificationRouting
import com.gravol.hermesclone.net.GatewayClient
import com.gravol.hermesclone.net.WsClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient

/**
 * vc78 review-fix: inline notification reply — the authenticated path.
 *
 *   shade / lock-screen "Reply" → RemoteInput results on this service's intent →
 *   (app-owned socket if one exists, else fresh login → ws-ticket → WS) →
 *   session.resume(longId, associated profile) → prompt.submit(shortId,
 *   surface=hermes-android) → HONEST outcome per the submit response status.
 *
 * It is NEVER a POST to an ntfy inbound topic: that would open a separate
 * `agent:main:ntfy:dm:<topic>` chat instead of answering THIS session.
 *
 * Review-fix invariants:
 *  1. Dedupe (ReplyDedupe): SHA-256 identity incl. profile; CLAIMED/SUBMITTED/UNKNOWN
 *     retained through the guard window — a redelivery after the submit ACK can never
 *     re-send. Release ONLY on known-rejected pre-submit failures (retry-safe class).
 *     No claim of exactly-once: prompt.submit has no idempotency key.
 *  2. Concurrency (JobLedger + ProgressIdPool): never stopSelf() while another job is
 *     active; per-job progress notification ids; own-socket close in finally.
 *  3. Correlation (ReplyCorrelation): only {status:"streaming"} (idle claim) may be
 *     answered from the next message.complete; busy statuses report accepted/queued
 *     honestly with no answer preview; ambiguous transport death = UNKNOWN, no
 *     auto-retry, no failure claim. Exception text is sanitized before it reaches a
 *     notification; the gateway/profile route is captured at submission and travels
 *     with the outcome — never re-read from mutable global association state.
 *  4. Connection ownership (ReplyTransportHub): when the app owns a live socket to
 *     this gateway, the reply is submitted ON THAT SOCKET. VERIFIED (methods_prompt.py):
 *     prompt.submit itself re-binds the session to the submitting transport, so a
 *     second socket would silence the open chat — reusing the app socket prevents the
 *     steal instead of documenting it away.
 *
 * Credentials: the saved gateway's username/password are read from the app's own
 * `gateways` prefs store purely for this authorized login. They are never logged,
 * never placed in a notification, and never written anywhere.
 */
class NtfyReplyService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ledger = JobLedger()
    private val progressIds = ProgressIdPool(NtfyNotifications.REPLY_PROGRESS_ID, 10)

    companion object {
        const val EXTRA_SESSION_ID = "reply.session_id"
        const val EXTRA_TITLE = "reply.title"
        const val EXTRA_GW_ID = "reply.gw_id"
        const val EXTRA_PROFILE = "reply.profile"

        /** WS connect + first RPC budget (own-socket path). */
        private const val CONNECT_TIMEOUT_MS = 20_000L
        /** How long to wait for an ANSWERABLE turn (minutes). Real turns run long here. */
        private const val REPLY_TIMEOUT_MIN = 10L
    }

    /** Terminal outcome of one submission — decides card + dedupe transition. */
    private sealed class Outcome {
        /** Idle claim, turn completed: preview allowed. */
        data class Answered(val text: String) : Outcome()
        /** Busy-accepted (steered/redirected/queued) or answered-but-unparseable.
         *  `line` is the honest, preview-free body. */
        data class Accepted(val line: String) : Outcome()
        /** Ambiguous: sent, outcome unknown — no retry claim, no failure claim. */
        data class Unconfirmed(val line: String) : Outcome()
        /** Known-rejected BEFORE the gateway could have admitted the prompt. */
        data class KnownReject(val reason: String) : Outcome()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_NOT_STICKY + null intent = system restart with no payload: stop,
        // NEVER resend blindly.
        if (intent == null) return refuseStart(startId)
        // FGS promise FIRST — before any prefs read, claim, or parse. A cold process
        // must never miss the startForeground window because of pre-work (VERIFIED:
        // ForegroundServiceDidNotStartInTimeException crash on cold am-start, vc78 QA).
        NtfyNotifications.ensureChannels(this)
        val progressId = progressIds.acquire() ?: NtfyNotifications.REPLY_PROGRESS_ID
        // vc79 hygiene: if startForeground FAILS we must NOT continue — the service
        // would be backgrounded mid-job (crash/ANR risk) and the user's reply would
        // silently ride an unowned process. Report honestly, refuse, send NOTHING.
        val fgsOk = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q)
                startForeground(progressId,
                    NtfyNotifications.postReplyProgress(this, intent.getStringExtra(EXTRA_TITLE) ?: ""),
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(progressId,
                NtfyNotifications.postReplyProgress(this, intent.getStringExtra(EXTRA_TITLE) ?: ""))
        }.isSuccess
        if (!fgsOk) {
            // No dedupe claim has been made yet (claim happens below), so nothing to
            // release; the user's Retry action on this card is never swallowed.
            NtfyNotifications.postReplyFailed(this,
                intent.getStringExtra(EXTRA_SESSION_ID) ?: "",
                intent.getStringExtra(EXTRA_TITLE) ?: "",
                intent.getStringExtra(EXTRA_GW_ID) ?: "",
                intent.getStringExtra(EXTRA_PROFILE) ?: "",
                "Could not start the reply service on this device — nothing was sent. Try again.")
            cancelProgressAndStop(progressId, startId)
            return START_NOT_STICKY
        }
        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
            ?.takeIf { NotificationRouting.isValidSessionId(it) }
        val gwId = intent.getStringExtra(EXTRA_GW_ID) ?: ""
        val profile = intent.getStringExtra(EXTRA_PROFILE) ?: ""
        val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        val reply = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(NtfyNotifications.KEY_REPLY_TEXT)?.toString()?.trim()
        // vc79 hygiene: the vc78 TEMP QA hook (debug_reply_text extra) is REMOVED.
        // Production path is RemoteInput ONLY — an intent extra must never inject a
        // reply body. QA now drives the real RemoteInput path via the notification UI.
        if (sessionId == null || reply.isNullOrBlank() || gwId.isEmpty()) {
            cancelProgressAndStop(progressId, startId)
            return START_NOT_STICKY
        }

        // Claim BEFORE any side effect. Retained through the window from here on:
        // only a KNOWN-REJECTED pre-submit outcome releases it (see Outcome walk).
        val dedupe = ReplyDedupe(LocalPrefStore(this))
        val claim = ReplyDedupe.claimKey(gwId, profile, sessionId, reply)
        if (!dedupe.tryClaim(claim, System.currentTimeMillis())) {
            cancelProgressAndStop(progressId, startId)
            return START_NOT_STICKY
        }
        ledger.begin(startId)
        scope.launch { runReply(startId, sessionId, title, gwId, profile, reply, dedupe, claim, progressId) }
        return START_NOT_STICKY
    }

    private fun releaseProgress(progressId: Int) {
        if (progressId != NtfyNotifications.REPLY_PROGRESS_ID) progressIds.release(progressId)
    }

    /** Refused start AFTER the progress card was already shown: remove the card,
     *  recycle the id, and hand the start off to the ledger (no orphaned service). */
    private fun cancelProgressAndStop(progressId: Int, startId: Int) {
        NtfyNotifications.cancelReplyProgress(this, progressId)
        releaseProgress(progressId)
        refuseStart(startId)
    }

    /** Refused/duplicate start: handled immediately only if no other job is active;
     *  otherwise its id is folded into the last running job's stopSelfResult report. */
    private fun refuseStart(startId: Int): Int {
        ledger.mayStopAfterRefusal(startId)?.let { stopSelfResult(it) }
        return START_NOT_STICKY
    }

    private fun finishJob(startId: Int, progressId: Int) {
        NtfyNotifications.cancelReplyProgress(this, progressId)
        if (progressId != NtfyNotifications.REPLY_PROGRESS_ID) progressIds.release(progressId)
        ledger.finish(startId)?.let { stopSelfResult(it) }
    }

    private suspend fun runReply(startId: Int, sessionId: String, title: String,
                                 gwId: String, profile: String, reply: String,
                                 dedupe: ReplyDedupe, claim: String, progressId: Int) {
        try {
            val outcome = try {
                val shared = ReplyTransportHub.forGateway(gwId)
                if (shared != null) viaSharedSocket(shared, sessionId, profile, reply, dedupe, claim)
                else viaOwnSocket(sessionId, gwId, profile, reply, dedupe, claim)
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Cancellation (service destroyed / scope cancelled) is NOT a known
                // pre-submit reject: the frame may already be in flight. NEVER release
                // the claim here — a redelivery must not re-send an ambiguous submit.
                // The claim stays CLAIMED/SUBMITTED; the guard window decides.
                throw e
            } catch (e: Exception) {
                // Anything escaping the paths above: if we never reached a submit
                // transition the claim is still CLAIMED → treat conservatively.
                when (dedupe.stateOf(claim)) {
                    null, ReplyDedupe.State.CLAIMED -> { dedupe.release(claim); Outcome.KnownReject(sanitize(e)) }
                    else -> Outcome.Unconfirmed(sanitize(e))
                }
            }
            // Immutable route: gwId/profile captured at submission, not re-read from prefs.
            when (outcome) {
                is Outcome.Answered ->
                    if (outcome.text.isBlank())
                        // VERIFIED vc78 QA: an interrupted turn ends with message.complete
                        // text="" — that is NOT an answer. Say what actually happened.
                        NtfyNotifications.postReplyAccepted(this, sessionId, title, gwId, profile,
                            "The turn ended without answer text — open the session to check.")
                    else
                        NtfyNotifications.postReplyAnswered(this, sessionId, title, gwId, profile, outcome.text)
                is Outcome.Accepted -> NtfyNotifications.postReplyAccepted(this, sessionId, title, gwId, profile, outcome.line)
                is Outcome.Unconfirmed -> NtfyNotifications.postReplyUnconfirmed(this, sessionId, title, gwId, profile, outcome.line)
                is Outcome.KnownReject -> {
                    // Central release point: EVERY known-rejected outcome (login, connect,
                    // resume, JSON-RPC refusal, never-sent) frees the claim so the Retry
                    // action on the failure card is never swallowed by the guard window.
                    dedupe.release(claim)
                    NtfyNotifications.postReplyFailed(this, sessionId, title, gwId, profile, outcome.reason)
                }
            }
        } finally {
            // vc79: job bookkeeping runs even if outcome handling or cancellation
            // threw — the progress card and the ledger slot are always released.
            finishJob(startId, progressId)
        }
    }

    private fun sanitize(e: Throwable) =
        ReplyCorrelation.sanitizeReason(e.message, "The reply could not be sent")

    // ---- shared (app-owned) socket: NO close, NO onEvent takeover ----------------

    private suspend fun viaSharedSocket(ws: WsClient, sessionId: String, profile: String,
                                        reply: String, dedupe: ReplyDedupe, claim: String): Outcome {
        val answered = CompletableDeferred<Pair<String, String?>>()
        val shortRef = AtomicReference<String?>(null)
        val listener: (String, String?, JsonElement, Long?) -> Unit = { type, sid, payload, _ ->
            val live = shortRef.get()
            if (type == "message.complete" && sid != null && (sid == sessionId || sid == live)) {
                val obj = payload as? JsonObject
                val text = (obj?.get("text") as? JsonPrimitive)?.contentOrNull ?: ""
                // vc79: capture the turn status — an error/interrupted completion is NOT
                // an answer to preview (VERIFIED contract: status complete|error|interrupted).
                val status = (obj?.get("status") as? JsonPrimitive)?.contentOrNull
                if (!answered.isCompleted) answered.complete(text to status)
            }
        }
        ws.addEventListener(listener)
        try {
            return submitAndCorrelate(ws, sessionId, profile, reply, dedupe, claim, answered, shortRef)
        } finally {
            ws.removeEventListener(listener)
        }
    }

    // ---- own socket (app not running / different gateway): close in finally -------

    private suspend fun viaOwnSocket(sessionId: String, gwId: String, profile: String,
                                     reply: String, dedupe: ReplyDedupe, claim: String): Outcome {
        val gw = NtfyNotifications.findLinkGateway(this, gwId)
            ?: return Outcome.KnownReject("The associated gateway is no longer saved")
        val client = GatewayClient(gw.baseUrl)
        // Authorized login with the USER'S OWN saved credentials (never logged).
        client.login(gw.username, gw.password)
            .onFailure { return Outcome.KnownReject("Gateway login was refused") }
        val (ticket, sig) = client.wsTicket()
            .getOrElse { return Outcome.KnownReject("No WebSocket ticket (gateway asleep?)") }
        val http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
        val wsBase = client.baseUrl.replaceFirst("http", "ws")
        val ws = WsClient(http,
            "$wsBase/api/ws?ticket=${java.net.URLEncoder.encode(ticket, "UTF-8")}",
            "${WsClient.SUBPROTOCOL_BASE}, ${WsClient.SUBPROTOCOL_TICKET_PREFIX}$sig")
        val answered = CompletableDeferred<Pair<String, String?>>()
        val shortRef = AtomicReference<String?>(null)
        ws.onEvent = { type, sid, payload, _ ->
            val live = shortRef.get()
            if (type == "message.complete" && sid != null && (sid == sessionId || sid == live)) {
                val obj = payload as? JsonObject
                val text = (obj?.get("text") as? JsonPrimitive)?.contentOrNull ?: ""
                val status = (obj?.get("status") as? JsonPrimitive)?.contentOrNull
                if (!answered.isCompleted) answered.complete(text to status)
            }
        }
        try {
            ws.connect()
            runCatching { ws.awaitOpen(CONNECT_TIMEOUT_MS) }
                .onFailure { return Outcome.KnownReject("Gateway connection failed") }
            runCatching { ws.rpc("client.capabilities", buildJsonObject { put("server_requests", false) }) }
            return submitAndCorrelate(ws, sessionId, profile, reply, dedupe, claim, answered, shortRef)
        } finally {
            // Cancellation-safe: the socket is always torn down on the own path.
            runCatching { ws.close() }
        }
    }

    // ---- shared flow: resume → submit → correlate by submit status ---------------

    private suspend fun submitAndCorrelate(
        ws: WsClient, sessionId: String, profile: String, reply: String,
        dedupe: ReplyDedupe, claim: String,
        answered: CompletableDeferred<Pair<String, String?>>, shortRef: AtomicReference<String?>): Outcome {
        // Attach the session (VERIFIED contract): long DB key in, short live id out.
        val resume = runCatching {
            ws.rpc("session.resume", buildJsonObject {
                put("session_id", sessionId)
                if (profile.isNotBlank()) put("profile", profile)
                put("defer_history", true)
                put("omit_messages", true)
                // close_on_disconnect REMOVED: the gateway's canonical resume contract
                // (CanonicalResumeParams) forbids the key -> 4001 invalid_params (verified 2026-12-10).
            }, 20_000L) as? JsonObject
        }
        val short = resume.getOrNull()?.get("session_id")
            ?.let { (it as? JsonPrimitive)?.contentOrNull }
            ?: return Outcome.KnownReject(
                "Session not found on the associated gateway/profile" +
                (resume.exceptionOrNull()?.message?.let { " (${ReplyCorrelation.sanitizeReason(it)})" } ?: ""))
        shortRef.set(short)
        // prompt.submit — VERIFIED: session_id is the SHORT live id. vc126 wire: no `surface`
        // (only 'hud'/'voice-live' are accepted; anything else is a bare 4001) and a REQUIRED
        // `submission_id` idempotency key. Fresh UUID per attempt: the same text sent twice is
        // two legitimate turns, and this service never auto-retries an ambiguous submit anyway.
        val submit = runCatching {
            ws.rpc("prompt.submit", buildJsonObject {
                put("session_id", short)
                if (profile.isNotBlank()) put("profile", profile)
                put("text", reply)
                put("submission_id", java.util.UUID.randomUUID().toString())
            }, 30_000L)
        }
        val e = submit.exceptionOrNull()
        if (e != null) {
            return when {
                // Known, structured refusal from the gateway: nothing was accepted.
                e is WsClient.RpcException ->
                    Outcome.KnownReject(ReplyCorrelation.sanitizeReason(e.message, "The gateway rejected the reply"))
                // Socket was already gone: the frame never left → known pre-submit failure.
                e.message == "websocket not open" ->
                    Outcome.KnownReject("The gateway connection was already closed")
                // Frame written, no answer (timeout / socket died mid-flight): AMBIGUOUS.
                // Retain the claim; never auto-retry; never claim failure or success.
                else -> {
                    dedupe.markUnknown(claim, System.currentTimeMillis())
                    Outcome.Unconfirmed("No confirmation from the gateway — your reply may or may " +
                        "not have been delivered. Open the session to check before replying again.")
                }
            }
        }
        val submitRes = submit.getOrNull() as? JsonObject
        val status = submitRes?.get("status")?.let { (it as? JsonPrimitive)?.contentOrNull }
        // The RPC was ANSWERED: accepted in some form. SUBMITTED is RETAINED through
        // the guard window — a redelivery of this intent must never re-send.
        dedupe.markSubmitted(claim, System.currentTimeMillis())
        return when (ReplyCorrelation.fromStatus(status)) {
            ReplyCorrelation.Submit.ANSWERABLE -> {
                // VERIFIED correlation (methods_prompt.py + contracts/events.py):
                // submit status "streaming" claims the turn, and message.complete is
                // the TERMINAL turn event (fires after all tool round trips; payload
                // carries no turn id). So the FIRST completion after this submit IS
                // our turn — but only status "complete" may be previewed as an answer.
                val answer = withTimeoutOrNull(REPLY_TIMEOUT_MIN * 60_000L) { answered.await() }
                when {
                    answer == null ->
                        Outcome.Unconfirmed("No confirmation after ${REPLY_TIMEOUT_MIN} minutes — your " +
                            "reply was accepted but the answer was not confirmed. Open the session to check.")
                    else -> ReplyCorrelation.completionNotice(answer.second)?.let { Outcome.Accepted(it) }
                        ?: Outcome.Answered(answer.first)
                }
            }
            ReplyCorrelation.Submit.INJECTED ->
                Outcome.Accepted("Injected into the turn already running — the answer lands in the chat.")
            ReplyCorrelation.Submit.QUEUED ->
                Outcome.Accepted("Queued behind the turn already running — the answer lands in the chat.")
            ReplyCorrelation.Submit.UNKNOWN ->
                Outcome.Accepted("Your reply was accepted (${ReplyCorrelation.sanitizeReason(status, "status unclear")}) — open the session to see the answer.")
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
