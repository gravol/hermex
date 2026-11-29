package com.gravol.hermesclone.ntfy

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.gravol.hermesclone.model.NtfyConfig
import com.gravol.hermesclone.model.NtfyTopicEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * vc77: the app-native ntfy subscriber — a foreground service holding ONE WebSocket
 * to the user's configured server (all topics share the single connection; ntfy has
 * no per-topic connections and accepts NO client frames).
 *
 * Foreground-service type: specialUse (NOT dataSync). Justification: this is a
 * persistent user-configured message-delivery subscription to a self-hosted server;
 * it is not data transfer for a one-shot sync job, and remoteMessaging is reserved for
 * real chat-app message sync (this app's chats ride the gateway WS in-process). specialUse
 * has no time quota; we still keep it honest with a persistent LOW-importance ongoing card
 * and a Stop action that PERSISTS ntfy_enabled=false so the service never restarts itself.
 *
 * Lifecycle / generation safety: every start/reload increments [generation]; the old
 * loop job AND the old socket are always cancelled before a new connect begins, and
 * every WebSocketListener callback of a superseded connection checks the generation and
 * does nothing (no stale status writes, no stale cursor/seen updates, no double notify).
 * stopRequested is reset ONLY at a validated start boundary.
 *
 * Actions:
 *  - ACTION_STOP   = USER stop (Stop button): persists ntfy_enabled=false.
 *  - ACTION_RELOAD = config/transport reload: stops the transport when the config is
 *    incomplete/permission-missing but NEVER touches the enabled preference (a
 *    temporarily invalid config must not silently disable the user's intent).
 *
 * Reconnect: exponential backoff 5s→60s, reset on a successful `open` frame. Catch-up
 * cursor + id dedupe persist across process restart (NtfyCursorStore). First connect
 * pins since=<now>; a topic that has NO cursor yet additionally gets a per-topic
 * watermark from the `open` frame, so adding a new topic to an existing config can
 * never replay that topic's retained history (the shared since= comes from the OLD
 * topics' cursors and would otherwise drag the new topic through all of history).
 */
class NtfySubscriptionService : Service() {

    companion object {
        const val ACTION_START = "ntfy.start"
        const val ACTION_STOP = "ntfy.stop"      // USER stop: persists disabled
        const val ACTION_RELOAD = "ntfy.reload"  // config/transport reload: NEVER persists

        /** One shared client for the whole app (OkHttp has no dispatcher.shutdown()).
         *  readTimeout=0 is WS-only; Test Connection uses NtfyProbe.probeClient.
         *  Redirects are NEVER followed on the WS handshake either: a 3xx from the
         *  configured server could otherwise move the subscription (and the bearer
         *  token) to an origin the private-only cleartext gate never approved.
         *  A redirect is a hard connection failure — no automatic fallback. */
        val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS) // WS: keep-alive frames pace us
                .pingInterval(0, TimeUnit.SECONDS)     // ntfy sends keepalive frames itself
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null
    private var socket: WebSocket? = null
    private var prefs: SharedPreferences? = null
    private var backoffSec = 5L

    /** Bumped on every start/reload/stop; stale connections compare against it. */
    @Volatile private var generation = 0

    private val localPrefs get() = prefs
        ?: getSharedPreferences("hm_local", MODE_PRIVATE).also { prefs = it }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // USER Stop must persist: the service will not be restarted by the app
                // (and there is no boot receiver), and the toggle shows OFF.
                generation++
                stopRequested = true
                suppressNextFailure = true
                localPrefs.edit().putBoolean(NtfyConfig.PREF_ENABLED, false).apply()
                writeStatus("stopped")
                stopEverything()
                return START_NOT_STICKY
            }
            else -> startLoop() // ACTION_START / ACTION_RELOAD / redelivery
        }
        return START_NOT_STICKY
    }

    private fun stopEverything() {
        stopRequested = true
        suppressNextFailure = true
        loopJob?.cancel(); loopJob = null
        socket?.cancel(); socket = null
        inForeground = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Read config from prefs (single source of truth) and run the connect loop. */
    private fun startLoop() {
        val gen = ++generation
        // Supersede EVERYTHING first: the loop job and the old socket are both closed,
        // so a repeated ACTION_START can never leave two sockets or two writers.
        loopJob?.cancel(); loopJob = null
        socket?.cancel(); socket = null
        suppressNextFailure = true // our own cancel ends the old socket — not an error

        val p = localPrefs
        val enabled = p.getBoolean(NtfyConfig.PREF_ENABLED, false)
        val server = p.getString(NtfyConfig.PREF_SERVER, "") ?: ""
        val topicsRaw = p.getString(NtfyConfig.PREF_TOPICS, "") ?: ""
        val (entries, errors) = NtfyConfig.parseTopics(topicsRaw)
        if (!enabled) { writeStatus("disabled"); stopEverything(); return }
        val serverErr = NtfyConfig.validateServerUrl(server)
        if (serverErr != null || entries.isEmpty() || errors.isNotEmpty()) {
            // Transport stop only — the user's enabled preference stays untouched.
            writeStatus("not configured")
            writeError(serverErr ?: (errors.firstOrNull() ?: "no topics set"))
            stopEverything()
            return
        }
        if (!NtfyNotifications.hasNotifPermission(this)) {
            writeStatus("permission denied")
            writeError("Notification permission is not granted")
            stopEverything()
            return
        }
        // Valid start boundary: only now may the stop flag be cleared.
        stopRequested = false
        NtfyNotifications.ensureChannels(this)
        // FGS must be entered before the 5s ANR window; type from the manifest + here.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        val started = runCatching {
            ServiceCompat.startForeground(
                this, NtfyNotifications.ONGOING_ID,
                NtfyNotifications.ongoingNotification(this, "connecting…"), type)
        }
        if (started.isFailure) {
            // e.g. FGS-start restrictions raced us — degrade to status, never crash.
            writeStatus("could not start")
            writeError(started.exceptionOrNull()?.javaClass?.simpleName ?: "foreground start failed")
            stopEverything()
            return
        }
        inForeground = true
        backoffSec = 5L
        loopJob = scope.launch { connectLoop(gen, server, entries) }
    }

    private suspend fun connectLoop(gen: Int, server: String, topics: List<NtfyTopicEntry>) {
        val store = NtfyCursorStore(PrefsStore())
        val token = localPrefs.getString(NtfyConfig.PREF_TOKEN, "") ?: ""
        // Topic names are CASE-SENSITIVE: exact-match lookup, no lowercasing.
        val topicByName = topics.associateBy { it.name }
        while (kotlin.coroutines.coroutineContext[Job]?.isActive == true && !stopRequested) {
            if (generation != gen) break // superseded by a newer start/reload/stop
            // Genuinely-new topics (no cursor ever) get since=<device now> for THIS
            // connect and have their initial cursor seeded from the open frame.
            val freshTopics = topics.filter { store.cursor(server, it) == null }
            // Topics already seeded but with zero accepted messages stay history-
            // guarded across reconnects/restarts: watermark = persisted initial cursor.
            val guardedWatermarks = ConcurrentHashMap<String, Long>()
            topics.filter { store.isFreshUntilFirstMessage(server, it) }.forEach { t ->
                store.cursor(server, t)?.let { guardedWatermarks[t.name] = it }
            }
            val since = topics.mapNotNull { store.reconnectSince(server, it) }.minOrNull()
            val url = if (since != null) NtfyConfig.wsUrl(server, topics, since)
                      else NtfyConfig.wsUrlFresh(server, topics, System.currentTimeMillis() / 1000)
            writeStatus(if (since != null) "reconnecting…" else "connecting…")
            val reqBuilder = Request.Builder().url(url)
            if (token.isNotEmpty()) reqBuilder.addHeader("Authorization", "Bearer $token")
            // Closed when the transport ENDS (failure/closed); the loop parks here
            // while the connection is healthy and reconnects only after it dies.
            val ended = Channel<Unit>(1)
            val ws = sharedClient.newWebSocket(reqBuilder.build(), object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (generation != gen) return // stale connection: hands off
                    backoffSec = 5L
                    writeStatus("connected")
                    writeError(null)
                }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (generation != gen) return
                    val f = NtfyFrames.parse(text) ?: return
                    if (f.event == "open") {
                        // Seed genuinely-new topics' INITIAL cursor with the SERVER
                        // clock (setIfAbsent: never overwritten forward by later
                        // opens). Without a PERSISTED seed, a zero-message fresh
                        // topic would be re-treated as brand-new on reconnect and
                        // its first offline message dropped by since=now.
                        val openTime = f.time
                        if (openTime != null) for (t in freshTopics) {
                            store.initCursor(server, t, openTime)
                            // guard the just-seeded topic for THIS connection too:
                            // retained frames may follow the open frame immediately.
                            guardedWatermarks[t.name] = openTime
                        }
                        return
                    }
                    if (!NtfyFrames.isMessage(f)) return
                    val topic = topicByName[f.topic ?: return] ?: return
                    val time = f.time ?: return
                    // History guard: until a topic has its FIRST accepted message,
                    // frames older than its initial cursor are dropped BEFORE
                    // dedupe/cursor (retained history never notifies, no seen-id
                    // is invented for a dropped frame).
                    val wm = guardedWatermarks[topic.name]
                    if (wm != null && NtfyCursorStore.isBeforeWatermark(time, wm)) return
                    if (!store.accept(server, topic, f.id ?: return, time)) return // duplicate
                    guardedWatermarks.remove(topic.name) // first accepted message: guard off
                    if (!categoryAllowed(topic)) return // user toggle off for assigned category
                    runCatching { NtfyNotifications.post(this@NtfySubscriptionService, topic, f) }
                }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (generation != gen) return // superseded socket — stay silent
                    if (!suppressNextFailure) writeError(NtfyProbe.sanitize(
                        t, server.substringAfter("://", "").substringBefore('/'), token))
                    suppressNextFailure = false
                    scope.launch { ended.trySend(Unit) }
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (generation != gen) return
                    scope.launch { ended.trySend(Unit) }
                }
            })
            socket = ws
            ended.receiveCatching()
            if (socket === ws) socket = null
            if (kotlin.coroutines.coroutineContext[Job]?.isActive != true ||
                stopRequested || generation != gen) break
            delay(backoffSec * 1000)
            backoffSec = (backoffSec * 2).coerceAtMost(60L)
        }
    }

    @Volatile private var stopRequested = false
    /** True while our OWN cancel/shutdown ends the socket — don't report it as an error. */
    @Volatile private var suppressNextFailure = false
    @Volatile private var inForeground = false

    /** cp_notif_* gates apply ONLY to explicitly category-assigned topics. */
    private fun categoryAllowed(topic: NtfyTopicEntry): Boolean {
        val cat = topic.category ?: return true // generic: not a category, never gated
        val key = when (cat) {
            "agent" -> "cp_notif_agent"
            "approvals" -> "cp_notif_approvals"
            "automations" -> "cp_notif_automations"
            "gateway" -> "cp_notif_gateway"
            else -> return true
        }
        return localPrefs.getBoolean(key, true)
    }

    private fun writeStatus(s: String) {
        localPrefs.edit().putString(NtfyConfig.PREF_STATUS, s).apply()
        // Keep the ongoing card's text honest ("connecting…" -> "connected").
        if (inForeground) {
            runCatching {
                getSystemService(NotificationManager::class.java)
                    .notify(NtfyNotifications.ONGOING_ID,
                        NtfyNotifications.ongoingNotification(this, s))
            }
        }
    }

    private fun writeError(s: String?) =
        localPrefs.edit().remove(NtfyConfig.PREF_LAST_ERROR)
            .apply { if (s != null) putString(NtfyConfig.PREF_LAST_ERROR, s) }.apply()

    private inner class PrefsStore : NtfyPrefStore {
        override fun get(key: String): String? = localPrefs.getString(key, null)
        override fun set(key: String, value: String) =
            localPrefs.edit().putString(key, value).apply()
    }

    override fun onDestroy() {
        generation++
        stopRequested = true
        loopJob?.cancel()
        socket?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}
