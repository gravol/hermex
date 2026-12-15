package com.gravol.hermesclone.state

import android.app.Application
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gravol.hermesclone.model.ChatMsg
import com.gravol.hermesclone.model.ExecGoal
import com.gravol.hermesclone.model.ExecProcess
import com.gravol.hermesclone.model.ExecSubagent
import com.gravol.hermesclone.model.ExecTask
import com.gravol.hermesclone.model.ExecutionSnapshot
import com.gravol.hermesclone.model.ClarifyQ
import com.gravol.hermesclone.model.ModelProviderRow
import com.gravol.hermesclone.model.WatchedChat
import com.gravol.hermesclone.model.ModelSheetState
import com.gravol.hermesclone.model.ModelCaps
import com.gravol.hermesclone.model.SessionLevers
import com.gravol.hermesclone.model.PendingAttach
import com.gravol.hermesclone.model.PendingSrq
import com.gravol.hermesclone.model.ProfileInfo
import com.gravol.hermesclone.model.ToolCard
import com.gravol.hermesclone.util.HeapTrace
import com.gravol.hermesclone.util.MemoryNotes
import com.gravol.hermesclone.model.SavedGateway
import com.gravol.hermesclone.model.SessionRow
import com.gravol.hermesclone.net.GatewayClient
import com.gravol.hermesclone.net.WsClient
import com.gravol.hermesclone.util.DebugLog
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

enum class ConnPhase { DISCONNECTED, CONNECTING, LIVE, RECONNECTING }
enum class DictationPhase { IDLE, RECORDING, TRANSCRIBING }

/** vc86 Live Mode loop phases (official: "Say something — a pause sends it"). */
enum class LivePhase { LISTENING, TRANSCRIBING, WAITING_REPLY, SPEAKING, PAUSED }

data class ProfileGroup(
    val profile: String,
    val sessions: List<SessionRow> = emptyList(),
    val total: Int? = null,
    val loadedPages: Int = 0,
    val expanded: Boolean = false,
    val expandedByUser: Boolean = false,
    val loading: Boolean = false,
)


/** Phase 2 chat surface state (one open session). Wire flow VERIFIED 2026-11-24. */
/** The official Chat Settings sheet's "Show in this chat" toggles (verified on official
 *  2026-11-24). Persisted app-wide in hm_chat prefs. Tool calls + Fold finished turns gate
 *  rendering today; Device actions/Link previews/Thinking persist state until V4 renders them. */
data class ClonePrefs(
    // vc70: settings sub-screens now PERSIST (were render-only vc52). Ints/floats are
    // segment/slider indices; booleans map 1:1 to the official toggles. Wire-up status:
    // dismissKb is honored (keyboard hides after send); theme/accent/notifications
    // values persist + restore but their visual effect still needs the theme system.
    val appearance: Int = 0,        // 0 System 1 Light 2 Dark
    val accent: Int = 0,
    val lightBg: Int = 0,
    val darkBg: Int = 0,
    val textSize: Float = 0.5f,
    val uiScale: Float = 1.0f,   // vc139: global UI scale (density multiplier), 0.8-1.4
    val typeface: Int = 0,
    val darkColors: String = "",
    val lightColors: String = "",
    val crtOverlay: Boolean = false, // vc119: CRT scanline/glow overlay (Neon CRT theme)
    val chatStyle: Int = 1,
    val dismissKb: Boolean = false,
    val workspaceLoc: Boolean = true,
    val streamReplies: Boolean = true,
    val openInHermes: Boolean = false,
    val activityEmoji: Boolean = true,
    val notifAgentReplies: Boolean = true,
    val notifApprovals: Boolean = true,
    val notifAutomations: Boolean = true,
    val notifGatewayStatus: Boolean = true,
    val requireLock: Boolean = false,
    // vc103: the clean official (Nous) chat layout is now the DEFAULT — assistant body in
    // a subtle card, no timestamps/subtitle/thought row, single-row composer, pill status
    // strip. Knobs remain for later dialing; "March to Nous" only adds the mono typeface.
    // See docs/chat-shapes.md.
    val shapeBubbleRadius: Int = 20,
    val shapeSpacing: Int = 16,
    val shapeComposerRoomy: Boolean = false,
    val shapeComposerChip: Boolean = false,
    val shapeStamps: Boolean = true,
    val shapeHeaderSub: Boolean = false,
    val shapeStripPill: Boolean = true,
    val shapeThoughtRow: Boolean = true,
    val shapeActionRow: Boolean = true,
)

data class ChatPrefs(
    val showToolCalls: Boolean = true,
    val deviceActions: Boolean = true,
    val showThinking: Boolean = true,
    val foldFinishedTurns: Boolean = true,
    val linkPreviews: Boolean = true,
    /** official vc49 6th toggle "Memory updates" (verified on official 2026-11-26):
     *  "Shows a note when Hermes updates its memory or skills after a turn." */
    val memoryUpdates: Boolean = true,
) {
    /** vc80: per-chat override layer (Settings>Chat caption: "Each chat can change these
     *  in its own settings. Chats you already changed keep their choice."). Store keys
     *  match the hm_chat keys so the override map needs no key translation. */
    fun withOverrides(ov: Map<String, Boolean>): ChatPrefs = copy(
        showToolCalls = ov["show_tool_calls"] ?: showToolCalls,
        deviceActions = ov["device_actions"] ?: deviceActions,
        showThinking = ov["show_thinking"] ?: showThinking,
        foldFinishedTurns = ov["fold_turns"] ?: foldFinishedTurns,
        linkPreviews = ov["link_previews"] ?: linkPreviews,
        memoryUpdates = ov["memory_updates"] ?: memoryUpdates,
    )
}

data class ChatState(
    val open: Boolean = false,
    val longId: String = "",
    val shortId: String? = null,
    val profile: String = "",
    val title: String = "",
    /** UI entry presentation only: agent-header landing versus New Session sheet. */
    val agentLanding: Boolean = false,
    val model: String? = null,
    /** session.resume info.provider — /model command display (VERIFIED: resume info carries it) */
    val provider: String? = null,
    val loading: Boolean = false,
    val messages: List<ChatMsg> = emptyList(),
    val streaming: ChatMsg? = null,
    val spinner: String = "",
    val running: Boolean = false,
    val sending: Boolean = false,
    val error: String? = null,
    /** the roster row this chat was opened from (archive/delete menu actions) */
    val row: SessionRow? = null,
    /** session.resume info.cwd — shown as "Workspace" in the official Session Settings sheet */
    val currentCwd: String? = null,
    val settingsSheet: Boolean = false,
    val renameTarget: Boolean = false,   // rename dialog for THIS chat's title
    // ---- vc49 parity pass (2026-11-26) ----
    /** epoch ms of the current turn's message.start (status-bar elapsed timer) */
    val workingSinceMs: Long? = null,
    /** prompts collected while a turn runs (client-side queue, official ChatQueuedPrompt) */
    val queued: List<com.gravol.hermesclone.model.QueuedPrompt> = emptyList(),
    /** vc147: message typed mid-turn awaiting the Steer/Queue/Stop choice (official parity). */
    val sendChoicePrompt: String? = null,
    /** composer text pushed back for Edit (official user-pill Edit); consumed by ChatComposer */
    val composerPrefill: String? = null,
    /** message whose reaction sheet is open */
    val reactionTargetKey: String? = null,
    /** bumped each time the reconnect resync replaces the message list — ChatScreen
     *  uses it to fully reset the LazyColumn (a replace under a pending scrollToItem wedges
     *  the scroll state mid-list: VERIFIED 2026-11-27).
     *  vc84: only bumped while the reader is AT the bottom (atBottom). Scrolled-up readers
     *  get the same silent list replace WITHOUT the state recreation — recreating reset the
     *  viewport to index 0 and dumped readers thousands of px up the thread right after
     *  every turn settled (VERIFIED 2026-11-29: JUMP idx2->1, -5225px, no drag). */
    val resyncTick: Int = 0,
    /** vc84: reader's follow-the-stream intent, hoisted from ChatScreen's tracker so the
     *  ViewModel can decide whether a list replace needs the resyncTick state reset. */
    val atBottom: Boolean = true,
    /** "Regenerate this reply?" confirm */
    val regenerateDialog: Boolean = false,
    /** session.context_breakdown (VERIFIED live 2026-11-26), fetched when Session Settings opens */
    val context: com.gravol.hermesclone.model.ContextUsage? = null,
    val contextLoading: Boolean = false,
    /** session.usage "compressions" — compactions this session has undergone (server carries the
     *  count across compaction rotations). Null until loaded, or when the route has no compressor;
     *  the sheet shows "—", never an invented zero. vc136: read via session.stats. */
    val compressions: Int? = null,
    /** vc136: session.stats counters for the details sheet's Usage card (null = not loaded). */
    val usageCalls: Int? = null,
    val usageInput: Int? = null,
    val usageOutput: Int? = null,
    /** vc66: files staged via the + menu, rendered as chips above the composer */
    val pendingAttachments: List<com.gravol.hermesclone.model.PendingAttach> = emptyList(),
)

data class UiState(
    val gateways: List<SavedGateway> = emptyList(),
    val activeGateway: SavedGateway? = null,
    val phase: ConnPhase = ConnPhase.DISCONNECTED,
    val statusText: String = "",
    val error: String? = null,
    val profiles: List<ProfileInfo> = emptyList(),
    val groups: Map<String, ProfileGroup> = emptyMap(),
    val working: Set<String> = emptySet(),
    val workingSince: Map<String, Long> = emptyMap(), // vc49 live-row elapsed timer
    val selectedProfile: String? = null, // null = All
    val query: String = "",
    val refreshing: Boolean = false,
    val avatars: Map<String, ImageBitmap> = emptyMap(),
    val profileOrder: List<String> = emptyList(),
    val chat: ChatState = ChatState(),
    val chatPrefs: ChatPrefs = ChatPrefs(),
    /** vc80: per-session "Show in this chat" overrides, keyed by session short id.
     *  Global chatPrefs are the defaults; a chat the user changed keeps its own choice. */
    val chatOverrides: Map<String, Map<String, Boolean>> = emptyMap(),
    val clonePrefs: ClonePrefs = ClonePrefs(),
    /** vc76: user-saved appearance themes (built-in baseline is synthesized in UI). */
    val savedThemes: List<com.gravol.hermesclone.model.SavedTheme> = emptyList(),
    /** unanswered server->client requests (approval/clarify cards), phase 3 */
    val pendingSrqs: List<PendingSrq> = emptyList(),
    /** phase 4: model picker sheet */
    val modelSheet: ModelSheetState = ModelSheetState(),
    /** phase 7 (menu parity): local pins (gateway has no pin endpoint — official stores on-device) */
    val pinnedIds: Set<String> = emptySet(),
    val archived: List<SessionRow> = emptyList(),
    val archivedOpen: Boolean = false,
    val routinesOpen: Boolean = false,
    val routines: List<com.gravol.hermesclone.model.CronJob> = emptyList(),
    val routinesLoading: Boolean = false,
    val routinesNote: String? = null, // honest banner for unsupported actions/states
    // artifacts page (chat menu): client-side transcript scan, no server endpoint
    val artifactsOpen: Boolean = false,
    val artifacts: List<com.gravol.hermesclone.util.Artifact> = emptyList(),
    val artifactThumbs: Map<String, android.graphics.Bitmap> = emptyMap(),
    val artifactsNote: String? = null, // honest banner (All Files not ported yet)
    // vc86: Terminal sheet (SSH/Mosh connect info — official parity)
    val terminalOpen: Boolean = false,
    val terminalNote: String? = null,
    // vc86: Execution sheet — goal/tasks/subagents/processes for the open chat
    val executionOpen: Boolean = false,
    val executionLoading: Boolean = false,
    val execution: ExecutionSnapshot = ExecutionSnapshot(),
    val executionNote: String? = null,
    // vc86: Live Mode — voice loop (record -> voice.transcribe -> send -> TTS reply)
    val liveOpen: Boolean = false,
    val livePhase: LivePhase = LivePhase.LISTENING,
    val liveTranscript: String = "",   // last thing the user said
    val liveReply: String = "",        // reply being read aloud / shown
    val liveNote: String? = null,      // errors, no-TTS-engine banner
    val liveLevel: Float = 0f,         // vc87: live mic input level 0..1 (meter + diagnostics)
    val liveRms: Int = 0,              // vc88: raw frame RMS + active VAD threshold, shown on-screen
    val liveThr: Int = 0,              // vc88: raw frame RMS + active VAD threshold, shown on-screen
    val ttsReplies: Boolean = false,   // vc91: speak assistant replies in normal chats
    val liveTuneOpen: Boolean = false, // vc90: Tune panel visibility
    val liveVadManual: Boolean = false,
    val liveVadThr: Int = 1200,        // manual threshold
    val liveVadMult: Float = 3f,       // auto: threshold = p70 * mult
    val renameTarget: Pair<SessionRow, String>? = null, // row to profile
    val toast: String? = null,
    // vc69: composer dictation (record locally -> gateway voice.transcribe)
    val dictationPhase: DictationPhase = DictationPhase.IDLE,
    val dictationSeconds: Int = 0,
    val pendingDictation: String? = null, // one-shot transcript handed to the composer
    val deleteDialog: Boolean = false,
    // phase 8: filter menu (options transcribed from official 2026-11-24)
    val filterView: Int = 0,        // 0 by agent, 1 by project, 2 sessions only, 3 agents only
    val filterSort: Int = 0,        // 0 recent activity, 1 name
    val filterRecentDays: Int = 1,  // group auto-expand window (official "Recent sessions")
    val filterShow: Int = 0,        // 0 all, 1 unread, 2 working, 3 pinned
    val filterAgent: String? = null,
    val filterProject: String? = null,
    val filterSheet: String? = null, // open submenu title
    // Include toggles (official rows): Routine runs ≈ roster source=cron, Kanban workers = kanban.
    // Group chats / Hidden agents need semantics we haven't observed — stay inert.
    // official defaults (verified on official app 2026-11-24): routine + kanban HIDDEN,
    // group chats shown, hidden agents off. Subtitle counts come from the server.
    val includeGroupChats: Boolean = true,
    val includeHiddenAgents: Boolean = false,
    val includeRoutine: Boolean = false,
    val includeKanban: Boolean = false,
    val sourceCounts: Map<String, Int> = emptyMap(), // "cron"/"kanban" -> total sessions
    // vc49: "N more sessions" opens a dedicated page (official, verified 2026-11-26)
    val moreSessions: MoreSessionsState = MoreSessionsState(),
    // ---- vc77: app-native ntfy delivery (see model/NtfyConfig.kt for the policy) ----
    /** Token is NEVER part of UiState — only its presence is surfaced to the UI. */
    val ntfyEnabled: Boolean = false,
    val ntfyServer: String = "",
    val ntfyTopics: String = "",
    val ntfyTokenSet: Boolean = false,
    /** sanitized status from the service: "" | disabled | not configured |
     *  connecting… | reconnecting… | connected | stopped | permission denied */
    val ntfyStatus: String = "",
    val ntfyLastError: String? = null,
    // ---- vc78: session-link association (Settings ▸ Notifications ▸ Session links) ----
    /** saved gateway id whose sessions notification links open ("" = unset/fail-closed) */
    val ntfyLinkGw: String = "",
    /** profile owning those sessions ("" = gateway default profile) */
    val ntfyLinkProfile: String = "",
)

/** Dedicated "more sessions" page state (vc49 item 5). The page has its own filter
 *  sheet (Show / Project / Include w/ per-source counts / Group by project /
 *  Select sessions) and a select mode with bulk archive. */
data class MoreSessionsState(
    val open: Boolean = false,
    val profile: String = "",
    val sessions: List<SessionRow> = emptyList(),
    val total: Int? = null,
    val loadedPages: Int = 0,
    val loading: Boolean = false,
    val filterSheet: String? = null,   // open submenu title in the page's own sheet
    val filterShow: Int = 0,           // All | Unread | Working | Pinned
    val filterProject: String? = null,
    val groupByProject: Boolean = false,
    val selectMode: Boolean = false,
    val selected: Set<String> = emptySet(), // row ids
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("gateways", Application.MODE_PRIVATE)
    private val localPrefs = app.getSharedPreferences("hm_local", Application.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _state = MutableStateFlow(UiState())

    /**
     * vc100: live segment commit. The official app renders each API round-trip as its
     * own row WHILE the turn runs (text segment + its Thought block + tool pill); the
     * gateway only emits deltas + tool events (message.start/message.complete are
     * per-TURN, verified in tui_gateway/prompt_turn.py), so segmentation must be
     * committed client-side. Cut point = tool.start: the committed row carries
     * everything streamed since the last cut (reasoning + text) plus the tool card
     * that just started, mirroring the server's row shape (content + reasoning +
     * tool_calls, finish_reason=tool_calls); a fresh empty live row opens for the
     * next segment. The post-settle refetch in message.complete replaces these
     * synthetic rows with the server's identical segmentation, so no dedupe is
     * needed. Revert: git revert the vc100 commit (restores the single merged
     * streaming bubble) and reinstall the previous release APK.
     */
    private fun commitLiveSegment(st: UiState, newTool: ToolCard? = null): UiState {
        val now = System.currentTimeMillis() / 1000
        val s = st.chat.streaming
        if (s == null) {
            if (newTool == null) return st
            return st.copy(chat = st.chat.copy(
                streaming = ChatMsg("s${System.nanoTime()}", "assistant", "", streaming = true,
                    ts = now, tools = listOf(newTool))))
        }
        val empty = s.content.isEmpty() && s.reasoning.isEmpty() && s.tools.isEmpty()
        if (empty && newTool != null) {
            // nothing streamed yet: the card opens the row instead of committing an empty one
            return st.copy(chat = st.chat.copy(streaming = s.copy(tools = s.tools + newTool)))
        }
        if (empty) return st
        val committed = s.copy(streaming = false, tools = s.tools + listOfNotNull(newTool), ts = now)
        return st.copy(chat = st.chat.copy(
            messages = st.chat.messages + committed,
            streaming = ChatMsg("s${System.nanoTime()}", "assistant", "", streaming = true, ts = now),
        ))
    }
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var client: GatewayClient? = null
    /** epoch ms of the last local pin write; roster pruning skips pins younger than 3s (PATCH in flight) */
    private var lastPinWriteAt = 0L
    private var ws: WsClient? = null
    // vc131: stream_segments identity (gateway 2026-12-10+). Every reply frame of a turn is
    // stamped {turn_id, segment, offset} — offset counts UTF-16 units inside the CURRENT
    // segment and resets to 0 after each message.interim seal. The old cumulative-length
    // offset check therefore dropped every delta after the first seal (tool turns never
    // streamed their final answer live). These track the applied identity; reset at
    // message.start, openChat and closeChat.
    private var streamTurnId: String? = null
    private var streamSeg = 0
    private var streamSegOffset = 0L
    // vc135: delta coalescing (ANR fix, trace 2026-12-10 08:30). message.delta /
    // reasoning.delta arrive ~20ms apart; each _state.update recomposed the live
    // row and MdText re-parsed the WHOLE reply (per-line Regex churn), so dense
    // bursts saturated the main thread and input dispatch timed out (ANR).
    // Deltas now land in a buffer; a single 40ms ticker (vc141: 100ms felt chunky)
    // pushes them to state.
    // Every boundary that reads/commits the live row (message.start settle,
    // tool.start commit, message.interim seal, message.complete) force-flushes
    // first, so committed rows and segment offsets stay byte-identical.
    // Revert: git revert the vc135 commit.
    private val pendingText = StringBuilder()
    private val pendingReasoning = StringBuilder()
    // vc151 TRACE: streaming-freeze forensics (2026-12-13 report: mid-answer freeze, text
    // only complete after app restart). Log.w to logcat HMTRACE: guard drops, flush deltas,
    // ws close/reconnect. Off unless traceBuild=true — flip for diagnosis runs only.
    private val traceBuild = true
    private fun trace(msg: String) {
        if (traceBuild) android.util.Log.w("HMTRACE", msg)
        // vc161: mirror connect-phase timing into the in-app debug ring (0.6.64) (Settings ▸
        // Debug ▸ export) so a remote user's slow/connect can be read without logcat.
        if (msg.startsWith("connect:")) com.gravol.hermesclone.util.DebugLog.log(
            com.gravol.hermesclone.util.DebugLog.APP, "[timing] $msg")
    }
    private val traceCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private var traceLastSummaryMs = 0L
    private fun traceEvent(kind: String) {
        if (!traceBuild) return
        traceCounts[kind] = (traceCounts[kind] ?: 0) + 1
        val now = System.currentTimeMillis()
        if (now - traceLastSummaryMs > 2_000) {
            val snap = traceCounts.entries.sortedBy { it.key }.joinToString(" ") { "${it.key}=${it.value}" }
            if (snap.isNotBlank()) { trace("summary: $snap"); traceLastSummaryMs = now }
        }
    }
    // deltas arrive on the OkHttp WS reader thread; the flush ticker runs on main —
    // both touch the buffers, so guard with one lock.
    private val streamBufLock = Any()
    private var streamFlushJob: Job? = null
    private fun scheduleStreamFlush() {
        if (streamFlushJob?.isActive == true) return
        streamFlushJob = viewModelScope.launch {
            delay(40)
            flushStreamDeltas()
        }
    }
    private fun flushStreamDeltas() {
        streamFlushJob?.cancel()
        streamFlushJob = null
        val t: String; val r: String
        synchronized(streamBufLock) {
            t = pendingText.toString(); pendingText.setLength(0)
            r = pendingReasoning.toString(); pendingReasoning.setLength(0)
        }
        traceEvent("flush")
        if (t.isEmpty() && r.isEmpty()) return
        val before = _state.value.chat.streaming?.content?.length ?: 0
        _state.update { st ->
            val s = st.chat.streaming ?: ChatMsg("s${System.nanoTime()}", "assistant", "", streaming = true)
            st.copy(chat = st.chat.copy(streaming = s.copy(
                content = s.content + t,
                reasoning = s.reasoning + r,
            )))
        }
        trace("flush applied text=${t.length} reason=${r.length} chat=${_state.value.chat.longId.takeLast(6)} before=$before after=${before + t.length}")
    }
    private fun resetStreamBuffers() {
        streamFlushJob?.cancel()
        streamFlushJob = null
        synchronized(streamBufLock) {
            pendingText.setLength(0)
            pendingReasoning.setLength(0)
        }
    }
    // short live id -> long REST id, learned from session.active_list session_key (VERIFIED 2026-11-24)
    private val liveIdMap = java.util.concurrent.ConcurrentHashMap<String, String>()
    // per-session last event seq (VERIFIED: session.events.since takes {session_id:<short>, last_seen:<seq>})
    private val sessionSeq = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
    private var manualDisconnect = false

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // WS: no read timeout
        // vc66: RPC heartbeat stays, but OkHttp WS-level pings every 30s keep the
        // Tailscale/NAT path warm — VERIFIED 2026-11-28: idle clone ws died every
        // 15-120s (server saw 1005 = TCP dropped, no close frame) and mid-pick
        // attaches landed in the dead window.
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private val chatPrefsStore = app.getSharedPreferences("hm_chat", Application.MODE_PRIVATE)

    private fun loadChatPrefs() {
        _state.update { it.copy(
            chatPrefs = ChatPrefs(
                showToolCalls = chatPrefsStore.getBoolean("show_tool_calls", true),
                deviceActions = chatPrefsStore.getBoolean("device_actions", true),
                showThinking = chatPrefsStore.getBoolean("show_thinking", true),
                foldFinishedTurns = chatPrefsStore.getBoolean("fold_turns", true),
                linkPreviews = chatPrefsStore.getBoolean("link_previews", true),
                memoryUpdates = chatPrefsStore.getBoolean("memory_updates", true),
            ),
            chatOverrides = loadChatOverrides(),
        ) }
    }

    /** vc80: hm_chat "chat_overrides" = JSON {durableLongId: {storeKey: bool}} (per-chat layer).
     *  vc83: codec lives in util/ChatOverridesCodec.kt (JVM-tested). */
    private fun loadChatOverrides(): Map<String, Map<String, Boolean>> =
        com.gravol.hermesclone.util.ChatOverridesCodec.decode(chatPrefsStore.getString("chat_overrides", null))

    private fun saveChatOverrides(map: Map<String, Map<String, Boolean>>) {
        // vc83 RETENTION FIX: the old code silently evicted everything but the newest
        // 100 entries, so a user's per-chat choices older than 100 chats vanished with
        // no notice. Overrides are tiny JSON booleans — keep ALL of them, always.
        // (No existing preference entry is ever dropped here.)
        chatPrefsStore.edit().putString(
            "chat_overrides",
            com.gravol.hermesclone.util.ChatOverridesCodec.encode(map),
        ).apply()
    }

    /** Effective prefs for one chat: global defaults + that chat's override, if any.
     *  Keyed on the DURABLE LONG session id (vc80 pitfall: resume shortIds change). */
    fun chatPrefsFor(longId: String?): ChatPrefs {
        val st = _state.value
        return st.chatPrefs.withOverrides(st.chatOverrides[longId ?: return st.chatPrefs] ?: emptyMap())
    }

    fun setChatPref(key: String, value: Boolean, sessionId: String? = null) {
        val k = when (key) {
            "tool_calls" -> "show_tool_calls"; "device_actions" -> "device_actions"
            "thinking" -> "show_thinking"; "fold_turns" -> "fold_turns"
            "memory_updates" -> "memory_updates"
            else -> "link_previews"
        }
        if (sessionId != null) {
            // vc80 per-chat: "Show in this chat" writes THIS chat, not the global default
            val cur = _state.value.chatOverrides[sessionId].orEmpty()
            val next = _state.value.chatOverrides + (sessionId to (cur + (k to value)))
            saveChatOverrides(next)
            _state.update { it.copy(chatOverrides = next) }
            return
        }
        chatPrefsStore.edit().putBoolean(k, value).apply()
        _state.update { st ->
            val p = st.chatPrefs.copy(
                showToolCalls = if (key == "tool_calls") value else st.chatPrefs.showToolCalls,
                deviceActions = if (key == "device_actions") value else st.chatPrefs.deviceActions,
                showThinking = if (key == "thinking") value else st.chatPrefs.showThinking,
                foldFinishedTurns = if (key == "fold_turns") value else st.chatPrefs.foldFinishedTurns,
                linkPreviews = if (key == "link_previews") value else st.chatPrefs.linkPreviews,
                memoryUpdates = if (key == "memory_updates") value else st.chatPrefs.memoryUpdates,
            )
            st.copy(chatPrefs = p)
        }
    }

    // ---- vc70: ClonePrefs load + generic persisted setter ----
    private fun loadClonePrefs() {
        val p = localPrefs
        _state.update { it.copy(clonePrefs = ClonePrefs(
            appearance = p.getInt("cp_appearance", 0),
            accent = p.getInt("cp_accent", 0),
            lightBg = p.getInt("cp_light_bg", 0),
            darkBg = p.getInt("cp_dark_bg", 0),
            textSize = p.getFloat("cp_text_size", 0.5f),
            uiScale = p.getFloat("cp_ui_scale", 1.0f),
            typeface = p.getInt("cp_typeface", 0),
            darkColors = p.getString("cp_dark_colors", "") ?: "",
            lightColors = p.getString("cp_light_colors", "") ?: "",
            crtOverlay = p.getInt("cp_crt_overlay", 0) == 1,
            chatStyle = p.getInt("cp_chat_style", 1),
            dismissKb = p.getBoolean("cp_dismiss_kb", false),
            workspaceLoc = p.getBoolean("cp_workspace_loc", true),
            streamReplies = p.getBoolean("cp_stream_replies", true),
            openInHermes = p.getBoolean("cp_open_in_hermes", false),
            activityEmoji = p.getBoolean("cp_activity_emoji", true),
            notifAgentReplies = p.getBoolean("cp_notif_agent", true),
            notifApprovals = p.getBoolean("cp_notif_approvals", true),
            notifAutomations = p.getBoolean("cp_notif_automations", true),
            notifGatewayStatus = p.getBoolean("cp_notif_gateway", true),
            requireLock = p.getBoolean("cp_require_lock", false),
            shapeBubbleRadius = p.getInt("cp_shape_bubble_radius", 20),
            shapeSpacing = p.getInt("cp_shape_spacing", 16),
            shapeComposerRoomy = p.getBoolean("cp_shape_composer_roomy", false),
            shapeComposerChip = p.getBoolean("cp_shape_composer_chip", false),
            shapeStamps = p.getBoolean("cp_shape_stamps", true),
            shapeHeaderSub = p.getBoolean("cp_shape_header_sub", false),
            shapeStripPill = p.getBoolean("cp_shape_strip_pill", true),
            shapeThoughtRow = p.getBoolean("cp_shape_thought_row_v2", true),
            shapeActionRow = p.getBoolean("cp_shape_action_row", true),
        )) }
    }

    fun setClonePref(key: String, value: Any) {
        localPrefs.edit().apply {
            when (value) {
                is Int -> putInt("cp_$key", value)
                is Boolean -> putBoolean("cp_$key", value)
                is Float -> putFloat("cp_$key", value)
                is String -> putString("cp_$key", value)
            }
        }.apply()
        _state.update { st ->
            val c = st.clonePrefs
            st.copy(clonePrefs = when (key) {
                "appearance" -> c.copy(appearance = value as Int)
                "accent" -> c.copy(accent = value as Int)
                "light_bg" -> c.copy(lightBg = value as Int)
                "dark_bg" -> c.copy(darkBg = value as Int)
                "text_size" -> c.copy(textSize = value as Float)
                "ui_scale" -> c.copy(uiScale = value as Float)
                "typeface" -> c.copy(typeface = value as Int)
                "dark_colors" -> c.copy(darkColors = value as String)
                "light_colors" -> c.copy(lightColors = value as String)
                "chat_style" -> c.copy(chatStyle = value as Int)
                "dismiss_kb" -> c.copy(dismissKb = value as Boolean)
                "workspace_loc" -> c.copy(workspaceLoc = value as Boolean)
                "stream_replies" -> c.copy(streamReplies = value as Boolean)
                "open_in_hermes" -> c.copy(openInHermes = value as Boolean)
                "activity_emoji" -> c.copy(activityEmoji = value as Boolean)
                "notif_agent" -> c.copy(notifAgentReplies = value as Boolean)
                "notif_approvals" -> c.copy(notifApprovals = value as Boolean)
                "notif_automations" -> c.copy(notifAutomations = value as Boolean)
                "notif_gateway" -> c.copy(notifGatewayStatus = value as Boolean)
                "require_lock" -> c.copy(requireLock = value as Boolean)
                "shape_bubble_radius" -> c.copy(shapeBubbleRadius = value as Int)
                "shape_spacing" -> c.copy(shapeSpacing = value as Int)
                "shape_composer_roomy" -> c.copy(shapeComposerRoomy = value as Boolean)
                "shape_composer_chip" -> c.copy(shapeComposerChip = value as Boolean)
                "shape_stamps" -> c.copy(shapeStamps = value as Boolean)
                "shape_header_sub" -> c.copy(shapeHeaderSub = value as Boolean)
                "shape_strip_pill" -> c.copy(shapeStripPill = value as Boolean)
                "shape_thought_row_v2" -> c.copy(shapeThoughtRow = value as Boolean)
                "shape_action_row" -> c.copy(shapeActionRow = value as Boolean)
                else -> c
            })
        }
    }

    /** Device-local appearance only; never changes gateway/profile configuration. */
    fun setAppearanceColor(dark: Boolean, role: String, hex: String?) {
        require(role in com.gravol.hermesclone.model.appearanceRoles)
        val c = _state.value.clonePrefs
        val values = com.gravol.hermesclone.model.themeOverrides(if (dark) c.darkColors else c.lightColors).toMutableMap()
        if (hex == null) values.remove(role) else {
            val color = requireNotNull(com.gravol.hermesclone.model.parseThemeColor(hex))
            values[role] = com.gravol.hermesclone.model.themeHex(color)
        }
        setClonePref(if (dark) "dark_colors" else "light_colors",
            com.gravol.hermesclone.model.encodeThemeOverrides(values))
    }

    /** vc102 preset: geometry read off the official app's chat (screenshots of
     *  2026-12-05). One button marches the clone to the official look; the individual
     *  Shapes & layout knobs stay free to deviate afterwards. */
    fun marchToNous() {
        setClonePref("shape_bubble_radius", 20)
        setClonePref("shape_spacing", 16)
        setClonePref("shape_composer_roomy", false)
        setClonePref("shape_composer_chip", false)
        setClonePref("shape_stamps", true)
        setClonePref("shape_header_sub", false)
        setClonePref("shape_strip_pill", true)
        setClonePref("shape_thought_row_v2", true)
        setClonePref("shape_action_row", true)
        setClonePref("chat_style", 1) // official renders assistant body in a chat card
        setClonePref("typeface", 3) // Mono — official body text is monospace
    }

    /** vc103: restore the clean official (Nous) default layout. */
    fun resetShapes() {
        setClonePref("shape_bubble_radius", 20)
        setClonePref("shape_spacing", 16)
        setClonePref("shape_composer_roomy", false)
        setClonePref("shape_composer_chip", false)
        setClonePref("shape_stamps", true)
        setClonePref("shape_header_sub", false)
        setClonePref("shape_strip_pill", true)
        setClonePref("shape_thought_row_v2", true)
        setClonePref("shape_action_row", true)
        setClonePref("chat_style", 1)
    }

    fun resetAppearance(officialDark: Boolean = false) {
        localPrefs.edit().putInt("cp_appearance", if (officialDark) 2 else 0)
            .putInt("cp_accent", 0).putInt("cp_light_bg", 0).putInt("cp_dark_bg", 0)
            .putInt("cp_typeface", 0).putFloat("cp_text_size", 0.5f).putFloat("cp_ui_scale", 1.0f)
            .putString("cp_dark_colors", "").putString("cp_light_colors", "")
            .putInt("cp_crt_overlay", 0).apply()
        _state.update { it.copy(clonePrefs = it.clonePrefs.copy(
            appearance = if (officialDark) 2 else 0, accent = 0, lightBg = 0, darkBg = 0,
            typeface = 0, textSize = 0.5f, uiScale = 1.0f, darkColors = "", lightColors = "", crtOverlay = false)) }
    }

    // ---- vc76: Saved Themes (device-local, versioned, appearance dimensions only) ----
    private fun loadSavedThemes() {
        _state.update { it.copy(savedThemes = com.gravol.hermesclone.model.decodeSavedThemes(
            localPrefs.getString(com.gravol.hermesclone.model.SAVED_THEMES_PREF_KEY, null))) }
    }

    private fun persistSavedThemes() {
        localPrefs.edit().putString(com.gravol.hermesclone.model.SAVED_THEMES_PREF_KEY,
            com.gravol.hermesclone.model.encodeSavedThemes(_state.value.savedThemes)).apply()
    }

    /** Snapshot the CURRENT appearance setup under `name`. Returns the user-facing
     *  error when the name is empty or duplicates an existing (or built-in) theme. */
    fun saveTheme(name: String): String? {
        val themes = _state.value.savedThemes
        com.gravol.hermesclone.model.validateThemeName(name, com.gravol.hermesclone.model.visibleThemes(themes))?.let { return it }
        val cp = _state.value.clonePrefs
        val theme = com.gravol.hermesclone.model.SavedTheme(
            id = com.gravol.hermesclone.model.newThemeId(),
            name = com.gravol.hermesclone.model.normalizeThemeName(name)!!,
            snapshot = com.gravol.hermesclone.model.themeSnapshot(cp.appearance, cp.accent, cp.lightBg,
                cp.darkBg, cp.textSize, cp.typeface, cp.darkColors, cp.lightColors, cp.crtOverlay))
        _state.update { it.copy(savedThemes = it.savedThemes + theme) }
        persistSavedThemes()
        return null
    }

    /** One atomic prefs write + state replace. Touches ONLY the 8 appearance keys. */
    fun applyTheme(id: String) {
        val theme = com.gravol.hermesclone.model.visibleThemes(_state.value.savedThemes)
            .firstOrNull { it.id == id } ?: return
        localPrefs.edit().apply {
            theme.snapshot.prefValues().forEach { (k, v) ->
                when (v) { is Int -> putInt(k, v); is Float -> putFloat(k, v); is String -> putString(k, v) }
            }
        }.apply()
        val s = theme.snapshot
        _state.update { it.copy(clonePrefs = it.clonePrefs.copy(
            appearance = s.appearance, accent = s.accent, lightBg = s.lightBg, darkBg = s.darkBg,
            textSize = s.textSize, typeface = s.typeface, darkColors = s.darkColors, lightColors = s.lightColors,
            crtOverlay = s.crt)) }
    }

    fun renameTheme(id: String, name: String): String? {
        val themes = _state.value.savedThemes
        val target = themes.firstOrNull { it.id == id } ?: return "Theme not found"
        com.gravol.hermesclone.model.validateThemeName(name, com.gravol.hermesclone.model.visibleThemes(themes), id)?.let { return it }
        _state.update { it.copy(savedThemes = it.savedThemes.map {
            if (it.id == id) it.copy(name = com.gravol.hermesclone.model.normalizeThemeName(name)!!) else it }) }
        persistSavedThemes()
        return null
    }

    /** Explicit-confirm path in the UI calls this only for user themes; built-ins are refused. */
    fun deleteTheme(id: String) {
        if (com.gravol.hermesclone.model.isBuiltInThemeId(id)) return
        _state.update { it.copy(savedThemes = it.savedThemes.filterNot { it.id == id }) }
        persistSavedThemes()
    }

    // ---- vc77: ntfy delivery config (transport policy — READ BEFORE EDITING) ----
    // This clone lineage NEVER had Nous/FCM native push (no Firebase deps/services/
    // registration ever existed here — audit: work/notification-ntfy-plan.md §1). The
    // intentional transport policy is ntfy-ONLY background delivery: user-configured
    // server + topics, fail closed, no compiled defaults, no public-topic fallback.
    // The official app and HermexV3 are separate apps; their push rails are untouched.
    private fun loadNtfy() {
        val p = localPrefs
        _state.update { it.copy(
            ntfyEnabled = p.getBoolean(com.gravol.hermesclone.model.NtfyConfig.PREF_ENABLED, false),
            ntfyServer = p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_SERVER, "") ?: "",
            ntfyTopics = p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOPICS, "") ?: "",
            ntfyTokenSet = !(p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOKEN, "") ?: "").isEmpty(),
            ntfyStatus = p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_STATUS, "") ?: "",
            ntfyLastError = p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_LAST_ERROR, null),
            ntfyLinkGw = p.getString(com.gravol.hermesclone.ntfy.NtfyNotifications.PREF_LINK_GW, "") ?: "",
            ntfyLinkProfile = p.getString(com.gravol.hermesclone.ntfy.NtfyNotifications.PREF_LINK_PROFILE, "") ?: "",
        ) }
    }

    /** Refresh just the status/error rows (service writes prefs; UI re-reads on resume). */
    fun refreshNtfyStatus() {
        val p = localPrefs
        _state.update { it.copy(
            ntfyStatus = p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_STATUS, "") ?: "",
            ntfyLastError = p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_LAST_ERROR, null),
        ) }
    }

    private fun ntfyServiceIntent(action: String) =
        android.content.Intent(getApplication(), com.gravol.hermesclone.ntfy.NtfySubscriptionService::class.java)
            .setAction(action)

    private fun startOrReloadNtfy() {
        val ctx = getApplication<Application>()
        val p = localPrefs
        val enabled = p.getBoolean(com.gravol.hermesclone.model.NtfyConfig.PREF_ENABLED, false)
        val complete = com.gravol.hermesclone.model.NtfyConfig.isComplete(
            p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_SERVER, "") ?: "",
            p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOPICS, "") ?: "") &&
            com.gravol.hermesclone.ntfy.NtfyNotifications.hasNotifPermission(ctx)
        if (enabled && complete) {
            // FGS contract: the service calls startForeground() right after its own
            // re-validation (which is the same check — this is belt + suspenders).
            runCatching { androidx.core.content.ContextCompat.startForegroundService(
                ctx, ntfyServiceIntent(com.gravol.hermesclone.ntfy.NtfySubscriptionService.ACTION_RELOAD)) }
                .onFailure { _state.update { it.copy(ntfyStatus = "could not start") } }
        } else {
            // Fail closed: never start the FGS on an incomplete/disabled config; a plain
            // startService only tells a running instance to stop (app is foreground here).
            // ACTION_RELOAD (NOT ACTION_STOP): this is an INTERNAL transport stop — a
            // temporarily invalid config must never persist ntfy_enabled=false; only the
            // user's Stop button / toggle-off may disable the preference.
            runCatching { ctx.startService(ntfyServiceIntent(
                com.gravol.hermesclone.ntfy.NtfySubscriptionService.ACTION_RELOAD)) }
        }
    }

    /** Toggle. Enabling requires POST_NOTIFICATIONS (UI requests it first) AND a
     *  complete config; the service itself re-validates and fails closed either way. */
    fun setNtfyEnabled(enabled: Boolean) {
        localPrefs.edit().putBoolean(com.gravol.hermesclone.model.NtfyConfig.PREF_ENABLED, enabled).apply()
        _state.update { it.copy(ntfyEnabled = enabled) }
        startOrReloadNtfy()
    }

    fun setNtfyServer(raw: String) {
        val v = raw.trim()
        localPrefs.edit().putString(com.gravol.hermesclone.model.NtfyConfig.PREF_SERVER, v).apply()
        _state.update { it.copy(ntfyServer = v) }
        startOrReloadNtfy()
    }

    fun setNtfyTopics(raw: String) {
        val v = raw.trim()
        localPrefs.edit().putString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOPICS, v).apply()
        _state.update { it.copy(ntfyTopics = v) }
        startOrReloadNtfy()
    }

    /** Write-only token field: pass "" to CLEAR. The stored value is never returned. */
    fun setNtfyToken(token: String) {
        val v = token.trim()
        localPrefs.edit().putString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOKEN, v).apply()
        _state.update { it.copy(ntfyTokenSet = v.isNotEmpty()) }
        startOrReloadNtfy()
    }

    /**
     * Test Connection = authenticated, NON-publishing GET read of the first topic
     * (`/json?poll=1`) against the SAME server + SAME bearer token the subscription
     * uses. Semantics (shown to the user): proves the server is reachable and the
     * token can READ the topic — it is NOT proof a phone push would land (no WS
     * subscription is opened and nothing is published).
     */
    suspend fun testNtfyConnection(): Pair<Boolean, String> {
        val st = _state.value
        val serverErr = com.gravol.hermesclone.model.NtfyConfig.validateServerUrl(st.ntfyServer)
        if (serverErr != null) return false to serverErr
        val (entries, errors) = com.gravol.hermesclone.model.NtfyConfig.parseTopics(st.ntfyTopics)
        if (entries.isEmpty()) return false to "Set at least one topic first."
        if (errors.isNotEmpty()) return false to errors.first()
        val token = localPrefs.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOKEN, "") ?: ""
        val url = com.gravol.hermesclone.model.NtfyConfig.pollUrl(st.ntfyServer, entries.first())
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // Bounded client: hard callTimeout, redirects NEVER followed (an https->http
            // 3xx could otherwise carry the bearer token off the configured origin and
            // bypass the private-only cleartext gate), bounded body consumption.
            val (ok, detail) = com.gravol.hermesclone.ntfy.NtfyProbe.readProbe(
                com.gravol.hermesclone.ntfy.NtfyProbe.probeClient, url, token)
            if (!ok) false to detail
            else true to "$detail This does NOT prove a push would reach the phone."
        }
    }

    /** Called on app open: restart the rail if it was left enabled + valid (no boot
     *  receiver — the service only ever starts while the app is running in the foreground). */
    fun ensureNtfyService() {
        val p = localPrefs
        if (!p.getBoolean(com.gravol.hermesclone.model.NtfyConfig.PREF_ENABLED, false)) return
        if (!com.gravol.hermesclone.model.NtfyConfig.isComplete(
                p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_SERVER, "") ?: "",
                p.getString(com.gravol.hermesclone.model.NtfyConfig.PREF_TOPICS, "") ?: "")) return
        if (!com.gravol.hermesclone.ntfy.NtfyNotifications.hasNotifPermission(getApplication())) return
        androidx.core.content.ContextCompat.startForegroundService(
            getApplication(),
            ntfyServiceIntent(com.gravol.hermesclone.ntfy.NtfySubscriptionService.ACTION_START))
    }


    fun openChatSettings(open: Boolean) {
        _state.update { it.copy(chat = it.chat.copy(settingsSheet = open)) }
        if (open) {
            fetchContextBreakdown()
            fetchCompressions()
        }
    }
    fun openChatRename(open: Boolean) = _state.update { it.copy(chat = it.chat.copy(renameTarget = open)) }

    /** session.context_breakdown — VERIFIED live 2026-11-26 against the real gateway:
     *  {session_id:<long REST id works>, profile} ->
     *  {categories:[{color,id,label,tokens}], estimated_total, context_max,
     *   context_percent, context_used, context_source, context_estimated, model, prompt_cache} */
    private fun fetchContextBreakdown() {
        val chat = _state.value.chat
        val w = ws ?: return
        // session.context_breakdown is a session-scoped RPC: the gateway resolves it against the
        // IN-MEMORY runtime registry (_sessions keyed by the resume short id), NOT the stored long id.
        // Sending chat.longId returns 4001 "session not found" (gateway log: "session-scoped RPC
        // rejected ... not in memory"). Use the runtime short id like prompt.submit/steer/interrupt.
        val sid = chat.shortId?.takeIf { it.isNotBlank() } ?: return
        _state.update { it.copy(chat = it.chat.copy(contextLoading = true)) }
        viewModelScope.launch {
            runCatching {
                w.rpc("session.context_breakdown", buildJsonObject {
                    put("session_id", sid)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                }) as? JsonObject
            }.onSuccess { res ->
                if (res == null) return@onSuccess
                val cats = (res["categories"] as? JsonArray)?.mapNotNull { el ->
                    if (el !is JsonObject) return@mapNotNull null
                    com.gravol.hermesclone.model.ContextCategory(
                        id = (el["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null,
                        label = (el["label"] as? JsonPrimitive)?.contentOrNull ?: "",
                        tokens = (el["tokens"] as? JsonPrimitive)?.intOrNull ?: 0,
                        color = (el["color"] as? JsonPrimitive)?.contentOrNull ?: "",
                    )
                } ?: emptyList()
                _state.update { st ->
                    st.copy(chat = st.chat.copy(
                        contextLoading = false,
                        context = com.gravol.hermesclone.model.ContextUsage(
                            categories = cats,
                            used = (res["context_used"] as? JsonPrimitive)?.intOrNull ?: 0,
                            max = (res["context_max"] as? JsonPrimitive)?.intOrNull ?: 0,
                            percent = (res["context_percent"] as? JsonPrimitive)?.intOrNull ?: 0,
                        ),
                    ))
                }
            }.onFailure {
                _state.update { st -> st.copy(chat = st.chat.copy(contextLoading = false)) }
            }
        }
    }

    /** vc136: compaction count + usage counters via `session.stats` — the canonical
     *  (hermes-gateway-v1) successor of `session.usage`, which is -32601 on the app's
     *  transport since the 2026-12-10 gateway update (the TUI-only method never entered the
     *  canonical catalog; gateway/session_usage.py::stats serves the same dict on demand).
     *  The contract is extra=forbid: session_id ONLY — a profile key now 4001s.
     *  `compression_count` carries across compaction rotations (carried_compression_count);
     *  absent = route has no compressor -> stay null so the sheet shows "—". */
    private fun fetchCompressions() {
        val chat = _state.value.chat
        val w = ws ?: return
        val sid = chat.shortId?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            val res = runCatching {
                w.rpc("session.stats", buildJsonObject {
                    put("session_id", sid)
                }) as? JsonObject
            }.getOrNull() ?: return@launch
            val count = (res["compression_count"] as? JsonPrimitive)?.intOrNull
            _state.update { st -> st.copy(chat = st.chat.copy(
                compressions = count,
                usageCalls = (res["api_calls"] as? JsonPrimitive)?.intOrNull,
                usageInput = (res["input_tokens"] as? JsonPrimitive)?.intOrNull,
                usageOutput = (res["output_tokens"] as? JsonPrimitive)?.intOrNull,
            )) }
        }
    }

    /**
     * vc101: watched-chat guard for ntfy turn cards — client-side, no server verb.
     *
     * REPLACES the vc93/vc94 `session.presence` heartbeat: that verb was never
     * registered on the gateway (the real RPC is `client.activity`; every ping
     * answered -32601 into runCatching), and turnwatch's presence.db had no writer.
     * The guard now lives entirely in-app: [WatchedChat] holds the on-screen session
     * id + the foreground flag, and NtfyNotifications.post() posts the card SILENTLY
     * when it matches (same notification id, Reply action kept — never a skip).
     * Design: docs/ntfy-delivery.md (Quiet-while-watching); old plan + reversal:
     * docs/PRESENCE_WATCHING_SYSTEM.md.
     */
    private fun bindWatchedChatLifecycle() {
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onResume(owner: androidx.lifecycle.LifecycleOwner) {
                    WatchedChat.appForeground = true
                }
                override fun onPause(owner: androidx.lifecycle.LifecycleOwner) {
                    WatchedChat.appForeground = false
                    // No close frame needed: the guard is read live at post time.
                }
            })
    }

    init {
        // vc101: watched-chat guard (quiet ntfy cards for the on-screen chat) — docs/ntfy-delivery.md
        bindWatchedChatLifecycle()
        // vc91: restore "read replies" pref
        runCatching {
            val sp = appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
            if (sp.getBoolean("tts_replies", false)) _state.update { it.copy(ttsReplies = true) }
        }
        // vc71: crash capture — full stacktraces survive force-close so a crash the
        // user can't reproduce is still exportable from the Debug screen.
        runCatching {
            val crashDir = File(app.filesDir, "crash").apply { mkdirs() }
            val prev = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                runCatching {
                    // vc137: append the heap ring so the next OOM shows WHAT filled the
                    // heap, not just where the last allocation died.
                    File(crashDir, "crash-${System.currentTimeMillis()}.txt")
                        .writeText("thread=${t.name}\n${e.stackTraceToString()}" +
                            "\n\n===== HEAP TRACE (vc137) =====\n${HeapTrace.dumpText()}")
                }
                prev?.uncaughtException(t, e)
            }
        }
        // vc137: heap ring sampler — 30s cadence; crash file + Debug export dump it.
        viewModelScope.launch {
            while (true) {
                val st = _state.value
                HeapTrace.sample("phase=${st.phase} msgs=${st.chat.messages.size} " +
                    "stream=${st.chat.streaming != null} working=${st.working.size}")
                kotlinx.coroutines.delay(30_000)
            }
        }
        _state.update { it.copy(gateways = loadGateways()) }
        loadPins()
        loadFilters()
        loadChatPrefs()
        loadClonePrefs()
        loadSavedThemes()
        loadNtfy()
        // vc77: re-arm the ntfy rail after process death (only when enabled + complete +
        // permission; NO boot receiver, so this only runs while the app is opened).
        ensureNtfyService()
        // Auto-reconnect to the last-used gateway after process death (system kill or
        // force-stop). Explicit disconnect() clears the marker so we don't fight the user.
        val activeId = localPrefs.getString("active_gw", null)
        _state.value.gateways.firstOrNull { it.id == activeId }?.let { connect(it) }
    }

    private fun loadFilters() {
        runCatching {
            // one-time migration: pre-parity installs saved routine/kanban as included;
            // official defaults hide them (verified on official app 2026-11-24)
            if (localPrefs.getInt("filters_v", 0) < 1) {
                localPrefs.edit().putInt("filters_v", 1).apply()
                _state.update { it.copy(includeRoutine = false, includeKanban = false) }
                saveFilters()
            }
            val o = json.parseToJsonElement(localPrefs.getString("filters", "") ?: "{}")
                .let { it as? kotlinx.serialization.json.JsonObject ?: return@runCatching }
            fun i(k: String, d: Int) = (o[k] as? JsonPrimitive)?.intOrNull ?: d
            _state.update {
                it.copy(
                    filterView = i("view", it.filterView),
                    filterSort = i("sort", it.filterSort),
                    filterRecentDays = i("recent", it.filterRecentDays),
                    filterShow = i("show", it.filterShow),
                    filterAgent = (o["agent"] as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotEmpty() },
                    filterProject = (o["project"] as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotEmpty() },
                    includeRoutine = (o["routine"] as? JsonPrimitive)?.booleanOrNull ?: it.includeRoutine,
                    includeKanban = (o["kanban"] as? JsonPrimitive)?.booleanOrNull ?: it.includeKanban,
                    includeGroupChats = (o["groupchats"] as? JsonPrimitive)?.booleanOrNull ?: it.includeGroupChats,
                    includeHiddenAgents = (o["hiddenagents"] as? JsonPrimitive)?.booleanOrNull ?: it.includeHiddenAgents,
                )
            }
        }
    }

    private fun saveFilters() {
        val st = _state.value
        localPrefs.edit().putString("filters", buildJsonObject {
            put("view", st.filterView); put("sort", st.filterSort)
            put("recent", st.filterRecentDays); put("show", st.filterShow)
            put("agent", st.filterAgent ?: ""); put("project", st.filterProject ?: "")
            put("routine", st.includeRoutine); put("kanban", st.includeKanban)
            put("groupchats", st.includeGroupChats); put("hiddenagents", st.includeHiddenAgents)
        }.toString()).apply()
    }

    fun openFilterSheet(name: String) = _state.update { it.copy(filterSheet = name) }
    fun closeFilterSheet() = _state.update { it.copy(filterSheet = null) }
    fun setFilterView(v: Int) { _state.update { it.copy(filterView = v, filterSheet = null) }; saveFilters() }
    fun setFilterSort(v: Int) { _state.update { it.copy(filterSort = v, filterSheet = null) }; saveFilters() }
    fun setFilterRecent(v: Int) {
        _state.update { it.copy(filterRecentDays = v, filterSheet = null) }; saveFilters(); orderGroupsByRecency()
    }
    fun setFilterShow(v: Int) { _state.update { it.copy(filterShow = v, filterSheet = null) }; saveFilters() }
    fun setFilterAgent(a: String?) { _state.update { it.copy(filterAgent = a, filterSheet = null) }; saveFilters() }
    fun setFilterProject(p: String?) { _state.update { it.copy(filterProject = p, filterSheet = null) }; saveFilters() }
    fun toggleIncludeRoutine() { _state.update { it.copy(includeRoutine = !it.includeRoutine) }; saveFilters(); reloadListsForExclusionChange() }
    fun toggleIncludeKanban() { _state.update { it.copy(includeKanban = !it.includeKanban) }; saveFilters(); reloadListsForExclusionChange() }

    /** the server-side exclusion set changed — re-fetch all profiles' loaded pages */
    private fun reloadListsForExclusionChange() {
        viewModelScope.launch { _state.value.groups.keys.toList().forEach { reloadLoaded(it) } }
    }
    // display-only: no server flag observed for either yet (stays inert like the official rows
    // we cannot back, but the switch state persists like the official's)
    fun toggleIncludeGroupChats() { _state.update { it.copy(includeGroupChats = !it.includeGroupChats) }; saveFilters() }
    fun toggleIncludeHiddenAgents() { _state.update { it.copy(includeHiddenAgents = !it.includeHiddenAgents) }; saveFilters() }

    // ---------------------------------------------------------------- gateways

    fun saveGateway(url: String, username: String, password: String): SavedGateway {
        val gw = SavedGateway(
            id = UUID.randomUUID().toString().take(8),
            baseUrl = GatewayClient.normalizeBase(url),
            username = username,
            password = password,
        )
        _state.update { s ->
            val list = s.gateways.filterNot { it.baseUrl == gw.baseUrl } + gw
            persistGateways(list)
            s.copy(gateways = list)
        }
        return gw
    }

    fun deleteGateway(id: String) {
        _state.update { s ->
            val list = s.gateways.filterNot { it.id == id }
            persistGateways(list)
            s.copy(gateways = list)
        }
    }

    private fun loadGateways(): List<SavedGateway> {
        val raw = prefs.getString("gateways", null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(SavedGateway.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private fun persistGateways(list: List<SavedGateway>) {
        prefs.edit()
            .putString("gateways",
                json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SavedGateway.serializer()), list))
            .apply()
    }

    // ---------------------------------------------------------------- connect

    fun connect(gw: SavedGateway) {
        manualDisconnect = false
        localPrefs.edit().putString("active_gw", gw.id).apply()
        teardownWs()
        val c = GatewayClient(gw.baseUrl)
        client = c
        com.gravol.hermesclone.util.InlineMedia.gateway = c // vc152: inline `MEDIA:` images in chat
        _state.update {
            it.copy(
                activeGateway = gw,
                phase = ConnPhase.CONNECTING,
                statusText = "Signing in…",
                error = null,
                profiles = emptyList(),
                groups = emptyMap(),
                working = emptySet(),
                selectedProfile = null,
                avatars = emptyMap(),
            )
        }
        viewModelScope.launch {
            // vc161: connect-phase timing (Jeff: "takes 15-20s to connect"). Each phase
            // logs its elapsed ms so a cold start on-device pinpoints the slow step
            // instead of guessing. Removed or kept quiet once root cause is fixed.
            val t0 = System.currentTimeMillis()
            trace("connect: begin url=${gw.baseUrl}")
            // 1) basic-auth login → hermes_session_rt cookie
            c.login(gw.username, gw.password)
                .onFailure {
                    trace("connect: login FAILED after ${System.currentTimeMillis() - t0}ms")
                    _state.update {
                        it.copy(
                            phase = ConnPhase.DISCONNECTED,
                            statusText = "",
                            error = "Hermes did not accept that username and password.",
                        )
                    }
                    return@launch
                }
            trace("connect: login ${System.currentTimeMillis() - t0}ms")
            _state.update { it.copy(statusText = "Loading profiles…") }
            // 2) profiles (REST, CONTRACT.md)
            val profiles = c.profiles().getOrElse { emptyList() }
            _state.update { st ->
                st.copy(
                    profiles = profiles,
                    groups = profiles.associate { p ->
                        p.name to (st.groups[p.name] ?: ProfileGroup(p.name, expanded = p.isDefault))
                    },
                )
            }
            // Include-sheet subtitles: official shows server-wide per-source totals
            // (verified: "738 sessions"/"28 sessions" = sum over profiles)
            viewModelScope.launch {
                val cron = profiles.sumOf { c.sourceTotal("cron", it.name) }
                val kan = profiles.sumOf { c.sourceTotal("kanban", it.name) }
                _state.update { it.copy(sourceCounts = mapOf("cron" to cron, "kanban" to kan)) }
            }
            // 3) WS ticket + ticket WebSocket
            trace("connect: profiles ${System.currentTimeMillis() - t0}ms")
            _state.update { it.copy(statusText = "Opening live connection…") }
            val ticketRes = c.wsTicket()
            if (ticketRes.isFailure) {
                val cause = ticketRes.exceptionOrNull()?.message ?: "?"
                _state.update {
                    it.copy(phase = ConnPhase.DISCONNECTED, statusText = "",
                        error = "Could not get a WebSocket ticket from the gateway. ($cause)")
                }
                return@launch
            }
            val (ticket, sig) = ticketRes.getOrThrow()
            trace("connect: wsTicket ${System.currentTimeMillis() - t0}ms")
            openWs(c, gw, ticket, sig)
            // 4) sessions for every profile (first page)
            _state.update { it.copy(statusText = "Loading sessions…") }
            for (p in profiles) {
                val lp = System.currentTimeMillis()
                loadPage(p.name, offset = 0, replace = true)
                trace("connect: loadPage ${p.name} ${System.currentTimeMillis() - lp}ms")
            }
            trace("connect: LIVE ${System.currentTimeMillis() - t0}ms")
            _state.update { it.copy(statusText = "", phase = ConnPhase.LIVE) }
            startPingLoop()
            // vc78: a notification tap queued a session link while we were connecting —
            // open it now that the associated gateway is actually LIVE.
            pendingSessionLink?.let { (sid, prof, ttl) ->
                pendingSessionLink = null
                openChatById(sid, prof, ttl)
            }
        }
    }

    // ---- vc78: notification session links + association (see docs/ntfy-delivery.md) ----
    // The ntfy click URI carries ONLY a session id. Gateway + profile identity comes
    // from the user's explicit association in Settings ▸ Notifications ▸ Session links.
    // Fail closed: no association (or an association naming a deleted gateway) → the
    // tap opens the app with an honest toast and opens NO session. Never guessed from
    // the first saved gateway, the active gateway, or message text.
    private data class PendingLink(val sessionId: String, val profile: String, val title: String?)
    private var pendingSessionLink: PendingLink? = null

    /** Called from MainActivity (cold start onCreate + warm onNewIntent). */
    fun handleSessionLink(sessionId: String?, titleHint: String?) {
        val sid = sessionId?.takeIf { com.gravol.hermesclone.model.NotificationRouting.isValidSessionId(it) }
            ?: return
        val p = localPrefs
        val gwId = p.getString(com.gravol.hermesclone.ntfy.NtfyNotifications.PREF_LINK_GW, "") ?: ""
        val profile = p.getString(com.gravol.hermesclone.ntfy.NtfyNotifications.PREF_LINK_PROFILE, "") ?: ""
        if (gwId.isEmpty()) {
            _state.update { it.copy(toast = "Session links: choose a gateway in Settings ▸ Notifications ▸ Session links") }
            return
        }
        val gw = _state.value.gateways.firstOrNull { it.id == gwId }
        if (gw == null) {
            _state.update { it.copy(toast = "Session links: the associated gateway is no longer saved — re-select it in Settings") }
            return
        }
        val st = _state.value
        if (st.activeGateway?.id == gwId && st.phase == ConnPhase.LIVE) {
            openChatById(sid, profile, titleHint)
            return
        }
        if (st.phase == ConnPhase.CONNECTING && st.activeGateway?.id == gwId) {
            pendingSessionLink = PendingLink(sid, profile, titleHint) // applied at LIVE
            return
        }
        pendingSessionLink = PendingLink(sid, profile, titleHint)
        connect(gw)
    }

    /**
     * vc80: is [candidate] a session this app actually knows (live short→long map or a
     * loaded roster row)? Used to decide if a clicked web link is a SESSION DEEP LINK —
     * known ids only: the NotificationRouting session-id regex alone would happily match
     * ordinary URL segments ("com", "docs"), so we never route on a regex match alone.
     */
    fun knownSessionLongId(candidate: String): String? {
        if (!com.gravol.hermesclone.model.NotificationRouting.isValidSessionId(candidate)) return null
        liveIdMap[candidate]?.let { return it }
        if (_state.value.groups.values.asSequence().flatMap { it.sessions }
            .any { r -> r.idCandidates.contains(candidate) }
        ) return candidate
        return null
    }

    /** Open a session known only by its durable id (deep link). A missing or
     *  inaccessible session surfaces honestly via chat.error from session.resume. */
    fun openChatById(longId: String, profile: String, titleHint: String?) {
        val row = com.gravol.hermesclone.model.SessionRow(
            id = longId,
            title = titleHint?.takeIf { it.isNotBlank() } ?: "Session",
            updatedAt = null,
            profile = profile,
        )
        openChat(row, profile)
    }

    /** Association setters ("" gateway = unset). Persisted in hm_local. */
    fun setNtfyLinkGateway(id: String) {
        localPrefs.edit().putString(com.gravol.hermesclone.ntfy.NtfyNotifications.PREF_LINK_GW, id).apply()
        _state.update { it.copy(ntfyLinkGw = id) }
    }

    /** Profile association; blank = the gateway's default profile (VERIFIED server-side:
     *  session RPCs treat an empty profile as default — methods_session.py `or None`). */
    fun setNtfyLinkProfile(profile: String) {
        val v = profile.trim()
        localPrefs.edit().putString(com.gravol.hermesclone.ntfy.NtfyNotifications.PREF_LINK_PROFILE, v).apply()
        _state.update { it.copy(ntfyLinkProfile = v) }
    }

    fun disconnect() {
        manualDisconnect = true
        localPrefs.edit().remove("active_gw").apply()
        teardownWs()
        client?.clearCookies()
        _state.update {
            it.copy(phase = ConnPhase.DISCONNECTED, activeGateway = null, statusText = "",
                profiles = emptyList(), groups = emptyMap(), working = emptySet())
        }
    }

    private fun openWs(c: GatewayClient, gw: SavedGateway, ticket: String, sig: String) {
        val wsBase = c.baseUrl.replaceFirst("http", "ws") // http→ws, https→wss
        val url = "$wsBase/api/ws?ticket=${java.net.URLEncoder.encode(ticket, "UTF-8")}"
        // official Lco6;->W: subprotocol "hermes-gateway-ticket." + ticket (sig == ticket)
        val subprotocols = "${WsClient.SUBPROTOCOL_BASE}, ${WsClient.SUBPROTOCOL_TICKET_PREFIX}$sig"
        val w = WsClient(http, url, subprotocols)
        ws = w
        // vc78 review-fix: expose the app-owned socket to the inline-reply service so
        // a shade reply submits HERE instead of stealing the session's event stream
        // with a second socket (prompt.submit re-binds the session's transport).
        com.gravol.hermesclone.ntfy.ReplyTransportHub.register(gw.id, w)
        com.gravol.hermesclone.util.DebugLog.log(
            com.gravol.hermesclone.util.DebugLog.APP, "opening ws ${c.baseUrl}/api/ws")
        w.onEvent = { type, sessionId, payload, seq -> handleEvent(type, sessionId, payload, seq) }
        w.onServerRequest = { id, method, params -> handleServerRequest(w, id, method, params) }
        w.onClosed = { code, reason ->
            com.gravol.hermesclone.ntfy.ReplyTransportHub.unregister(w)
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.APP, "ws closed code=$code reason=$reason")
            if (!manualDisconnect) {
                _state.update { it.copy(phase = ConnPhase.RECONNECTING, statusText = "Reconnecting…") }
                scheduleReconnect(c, gw)
            }
        }
        viewModelScope.launch {
            val tw0 = System.currentTimeMillis()
            w.connect()
            try {
                w.awaitOpen()
                trace("connect: ws open ${System.currentTimeMillis() - tw0}ms")
            } catch (e: Exception) {
                if (!manualDisconnect) {
                    _state.update {
                        it.copy(phase = ConnPhase.RECONNECTING, statusText = "Reconnecting…")
                    }
                    scheduleReconnect(c, gw)
                }
                return@launch
            }
            handshake(w)
            trace("connect: handshake done ${System.currentTimeMillis() - tw0}ms")
        }
    }

    private suspend fun handshake(w: WsClient) {
        // client.capabilities — CONTRACT.md (observed C2S method)
        runCatching { w.rpc("client.capabilities", buildJsonObject { put("server_requests", true) }) }
        // profiles.list (WS) — refresh group list
        runCatching {
            val res = w.rpc("profiles.list", buildJsonObject { })
            val names = parseNameList(res)
            if (names.isNotEmpty()) {
                _state.update { st ->
                    val groups = names.associateWith { n -> st.groups[n] ?: ProfileGroup(n) }
                    st.copy(profiles = names.map { n ->
                        st.profiles.firstOrNull { it.name == n } ?: ProfileInfo(n)
                    }, groups = groups)
                }
            }
        }
        // session.active_list per profile → live/working sessions (CONTRACT.md)
        refreshActiveLists(w)
        // profiles that arrived only via profiles.list still need their first page
        val known = _state.value.groups
        _state.value.profiles.map { it.name }
            .filter { known[it]?.sessions?.isEmpty() != false }
            .forEach { loadPage(it, 0, replace = true) }
        loadAvatars(_state.value.profiles.map { it.name })
        orderGroupsByRecency()
    }

    /**
     * Official order (verified 2026-11-24 vs official app on same gateway):
     * group with a live/working session first, then by most-recent session activity
     * descending. Auto-expand groups whose newest activity is within 24h
     * (official: live group + link-curator(13h) expanded; clerk(1w)/job-logger(23w) collapsed).
     */
    private fun orderGroupsByRecency() {
        _state.update { st ->
            val nowSec = System.currentTimeMillis() / 1000
            val liveProfiles = st.working.mapNotNull { id ->
                st.groups.entries.firstOrNull { (_, g) -> g.sessions.any { id in it.idCandidates } }?.key
            }.toSet()
            val sorted = st.profiles.map { it.name }.sortedWith(
                compareByDescending<String> { it in liveProfiles }
                    .thenByDescending { st.groups[it]?.sessions?.maxOfOrNull { s -> s.updatedAt ?: 0L } ?: 0L }
            )
            st.copy(
                profileOrder = sorted,
                groups = st.groups.mapValues { (name, g) ->
                    val newest = g.sessions.maxOfOrNull { s -> s.updatedAt ?: 0L } ?: 0L
                    if (g.expandedByUser) g
                    else g.copy(expanded = name in liveProfiles || (newest > 0 && nowSec - newest < st.filterRecentDays * 86400L))
                },
            )
        }
    }

    // vc68: while any roster row claims "working", reconcile against session.active_list
    // every 45s. Covers the multi-client trap (message.complete routed to another
    // transport) and any other missed event — the row can no longer stay stuck.
    private var workingReconcileJob: Job? = null
    private fun startWorkingReconciler() {
        if (workingReconcileJob?.isActive == true) return
        workingReconcileJob = viewModelScope.launch {
            while (_state.value.working.isNotEmpty()) {
                val w = ws ?: break
                runCatching { refreshActiveLists(w) }
                delay(45_000)
            }
        }
    }

    private suspend fun refreshActiveLists(w: WsClient) {
        val profiles = _state.value.profiles.map { it.name }
        val working = mutableSetOf<String>()
        val sinceNew = mutableMapOf<String, Long>()
        for (p in profiles) {
            runCatching {
                // VERIFIED live 2026-11-24: {sessions:[{id:<short>, session_key:<long REST id>,
                // status:"idle"|"working", ...}]} - profile param is IGNORED (global list).
                // Only status != "idle" is live; session_key is the short<->long mapping.
                val res = w.rpc("session.active_list", buildJsonObject { if (p.isNotBlank()) put("profile", p) })
                val sessions = (res as? JsonObject)?.get("sessions") as? JsonArray ?: return@runCatching
                for (s in sessions) {
                    val o = s as? JsonObject ?: continue
                    val status = (o["status"] as? JsonPrimitive)?.contentOrNull ?: continue
                    val shortId = (o["id"] as? JsonPrimitive)?.contentOrNull ?: continue
                    val longId = (o["session_key"] as? JsonPrimitive)?.contentOrNull
                    if (!longId.isNullOrBlank()) liveIdMap[shortId] = longId
                    if (!status.equals("idle", ignoreCase = true)) {
                        working.add(shortId)
                        if (!longId.isNullOrBlank()) working.add(longId)
                        val sa = (o["started_at"] as? JsonPrimitive)?.content?.toDoubleOrNull()
                        val ms = if (sa != null && sa > 0) (sa * 1000).toLong() else 0L
                        if (ms > 0) { sinceNew[shortId] = ms; if (!longId.isNullOrBlank()) sinceNew[longId] = ms }
                    }
                }
            }
        }
        _state.update { st ->
            val keep = st.workingSince.filterKeys { it in working }
            val merged = keep + sinceNew + working.filterNot { it in keep || it in sinceNew }
                .associateWith { System.currentTimeMillis() }
            // vc68: the open chat's spinner rides the same truth — if active_list no
            // longer lists this session, its turn ended (event may have gone elsewhere).
            val openLong = st.chat.longId
            val openStill = st.chat.running && (openLong in working ||
                st.chat.shortId in working ||
                working.any { liveIdMap[it] == openLong })
            st.copy(
                working = working,
                workingSince = merged,
                chat = if (st.chat.running && !openStill)
                    st.chat.copy(running = false, spinner = "", workingSinceMs = null)
                else st.chat,
            )
        }
    }

    private fun scheduleReconnect(c: GatewayClient, gw: SavedGateway) {
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            var backoff = 1_000L
            var ticketFails = 0
            while (!manualDisconnect) {
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000L) // backoff cadence: estimated, see NOTES
                // Two consecutive ticket failures means our session cookie is dead (revoked or
                // expired) — re-login with the saved credentials before the next attempt.
                if (ticketFails >= 2) {
                    ticketFails = 0
                    c.login(gw.username, gw.password).getOrNull() ?: continue
                }
                val ticketRes = c.wsTicket()
                if (ticketRes.isFailure) { ticketFails++; continue }
                val ticket = ticketRes.getOrThrow()
                ticketFails = 0
                val w = WsClient(
                    http,
                    "${c.baseUrl.replaceFirst("http", "ws")}/api/ws?ticket=${java.net.URLEncoder.encode(ticket.first, "UTF-8")}",
                    "${WsClient.SUBPROTOCOL_BASE}, ${WsClient.SUBPROTOCOL_TICKET_PREFIX}${ticket.second ?: ticket.first}",
                )
                w.onEvent = { type, sessionId, payload, seq -> handleEvent(type, sessionId, payload, seq) }
                w.onServerRequest = { id, method, params -> handleServerRequest(w, id, method, params) }
                w.onClosed = { _, _ ->
                    com.gravol.hermesclone.ntfy.ReplyTransportHub.unregister(w)
                    if (!manualDisconnect) {
                        _state.update {
                            it.copy(phase = ConnPhase.RECONNECTING, statusText = "Reconnecting…")
                        }
                        // The loop below has already exited (it breaks on success) — this
                        // socket dying needs a FRESH loop, else the app is disconnected
                        // forever (VERIFIED: stuck spinner after second drop, 2026-11-27).
                        scheduleReconnect(c, gw)
                    }
                }
                ws = w
                com.gravol.hermesclone.ntfy.ReplyTransportHub.register(gw.id, w)
                w.connect()
                val opened = runCatching { w.awaitOpen() }.isSuccess
                if (!opened) continue
                // official Lco6;->q @0x58: after a reconnect the client waits 1000 ms, then
                // replays session.events.since per pending session (dropping any whose last
                // event is older than 90 s — 0xd18c2e2800 ns @0xa5).
                delay(1_000)
                // replay gap: session.events.since — VERIFIED params are per-session
                // {session_id:<short>, last_seen:<seq>} (NOT global epoch/seq — old call was wrong).
                // open_requests[] entries look exactly like live srq frames → re-arm the cards.
                val chatSid = _state.value.chat.shortId
                if (chatSid != null) runCatching {
                    val since = w.rpc("session.events.since", buildJsonObject {
                        put("session_id", chatSid)
                        put("last_seen", sessionSeq[chatSid] ?: 0L)
                    })
                    if (since is JsonObject) {
                        w.noteReplayState(
                            (since["latest_seq"] as? JsonPrimitive)?.content?.toLongOrNull(),
                            (since["epoch"] as? JsonPrimitive)?.contentOrNull,
                        )
                        if (since["truncated"]?.jsonPrimitive?.booleanOrNull == true) {
                            profilesSnapshot().forEach { p -> loadPage(p, 0, replace = true) }
                        }
                        (since["open_requests"] as? JsonArray)?.forEach { el ->
                            if (el is JsonObject) {
                                val rid = (el["id"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                                val rmethod = (el["method"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                                addPendingSrq(rid, rmethod, el["params"] as? JsonObject ?: JsonObject(emptyMap()))
                            }
                        }
                        // vc162: APPLY the replayed frames. events_since returns the missed
                        // events (each a params dict {type, session_id, payload, seq}, in seq
                        // order) and the old code threw them away — a mid-turn socket drop then
                        // left the live row frozen (lost reasoning/message deltas) until a later
                        // refetch. Debug export 20261214-185442: 3b384d's 16:26 turn generated
                        // 5387 chars of reasoning the phone never saw across two reconnects.
                        // Dispatched through handleEvent: watermark advances, delta segment/offset
                        // guards drop re-sends, message.complete settles the row.
                        val replayEvents = since["events"] as? JsonArray
                        if (replayEvents != null && replayEvents.isNotEmpty()) {
                            var applied = 0
                            for (el in replayEvents) {
                                if (el !is JsonObject) continue
                                val t = (el["type"] as? JsonPrimitive)?.contentOrNull ?: continue
                                val esid = (el["session_id"] as? JsonPrimitive)?.contentOrNull
                                val epayload = el["payload"] ?: JsonObject(emptyMap())
                                val eseq = (el["seq"] as? JsonPrimitive)?.content?.toLongOrNull()
                                runCatching { handleEvent(t, esid, epayload, eseq) }
                                applied++
                            }
                            com.gravol.hermesclone.util.DebugLog.log(
                                com.gravol.hermesclone.util.DebugLog.APP,
                                "[replay] applied $applied/${replayEvents.size} events chat=${chatSid.take(12)}",
                            )
                        }
                    }
                }
                handshake(w)
                profilesSnapshot().forEach { p -> loadPage(p, 0, replace = true) }
                // Re-sync the OPEN chat after a gap (Jeff 2026-11-27: a dropped WS that
                // missed message.complete left the transcript stale + the "compacting..."
                // spinner stuck forever — reconnect replayed open_requests + home list
                // only, never the chat itself). Refetch messages, then trust the server's
                // running flag to clear or keep the working state.
                val reSync = _state.value.chat
                if (reSync.open && reSync.longId.isNotBlank()) {
                    android.util.Log.d("HMWATCH", "resync: fetch1 start long=${reSync.longId}")
                    c.messages(reSync.longId)
                        .onSuccess { msgs ->
                            android.util.Log.d("HMWATCH", "resync: fetch1 ok n=${msgs.size} last=${msgs.lastOrNull()?.content?.take(30)}")
                            _state.update { st -> st.copy(chat = st.chat.copy(messages = withSlashOverlay(msgs, reSync.longId), resyncTick = if (st.chat.atBottom) st.chat.resyncTick + 1 else st.chat.resyncTick)) }
                        }
                        .onFailure { e ->
                            android.util.Log.d("HMWATCH", "resync: fetch1 FAIL ${e.message}")
                        }
                    // Belt-and-braces: the server read path has been observed briefly behind
                    // right after a turn lands (2026-11-27) — one more pass after a beat.
                    viewModelScope.launch {
                        delay(2_500)
                        if (_state.value.chat.longId == reSync.longId) {
                            c.messages(reSync.longId)
                                .onSuccess { msgs ->
                                    android.util.Log.d("HMWATCH", "resync: fetch2 ok n=${msgs.size} last=${msgs.lastOrNull()?.content?.take(30)}")
                                    _state.update { st -> st.copy(chat = st.chat.copy(messages = withSlashOverlay(msgs, reSync.longId), resyncTick = if (st.chat.atBottom) st.chat.resyncTick + 1 else st.chat.resyncTick)) }
                                }
                                .onFailure { e ->
                                    android.util.Log.d("HMWATCH", "resync: fetch2 FAIL ${e.message}")
                                }
                        }
                    }
                    runCatching {
                        (w.rpc("session.resume", buildJsonObject {
                            put("session_id", reSync.longId)
                            if (reSync.profile.isNotBlank()) put("profile", reSync.profile)
                            put("defer_history", true)
                            put("omit_messages", true)
                            // close_on_disconnect REMOVED: forbidden by the gateway's canonical
                            // resume contract -> 4001 invalid_params (verified 2026-12-10).
                        }) as? JsonObject)?.let { res ->
                            val short = res["session_id"]?.jsonPrimitive?.contentOrNull
                            if (!short.isNullOrBlank()) liveIdMap[short] = reSync.longId
                            // vc98: seed levers from the resume `info` payload (see openChat)
                            (res["info"] as? JsonObject)?.let { info ->
                                val lv = parseLevers(info)
                                short?.let { sessionLevers[it] = lv }
                                sessionLevers[reSync.longId] = lv
                                if (lv.reasoningEffort.isNotBlank() && lv.reasoningEffort != "none")
                                    lastReasoningLevel = lv.reasoningEffort
                            }
                            val isRunning = (res["running"] as? JsonPrimitive)?.booleanOrNull == true
                            android.util.Log.d("HMWATCH", "resync: resume running=$isRunning short=$short")
                            _state.update { st -> st.copy(chat = st.chat.copy(
                                shortId = short ?: st.chat.shortId,
                                running = isRunning,
                                // vc84: a successful resync-resume supersedes any earlier
                                // "resume: websocket not open" banner — the stale error used
                                // to sit at the top of the chat forever (Jeff 2026-11-29).
                                error = null,
                                streaming = if (isRunning) st.chat.streaming else null,
                                spinner = if (isRunning) st.chat.spinner else "",
                                workingSinceMs = if (isRunning)
                                    (st.chat.workingSinceMs ?: System.currentTimeMillis()) else null,
                            )) }
                        }
                    }
                }
                _state.update { it.copy(phase = ConnPhase.LIVE, statusText = "") }
                startPingLoop()
                break
            }
        }
    }

    private fun profilesSnapshot(): List<String> = _state.value.profiles.map { it.name }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            // Official Lco6;->B (classes.dex) heartbeat loop, verbatim:
            //   threshold = max(1, Ldo6->j / Ldo6->i) = 45000/15000 = 3   (@0077-007e)
            //   every Ldo6->i = 15_000 ms tick (Lsh;->g0 @0098):
            //     if (ackFlag F) { F=false; misses=0; continue }          (@00a9-00b7)
            //     misses++
            //     if (misses >= 3) → Len6 path: Exception("No frame from Hermes for N heartbeat intervals")
            //                            (classes2 Len6;->invokeSuspend @0075) → Lco6;->k → reconnect
            //     else send heartbeat frame                                (@00df-014d)
            var misses = 0
            while (true) {
                delay(WsClient.HEARTBEAT_INTERVAL_MS)
                val s = ws ?: return@launch
                if (!s.isOpen) continue
                if (s.takeHeartbeatAck()) { misses = 0; continue }
                misses++
                if (misses >= WsClient.HEARTBEAT_MISS_LIMIT) {
                    // Dead link: HARD kill; graceful close(1000) on a dead socket never
                    // completes its handshake → onClosed never fires → no reconnect.
                    // cancel() forces onFailure → onClosed(-1) → scheduleReconnect.
                    s.cancel()
                    break
                }
                runCatching { s.sendHeartbeat() }
            }
        }
    }

    private fun teardownWs() {
        pingJob?.cancel(); pingJob = null
        reconnectJob?.cancel(); reconnectJob = null
        ws?.let { com.gravol.hermesclone.ntfy.ReplyTransportHub.unregister(it) }
        ws?.close(); ws = null
    }

    // ---------------------------------------------------------------- events

    private fun handleEvent(type: String, sessionId: String?, payload: JsonElement, seq: Long?) {
        if (sessionId != null && seq != null) sessionSeq.merge(sessionId, seq) { a, b -> if (b > a) b else a }
        handleChatEvent(type, sessionId, payload, seq)
        when (type) {
            "gateway.ready" -> {
                // official Lco6;->y @0x34-0x64 reads payload.session_authority; @025c-025f
                // picks "gateway.ping" (flag true) vs "ping" (false), stored to Lco6;->H @0261.
                // Default from Lco6;-><init> @003d is "gateway.ping". No interval key exists.
                val pl = payload as? JsonObject
                val flag = (pl?.get("supports_gateway_ping") ?: pl?.get("session_authority"))
                    ?.let { (it as? JsonPrimitive)?.booleanOrNull }
                ws?.applyReady(flag)
            }
            "sessions.changed" -> {
                // payload shape not in CONTRACT.md (NOTES): treat as "tree dirty" → silent refresh
                // vc84: debounced — every event used to fan out an immediate full-page reload
                // per loaded profile (full-roster dump every few seconds while idle).
                viewModelScope.launch {
                    val sel = _state.value.selectedProfile
                    val targets = if (sel != null) listOf(sel) else profilesSnapshot()
                    targets.forEach { p ->
                        val pages = _state.value.groups[p]?.loadedPages ?: 0
                        if (pages > 0) scheduleProfileReload(p)
                    }
                }
            }
            "message.start", "tool.start" -> if (sessionId != null) {
                val mapped = liveIdMap[sessionId]
                _state.update { it.copy(
                    working = it.working + sessionId + (mapped ?: ""),
                    workingSince = it.workingSince + (sessionId to (it.workingSince[sessionId] ?: System.currentTimeMillis()))
                        + (mapped?.let { m -> mapOf(m to (it.workingSince[m] ?: System.currentTimeMillis())) } ?: emptyMap()),
                ) }
                // vc68 (Jeff 2026-11-28: row stuck "working" ~13 min after the turn ended):
                // the gateway routes message.complete to the session's CURRENT transport only.
                // With two clients on one session (TUI + phone), the phone receives
                // message.start but the completion goes to the other client — the row then
                // stays working until a manual refresh. Self-heal: while any row claims
                // working, reconcile against session.active_list (server truth).
                startWorkingReconciler()
            }
            "message.complete" -> if (sessionId != null) {
                _state.update { it.copy(working = it.working - sessionId - (liveIdMap[sessionId] ?: "")) }
                val p = profileOfSession(sessionId)
                if (p != null) scheduleProfileReload(p) // vc84: debounced like sessions.changed
            }
            "session.reclaimed" -> if (sessionId != null) {
                _state.update { st ->
                    st.copy(
                        pendingSrqs = st.pendingSrqs.filterNot { it.sessionId == sessionId },
                        working = st.working - sessionId - (liveIdMap[sessionId] ?: ""),
                        groups = st.groups.mapValues { (_, g) ->
                            g.copy(sessions = g.sessions.filterNot { s ->
                                s.idCandidates.any { it == sessionId }
                            })
                        },
                    )
                }
            }
            "session.title" -> if (sessionId != null) {
                val title = (payload as? JsonObject)
                    ?.let { (it["title"] as? JsonPrimitive)?.contentOrNull }
                if (!title.isNullOrBlank()) {
                    _state.update { st ->
                        st.copy(groups = st.groups.mapValues { (_, g) ->
                            g.copy(sessions = g.sessions.map { s ->
                                if (s.idCandidates.any { it == sessionId }) s.copy(title = title) else s
                            })
                        })
                    }
                }
            }
            // vc98 (model sheet levers): session.info is the server's authoritative snapshot —
            // reasoning_effort ("" = provider default, "none" = off, else level), the route-clamped
            // wire level, fast/service_tier and yolo. Emitted on resume, model switch, and every
            // lever config.set, so the sheet never needs to guess its chip state.
            "session.info" -> if (sessionId != null) {
                val pl = payload as? JsonObject
                if (pl != null) {
                    val lv = parseLevers(pl)
                    sessionLevers[sessionId] = lv
                    liveIdMap[sessionId]?.let { sessionLevers[it] = lv }
                    val st = _state.value
                    val isCurrentChat = sessionId == st.chat.shortId ||
                        liveIdMap[sessionId] == st.chat.shortId ||
                        (st.chat.shortId?.let { liveIdMap[it] } == sessionId)
                    if (lv.reasoningEffort.isNotBlank() && lv.reasoningEffort != "none")
                        lastReasoningLevel = lv.reasoningEffort
                    if (isCurrentChat && st.modelSheet.open) {
                        _state.update { it.copy(modelSheet = it.modelSheet.copy(levers = lv, busy = false)) }
                    }
                    // vc123: server-side turn truth. `running` stays true across API round-
                    // trips and flips false only at turn end — keep the fold live and the
                    // working bar on for the whole turn, settle when the server says over.
                    val runFlag = (pl["running"] as? JsonPrimitive)?.contentOrNull
                        ?.let { it.equals("true", true) || it == "1" }
                    if (isCurrentChat && runFlag != null) {
                        _state.update { st2 -> st2.copy(chat = st2.chat.copy(
                            running = runFlag,
                            workingSinceMs = if (runFlag) st2.chat.workingSinceMs
                                ?: System.currentTimeMillis() else null,
                        )) }
                    }
                }
            }
            // phase 1 ignores chat-stream events (thinking.delta, message.delta, tool.complete, …)
            else -> Unit
        }
    }

    private fun handleServerRequest(w: WsClient, id: String, method: String, params: JsonObject) {
        // Phase 3: approval/clarify render real cards (shapes VERIFIED, capture tour3/3c);
        // other capabilities still get method-not-found.
        when (method) {
            "approval", "clarify" -> addPendingSrq(id, method, params)
            else -> w.respondErrorToServerRequest(id, "capability '$method' not handled")
        }
    }

    private fun addPendingSrq(id: String, method: String, params: JsonObject) {
        val sid = (params["session_id"] as? JsonPrimitive)?.contentOrNull ?: ""
        val srq = when (method) {
            "approval" -> PendingSrq(
                id = id, method = method, sessionId = sid,
                command = (params["command"] as? JsonPrimitive)?.contentOrNull ?: "",
                description = (params["description"] as? JsonPrimitive)?.contentOrNull ?: "",
                // choices arrive from the SERVER (VERIFIED ["once","session","always","deny"])
                choices = (params["choices"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    ?: listOf("once", "session", "always", "deny"),
                allowPermanent = (params["allow_permanent"] as? JsonPrimitive)?.booleanOrNull ?: true,
                timeoutS = (params["timeout_s"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 600,
            )
            "clarify" -> PendingSrq(
                id = id, method = method, sessionId = sid,
                questions = (params["questions"] as? JsonArray)?.mapNotNull { q ->
                    if (q !is JsonObject) return@mapNotNull null
                    ClarifyQ(
                        qid = (q["qid"] as? JsonPrimitive)?.contentOrNull ?: "q0",
                        question = (q["question"] as? JsonPrimitive)?.contentOrNull ?: "",
                        choices = (q["choices"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                            ?: emptyList(),
                        multiSelect = (q["multi_select"] as? JsonPrimitive)?.booleanOrNull ?: false,
                    )
                } ?: emptyList(),
            )
            else -> null
        } ?: return
        _state.update { st ->
            if (st.pendingSrqs.any { it.id == srq.id }) st
            else st.copy(pendingSrqs = st.pendingSrqs + srq)
        }
    }

    /** approval answer — VERIFIED: {id:"srq-…", result:{choice:<one of server choices>}} */
    fun answerApproval(srqId: String, choice: String) {
        val w = ws ?: return
        w.respondToServerRequest(srqId, buildJsonObject { put("choice", choice) })
        _state.update { it.copy(pendingSrqs = it.pendingSrqs.filterNot { s -> s.id == srqId }) }
    }

    private val clarifyAnswers = java.util.concurrent.ConcurrentHashMap<String, MutableMap<String, String>>()

    /**
     * clarify answer — VERIFIED two-phase (capture tour3c):
     *  1) clarify.lock{request_id, question_id, answer, profile} (int-id C2S req; claims the
     *     answer across devices — first lock wins)
     *  2) once every question has an answer: {id:"srq-…", result:{answers:{qid:text}}}
     */
    fun answerClarify(srqId: String, qid: String, answer: String) {
        val srq = _state.value.pendingSrqs.firstOrNull { it.id == srqId } ?: return
        val w = ws ?: return
        val profile = profileOfSession(srq.sessionId)
            ?: _state.value.profiles.firstOrNull()?.name ?: "default"
        w.sendRequestNoWait("clarify.lock", buildJsonObject {
            put("request_id", srqId)
            put("question_id", qid)
            put("answer", answer)
            if (profile.isNotBlank()) put("profile", profile)
        })
        val answers = clarifyAnswers.getOrPut(srqId) { java.util.concurrent.ConcurrentHashMap() }
        answers[qid] = answer
        if (answers.keys.size >= srq.questions.size) {
            w.respondToServerRequest(srqId, buildJsonObject {
                put("answers", JsonObject(answers.toMap().mapValues { (_, v) -> JsonPrimitive(v) }))
            })
            clarifyAnswers.remove(srqId)
            _state.update { st -> st.copy(pendingSrqs = st.pendingSrqs.filterNot { s -> s.id == srqId }) }
        } else {
            // more questions pending — force recompose for sequential rendering
            _state.update { st -> st.copy(pendingSrqs = st.pendingSrqs.toList()) }
        }
    }

    fun dismissSrq(id: String) {
        _state.update { it.copy(pendingSrqs = it.pendingSrqs.filterNot { s -> s.id == id }) }
    }

    // ── phase 4: model sheet ─────────────────────────────────────────
    // VERIFIED (live probe + server source methods_complete.py): model.options{profile,session_id?}
    // -> {model, provider, providers:[{slug,name,source,models:[str],is_current,...}]};
    // vc148: pick = session.mutate{operation:"model", payload:{model, provider:<slug|custom:slug>},
    // expected_revision, expected_generation} -> receipt {status|confirm_required, revision};
    // JSON-RPC errors (e.g. 5001 unauthenticated) surface
    // as failures with human-readable messages.
    fun openModelSheet() {
        val w = ws ?: return
        val chat = _state.value.chat
        _state.update { it.copy(modelSheet = ModelSheetState(open = true, loading = true)) }
        viewModelScope.launch {
            runCatching {
                w.rpc("model.options", buildJsonObject {
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                    chat.shortId?.let { put("session_id", it) }
                }) as? JsonObject
            }.onSuccess { res ->
                if (res == null) {
                    _state.update { st -> st.copy(modelSheet = st.modelSheet.copy(loading = false, note = "no model data")) }
                    return@onSuccess
                }
                val provs = (res["providers"] as? JsonArray)?.mapNotNull { el ->
                    if (el !is JsonObject) return@mapNotNull null
                    ModelProviderRow(
                        slug = (el["slug"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null,
                        name = (el["name"] as? JsonPrimitive)?.contentOrNull ?: "",
                        source = (el["source"] as? JsonPrimitive)?.contentOrNull ?: "",
                        models = (el["models"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                            ?: emptyList(),
                        isCurrent = (el["is_current"] as? JsonPrimitive)?.booleanOrNull == true,
                        authenticated = (el["authenticated"] as? JsonPrimitive)?.booleanOrNull,
                        capabilities = (el["capabilities"] as? JsonObject)?.mapNotNull { (k, v) ->
                            if (v !is JsonObject) return@mapNotNull null
                            k to ModelCaps(
                                fast = (v["fast"] as? JsonPrimitive)?.booleanOrNull ?: true,
                                reasoning = (v["reasoning"] as? JsonPrimitive)?.booleanOrNull ?: true,
                            )
                        }?.toMap() ?: emptyMap(),
                    )
                } ?: emptyList()
                // seed levers from the latest session.info (server pushes it on resume/switch)
                val sid = chat.shortId
                val lv = sid?.let { sessionLevers[it] ?: liveIdMap[it]?.let { l -> sessionLevers[l] } }
                    ?: SessionLevers()
                _state.update { st ->
                    st.copy(modelSheet = st.modelSheet.copy(
                        loading = false,
                        currentModel = (res["model"] as? JsonPrimitive)?.contentOrNull ?: "",
                        currentProvider = (res["provider"] as? JsonPrimitive)?.contentOrNull ?: "",
                        providers = provs,
                        expanded = provs.firstOrNull { it.isCurrent }?.slug,
                        levers = lv,
                    ))
                }
            }.onFailure { e ->
                _state.update { st -> st.copy(modelSheet = st.modelSheet.copy(loading = false, note = e.message ?: "model.options failed")) }
            }
        }
    }

    fun closeModelSheet() = _state.update { it.copy(modelSheet = ModelSheetState()) }

    fun toggleProvider(slug: String) = _state.update {
        it.copy(modelSheet = it.modelSheet.copy(
            expanded = if (it.modelSheet.expanded == slug) null else slug,
        ))
    }

    // ── vc98: model sheet levers ──────────────────────────────────────
    // All three write session-scoped overrides via config.set (VERIFIED
    // tui_gateway/methods_config_set.py): "reasoning" accepts minimal|low|medium|high|
    // xhigh|max|ultra + none/show/hide/full/clamp; "fast" accepts fast|normal (4002 error
    // when the model has no fast mode); "yolo" accepts on/off (session scope by default).
    // Each success re-emits session.info, which refreshes the sheet (see handleEvent).
    private val sessionLevers = java.util.concurrent.ConcurrentHashMap<String, SessionLevers>()
    private var lastReasoningLevel = "medium"
    // vc123: freshness of the last chat-scoped event for THIS chat — the settle grace
    // timer uses it so a lost session.info(running=false) can never stick the working
    // bar / fold on, while tool traffic mid-turn keeps resetting it.
    private var lastChatEventMs = 0L

    private fun parseLevers(pl: JsonObject) = SessionLevers(
        model = (pl["model"] as? JsonPrimitive)?.contentOrNull ?: "",
        provider = (pl["provider"] as? JsonPrimitive)?.contentOrNull ?: "",
        reasoningEffort = (pl["reasoning_effort"] as? JsonPrimitive)?.contentOrNull ?: "",
        reasoningEffortWire = (pl["reasoning_effort_wire"] as? JsonPrimitive)?.contentOrNull ?: "",
        serviceTier = (pl["service_tier"] as? JsonPrimitive)?.contentOrNull ?: "",
        fast = (pl["fast"] as? JsonPrimitive)?.booleanOrNull == true,
        yolo = (pl["yolo"] as? JsonPrimitive)?.booleanOrNull == true,
    )

    private fun leverRpc(key: String, value: String) {
        val w = ws ?: return
        val sid = _state.value.chat.shortId ?: return
        _state.update { st -> st.copy(modelSheet = st.modelSheet.copy(busy = true, note = null)) }
        viewModelScope.launch {
            runCatching {
                w.rpc("config.set", buildJsonObject {
                    put("key", key); put("value", value); put("session_id", sid)
                })
            }.onFailure { e ->
                _state.update { st -> st.copy(modelSheet = st.modelSheet.copy(
                    busy = false, note = e.message ?: "$key '$value' failed")) }
            }.onSuccess {
                // session.info normally lands first and clears busy; this is the fallback.
                _state.update { st -> st.copy(modelSheet = st.modelSheet.copy(busy = false)) }
            }
        }
    }

    fun setReasoningEffort(level: String) {
        if (level != "none") lastReasoningLevel = level
        leverRpc("reasoning", level)
    }

    /** Thinking chip: off -> reasoning none; on -> restore the last real level. */
    fun toggleThinking() {
        val cur = _state.value.modelSheet.levers.reasoningEffort
        leverRpc("reasoning", if (cur.isNotBlank() && cur != "none") "none" else lastReasoningLevel)
    }

    // vc149: model-name tap cycles the effort level. `medium` is intentionally
    // skipped — swiftfly routes 400 on it (verified 2026-12-13), so the cycle is
    // low -> high -> xhigh -> off, wrapping.
    private val effortCycle = listOf("low", "high", "xhigh", "none")
    fun cycleReasoning() {
        val cur = _state.value.modelSheet.levers.reasoningEffort
        val next = if (cur == "none") "low"
        else effortCycle.getOrNull(effortCycle.indexOf(cur) + 1) ?: "low"
        if (next != "none") lastReasoningLevel = next
        leverRpc("reasoning", next)
    }

    fun toggleFast() {
        leverRpc("fast", if (_state.value.modelSheet.levers.fast) "normal" else "fast")
    }

    fun toggleYolo() {
        leverRpc("yolo", if (_state.value.modelSheet.levers.yolo) "off" else "on")
    }

    /** Per-model capability for the current sheet model (fast lever gating). */
    fun currentModelCaps(): ModelCaps? {
        val st = _state.value.modelSheet
        val prov = st.providers.firstOrNull { it.isCurrent }
            ?: st.providers.firstOrNull { it.slug == st.currentProvider.removePrefix("custom:") }
        return prov?.capabilities?.get(st.currentModel)
    }

        /** vc148: model pick = revision-fenced `session.mutate operation:"model"` (payload
     *  {model, provider}, confirm token on a guarded resend). The gateway refuses
     *  `config.set key="model"` outright (4001 use_session_mutation_model, upstream
     *  ae2fd61c508), so taps used to go nowhere — the reported "picker can't select".
     *  Fence comes from the same mutation-snapshot read the rewind path uses. A guard
     *  refusal answers confirm_required + the owner's one-time token; "Confirm switch"
     *  resends the identical payload with payload.confirm = token (never a new pick).
     *  Deferred = session busy, pick applies next turn. */
    private val pendingModelConfirm = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun pickModel(p: ModelProviderRow, model: String, confirmed: Boolean = false) {
        val w = ws ?: return
        val chat = _state.value.chat
        val sid = chat.shortId ?: return
        _state.update { st -> st.copy(modelSheet = st.modelSheet.copy(busy = true, note = null, pending = null)) }
        viewModelScope.launch {
            val c = client
            val provVal = if (p.source == "hermes") p.slug else "custom:" + p.slug
            val confirmKey = "$sid|$provVal|$model"
            runCatching {
                val fence = c?.mutationFence(sid, chat.profile)
                    ?: error("session revision unavailable; reopen this chat")
                val token = pendingModelConfirm[confirmKey]
                w.rpc("session.mutate", buildJsonObject {
                    put("session_id", sid)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                    put("request_id", java.util.UUID.randomUUID().toString())
                    put("expected_revision", fence.first)
                    put("expected_generation", fence.second)
                    put("operation", "model")
                    putJsonObject("payload") {
                        put("model", model)
                        put("provider", provVal)
                        if (confirmed && token != null) put("confirm", token)
                    }
                }) as? JsonObject
            }.onSuccess { res ->
                val needConfirm = (res?.get("confirm_required") as? JsonPrimitive)?.booleanOrNull == true
                val status = (res?.get("status") as? JsonPrimitive)?.contentOrNull
                val confirmToken = (res?.get("confirm") as? JsonPrimitive)?.contentOrNull
                val msg = (res?.get("confirm_message") as? JsonPrimitive)?.contentOrNull
                val deferred = status == "deferred"
                val warn = (res?.get("warning") as? JsonPrimitive)?.contentOrNull
                _state.update { st ->
                    val sheet = when {
                        (needConfirm || status == "confirmation_required") && confirmToken != null -> {
                            pendingModelConfirm[confirmKey] = confirmToken
                            st.modelSheet.copy(busy = false, note = msg, pending = p.slug to model)
                        }
                        deferred -> {
                            st.modelSheet.copy(open = false, busy = false,
                                note = "Scheduled for the next message")
                        }
                        !warn.isNullOrBlank() -> st.modelSheet.copy(busy = false, note = warn)
                        else -> st.modelSheet.copy(open = false, busy = false)
                    }
                    // chip moves only when the owner committed (server answers a receipt); a
                    // confirm_required answer wrote NOTHING, so the chip must not move either
                    // (old bug: chip changed, replies did not). Lazy truth arrives via session.info.
                    val committed = !needConfirm && status != "confirmation_required" && !deferred
                    val chat2 = if (committed) st.chat.copy(model = model) else st.chat
                    st.copy(chat = chat2, modelSheet = sheet)
                }
            }.onFailure { e ->
                _state.update { st ->
                    st.copy(modelSheet = st.modelSheet.copy(busy = false, note = e.message ?: "model switch failed"))
                }
            }
        }
    }

    fun confirmPendingModel() {
        val ms = _state.value.modelSheet
        val (slug, model) = ms.pending ?: return
        val p = ms.providers.firstOrNull { it.slug == slug } ?: return
        // confirmed=true: present the owner's token verbatim (retained for the resend).
        pickModel(p, model, confirmed = true)
    }

    // ---------------------------------------------------------------- sessions

    private fun excludeSourcesNow(): List<String> {
        val s = _state.value
        return buildList {
            if (!s.includeRoutine) add("cron")
            if (!s.includeKanban) add("kanban")
        }
    }

    fun loadPage(profile: String, offset: Int, replace: Boolean) {
        val c = client ?: return
        _state.update { st ->
            val g = st.groups[profile] ?: ProfileGroup(profile)
            st.copy(groups = st.groups + (profile to g.copy(loading = true)))
        }
        viewModelScope.launch {
            c.sessions(profile, offset, excludeSourcesNow()).onSuccess { page ->
                _state.update { st ->
                    val g = st.groups[profile] ?: ProfileGroup(profile)
                    val merged = if (replace) page.sessions
                        else (g.sessions + page.sessions).distinctBy { it.id }
                    // official: archived rows are absent from the list; an "Archived" entry
                    // at the bottom opens a dedicated screen (verified vs official 2026-11-24)
                    // REST rows don't reliably carry the archived flag, and a silent roster
                    // refresh would otherwise resurrect an archived row — the local archived
                    // list is authoritative for rows this device has archived/unarchived.
                    val knownArch = st.archived.filter { it.profile == profile }
                    val isArch = { r: SessionRow ->
                        r.archived || knownArch.any { a -> a.idCandidates.any { c -> r.idCandidates.contains(c) } }
                    }
                    val (arch, live) = merged.partition { isArch(it) }
                    val others = st.archived.filter { it.profile != profile }
                    // Server is the source of truth once it answers: drop local pins the roster
                    // now reports unpinned (a pin removed on the desktop must not linger here).
                    // Guard against the PATCH-in-flight race: skip for 3s after a local write.
                    val fresh = System.currentTimeMillis() - lastPinWriteAt > 3000
                    val serverUnpinned = if (fresh)
                        live.filter { !it.serverPinned }.flatMap { it.idCandidates }.toSet() else emptySet()
                    st.copy(
                        groups = st.groups + (profile to g.copy(
                            sessions = live,
                            total = page.total ?: g.total,
                            loadedPages = if (replace) 1 else g.loadedPages + 1,
                            loading = false,
                        )),
                        pinnedIds = if (serverUnpinned.isEmpty()) st.pinnedIds
                                    else st.pinnedIds - serverUnpinned,
                        archived = (others + arch).sortedByDescending { it.updatedAt ?: 0L },
                    )
                }
                localPrefs.edit().putString("pinned", _state.value.pinnedIds.joinToString(",")).apply()
                orderGroupsByRecency() // re-sort once sessions land
            }.onFailure {
                _state.update { st ->
                    val g = st.groups[profile] ?: ProfileGroup(profile)
                    st.copy(groups = st.groups + (profile to g.copy(loading = false)))
                }
            }
        }
    }

    /** re-fetch every page already loaded for a profile (pull-to-refresh) */
    private suspend fun reloadLoaded(profile: String) {
        val c = client ?: return
        val pages = _state.value.groups[profile]?.loadedPages?.coerceAtLeast(1) ?: 1
        var acc: List<SessionRow> = emptyList()
        var total: Int? = null
        for (i in 0 until pages) {
            val page = c.sessions(profile, i * GatewayClient.PAGE_SIZE, excludeSourcesNow()).getOrNull() ?: break
            acc = (acc + page.sessions).distinctBy { it.id }
            total = page.total ?: total
        }
        _state.update { st ->
            val g = st.groups[profile] ?: ProfileGroup(profile)
            st.copy(groups = st.groups + (profile to g.copy(
                sessions = acc, total = total,
                loadedPages = pages, loading = false,
            )))
        }
        // live-home fix: silent sessions.changed reloads must re-sort groups by recency
        // too (loadPage did it; reloadLoaded did not) - otherwise a background profile
        // updates its rows but the group stays stuck in its old position.
        orderGroupsByRecency()
    }

    fun refreshAll() {
        val st = _state.value
        if (st.phase == ConnPhase.DISCONNECTED) {
            // vc68: a refresh while fully disconnected used to no-op, leaving a stale
            // "working" row forever (Jeff 2026-11-28). No socket = no truth; showing a
            // stale live state is worse than showing none.
            _state.update { it.copy(working = emptySet(), workingSince = emptyMap()) }
            return
        }
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val targets = st.selectedProfile?.let { listOf(it) } ?: profilesSnapshot()
            targets.forEach { reloadLoaded(it) }
            ws?.let { refreshActiveLists(it) }
            _state.update { it.copy(refreshing = false) }
        }
    }

    fun toggleExpand(profile: String) {
        _state.update { st ->
            val g = st.groups[profile] ?: return@update st
            val nowExpanded = !g.expanded
            st.copy(groups = st.groups + (profile to g.copy(expanded = nowExpanded, expandedByUser = true)))
        }
    }

    fun selectProfile(name: String?) = _state.update { it.copy(selectedProfile = name) }
    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    // ---- phase 7 menu parity (behaviors verified vs official 2026-11-24) ----

    /**
     * Pin is durable server-side (official desktop session-pin-sync → PATCH /api/sessions/{id});
     * the roster row's `pinned` flag is what floats the row on every device. Local prefs stay
     * the instant visual + offline fallback, but the server write is what makes the pin real.
     * A server-pinned row (row.serverPinned, e.g. pinned on the other phone) must UNPIN here.
     */
    fun togglePin(row: SessionRow) {
        val pinned = _state.value.pinnedIds
        val isPinned = row.serverPinned || row.idCandidates.any { it in pinned }
        val next = if (isPinned) pinned - row.idCandidates
                   else pinned + row.idCandidates
        _state.update { it.copy(pinnedIds = next, toast = if (isPinned) "Conversation unpinned" else "Conversation pinned") }
        localPrefs.edit().putString("pinned", next.joinToString(",")).apply()
        autoClearToast()
        val want = !isPinned
        val c = client ?: return
        lastPinWriteAt = System.currentTimeMillis()
        viewModelScope.launch {
            if (c.setPinned(row.id, want, row.profile).isFailure) {
                val now = _state.value.pinnedIds
                val reverted = if (want) now - row.idCandidates else now + row.idCandidates
                _state.update { it.copy(pinnedIds = reverted, toast = "Couldn't save pin") }
                localPrefs.edit().putString("pinned", reverted.joinToString(",")).apply()
                autoClearToast()
            }
        }
    }

    private fun loadPins() {
        val raw = localPrefs.getString("pinned", "") ?: ""
        if (raw.isNotBlank()) _state.update { it.copy(pinnedIds = raw.split(",").filter { it.isNotBlank() }.toSet()) }
    }

    fun setRenameTarget(row: SessionRow) = _state.update { it.copy(renameTarget = row to row.profile) }
    fun clearRenameTarget() = _state.update { it.copy(renameTarget = null) }

    /** rename from the Chat Settings sheet — updates chat header + roster row via RPC */
    fun renameChat(title: String) {
        val chat = _state.value.chat
        val t = title.trim()
        _state.update { it.copy(chat = it.chat.copy(renameTarget = false)) }
        if (t.isNotEmpty() && t != chat.title) {
            _state.update { it.copy(chat = it.chat.copy(title = t)) }
            chat.row?.let { renameSession(it, chat.profile, t) }
        }
    }

    fun renameSession(row: SessionRow, profile: String, title: String) {
        val t = title.trim()
        _state.update { it.copy(renameTarget = null) }
        if (t.isEmpty() || t == row.title) return
        viewModelScope.launch {
            val w = ws ?: return@launch
            runCatching {
                w.rpc("session.title", buildJsonObject {
                    put("session_id", row.id); put("title", t)
                    if (profile.isNotBlank()) put("profile", profile)
                })
            }.onSuccess {
                _state.update { st -> st.copy(
                    groups = st.groups.mapValues { (_, g) -> g.copy(
                        sessions = g.sessions.map { if (it.id == row.id) it.copy(title = t) else it }) },
                    archived = st.archived.map { if (it.id == row.id) it.copy(title = t) else it },
                    chat = if (st.chat.longId == row.id || st.chat.shortId in row.idCandidates)
                        st.chat.copy(title = t) else st.chat,
                ) }
            }.onFailure { _state.update { it.copy(toast = "Rename failed") }; autoClearToast() }
        }
    }

    fun setArchived(row: SessionRow, archived: Boolean) {
        viewModelScope.launch {
            val w = ws ?: return@launch
            runCatching {
                w.rpc("session.archive", buildJsonObject {
                    put("session_id", row.id); put("archived", archived)
                    if (row.profile.isNotBlank()) put("profile", row.profile)
                })
            }.onSuccess {
                _state.update { st ->
                    val g = st.groups[row.profile]
                    st.copy(
                        groups = if (g != null) st.groups + (row.profile to g.copy(
                            sessions = if (archived) g.sessions.filter { it.id != row.id }
                                       else (st.archived.find { it.id == row.id }?.let { listOf(it) } ?: listOf(row)) + g.sessions
                        )) else st.groups,
                        archived = if (archived) (st.archived + row).sortedByDescending { it.updatedAt ?: 0L }
                                   else st.archived.filter { it.id != row.id },
                        toast = if (archived) "Conversation archived" else "Conversation unarchived",
                    )
                }
                autoClearToast()
            }.onFailure { _state.update { it.copy(toast = "Archive failed") }; autoClearToast() }
        }
    }

    fun deleteSession(row: SessionRow) {
        viewModelScope.launch {
            val w = ws ?: return@launch
            runCatching {
                w.rpc("session.delete", buildJsonObject {
                    put("session_id", row.id)
                    if (row.profile.isNotBlank()) put("profile", row.profile)
                })
            }.onSuccess {
                // vc101: deleting the on-screen chat ends the watched claim — mirror
                // the SAME condition the state update below uses to close the chat,
                // and clear whatever long id we were claiming (onChatClose no-ops
                // unless the claim matches, so a different chat is never wiped).
                val ch = _state.value.chat
                if (ch.open && (ch.longId == row.id || ch.shortId in row.idCandidates))
                    WatchedChat.onChatClose(ch.longId)
                _state.update { st ->
                    val g = st.groups[row.profile]
                    st.copy(
                        groups = if (g != null) st.groups + (row.profile to g.copy(
                            sessions = g.sessions.filter { it.id != row.id }
                        )) else st.groups,
                        archived = st.archived.filter { it.id != row.id },
                        deleteDialog = false,
                        chat = if (st.chat.longId == row.id || st.chat.shortId in row.idCandidates)
                            st.chat.copy(open = false) else st.chat,
                    )
                }
            }.onFailure { _state.update { it.copy(toast = "Delete failed", deleteDialog = false) }; autoClearToast() }
        }
    }

    // ---- vc86: Terminal sheet ------------------------------------------------
    // Official "Connect a Terminal" (VERIFIED on-device 2026-11-29): SSH/Mosh into
    // the session's working folder — host from the active gateway, path from
    // session.resume info.cwd (chat.currentCwd). Pure client-side info card; the
    // terminal itself is the user's SSH/Mosh client. "+ Add" saves extra host rows
    // on-device (official stores its own list; ours is local prefs).

    fun openTerminal() = _state.update { it.copy(terminalOpen = true) }
    fun closeTerminal() = _state.update { it.copy(terminalOpen = false, terminalNote = null) }
    fun terminalNote(text: String) = _state.update { it.copy(terminalNote = text) }

    /** host[:port] from the gateway base URL (scheme stripped; port dropped for ssh/mosh). */
    fun terminalHost(): String {
        val base = _state.value.activeGateway?.baseUrl.orEmpty()
        return base.substringAfter("://").substringBefore("/").substringBefore(":")
    }
    fun terminalUser(): String = _state.value.activeGateway?.username ?: "jeff"
    fun terminalCwd(): String = _state.value.chat.currentCwd ?: "~"

    // ---- vc86: Execution sheet -----------------------------------------------
    // Three live-session RPCs + the client-side todo cache (todo.updated is push-only).
    // Official shows "No Execution Activity" when all four sections are empty.

    fun openExecution() {
        _state.update { it.copy(executionOpen = true) }
        loadExecution()
    }
    fun closeExecution() = _state.update {
        it.copy(executionOpen = false, executionNote = null)
    }

    private fun JsonElement.asArrayOrEmpty(): List<JsonElement> =
        (this as? JsonArray)?.toList() ?: emptyList()

    /** todo.updated full snapshots, keyed by session id (no read RPC exists). */
    private val todoCache = java.util.concurrent.ConcurrentHashMap<String, List<ExecTask>>()

    private fun parseTodos(payload: JsonElement?): List<ExecTask> =
        (payload as? JsonObject)?.get("todos")?.asArrayOrEmpty()?.mapNotNull { t ->
            val o = t as? JsonObject ?: return@mapNotNull null
            val c = (o["content"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            ExecTask(c, (o["status"] as? JsonPrimitive)?.contentOrNull ?: "pending")
        } ?: emptyList()

    fun onTodoEvent(sessionId: String?, payload: JsonElement?) {
        val sid = sessionId ?: return
        val todos = parseTodos(payload)
        todoCache[sid] = todos
        if (_state.value.executionOpen && sid == (_state.value.chat.shortId ?: _state.value.chat.longId)) {
            _state.update { it.copy(execution = it.execution.copy(tasks = todos)) }
        }
    }

    fun loadExecution() {
        val w = ws ?: run {
            _state.update { it.copy(executionNote = "not connected", executionLoading = false) }
            return
        }
        val sid = _state.value.chat.shortId ?: _state.value.chat.longId ?: return
        _state.update { it.copy(executionLoading = true, executionNote = null) }
        viewModelScope.launch {
            var snapshot = ExecutionSnapshot(tasks = todoCache[sid] ?: emptyList())
            var note: String? = null

            runCatching { w.rpc("session.control.read", buildJsonObject { put("session_id", sid) }) }
                .onSuccess { res ->
                    val g = (res as? JsonObject)?.get("goal") as? JsonObject
                    if (g != null) {
                        snapshot = snapshot.copy(goal = ExecGoal(
                            title = (g["title"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            status = (g["status"] as? JsonPrimitive)?.contentOrNull ?: "active",
                            turnsUsed = (g["turns_used"] as? JsonPrimitive)?.intOrNull ?: 0,
                            maxTurns = (g["max_turns"] as? JsonPrimitive)?.intOrNull,
                            subgoals = g["subgoals"]?.asArrayOrEmpty()?.mapNotNull {
                                (it as? JsonPrimitive)?.contentOrNull
                            } ?: emptyList(),
                        ))
                    }
                }.onFailure { note = "goal unavailable: ${it.message}" }

            runCatching { w.rpc("subagent.list", buildJsonObject { put("session_id", sid) }) }
                .onSuccess { res ->
                    snapshot = snapshot.copy(subagents =
                        (res as? JsonObject)?.get("subagents")?.asArrayOrEmpty()?.mapNotNull { o ->
                            val j = o as? JsonObject ?: return@mapNotNull null
                            ExecSubagent(
                                id = (j["subagent_id"] as? JsonPrimitive)?.contentOrNull ?: "?",
                                goal = (j["goal"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                                status = (j["status"] as? JsonPrimitive)?.contentOrNull ?: "?",
                                model = (j["model"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                                toolCount = (j["tool_count"] as? JsonPrimitive)?.intOrNull ?: 0,
                                lastTool = (j["last_tool"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                                startedAt = (j["started_at"] as? JsonPrimitive)?.doubleOrNull,
                            )
                        } ?: emptyList()
                    )
                }.onFailure { note = note ?: "subagents unavailable: ${it.message}" }

            runCatching { w.rpc("process.list", buildJsonObject { put("session_id", sid) }) }
                .onSuccess { res ->
                    snapshot = snapshot.copy(processes =
                        (res as? JsonObject)?.get("processes")?.asArrayOrEmpty()?.mapNotNull { o ->
                            val j = o as? JsonObject ?: return@mapNotNull null
                            ExecProcess(
                                id = (j["session_id"] as? JsonPrimitive)?.contentOrNull ?: "?",
                                command = (j["command"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                                status = (j["status"] as? JsonPrimitive)?.contentOrNull ?: "?",
                                uptimeSeconds = (j["uptime_seconds"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
                                outputTail = (j["output_tail"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            )
                        } ?: emptyList()
                    )
                }.onFailure { note = note ?: "processes unavailable: ${it.message}" }

            // todo cache wins over any stale sheet state
            snapshot = snapshot.copy(tasks = todoCache[sid] ?: snapshot.tasks)
            _state.update { it.copy(execution = snapshot, executionLoading = false, executionNote = note) }
        }
    }

    // ---- vc86: Live Mode -------------------------------------------------------
    // Official (VERIFIED on-device 2026-11-29): full-screen voice conversation —
    // "Your turn" / "Say something — a pause sends it". This loop: record with
    // client-side VAD (silence sends), voice.transcribe, sendPrompt, wait for the
    // turn to settle, read the reply aloud with local TTS, listen again. Barge-in:
    // arming the mic always cuts TTS (mirrors the gateway voice.record behavior).
    // SpeechRecognizer is dead on GrapheneOS so STT stays gateway-side; TTS goes
    // through the system TextToSpeech API (GrapheneOS Speech Services / piper).

    @Volatile private var liveStop = false
    private var liveJob: Job? = null
    private var liveTts: TextToSpeech? = null
    @Volatile private var liveTtsReady = false
    @Volatile private var liveTtsFailed = false

    // vc91: bind TTS explicitly to GrapheneOS Speech Services (piper) when
    // installed — tts_default is null on a fresh GrapheneOS device, so the
    // default-engine constructor silently never binds ("stop failed: not
    // bound to TTS engine"). Falls back to system default otherwise.
    private fun ttsEnginePkg(): String? {
        val pkg = "app.grapheneos.speechservices"
        val has = runCatching {
            appContext.packageManager.resolveService(
                android.content.Intent("android.intent.action.TTS_SERVICE").setPackage(pkg), 0) != null
        }.getOrDefault(false)
        return if (has) pkg else null
    }

    // vc91: "Read replies" — speak the final assistant text of each turn in
    // normal chats using the same engine Live Mode uses (GrapheneOS Speech
    // Services / piper). Sanitized: code blocks and URLs don't read well.
    private var replyTts: TextToSpeech? = null
    @Volatile private var replyTtsReady = false

    fun toggleTtsReplies() {
        val on = !_state.value.ttsReplies
        _state.update { it.copy(ttsReplies = on) }
        appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("tts_replies", on).apply()
        if (on) initReplyTts() else runCatching { replyTts?.stop() }
    }

    private fun initReplyTts() {
        if (replyTts != null) return
        replyTts = TextToSpeech(appContext, { status ->
            DebugLog.log(DebugLog.DICT, "reply tts bind status=$status engine=${ttsEnginePkg()}")
            if (status == TextToSpeech.SUCCESS) {
                replyTts?.language = java.util.Locale.US
                replyTtsReady = true
                // speak any reply that arrived while the engine was booting
                pendingSpeak?.let { txt -> pendingSpeak = null; speakNow(txt) }
            } else {
                liveTtsFailed = true
                DebugLog.log(DebugLog.DICT, "reply tts bind failed status=$status")
            }
        }, ttsEnginePkg())
    }

    private var pendingSpeak: String? = null
    private fun speakNow(text: String) {
        runCatching {
            @Suppress("DEPRECATION")
            replyTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply-${System.nanoTime()}")
        }
    }

    private fun speakReply(raw: String) {
        if (!_state.value.ttsReplies || _state.value.liveOpen) return
        val txt = raw
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted ")
            .replace(Regex("\\[([^\\]]*)\\]\\([^\\)]*\\)"), "$1")  // [text](url) -> text
            .replace(Regex("https?://\\S+"), " link ")
            .replace(Regex("[*_`#]"), "")
            .replace(Regex("\\s+"), " ")
            .trim().take(1500)
        if (txt.isEmpty()) return
        if (!replyTtsReady) { pendingSpeak = txt; initReplyTts(); return }
        speakNow(txt)
    }

    fun openLiveMode() {
        if (_state.value.chat.shortId == null && _state.value.chat.longId == null) {
            _state.update { it.copy(toast = "open a chat first") }; autoClearToast(); return
        }
        if (liveJob != null) return
        liveStop = false
        // vc90: restore persisted VAD tune settings
        val sp = appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
        _state.update {
            it.copy(
                liveVadManual = sp.getBoolean("live_vad_manual", false),
                liveVadThr = sp.getInt("live_vad_thr", 1200),
                liveVadMult = sp.getFloat("live_vad_mult", 3f),
            )
        }
        initLiveTts()
        _state.update { it.copy(liveOpen = true, livePhase = LivePhase.LISTENING,
            liveTranscript = "", liveReply = "", liveNote = null) }
        liveJob = viewModelScope.launch { liveLoop() }
    }

    fun closeLiveMode() {
        liveStop = true
        liveJob?.cancel(); liveJob = null
        runCatching { liveTts?.stop() }
        runCatching { liveTts?.shutdown() }
        liveTts = null; liveTtsReady = false; liveTtsFailed = false
        _state.update { it.copy(liveOpen = false, livePhase = LivePhase.LISTENING) }
    }

    /** Mic button: PAUSED <-> resume the loop. */
    fun livePauseToggle() {
        val ph = _state.value.livePhase
        if (ph == LivePhase.PAUSED) {
            _state.update { it.copy(livePhase = LivePhase.LISTENING) }
        } else {
            runCatching { liveTts?.stop() }
            _state.update { it.copy(livePhase = LivePhase.PAUSED) }
        }
    }

    private fun initLiveTts() {
        if (liveTts != null) return
        liveTts = TextToSpeech(appContext, { status ->
            if (status == TextToSpeech.SUCCESS) {
                liveTts?.setLanguage(java.util.Locale.US)
                liveTts!!.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == "live-reply") liveTtsDone = true
                    }
                    @Suppress("DEPRECATION")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == "live-reply") liveTtsDone = true
                    }
                })
                liveTtsReady = true
            } else {
                liveTtsFailed = true
                _state.update { it.copy(liveNote = "no TTS engine — replies shown as text") }
            }
        }, ttsEnginePkg())
    }

    @Volatile private var liveTtsDone = false

    private suspend fun liveLoop() {
        while (!liveStop) {
            // wait out a PAUSED phase (mic button)
            while (_state.value.livePhase == LivePhase.PAUSED && !liveStop) delay(300)
            if (liveStop) return
            _state.update { it.copy(livePhase = LivePhase.LISTENING, liveNote = null) }

            // barge-in: any new capture cuts speech output
            runCatching { liveTts?.stop() }

            val wav = runCatching { recordWavPcm16Vad() }
                .onFailure { err ->
                    _state.update { st -> st.copy(liveNote = "mic unavailable: ${err.message}") }
                }.getOrNull()
            _state.update { st -> st.copy(liveLevel = 0f, liveRms = 0, liveThr = 0) }
            if (liveStop) return
            if (wav == null) continue  // no speech / error — keep listening

            _state.update { it.copy(livePhase = LivePhase.TRANSCRIBING) }
            val w = ws
            if (w == null) { delay(2000); continue }
            val transcript = runCatching {
                // vc128: the 2026-12-10 gateway update removed the `voice.transcribe`
                // RPC; transcription now rides POST /api/audio/transcribe (GatewayClient).
                client?.transcribeAudio(wav, _state.value.chat.profile).orEmpty()
            }.getOrElse { "" }
            if (liveStop) return
            if (transcript.isBlank()) {
                _state.update { it.copy(liveNote = "Didn't catch that — try again") }
                continue
            }
            _state.update { it.copy(liveTranscript = transcript) }

            // send + wait for the turn to settle
            sendPrompt(transcript)
            _state.update { it.copy(livePhase = LivePhase.WAITING_REPLY) }
            val settled = withTimeoutOrNull(300_000L) {
                // let the turn arm, then wait for it to finish
                delay(1500)
                while (!liveStop &&
                    (_state.value.chat.running || _state.value.chat.streaming != null)) {
                    delay(400)
                }
                true
            } ?: false
            if (liveStop) return
            val reply = _state.value.chat.messages.lastOrNull { it.role == "assistant" }
                ?.content.orEmpty()
            _state.update { it.copy(liveReply = reply) }

            if (settled && reply.isNotBlank() && liveTtsReady) {
                _state.update { it.copy(livePhase = LivePhase.SPEAKING) }
                liveTtsDone = false
                val spoken = reply.take(1500)
                runCatching {
                    @Suppress("DEPRECATION")
                    liveTts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "live-reply")
                }
                // cap the wait at 90 s; barge-in (stop()) also ends the utterance
                withTimeoutOrNull(90_000L) {
                    while (!liveTtsDone && !liveStop && _state.value.liveOpen) delay(300)
                }
            }
        }
    }

    /** recordWavPcm16 + client-side VAD: silence after speech sends; 8 s of
     *  leading silence returns null (nothing said). Threshold is RMS on 16-bit
     *  frames — 500 ≈ normal speech at conversational distance, tuned on device. */
    private suspend fun recordWavPcm16Vad(): ByteArray? = withContext(Dispatchers.IO) {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minBuf > 0) { "no audio input" }
        if (appContext.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            throw SecurityException("Microphone permission is required")
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, minBuf * 4)
        try {
            check(rec.state != 0) { "mic init failed" }
            val out = java.io.ByteArrayOutputStream()
            val frame = ShortArray(1600)  // 100 ms @ 16 kHz
            rec.startRecording()
            var speechStarted = false
            var silentFrames = 0
            var leadFrames = 0
            val start = System.currentTimeMillis()
            // vc87: adaptive VAD. The first ~2.5 s calibrate against THIS mic in
            // THIS room: threshold = clamp(3x the 70th-percentile frame energy,
            // 250, 2000). A fixed 500 guessed threshold missed quiet/cased mics
            // entirely (10a report: "mic doesn't seem to work"). Frame RMS also
            // feeds the on-screen meter + the DICT debug ring, so a dead mic
            // (GrapheneOS mic toggle -> all-zero reads) is visible, not silent.
            val sp = appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
            val manual = sp.getBoolean("live_vad_manual", false)
            val manualThr = sp.getInt("live_vad_thr", 1200)
            val mult = sp.getFloat("live_vad_mult", 3f)
            val calib = java.util.TreeMap<Int, Int>()  // rms histogram for percentile
            var calibFrames = 0
            var threshold = if (manual) manualThr else 500
            var maxRms = 0
            var lastLevelAt = 0L
            var lastLogAt = 0L
            while (!liveStop && System.currentTimeMillis() - start < 30_000L) {
                val n = rec.read(frame, 0, frame.size)
                if (n <= 0) { if (n < 0) break; continue }
                var sum = 0L
                for (i in 0 until n) { val v = frame[i].toInt(); sum += v.toLong() * v }
                val rms = kotlin.math.sqrt(sum.toDouble() / n).toInt()
                if (rms > maxRms) maxRms = rms
                val now = System.currentTimeMillis()
                if (now - lastLevelAt > 250) {
                    lastLevelAt = now
                    val lvl = (rms / 32767f).coerceIn(0f, 1f)
                    _state.update { st -> st.copy(liveLevel = lvl, liveRms = rms, liveThr = threshold) }
                }
                if (now - lastLogAt > 1000) {
                    lastLogAt = now
                    DebugLog.log(DebugLog.DICT, "live vad: rms=$rms max=$maxRms thr=$threshold calib=$calibFrames")
                }
                val bb = java.nio.ByteBuffer.allocate(n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until n) bb.putShort(frame[i])
                out.write(bb.array())
                if (!speechStarted) {
                    leadFrames++
                    if (!manual && calibFrames < 25) { calib[(rms / 50) * 50] = (calib[(rms / 50) * 50] ?: 0) + 1; calibFrames++ }
                    if (!manual && calibFrames >= 25) {
                        // 70th percentile of calibration frame energies
                        var seen = 0
                        var p70 = 0
                        val target = (calibFrames * 0.7).toInt().coerceAtLeast(1)
                        for ((k, v) in calib) { seen += v; p70 = k; if (seen >= target) break }
                        threshold = (p70 * mult).toInt().coerceIn(250, 8000)
                        DebugLog.log(DebugLog.DICT, "live vad calibrated: p70=$p70 -> threshold=$threshold")
                    }
                    if (rms >= threshold) { speechStarted = true; silentFrames = 0 }
                    else if (leadFrames >= 80) {
                        DebugLog.log(DebugLog.DICT, "live vad: no speech in 8s (maxRms=$maxRms thr=$threshold)")
                        runCatching { rec.stop() }
                        return@withContext null
                    }
                } else {
                    if (rms >= threshold) { silentFrames = 0 }
                    else {
                        silentFrames++
                        if (silentFrames >= 12) break  // 1.2 s of silence sends
                    }
                }
            }
            runCatching { rec.stop() }
            val pcm = out.toByteArray()
            if (!speechStarted || pcm.size <= 44) return@withContext null
            val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()); h.putInt(pcm.size + 36)
            h.put("WAVE".toByteArray()); h.put("fmt ".toByteArray())
            h.putInt(16); h.putShort(1); h.putShort(1)
            h.putInt(rate); h.putInt(rate * 2)
            h.putShort(2); h.putShort(16)
            h.put("data".toByteArray()); h.putInt(pcm.size)
            h.array() + pcm
        } finally { rec.release() }
    }

    fun openDeleteDialog() = _state.update { it.copy(deleteDialog = true) }
    fun closeDeleteDialog() = _state.update { it.copy(deleteDialog = false) }
    fun openRoutines() {
        _state.update { it.copy(routinesOpen = true) }
        loadRoutines()
    }
    fun closeRoutines() = _state.update { it.copy(routinesOpen = false, routinesNote = null) }
    fun routinesNote(text: String) = _state.update { it.copy(routinesNote = text) }

    // ---- Artifacts (chat menu): official derives the list client-side from the
    // transcript (no server endpoint — verified). Scan runs on open; thumbnails
    // stream in from GET /api/media?path= (allowlisted image roots). ----
    fun openArtifacts() {
        _state.update { it.copy(artifactsOpen = true) }
        refreshArtifacts()
    }
    fun closeArtifacts() = _state.update {
        it.copy(artifactsOpen = false, artifactsNote = null)
    }
    fun artifactsNote(text: String) = _state.update { it.copy(artifactsNote = text) }
    /** Folder/"All Files" and row taps return to the chat (source conversation). */
    fun openChatFromArtifacts() = closeArtifacts()

    fun refreshArtifacts() {
        // Official parity (xf6.java + df.java case 7): Artifacts is SESSION-SCOPED —
        // session -> More -> Artifacts scans ONLY this session's transcript, fetched
        // oldest-first in pages of 500, hard-capped at 5000 raw rows.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val c = client ?: return@launch
            val chat = _state.value.chat
            if (!chat.open || chat.longId.isEmpty()) {
                _state.update { it.copy(artifacts = emptyList()) }
                return@launch
            }
            val sess = com.gravol.hermesclone.util.ArtifactSession(
                id = chat.longId, title = chat.title, preview = null,
                lastActive = null, startedAt = null,
            )
            val profile = chat.profile.ifEmpty { "default" }
            // Official parity: cumulative index survives server-side compaction.
            // Show the persisted index instantly, then merge this window's scan in.
            val cached = com.gravol.hermesclone.util.ArtifactIndex.load(
                getApplication(), profile, sess.id)
            _state.update {
                it.copy(artifacts = cached.sortedByDescending { a -> a.timestampMs })
            }
            val found = LinkedHashMap<String, com.gravol.hermesclone.util.Artifact>()
            for (a in cached) found[a.id] = a
            for (a in com.gravol.hermesclone.util.ArtifactExtractor.forSession(sess, profile) { off ->
                    runCatching { kotlinx.coroutines.runBlocking { c.artifactRowsPage(sess.id, off) }.getOrThrow() }
                        .getOrNull()
                }) {
                val prev = found[a.id]
                found[a.id] = if (prev != null && prev.timestampMs > a.timestampMs) prev else a
            }
            val list = found.values.sortedByDescending { it.timestampMs }
            android.util.Log.d("HMART", "SESSIONSCAN cached=" + cached.size + " merged=" + list.size)
            com.gravol.hermesclone.util.ArtifactIndex.save(getApplication(), profile, sess.id, list)
            _state.update { it.copy(artifacts = list) }
            loadArtifactThumbs(list)
        }
    }

    private fun loadArtifactThumbs(list: List<com.gravol.hermesclone.util.Artifact>) {
        val c = client ?: return
        val images = list.filter { it.kind == com.gravol.hermesclone.util.ArtifactKind.Image }
        if (images.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (art in images.take(40)) {
                if (_state.value.artifactThumbs.containsKey(art.id)) continue
                if (!_state.value.artifactsOpen) return@launch
                val bytes = c.mediaBytes(art.value) ?: continue
                val bmp = runCatching {
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull() ?: continue
                _state.update { it.copy(artifactThumbs = it.artifactThumbs + (art.id to bmp)) }
            }
        }
    }

    fun loadRoutines() {
        val client = client ?: return
        _state.update { it.copy(routinesLoading = true) }
        viewModelScope.launch {
            client.fetchCronJobs().onSuccess { jobs ->
                // official order: next_run_at asc, paused/completed (null next) first
                val sorted = jobs.sortedWith(
                    compareBy({ it.nextRunAt ?: -1L }, { it.name.lowercase() })
                )
                _state.update { it.copy(routines = sorted, routinesLoading = false) }
            }.onFailure {
                _state.update { it.copy(routinesLoading = false) }
            }
        }
    }

    fun openArchived() = _state.update { it.copy(archivedOpen = true) }
    fun closeArchived() = _state.update { it.copy(archivedOpen = false) }

    // ---- vc49 item 5: dedicated "more sessions" page + select mode ----

    fun openMoreSessions(profile: String) {
        _state.update { it.copy(moreSessions = MoreSessionsState(open = true, profile = profile)) }
        loadMoreSessionsPage(0, replace = true)
    }
    fun closeMoreSessions() = _state.update { it.copy(moreSessions = MoreSessionsState()) }

    fun loadMoreSessionsPage(page: Int, replace: Boolean) {
        val c = client ?: return
        val ms = _state.value.moreSessions
        if (ms.loading) return
        _state.update { it.copy(moreSessions = ms.copy(loading = true)) }
        viewModelScope.launch {
            c.sessions(ms.profile, page * GatewayClient.PAGE_SIZE, excludeSourcesNow()).onSuccess { p ->
                _state.update { st ->
                    val m = st.moreSessions
                    val merged = if (replace) p.sessions else (m.sessions + p.sessions).distinctBy { it.id }
                    st.copy(moreSessions = m.copy(
                        sessions = merged, total = p.total ?: m.total,
                        loadedPages = if (replace) 1 else m.loadedPages + 1,
                        loading = false,
                    ))
                }
            }.onFailure {
                _state.update { st -> st.copy(moreSessions = st.moreSessions.copy(loading = false)) }
            }
        }
    }

    fun moreSessionsFilterSheet(name: String?) = _state.update {
        it.copy(moreSessions = it.moreSessions.copy(filterSheet = name))
    }
    fun setMoreFilterShow(v: Int) = _state.update {
        it.copy(moreSessions = it.moreSessions.copy(filterShow = v, filterSheet = null))
    }
    fun setMoreFilterProject(p: String?) = _state.update {
        it.copy(moreSessions = it.moreSessions.copy(filterProject = p, filterSheet = null))
    }
    fun toggleMoreGroupByProject() = _state.update {
        it.copy(moreSessions = it.moreSessions.copy(groupByProject = !it.moreSessions.groupByProject))
    }
    fun enterMoreSelectMode() = _state.update {
        it.copy(moreSessions = it.moreSessions.copy(selectMode = true, filterSheet = null))
    }
    fun exitMoreSelectMode() = _state.update {
        it.copy(moreSessions = it.moreSessions.copy(selectMode = false, selected = emptySet()))
    }
    fun toggleMoreSelection(id: String) = _state.update {
        val sel = it.moreSessions.selected
        it.copy(moreSessions = it.moreSessions.copy(
            selected = if (id in sel) sel - id else sel + id,
        ))
    }
    fun selectAllMoreSessions() = _state.update { st ->
        val m = st.moreSessions
        st.copy(moreSessions = m.copy(selected = m.sessions.map { it.id }.toSet()))
    }

    /** Bulk archive — session.archive VERIFIED with the LONG id ({session_id:<long>, profile}
     *  -> {archived:true, session_key}); short id answers 4001 "session not found". */
    fun bulkArchiveMore() {
        val m = _state.value.moreSessions
        val rows = m.sessions.filter { it.id in m.selected }
        if (rows.isEmpty()) return
        exitMoreSelectMode()
        viewModelScope.launch {
            val w = ws ?: return@launch
            var done = 0
            for (row in rows) {
                runCatching {
                    w.rpc("session.archive", buildJsonObject {
                        put("session_id", row.id)
                        put("archived", true)
                        if (row.profile.isNotBlank()) put("profile", row.profile)
                    })
                }.onSuccess { done++ }
            }
            // drop from both the page and the home roster
            _state.update { st ->
                val ids = rows.map { it.id }.toSet()
                st.copy(
                    moreSessions = st.moreSessions.copy(
                        sessions = st.moreSessions.sessions.filterNot { it.id in ids },
                        total = st.moreSessions.total?.let { it - rows.size },
                    ),
                    groups = st.groups.mapValues { (_, g) ->
                        g.copy(sessions = g.sessions.filterNot { it.id in ids })
                    },
                    archived = (st.archived + rows).sortedByDescending { it.updatedAt ?: 0L },
                    toast = if (done > 0) "$done conversation${if (done == 1) "" else "s"} archived" else "Archive failed",
                )
            }
            autoClearToast()
        }
    }

    fun showToast(msg: String) {
        _state.update { it.copy(toast = msg) }
        autoClearToast()
    }

    private fun autoClearToast() {
        viewModelScope.launch {
            kotlinx.coroutines.delay(2400)
            _state.update { it.copy(toast = null) }
        }
    }

    fun newSession(profile: String, agentLanding: Boolean = false) {
        val w = ws ?: return
        viewModelScope.launch {
            val res = runCatching {
                // session.create — VERIFIED params + result {session_id:<short>, stored_session_id:<long>}
                w.rpc("session.create", buildJsonObject {
                    if (profile.isNotBlank()) put("profile", profile)
                    put("source", "gui")
                    put("close_on_disconnect", false)
                    put("hidden", false)
                    put("follow_profile_config", false)
                })
            }.getOrNull() as? JsonObject
            loadPage(profile, 0, replace = true)
            val short = res?.get("session_id")?.jsonPrimitive?.contentOrNull
            val longId = res?.get("stored_session_id")?.jsonPrimitive?.contentOrNull
            if (longId != null) {
                if (!short.isNullOrBlank()) liveIdMap[short] = longId
                openChat(SessionRow(longId, "New session", null), profile, short, agentLanding)
            }
        }
    }


    // ---------------------------------------------------------------- chat (phase 2)

    /**
     * Open a session in the chat surface.
     * History: GET /api/sessions/<long id>/messages?limit=24&order=latest (VERIFIED live 2026-11-24:
     *   {session_id, profile, messages:[{id:int, role, content, tool_call_id, tool_calls:[...]}], pagination})
     * Subscribe: session.resume with the LONG id (VERIFIED capture: session_id:"20261015_193455_75aad0",
     *   defer_history:true, omit_messages:true, close_on_disconnect:false) —
     *   result carries session_id (SHORT live id), session_key, running, status, info{model,title,...}.
     */
    fun openChat(row: SessionRow, profile: String, shortId: String? = null, agentLanding: Boolean = false) {
        streamTurnId = null; streamSeg = 0; streamSegOffset = 0L // vc131: fresh turn identity
        resetStreamBuffers() // vc135: drop any buffered deltas from the previous chat
        _state.update {
            it.copy(chat = ChatState(
                open = true, longId = row.id, profile = profile,
                title = row.title, shortId = shortId, loading = true, agentLanding = agentLanding,
                row = row,
                queued = restoreQueue(row.id),
            ))
        }
        WatchedChat.onChatOpen(row.id) // vc101: this chat is now the watched one
        val c = client ?: return
        viewModelScope.launch {
            c.messages(row.id).onSuccess { msgs ->
                lastChatFetchMs = System.currentTimeMillis() // vc84
                _state.update { st -> st.copy(chat = st.chat.copy(
                    messages = withSlashOverlay(msgs, row.id), loading = false)) }
            }.onFailure { e ->
                // a brand-new session has no persisted history yet -> 404 is normal, not an error
                val is404 = e.message?.contains("404") == true
                _state.update { st -> st.copy(chat = st.chat.copy(
                    loading = false,
                    error = if (is404 && st.chat.messages.isEmpty()) null else "history: ${e.message}",
                )) }
            }
            val w = ws ?: run {
                _state.update { st -> st.copy(chat = st.chat.copy(error = "not connected")) }
                return@launch
            }
            runCatching {
                w.rpc("session.resume", buildJsonObject {
                    put("session_id", row.id)
                    if (profile.isNotBlank()) put("profile", profile)
                    put("defer_history", true)
                    put("omit_messages", true)
                    // close_on_disconnect REMOVED: forbidden by the gateway's canonical
                    // resume contract -> 4001 invalid_params (verified 2026-12-10).
                }) as? JsonObject
            }.onSuccess { res ->
                if (res == null) return@onSuccess
                val short = res["session_id"]?.jsonPrimitive?.contentOrNull
                val info = res["info"] as? JsonObject
                if (!short.isNullOrBlank()) liveIdMap[short] = row.id
                // vc98: resume returns the lever snapshot in `info` (VERIFIED server
                // methods_session.py:940 — _session_info rides the response, no event).
                if (info != null) {
                    val lv = parseLevers(info)
                    short?.let { sessionLevers[it] = lv }
                    sessionLevers[row.id] = lv
                    if (lv.reasoningEffort.isNotBlank() && lv.reasoningEffort != "none")
                        lastReasoningLevel = lv.reasoningEffort
                    _state.update { st -> if (st.modelSheet.open) st.copy(
                        modelSheet = st.modelSheet.copy(levers = lv)) else st }
                }
                _state.update { st -> st.copy(chat = st.chat.copy(
                    shortId = short ?: st.chat.shortId,
                    model = (info?.get("model") as? JsonPrimitive)?.contentOrNull ?: st.chat.model,
                    provider = (info?.get("provider") as? JsonPrimitive)?.contentOrNull ?: st.chat.provider,
                    title = (info?.get("title") as? JsonPrimitive)?.contentOrNull ?: st.chat.title,
                    currentCwd = (info?.get("cwd") as? JsonPrimitive)?.contentOrNull ?: st.chat.currentCwd,
                    // re-opened onto a live turn: elapsed base starts now (true turn start not
                    // on the wire — resume only says running:true; timer base is our guess)
                    workingSinceMs = if ((res["running"] as? JsonPrimitive)?.booleanOrNull == true)
                        System.currentTimeMillis() else st.chat.workingSinceMs,
                    running = (res["running"] as? JsonPrimitive)?.booleanOrNull == true || st.chat.running,
                )) }
                // vc136: fetch the ctx breakdown on open so the composer's ctx dot and the
                // settings sheet show real numbers right away (was: sheet-only fetch, so the
                // dot never appeared until a usage event or opening the sheet).
                fetchContextBreakdown()
                // Phase 3: re-arm unanswered approval/clarify cards. VERIFIED (server source
                // methods_session.py:2288 + server_requests.py): session.events.since returns
                // open_requests=[{id,method,params}] for still-unanswered srqs; approval/clarify
                // are replayable; params carry session_id (short) + the original fields.
                if (!short.isNullOrBlank()) runCatching {
                    val since = w.rpc("session.events.since", buildJsonObject {
                        put("session_id", short)
                        put("last_seen", 0L)
                    }) as? JsonObject
                    (since?.get("open_requests") as? JsonArray)?.forEach { el ->
                        if (el is JsonObject) {
                            val rid = (el["id"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                            val rmethod = (el["method"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                            addPendingSrq(rid, rmethod, el["params"] as? JsonObject ?: JsonObject(emptyMap()))
                        }
                    }
                }
            }.onFailure { e ->
                _state.update { st -> st.copy(chat = st.chat.copy(error = "resume: ${e.message}")) }
            }
        }
    }

    fun closeChat() {
        val closing = _state.value.chat.longId
        streamTurnId = null; streamSeg = 0; streamSegOffset = 0L // vc131: fresh turn identity
        resetStreamBuffers() // vc135: drop any buffered deltas — they belong to the closing chat
        _state.update { it.copy(chat = ChatState()) }
        WatchedChat.onChatClose(closing) // vc101: clear only if this was the watched chat
    }

    /** vc84: ChatScreen's scroll tracker reports follow-intent transitions here (only on
     *  change — this is a per-layout-pass hot path, never call it unconditionally). */
    fun setChatAtBottom(atBottom: Boolean) {
        if (_state.value.chat.atBottom == atBottom) return
        _state.update { st -> st.copy(chat = st.chat.copy(atBottom = atBottom)) }
    }

    /** vc84: timestamp of the last chat-history fetch, so a foreground resume that lands
     *  right after openChat's fetch (or a manual pull-to-refresh) doesn't double-fetch. */
    private var lastChatFetchMs = 0L

    /** vc84: returning to the app (or to a still-open chat) used to leave the transcript
     *  stale until a manual pull-to-refresh — if the socket died or the app was
     *  backgrounded, message.complete never arrived and nothing refetched (Jeff 2026-11-29).
     *  Refetch silently; replace WITHOUT resyncTick bump unless the reader is at the bottom
     *  (streaming rows keep their own follow path; a bump mid-read is the jump bug). */
    fun refreshChatOnResume() {
        val chat = _state.value.chat
        if (!chat.open || chat.loading || chat.messages.isEmpty() || chat.longId.isBlank()) return
        if (System.currentTimeMillis() - lastChatFetchMs < 5_000) return
        val c = client ?: return
        val longId = chat.longId
        viewModelScope.launch {
            c.messages(longId).onSuccess { msgs ->
                if (_state.value.chat.longId != longId) return@onSuccess
                lastChatFetchMs = System.currentTimeMillis()
                _state.update { st -> st.copy(chat = st.chat.copy(
                    messages = withSlashOverlay(msgs, longId),
                    error = null,
                    resyncTick = if (st.chat.atBottom) st.chat.resyncTick + 1 else st.chat.resyncTick,
                )) }
            }.onFailure { /* keep the transcript we have; next resume retries */ }
        }
    }

    /** vc84: coalesce the sessions.changed / message.complete reload fan-out. Every event
     *  used to fire an immediate full-page reload per loaded profile — a busy gateway
     *  (any session anywhere, including other clients') produced a full-roster dump every
     *  few seconds while idle (VERIFIED 2026-11-29). Pull-to-refresh stays immediate. */
    private val profileReloadJobs = HashMap<String, Job>()
    private fun scheduleProfileReload(profile: String, delayMs: Long = 1_200) {
        profileReloadJobs.remove(profile)?.cancel()
        profileReloadJobs[profile] = viewModelScope.launch {
            delay(delayMs)
            profileReloadJobs.remove(profile)
            loadPage(profile, 0, replace = true)
        }
    }


    // ---- vc57 slash commands (official parity, VERIFIED 2026-11-28 on official 1.0.0-54) ----
    // Slash text NEVER reaches prompt.submit: the official app intercepts it locally and
    // renders pills/output itself. Output rows live in a per-session in-memory overlay —
    // they survive back-nav/reopen (merged back onto server history) but die on app kill,
    // exactly like the official.

    /** longId -> ephemeral slash rows for the current process lifetime */
    private val slashOverlays = HashMap<String, List<ChatMsg>>()

    /** vc83: longId -> ephemeral review.summary "Memory updates" note rows (same lifetime
     *  rules as slashOverlays: survive reopen, die on app kill — not in server history). */
    private val memoryNoteOverlays = HashMap<String, List<ChatMsg>>()

    // vc99: merge overlays into the transcript BY TIMESTAMP. They used to be appended
    // unconditionally, so every resync (turn end, background refetch, reopen) re-pinned old
    // /reasoning output + memory notes BELOW all newer messages (Jeff 2026-12-03 screenshot:
    // 18:19 /reasoning rows rendered under an 18:39 reply). Ties keep server-row-first order
    // (strict <), so a command pill and its output still land after their same-second server row.
    private fun withSlashOverlay(msgs: List<ChatMsg>, longId: String): List<ChatMsg> {
        val overlays = ((slashOverlays[longId] ?: emptyList()) + (memoryNoteOverlays[longId] ?: emptyList()))
            .sortedBy { it.ts ?: Long.MAX_VALUE }  // merge assumes ascending ts; the two lists interleave
        if (overlays.isEmpty()) return msgs
        val out = ArrayList<ChatMsg>(msgs.size + overlays.size)
        var i = 0
        for (m in msgs) {
            while (i < overlays.size && (overlays[i].ts ?: Long.MAX_VALUE) < (m.ts ?: Long.MAX_VALUE))
                out += overlays[i++]
            out += m
        }
        while (i < overlays.size) out += overlays[i++]
        return out.distinctBy { it.key }
    }

    /** commands.catalog cache (popup badges + /help). Cleared on disconnect via ws=null. */
    private var slashCatalog: com.gravol.hermesclone.util.SlashCatalog? = null

    private suspend fun ensureSlashCatalog(profile: String): com.gravol.hermesclone.util.SlashCatalog? {
        slashCatalog?.let { return it }
        val w = ws ?: return null
        val res = runCatching {
            w.rpc("commands.catalog", buildJsonObject {
                if (profile.isNotBlank()) put("profile", profile)
            }) as? JsonObject
        }.getOrNull()
        return com.gravol.hermesclone.util.SlashCommands.parseCatalog(res)
            .also { slashCatalog = it }
    }

    /** complete.slash for the composer popup (VERIFIED server: {items:[{text,display,meta,kind}],
     *  replace_from}); session_id scopes project skills, profile scopes a session-less draft. */
    suspend fun slashCompletions(text: String): Pair<List<com.gravol.hermesclone.util.SlashItem>, Int?> {
        val w = ws ?: return emptyList<com.gravol.hermesclone.util.SlashItem>() to null
        val chat = _state.value.chat
        val res = runCatching {
            w.rpc("complete.slash", buildJsonObject {
                put("text", text)
                chat.shortId?.let { put("session_id", it) }
                if (chat.profile.isNotBlank()) put("profile", chat.profile)
            }) as? JsonObject
        }.getOrNull()
        return com.gravol.hermesclone.util.SlashCommands.parseCompletions(res)
    }

    fun slashCategoryBadge(name: String): String? =
        slashCatalog?.commandCategories?.get("/${name.lowercase()}")?.uppercase()

    /** Official /help layout puts skills under their own header; make sure the catalog is
     *  warm for popup badges without blocking the popup itself. */
    fun warmSlashCatalog() {
        if (slashCatalog != null) return
        viewModelScope.launch { ensureSlashCatalog(_state.value.chat.profile) }
    }

    // TUI slash output can carry ANSI SGR sequences; the card renderer is plain text.
    private val ansiRegex = Regex("\u001B\\[[;\\d]*[ -/]*[@-~]")
    private fun stripAnsi(s: String) = ansiRegex.replace(s, "")

    private fun handleSlash(text: String, name: String) {
        val chat = _state.value.chat
        val uid = System.currentTimeMillis()
        val agentName = if (chat.profile.isBlank() || chat.profile == "default") "Hermes" else chat.profile
        fun appendRows(vararg rows: ChatMsg) {
            _state.update { st ->
                val msgs = st.chat.messages + rows.toList()
                slashOverlays[st.chat.longId] = msgs.filter { it.local }
                st.copy(chat = st.chat.copy(messages = msgs))
            }
        }
        fun pill() = ChatMsg("sl-u$uid", "user", text, ts = System.currentTimeMillis() / 1000, local = true)
        fun out(body: String) = ChatMsg("sl-a$uid", "assistant", body, ts = System.currentTimeMillis() / 1000, local = true)
        when (name) {
            // /new = blank slate. The old branch cleared only the local transcript but
            // kept chat.shortId/longId, so the next send went to the OLD session and
            // the history resync reloaded the old transcript ("reverts to the old
            // session", Jeff 2026-12-01). Official semantics: next message mints a
            // session; our sessions are minted at hero open, so route /new through the
            // same newSession() the New-chat FAB uses (same profile, blank chat).
            "new" -> newSession(chat.profile)
            "model" -> appendRows(pill(), out(com.gravol.hermesclone.util.SlashCommands.modelMarkdown(chat.model, chat.provider)))
            "history" -> appendRows(pill(), out(com.gravol.hermesclone.util.SlashCommands.historyMarkdown(chat.messages, agentName)))
            // vc58: /usage — official card; vc136: fed by session.stats (session.usage is
            // -32601 on the app transport since the 2026-12-10 gateway update). Map the
            // canonical counter names back to the legacy card keys usageMarkdown reads.
            "usage" -> viewModelScope.launch {
                val short = chat.shortId
                val usage = if (short != null && ws != null) runCatching {
                    val st = ws!!.rpc("session.stats", buildJsonObject {
                        put("session_id", short)
                    }) as? JsonObject ?: return@runCatching null
                    buildJsonObject {
                        put("model", st["model"] ?: JsonPrimitive(""))
                        put("input", st["input_tokens"] ?: JsonPrimitive(0))
                        put("output", st["output_tokens"] ?: JsonPrimitive(0))
                        put("reasoning", st["reasoning_tokens"] ?: JsonPrimitive(0))
                        put("prompt", st["prompt_tokens"] ?: JsonPrimitive(0))
                        put("completion", st["completion_tokens"] ?: JsonPrimitive(0))
                        put("total", st["total_tokens"] ?: JsonPrimitive(0))
                        put("calls", st["api_calls"] ?: JsonPrimitive(0))
                        put("context_used", st["context_tokens"] ?: JsonPrimitive(0))
                        put("context_max", st["config_context_length"] ?: st["context_length"] ?: JsonPrimitive(0))
                        put("compressions", st["compression_count"] ?: JsonPrimitive(0))
                    }
                }.getOrNull() else null
                appendRows(pill(), out(com.gravol.hermesclone.util.SlashCommands
                    .usageMarkdown(usage, chat.model, chat.row?.messageCount)))
            }
            "help" -> viewModelScope.launch {
                val cat = ensureSlashCatalog(chat.profile)
                appendRows(pill(), out(if (cat != null)
                    com.gravol.hermesclone.util.SlashCommands.helpMarkdown(cat)
                else "```\nCommand catalog unavailable.\n```"))
            }
            // vc129: /stop and /reset have no gateway slash handler (stop is only an
            // escape-hatch flag in _ESCAPE_HATCHES; reset is a session MUTATION, not a
            // catalog command), so the catalog gate below refuses both as unknown.
            // Wire them to the primitives that do exist: /stop -> the fenced interrupt
            // behind the Stop button; /reset -> session.mutate operation=reset with the
            // revision/generation fence, then re-resume the session so the UI shows the
            // cleared transcript.
            "stop" -> {
                appendRows(pill())
                stopTurn()
            }
            "reset" -> viewModelScope.launch {
                val short = chat.shortId
                val w = ws
                if (short == null || w?.isOpen != true) {
                    appendRows(pill(), out("```\nNo active session — nothing to reset.\n```"))
                    return@launch
                }
                val res = runCatching {
                    val c = client ?: error("gateway not connected")
                    val fence = c.mutationFence(short, chat.profile)
                        ?: error("session revision unavailable; reopen the chat")
                    w.rpc("session.mutate", buildJsonObject {
                        put("session_id", short)
                        if (chat.profile.isNotBlank()) put("profile", chat.profile)
                        put("request_id", java.util.UUID.randomUUID().toString())
                        put("expected_revision", fence.first)
                        put("expected_generation", fence.second)
                        put("operation", "reset")
                        putJsonObject("payload") {}
                    })
                }
                res.onSuccess {
                    appendRows(pill(), out("```\nSession context reset.\n```"))
                    openChatById(chat.longId, chat.profile, null)
                }.onFailure { e ->
                    appendRows(pill(), out("```\nReset failed: ${e.message}\n```"))
                }
            }
            // vc62: EVERY other catalog command now works like the official app —
            // VERIFIED from official smali (vei.smali: "slash.exec"+"command.dispatch")
            // and live /context capture 2026-11-28: official sends slash.exec
            // {command, session_id} and renders the returned {output} verbatim in a
            // monospace card; skill/plugin commands return JSON-RPC 4018 and the
            // official falls back to command.dispatch {name, arg, session_id}.
            else -> viewModelScope.launch {
                val cmd = text.trim()
                val base = cmd.removePrefix("/").trim()
                val cmdName = base.substringBefore(' ')
                val arg = base.substringAfter(' ', "")
                // Unknown commands never hit the wire (official unknown card, VERIFIED vc57)
                val cat = ensureSlashCatalog(chat.profile)
                if (cat != null && !cat.commandCategories.containsKey("/${cmdName.lowercase()}")
                    && cat.skills.none { it.first.equals("/$cmdName", ignoreCase = true) }) {
                    appendRows(pill(), out(com.gravol.hermesclone.util.SlashCommands.unknownMarkdown(cmdName)))
                    return@launch
                }
                val short = chat.shortId
                if (short == null) {
                    appendRows(pill(), out("```\nNo active session yet — send a message first.\n```"))
                    return@launch
                }
                val params = { m: String -> buildJsonObject {
                    if (m == "slash.exec") put("command", cmd) else { put("name", cmdName); put("arg", arg) }
                    put("session_id", short)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                } }
                val res = try {
                    // compress/insights/retry can run long — 120s like the TUI, not 10s
                    Result.success<JsonElement?>(ws!!.rpc("slash.exec", params("slash.exec"), 120_000))
                } catch (ex: com.gravol.hermesclone.net.WsClient.RpcException) {
                    if (ex.code == 4018) try {
                        Result.success<JsonElement?>(ws!!.rpc("command.dispatch", params("command.dispatch"), 120_000))
                    } catch (e2: Exception) { Result.failure(e2) }
                    else Result.failure<JsonElement?>(ex)
                } catch (ex: Exception) { Result.failure(ex) }
                // VERIFIED official 2026-11-28 (/sherlock on 1.0.0-54): skill dispatch
                // renders NOTHING but the pill, then runs a normal agent turn with the
                // skill's scaffold message (server stores it display_kind=hidden).
                val skillMsg = (res.getOrNull() as? JsonObject)
                    ?.takeIf { (it["type"] as? JsonPrimitive)?.contentOrNull == "skill" }
                    ?.get("message")?.jsonPrimitive?.contentOrNull
                if (skillMsg != null) {
                    appendRows(pill())
                    sendPrompt(skillMsg, showUserRow = false)
                    return@launch
                }
                val body = res.fold(
                    onSuccess = { el ->
                        val output = (el as? JsonObject)?.get("output")?.jsonPrimitive?.contentOrNull
                        "```\n${stripAnsi(output ?: "(no output)")}\n```"
                    },
                    onFailure = { ex -> "```\n${ex.message ?: "command failed"}\n```" },
                )
                appendRows(pill(), out(body))
            }
        }
    }

    /** prompt.submit — VERIFIED capture: session_id is the SHORT live id, surface "hermes-android".
     *  vc49 queue (VERIFIED live 2026-11-26): while a turn runs the official does NOT submit —
     *  a direct prompt.submit mid-turn returns {status:"redirected"} — it collects the prompt in
     *  a client-side queue (official ChatQueuedPrompt) shown in a queue bar, flushes it when the
     *  turn settles, and offers "Steer current task" via session.steer -> {status:"queued"}. */
    // ---- vc69: composer dictation. VERIFIED 2026-11-28: Android SpeechRecognizer is
    // dead on GrapheneOS ("no selected voice recognition service" — the official app's
    // own mic fails there too), so we record 16 kHz mono PCM locally and transcribe on
    // the gateway via voice.transcribe (faster-whisper medium; piper->whisper
    // round-trip returned the exact sentence). ----

    @Volatile private var dictationStop = false
    @Volatile private var dictationCancel = false

    // ── vc71: Debug screen report builder ─────────────────────────────────────
    /** Build the plain-text debug export. Sections = chosen keys; safe to share —
     *  gateway passwords masked, no raw payloads, no audio. */
    fun debugReport(sections: Set<String>): String = buildString {
        val ctx = getApplication<Application>()
        val pkg = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        }.getOrNull()
        appendLine("Hermex4 debug report — ${java.util.Date()}")
        appendLine("app ${pkg?.versionName ?: "?"} (${pkg?.let { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it) } ?: 0}) · " +
            "android ${android.os.Build.VERSION.SDK_INT} · ${android.os.Build.MODEL}")
        appendLine()
        for (key in sections.sorted()) {
            appendLine("===== ${key.uppercase()} =====")
            appendLine(sectionBody(key))
            appendLine()
        }
    }.trimEnd() + "\n"

    private fun sectionBody(key: String): String = when (key) {
        "state" -> runCatching {
            val st = _state.value
            buildString {
                appendLine("phase=${st.phase} status='${st.statusText}' error=${st.error}")
                appendLine("gateway=${st.activeGateway?.baseUrl ?: "-"} user=${st.activeGateway?.username ?: "-"}")
                appendLine("profiles=${st.profiles.map { it.name }}")
                appendLine("working=${st.working.sorted()}")
                appendLine("workingSince=${st.workingSince.entries.joinToString { "${it.key}+${(System.currentTimeMillis() - it.value) / 1000}s" }}")
                // vc137: heap ring — what the heap looked like over the last ~30 min.
                appendLine("heapTrace:")
                HeapTrace.dump(60).forEach { appendLine("  $it") }
                appendLine("selectedProfile=${st.selectedProfile} query='${st.query}'")
                appendLine("groups=" + st.groups.entries.joinToString { "${it.key}:${it.value.sessions.size}rows" })
                appendLine("chat=${st.chat.longId ?: st.chat.shortId ?: "-"} model=${st.chat.model} provider=${st.chat.provider} msgs=${st.chat.messages.size} streaming=${st.chat.streaming != null}")
                appendLine("dictation phase=${st.dictationPhase} secs=${st.dictationSeconds} pending=${st.pendingDictation?.length ?: 0}chars")
                appendLine("pendingSrqs=${st.pendingSrqs.size} pinned=${st.pinnedIds.size} archived=${st.archived.size}")
                appendLine("sourceCounts=${st.sourceCounts}")
                appendLine("ws.isOpen=${ws?.isOpen}")
            }
        }.getOrElse { "FAILED: $it" }
        "ws" -> DebugLog.dump(DebugLog.WS)
        "rpc" -> DebugLog.dump(DebugLog.RPC)
        "dictation" -> DebugLog.dump(DebugLog.DICT)
        "app" -> DebugLog.dump(DebugLog.APP)
        "sessions" -> runCatching {
            _state.value.groups.values.flatMap { it.sessions }
                .distinctBy { it.id }
                .joinToString("\n") { "${it.profile}/${it.id.take(12)} pinned=${it.serverPinned} " +
                    "archived=${it.archived} msgs=${it.messageCount ?: "-"} '${it.title.take(60)}'" }
                .ifBlank { "(no rows loaded)" }
        }.getOrElse { "FAILED: $it" }
        "settings" -> runCatching {
            val pwRe = Regex("(\"password\"\\s*:\\s*)\"[^\"]*\"")
            buildString {
                for ((name, p) in listOf(
                    "hm_local" to localPrefs, "hm_chat" to chatPrefsStore, "gateways" to prefs,
                )) {
                    appendLine("[$name]")
                    p.all.entries.sortedBy { it.key.toString() }.forEach {
                        var v = it.value.toString()
                        if (name == "gateways") {
                            // the whole entry is one JSON blob — mask the password FIELD
                            v = v.replace(pwRe, "$1\"***\"")
                        }
                        // vc77: any secret-shaped key (password/token) is masked in EVERY
                        // store — the ntfy bearer token (ntfy_token) must never be exported.
                        // Same rule as NtfyConfig.maskSecret (unit-tested with a
                        // conspicuously synthetic fixture — see NtfyConfigTest).
                        appendLine("  ${it.key} = ${com.gravol.hermesclone.model.NtfyConfig.maskSecret(
                            it.key.toString(), v)}")
                    }
                }
            }
        }.getOrElse { "FAILED: $it" }
        "gateways" -> runCatching {
            _state.value.gateways.joinToString("\n") {
                "${it.id} ${it.baseUrl} user=${it.username} password=${if (it.password.isNotEmpty()) "***" else "(empty)"}"
            }.ifBlank { "(none saved)" }
        }.getOrElse { "FAILED: $it" }
        "logcat" -> runCatching {
            val p = Runtime.getRuntime().exec(
                arrayOf("logcat", "-d", "-v", "time", "--pid=${android.os.Process.myPid()}"))
            p.inputStream.bufferedReader().readText().takeLast(400_000)
        }.getOrElse { "FAILED: $it" }
        "crashes" -> runCatching {
            val dir = File(getApplication<Application>().filesDir, "crash")
            dir.listFiles()?.sortedByDescending { it.name }
                ?.joinToString("\n\n") { "----- ${it.name} -----\n${it.readText()}" }
                ?.ifBlank { "(none)" } ?: "(none)"
        }.getOrElse { "FAILED: $it" }
        else -> "(unknown section)"
    }

    fun clearDebugLogs() {
        DebugLog.clear()
        runCatching { File(getApplication<Application>().filesDir, "crash")
            .listFiles()?.forEach { it.delete() } }
    }

    /** Line counts per ring section for the Debug screen (−1 = not a ring). */
    fun debugLineCount(key: String): Int = when (key) {
        "ws" -> DebugLog.size(DebugLog.WS)
        "rpc" -> DebugLog.size(DebugLog.RPC)
        "dictation" -> DebugLog.size(DebugLog.DICT)
        "app" -> DebugLog.size(DebugLog.APP)
        else -> -1
    }

    val appContext: android.content.Context get() = getApplication()

    fun startDictation() {
        if (_state.value.dictationPhase != DictationPhase.IDLE) {
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.DICT, "start ignored (phase != IDLE)")
            return
        }
        if (ws?.isOpen != true) {
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.DICT, "start refused: ws closed")
            _state.update { it.copy(toast = "not connected — can't dictate") }
            autoClearToast(); return
        }
        com.gravol.hermesclone.util.DebugLog.log(
            com.gravol.hermesclone.util.DebugLog.DICT, "start: recording begin")
        dictationStop = false; dictationCancel = false
        viewModelScope.launch {
            val wav = runCatching { recordWavPcm16() }
                .onFailure {
                    com.gravol.hermesclone.util.DebugLog.log(
                        com.gravol.hermesclone.util.DebugLog.DICT,
                        "record FAILED: ${it::class.simpleName}: ${it.message}")
                    _state.update { it.copy(dictationPhase = DictationPhase.IDLE, dictationSeconds = 0) }
                    _state.update { it.copy(toast = "mic unavailable") }; autoClearToast()
                }.getOrNull() ?: return@launch
            com.gravol.hermesclone.util.DebugLog.log(
                com.gravol.hermesclone.util.DebugLog.DICT,
                "recorded ${wav.size}B (${_state.value.dictationSeconds}s) cancel=$dictationCancel")
            if (dictationCancel || wav.size <= 44) {
                _state.update { it.copy(dictationPhase = DictationPhase.IDLE, dictationSeconds = 0) }
                return@launch
            }
            _state.update { it.copy(dictationPhase = DictationPhase.TRANSCRIBING) }
            // vc128: voice.transcribe RPC removed by the 2026-12-10 gateway update;
            // transcription now rides POST /api/audio/transcribe (GatewayClient).
            val result = runCatching {
                val c = client ?: error("offline")
                c.transcribeAudio(wav, _state.value.chat.profile)
            }
            _state.update { it.copy(dictationPhase = DictationPhase.IDLE, dictationSeconds = 0) }
            result.onSuccess { transcript ->
                com.gravol.hermesclone.util.DebugLog.log(
                    com.gravol.hermesclone.util.DebugLog.DICT,
                    "transcribe ok: ${transcript.length} chars")
                if (transcript.isNotBlank()) {
                    _state.update { it.copy(pendingDictation = transcript) }
                } else {
                    _state.update { it.copy(toast = "Didn't catch that — try again") }
                    autoClearToast()
                }
            }.onFailure {
                com.gravol.hermesclone.util.DebugLog.log(
                    com.gravol.hermesclone.util.DebugLog.DICT,
                    "transcribe FAILED: ${it::class.simpleName}: ${it.message}")
                _state.update { it.copy(toast = "Transcription failed") }; autoClearToast()
            }
        }
    }

    // vc90: Live Mode VAD tuning — persisted; applies from the next capture.
    fun toggleLiveTune() { _state.update { it.copy(liveTuneOpen = !it.liveTuneOpen) } }
    fun setLiveVadManual(on: Boolean) {
        _state.update { it.copy(liveVadManual = on) }
        appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("live_vad_manual", on).apply()
    }
    fun setLiveVadThr(v: Int) {
        val c = v.coerceIn(200, 10000)
        _state.update { it.copy(liveVadThr = c) }
        appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
            .edit().putInt("live_vad_thr", c).apply()
    }
    fun setLiveVadMult(v: Float) {
        val c = v.coerceIn(1.5f, 6f)
        _state.update { it.copy(liveVadMult = c) }
        appContext.getSharedPreferences("hermex_clone", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("live_vad_mult", c).apply()
    }

    /** Tap stop: finish the capture and transcribe it. */
    fun stopDictation() { dictationStop = true }

    /** Long-press / cancel: discard the capture, no round trip. */
    fun cancelDictation() { dictationCancel = true; dictationStop = true }

    fun consumePendingDictation() { _state.update { it.copy(pendingDictation = null) } }

    private suspend fun recordWavPcm16(): ByteArray = withContext(Dispatchers.IO) {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minBuf > 0) { "no audio input" }
        if (appContext.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            throw SecurityException("Microphone permission is required")
        // vc89: VOICE_COMMUNICATION (not raw MIC) — HAL noise suppression + AGC
        // tuned for speech. Driving report: road noise (rms ~2000) sat above the
        // send threshold, so pause-detection never fired and recordings ran to
        // the cap. NS pulls broadband noise down relative to voice.
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, minBuf * 4).also {
                if (it.state == 0) { it.release(); throw IllegalStateException("vc init") }
            }
        } catch (_: Exception) {
            AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, minBuf * 4)
        }
        try {
            check(rec.state != 0) { "mic init failed" }  // 0 = RECORDSTATE_UNINITIALIZED
            val out = java.io.ByteArrayOutputStream()
            val frame = ShortArray(1600)  // exactly 100 ms @ 16 kHz
            rec.startRecording()
            _state.update { it.copy(dictationPhase = DictationPhase.RECORDING, dictationSeconds = 0) }
            val start = System.currentTimeMillis()
            while (!dictationStop && System.currentTimeMillis() - start < 120_000L) {
                val n = rec.read(frame, 0, frame.size)
                if (n > 0) {
                    val bb = java.nio.ByteBuffer.allocate(n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until n) bb.putShort(frame[i])
                    out.write(bb.array())
                    _state.update { st ->
                        st.copy(dictationSeconds = ((System.currentTimeMillis() - start) / 1000).toInt())
                    }
                } else if (n < 0) break
            }
            runCatching { rec.stop() }
            val pcm = out.toByteArray()
            val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()); h.putInt(pcm.size + 36)
            h.put("WAVE".toByteArray()); h.put("fmt ".toByteArray())
            h.putInt(16); h.putShort(1); h.putShort(1)
            h.putInt(rate); h.putInt(rate * 2)
            h.putShort(2); h.putShort(16)
            h.put("data".toByteArray()); h.putInt(pcm.size)
            h.array() + pcm
        } finally { rec.release() }
    }

    // ---- vc66: attachments (gateway RPCs VERIFIED 2026-11-28 in
    // tui_gateway/methods_prompt.py: image.attach_bytes / pdf.attach / file.attach /
    // image.detach). Images+PDFs queue server-side onto the session; non-image files
    // come back as an @file: ref we append to the prompt text. ----

    /** vc66: pickers can outlive the socket — force a fresh connect (beats the
     *  reconnect loop's up-to-30s backoff) and wait for it, instead of failing in
     *  the dead window. Chronic idle-ws churn (server sees 1005 every 15-120s) is a
     *  separate known issue — see NOTES.md ws-churn. */
    private suspend fun attachTarget(): Pair<WsClient, String>? {
        if (ws?.isOpen != true) {
            _state.value.activeGateway?.let { connect(it) }
        }
        var tries = 0
        while (ws?.isOpen != true && tries < 60) { delay(500); tries++ }
        val w = ws
        if (w?.isOpen != true) {
            _state.update { it.copy(chat = it.chat.copy(error = "not connected — try again")) }
            return null
        }
        val short = _state.value.chat.shortId ?: run {
            _state.update { it.copy(chat = it.chat.copy(error = "open a chat first to attach files")) }
            return null
        }
        return w to short
    }

    fun attachImage(base64: String, filename: String) {
        viewModelScope.launch {
            val (w, short) = attachTarget() ?: return@launch
            val profile = _state.value.chat.profile
            runCatching {
                w.rpc("image.attach_bytes", buildJsonObject {
                    put("session_id", short); if (profile.isNotBlank()) put("profile", profile)
                    put("content_base64", base64); put("filename", filename)
                })
            }.onSuccess { res ->
                val o = res as? JsonObject
                _state.update { st -> st.copy(chat = st.chat.copy(
                    error = null,
                    pendingAttachments =
                    st.chat.pendingAttachments + PendingAttach(
                        id = "a${System.currentTimeMillis()}", label = filename, kind = "image",
                        serverPath = o?.get("path")?.jsonPrimitive?.contentOrNull,
                        sendText = o?.get("text")?.jsonPrimitive?.contentOrNull
                            ?: "[User attached image: $filename]",
                        // vc67: keep the bytes for the chip thumbnail (client-side only)
                        thumbBytes = runCatching {
                            android.util.Base64.decode(base64, android.util.Base64.NO_WRAP)
                        }.getOrNull()))) }
            }.onFailure { e ->
                _state.update { it.copy(chat = it.chat.copy(error = "attach failed: ${e.message}")) }
            }
        }
    }

    fun attachPdf(base64: String, filename: String) {
        viewModelScope.launch {
            val (w, short) = attachTarget() ?: return@launch
            val profile = _state.value.chat.profile
            runCatching {
                w.rpc("pdf.attach", buildJsonObject {
                    put("session_id", short); if (profile.isNotBlank()) put("profile", profile)
                    put("content_base64", base64); put("filename", filename)
                })
            }.onSuccess { res ->
                val o = res as? JsonObject
                // pages are queued server-side as images; detach the first page path
                // is not per-file — keep the chip client-side only (sendText carries it)
                _state.update { st -> st.copy(chat = st.chat.copy(
                    error = null,
                    pendingAttachments =
                    st.chat.pendingAttachments + PendingAttach(
                        id = "a${System.currentTimeMillis()}", label = filename, kind = "pdf",
                        serverPath = null,
                        sendText = o?.get("text")?.jsonPrimitive?.contentOrNull
                            ?: "[User attached PDF: $filename]"))) }
            }.onFailure { e ->
                _state.update { it.copy(chat = it.chat.copy(error = "attach failed: ${e.message}")) }
            }
        }
    }

    fun attachFile(dataUrl: String, name: String) {
        viewModelScope.launch {
            val (w, short) = attachTarget() ?: return@launch
            val profile = _state.value.chat.profile
            runCatching {
                w.rpc("file.attach", buildJsonObject {
                    put("session_id", short); if (profile.isNotBlank()) put("profile", profile)
                    put("data_url", dataUrl); put("name", name)
                })
            }.onSuccess { res ->
                val o = res as? JsonObject
                _state.update { st -> st.copy(chat = st.chat.copy(
                    error = null,
                    pendingAttachments =
                    st.chat.pendingAttachments + PendingAttach(
                        id = "a${System.currentTimeMillis()}",
                        label = o?.get("name")?.jsonPrimitive?.contentOrNull ?: name,
                        kind = "file", serverPath = null,
                        sendText = o?.get("ref_text")?.jsonPrimitive?.contentOrNull
                            ?: "@file:$name"))) }
            }.onFailure { e ->
                _state.update { it.copy(chat = it.chat.copy(error = "attach failed: ${e.message}")) }
            }
        }
    }

    fun detachAttachment(a: PendingAttach) {
        _state.update { st -> st.copy(chat = st.chat.copy(
            pendingAttachments = st.chat.pendingAttachments.filter { it.id != a.id })) }
        if (a.serverPath != null) {
            val w = ws ?: return
            val short = _state.value.chat.shortId ?: return
            val profile = _state.value.chat.profile
            viewModelScope.launch {
                runCatching {
                    w.rpc("image.detach", buildJsonObject {
                        put("session_id", short); if (profile.isNotBlank()) put("profile", profile)
                        put("path", a.serverPath)
                    })
                }
            }
        }
    }

    fun clearPendingAttachments() {
        _state.update { st -> st.copy(chat = st.chat.copy(pendingAttachments = emptyList())) }
    }

    fun sendPrompt(
        text: String,
        // skill scaffold rows are hidden in the official transcript (display_kind=hidden)
        showUserRow: Boolean = true,
        // vc147: only the typed-composer send may open the Steer/Queue/Stop choice;
        // internal sends (voice, skill, regenerate, queued flush) keep silent queueing
        userInitiated: Boolean = false,
    ) {
        // vc91: barge-in — a new message cuts spoken replies
        runCatching { replyTts?.stop() }
        if (text.isBlank()) return
        // vc57 (VERIFIED official 1.0.0-54): slash text is intercepted client-side BEFORE
        // any session/ws gating — /help ran in the new-chat hero with no session at all.
        com.gravol.hermesclone.util.SlashCommands.commandName(text)?.let { name ->
            handleSlash(text.trim(), name)
            return
        }
        val chat = _state.value.chat
        val w = ws ?: return
        val short = chat.shortId ?: run {
            _state.update { it.copy(chat = it.chat.copy(error = "session not resumed yet")) }
            return
        }
        if (text.isBlank()) return
        if (chat.running) {
            // working: vc147 typed sends offer the choice (official mid-turn sheet:
            // steer / queue / stop-and-send); internal sends keep the old silent queue.
            if (userInitiated) {
                _state.update { it.copy(chat = it.chat.copy(sendChoicePrompt = text.trim())) }
            } else {
                _state.update { st -> st.copy(chat = st.chat.copy(
                    queued = st.chat.queued + com.gravol.hermesclone.model.QueuedPrompt(
                        id = "q${System.currentTimeMillis()}", text = text.trim(),
                    ),
                )) }
                persistQueue()
            }
            return
        }
        if (chat.sending) return
        _state.update { st -> st.copy(chat = st.chat.copy(
            sending = true,
            messages = st.chat.messages + if (showUserRow) listOf(
                ChatMsg("u${System.currentTimeMillis()}", "user", text, ts = System.currentTimeMillis() / 1000))
                else emptyList(),
        )) }
        viewModelScope.launch {
            runCatching {
                // vc126 wire (VERIFIED live 2026-12-10 against the updated gateway):
                //  - `surface` only accepts 'hud'/'voice-live' (gateway/session_surface.py
                //    SURFACES); any other value is a bare 4001 invalid_params. We omit it.
                //  - `submission_id` (idempotency key) is REQUIRED (session_controls.submission).
                //  - truncate_*/confirm_* keys are FORBIDDEN; Regenerate cuts via a fenced
                //    session.mutate rewind first (see regenerateLastReply), then plain submit.
                w.rpc("prompt.submit", buildJsonObject {
                    put("session_id", short)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                    put("text", text)
                    put("submission_id", java.util.UUID.randomUUID().toString())
                })
            }.onSuccess { res ->
                // survivor_row_id_map {old:new|null}: a strict-prefix cut keeps ids unchanged;
                // a divergent rewrite mints new rows, null = dropped — rebind our cached rowIds.
                val map = (res as? JsonObject)?.get("survivor_row_id_map") as? JsonObject
                _state.update { st -> st.copy(chat = st.chat.copy(
                    sending = false,
                    messages = if (map.isNullOrEmpty()) st.chat.messages else st.chat.messages.map { m ->
                        val old = m.rowId ?: return@map m
                        val entry = map[old.toString()] ?: return@map m
                        m.copy(rowId = if (entry == JsonNull) null
                               else (entry as? JsonPrimitive)?.longOrNull ?: old)
                    },
                )) }
            }.onFailure { e ->
                _state.update { it.copy(chat = it.chat.copy(sending = false, error = e.message)) }
            }
        }
    }

    // ---- vc49 queue controls ----

    /** vc147: mid-turn send choice (official: steer / queue / stop-and-send).
     *  Consumption path: restore the typed text, apply the choice, clear the sheet.
     *  On dismiss/cancel the text goes back to the composer unsent. */
    fun sendChoice(mode: String, text: String?) {
        val t = text?.trim() ?: ""
        when (mode) {
            "steer" -> if (t.isNotEmpty()) steerNow(t)
            "queue" -> if (t.isNotEmpty()) {
                _state.update { st -> st.copy(chat = st.chat.copy(queued = st.chat.queued +
                    com.gravol.hermesclone.model.QueuedPrompt(
                        id = "q${System.currentTimeMillis()}", text = t))) }
                persistQueue()
            }
            "stop" -> {
                stopTurn()
                if (t.isNotEmpty()) {
                    // marked so the stop-triggered resync does not resurrect the text;
                    // the composer re-send would hit a just-interrupted session — instead
                    // requeue it; it auto-submits once the interrupted turn settles.
                    _state.update { st -> st.copy(chat = st.chat.copy(queued = st.chat.queued +
                        com.gravol.hermesclone.model.QueuedPrompt(
                            id = "q${System.currentTimeMillis()}", text = t))) }
                    persistQueue()
                }
            }
            "cancel" -> if (t.isNotEmpty()) _state.update { it.copy(chat = it.chat.copy(composerPrefill = t)) }
        }
        _state.update { it.copy(chat = it.chat.copy(sendChoicePrompt = null)) }
    }

    /** vc147: session.steer for a fresh (unqueued) mid-turn message — fenced like vc146.
     *  On reject, falls back to the queue bar rather than losing the text. */
    private fun steerNow(text: String) {
        val chat = _state.value.chat
        val w = ws ?: return run { enqueueOrError(text, null, "gateway offline") }
        val short = chat.shortId ?: return run { enqueueOrError(text, null, "session not resumed") }
        viewModelScope.launch {
            var lastError: String? = null
            repeat(2) {
                val fence = runCatching { client?.mutationFence(short, chat.profile) }.getOrNull()
                lastError = runCatching {
                    w.rpc("session.steer", buildJsonObject {
                        put("session_id", short); if (chat.profile.isNotBlank()) put("profile", chat.profile)
                        if (fence != null) put("execution_generation", fence.second)
                        put("text", text)
                    })
                    null
                }.exceptionOrNull()?.message
            }
            if (lastError == null) {
                _state.update { st -> st.copy(chat = st.chat.copy(
                    messages = st.chat.messages + ChatMsg("u${System.currentTimeMillis()}", "user", text,
                        ts = System.currentTimeMillis() / 1000),
                )) }
            } else {
                enqueueOrError(text, null, "Steer failed: $lastError")
            }
        }
    }

    private fun enqueueOrError(text: String, ignored: Any?, err: String?) {
        _state.update { st -> st.copy(chat = st.chat.copy(
            queued = st.chat.queued + com.gravol.hermesclone.model.QueuedPrompt(
                id = "q${System.currentTimeMillis()}", text = text),
            error = err,
        )) }
        persistQueue()
    }

    /** "Steer" on a queued prompt — session.steer {session_id,profile,text}
     *  VERIFIED live 2026-11-26 -> {status:"queued", text} (injects into the running turn). */
    fun steerQueued(id: String) {
        val chat = _state.value.chat
        val q = chat.queued.firstOrNull { it.id == id } ?: return
        val w = ws ?: return
        val short = chat.shortId ?: return
        _state.update { st -> st.copy(chat = st.chat.copy(queued = st.chat.queued.filterNot { it.id == id })) }
        persistQueue()
        viewModelScope.launch {
            // vc146: the 2026-12-10 gateway update fenced session.steer like session.interrupt —
            // the canonical dispatcher REFUSES a missing execution_generation with a bare
            // 4001 invalid_params (verified live 2026-12-13), so bare {session_id,profile,text}
            // steer silently failed. Read the live fence from mutation-snapshot (same source as
            // the vc128 Stop fix) and pass it; retry once on a fence race.
            var lastError: String? = null
            repeat(2) {
                val fence = runCatching { client?.mutationFence(short, chat.profile) }.getOrNull()
                lastError = runCatching {
                    w.rpc("session.steer", buildJsonObject {
                        put("session_id", short); if (chat.profile.isNotBlank()) put("profile", chat.profile)
                        if (fence != null) put("execution_generation", fence.second)
                        put("text", q.text)
                    })
                    null
                }.exceptionOrNull()?.message
            }
            if (lastError == null) {
                _state.update { st -> st.copy(chat = st.chat.copy(
                    messages = st.chat.messages + ChatMsg("u${System.currentTimeMillis()}", "user", q.text,
                        ts = System.currentTimeMillis() / 1000),
                )) }
            } else {
                _state.update { st -> st.copy(chat = st.chat.copy(
                    queued = st.chat.queued + q, error = lastError,
                )) }
                persistQueue()
            }
        }
    }

    fun dropQueued(id: String) {
        _state.update { st -> st.copy(chat = st.chat.copy(queued = st.chat.queued.filterNot { it.id == id })) }
        persistQueue()
    }

    /** Edit a queued prompt: remove from queue, push text back into the composer. */
    fun editQueued(id: String) {
        val q = _state.value.chat.queued.firstOrNull { it.id == id } ?: return
        _state.update { st -> st.copy(chat = st.chat.copy(
            queued = st.chat.queued.filterNot { it.id == id },
            composerPrefill = q.text,
        )) }
        persistQueue()
    }

    /** Official user-pill Edit: push the message text back into the composer (NOTES: the
     *  official rewrites the server-side row; we only re-fill the composer — the server
     *  edit method was not observed on this backend). */
    fun editMessage(msg: ChatMsg) {
        _state.update { it.copy(chat = it.chat.copy(composerPrefill = msg.content)) }
    }

    fun consumeComposerPrefill() = _state.update { it.copy(chat = it.chat.copy(composerPrefill = null)) }

    /** Queue persistence (official strings "Couldn't save queued messages:" imply the
     *  official persists per session; our storage key/format is our own). */
    private fun persistQueue() {
        val chat = _state.value.chat
        if (chat.longId.isEmpty()) return
        localPrefs.edit().putString(
            "queue_" + chat.longId,
            chat.queued.joinToString("\n") { it.text.replace("\n", "\\n") },
        ).apply()
    }

    private fun restoreQueue(longId: String): List<com.gravol.hermesclone.model.QueuedPrompt> {
        val raw = localPrefs.getString("queue_$longId", null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").filter { it.isNotBlank() }.mapIndexed { i, t ->
            com.gravol.hermesclone.model.QueuedPrompt(id = "qr$i${longId}", text = t.replace("\\n", "\n"))
        }
    }

    /** Stop the running turn. vc128: the gateway fences session.interrupt by
     *  execution_generation (authority.interrupt raises stale_generation on mismatch),
     *  so read the live fence from mutation-snapshot and pass it. A refusal means the
     *  fence raced a commit — retry once with a fresh one. Failures surface instead
     *  of vanishing into runCatching. (Pre-vc128: bare {session_id, profile} with no
     *  generation was refused stale_generation and Stop silently did nothing.) */
    fun stopTurn() {
        val chat = _state.value.chat
        val w = ws ?: return
        val short = chat.shortId ?: return
        viewModelScope.launch {
            var lastError: String? = null
            repeat(2) {
                val fence = runCatching { client?.mutationFence(short, chat.profile) }.getOrNull()
                lastError = runCatching {
                    w.rpc("session.interrupt", buildJsonObject {
                        put("session_id", short); if (chat.profile.isNotBlank()) put("profile", chat.profile)
                        if (fence != null) put("execution_generation", fence.second)
                    })
                    null
                }.exceptionOrNull()?.message
                if (lastError == null) return@launch
            }
            _state.update { it.copy(chat = it.chat.copy(error = "Stop failed: $lastError")) }
        }
    }

    // ---- vc49 inline message actions ----

    /** message.react — VERIFIED live 2026-11-26:
     *  {session_id:<short>, profile, row_id | newest_role, emoji} ->
     *  {row_id, reactions:[{emoji, author, at}]}; same emoji twice toggles it off.
     *  No dedicated reaction event fires (only sessions.changed) — update from the RPC result. */
    fun react(msgKey: String, emoji: String) {
        // official guards (Lh38;->P @02c0/@02c6/@02cc)
        if (emoji.isBlank()) {
            _state.update { it.copy(toast = "Choose an emoji.") }; autoClearToast(); return
        }
        val chat = _state.value.chat
        val w = ws
        val short = chat.shortId
        if (w == null || short.isNullOrBlank()) {
            _state.update { it.copy(toast = "Reconnect this conversation before reacting.") }
            autoClearToast(); return
        }
        val msg = chat.messages.firstOrNull { it.key == msgKey }
        viewModelScope.launch {
            runCatching {
                // official MessageReactParams key order (serializer Lrea;->serialize
                // @0022/0037/0061/008d/00b7/00e1): session_id, profile, row_id,
                // newest_role, emoji, author
                w.rpc("message.react", buildJsonObject {
                    put("session_id", short)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                    if (msg?.rowId != null) put("row_id", msg.rowId)
                    put("newest_role", if (msg?.role == "user") "user" else "assistant")
                    put("emoji", emoji)
                    put("author", "user")
                }) as? JsonObject
            }.onSuccess { res ->
                recordFrequentReaction(emoji)
                val rxs = (res?.get("reactions") as? JsonArray)?.mapNotNull { el ->
                    if (el !is JsonObject) return@mapNotNull null
                    com.gravol.hermesclone.model.Reaction(
                        emoji = (el["emoji"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null,
                        author = (el["author"] as? JsonPrimitive)?.contentOrNull ?: "user",
                        at = (el["at"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0,
                    )
                }.orEmpty()
                val rowId = (res?.get("row_id") as? JsonPrimitive)?.longOrNull
                _state.update { st ->
                    st.copy(chat = st.chat.copy(messages = st.chat.messages.map { m ->
                        if (m.key == msgKey) m.copy(reactions = rxs, rowId = rowId ?: m.rowId) else m
                    }))
                }
            }.onFailure { e ->
                _state.update { st -> st.copy(toast = "Could not add reaction", chat = st.chat.copy(error = e.message)) }
                autoClearToast()
            }
        }
    }

    fun openReactionSheet(msgKey: String?) = _state.update { it.copy(chat = it.chat.copy(reactionTargetKey = msgKey)) }

    /** "FREQUENTLY USED" section of the Add Reaction sheet — persisted on-device
     *  (official behavior; our storage format is our own). */
    val frequentReactions: List<String>
        get() = (localPrefs.getString("frequent_reactions", null) ?: "👍,❤️,🙏,😂,🔥,✅,👀,😍")
            .split(",").filter { it.isNotBlank() }

    private fun recordFrequentReaction(emoji: String) {
        val cur = frequentReactions.toMutableList()
        cur.remove(emoji); cur.add(0, emoji)
        localPrefs.edit().putString("frequent_reactions", cur.take(18).joinToString(",")).apply()
    }

    /** Branch in new chat — session.branch VERIFIED live 2026-11-26:
     *  {session_id:<short>, profile} -> {session_id:<new short>, stored_session_id, title:"<parent> #2",
     *  parent, message_count, info{...}}. Requires the session to be idle (official toast
     *  "Stop the current turn before branching this chat."). */
    /** official SessionBranchParams key order (Ldoe;->serialize @0022/0037/0061/008b/00b7):
     *  session_id, profile, name, count, idempotency_key. `count` is the per-message
     *  branch anchor (messages kept through the tapped reply); `idempotency_key` is
     *  client-generated. `name` is left out so the server names the chat — the client
     *  reads the title back and shows "Hermes did not name the new chat." when it is
     *  missing (Ll17;->Q @01aa). */
    fun branchChat(keepCount: Int? = null) {
        val chat = _state.value.chat
        if (chat.running) {
            _state.update { it.copy(toast = "Stop the current turn before branching this chat.") }
            autoClearToast(); return
        }
        val w = ws
        val short = chat.shortId
        if (w == null || short.isNullOrBlank()) {
            _state.update { it.copy(toast = "Reconnect this conversation to branch it.") }
            autoClearToast(); return
        }
        viewModelScope.launch {
            runCatching {
                w.rpc("session.branch", buildJsonObject {
                    put("session_id", short)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                    if (keepCount != null) put("count", keepCount)
                    put("idempotency_key", java.util.UUID.randomUUID().toString())
                }) as? JsonObject
            }.onSuccess { res ->
                val newShort = res?.get("session_id")?.jsonPrimitive?.contentOrNull
                val newLong = res?.get("stored_session_id")?.jsonPrimitive?.contentOrNull
                val title = res?.get("title")?.jsonPrimitive?.contentOrNull ?: chat.title
                if (newLong != null) {
                    if (!newShort.isNullOrBlank()) liveIdMap[newShort] = newLong
                    openChat(SessionRow(newLong, title, null, profile = chat.profile), chat.profile, newShort)
                    chat.row?.profile?.let { loadPage(it, 0, replace = true) }
                } else if (title.isNullOrBlank()) {
                    _state.update { it.copy(toast = "Hermes did not name the new chat.") }
                    autoClearToast()
                }
            }.onFailure {
                _state.update { it.copy(toast = "Could not branch this chat") }; autoClearToast()
            }
        }
    }

    fun openRegenerateDialog(open: Boolean) = _state.update { it.copy(chat = it.chat.copy(regenerateDialog = open)) }

    /** Regenerate — vc126 wire (VERIFIED live 2026-12-10): the gateway FORBIDS the legacy
     *  truncate/confirm submit keys (bare 4001). The cut is now a revision-fenced
     *  `session.mutate` {operation:"rewind", payload:{target_message_id}} followed by a plain
     *  prompt.submit — exactly the split Desktop's canonical-protocol.ts splitRewindSubmit makes.
     *  `session.undo` no longer exists on the dashboard authority, so an unsaved row is a
     *  honest refusal (Desktop: "not saved yet; wait for it to settle"). */
    fun regenerateLastReply() {
        val chat = _state.value.chat
        val w = ws ?: return
        val short = chat.shortId ?: return
        val lastUserIdx = chat.messages.indexOfLast { it.role == "user" }
        if (lastUserIdx < 0) return
        val lastUser = chat.messages[lastUserIdx]
        openRegenerateDialog(false)
        val rowId = lastUser.rowId
        if (rowId == null) {
            _state.update { st -> st.copy(chat = st.chat.copy(
                error = "This message is not saved yet; wait for it to settle, then regenerate again."
            )) }
            return
        }
        _state.update { st -> st.copy(chat = st.chat.copy(
            messages = st.chat.messages.take(lastUserIdx),
            sending = true,
        )) }
        viewModelScope.launch {
            runCatching {
                val c = client ?: error("gateway not connected")
                val fence = c.mutationFence(short, chat.profile)
                    ?: error("session revision unavailable; reopen the chat before regenerating")
                w.rpc("session.mutate", buildJsonObject {
                    put("session_id", short)
                    if (chat.profile.isNotBlank()) put("profile", chat.profile)
                    put("request_id", java.util.UUID.randomUUID().toString())
                    put("expected_revision", fence.first)
                    put("expected_generation", fence.second)
                    put("operation", "rewind")
                    putJsonObject("payload") { put("target_message_id", rowId) }
                })
            }.onFailure { e ->
                _state.update { it.copy(chat = it.chat.copy(sending = false, error = e.message)) }
                return@launch
            }
            // vc127: the rewind guard set sending=true above; sendPrompt() silently
            // returns while sending==true, so vc126's Regenerate cleared the transcript
            // and never re-submitted. Release the guard once the mutate has landed.
            _state.update { it.copy(chat = it.chat.copy(sending = false)) }
            sendPrompt(lastUser.content)
        }
    }

    /** Route turn events into the open chat. Event shapes VERIFIED (capture + live). */
    private fun handleChatEvent(type: String, sid: String?, payload: JsonElement, seq: Long?) {
        val chat = _state.value.chat
        if (!chat.open) return
        val mine = sid != null && (sid == chat.shortId || sid == chat.longId || liveIdMap[sid] == chat.longId)
        if (!mine) return
        lastChatEventMs = System.nanoTime()
        val pl = payload as? JsonObject
        when (type) {
            "todo.updated" ->
                // vc86: full task-list snapshot -> cache for the Execution sheet
                onTodoEvent(chat.shortId ?: chat.longId, payload)
            "session.usage" -> {
                // vc136: the gateway pushes this after every API round-trip and at turn end
                // (payload.usage = context_used/context_max/context_percent/compressions +
                // token counters). Keeps the composer's ctx dot and the settings sheet live
                // with ZERO extra RPCs. Keys mirror session.stats (compression_count et al
                // are mapped back to the legacy names here by the server's event builder).
                val usage = pl?.get("usage") as? JsonObject
                if (usage != null) {
                    val used = (usage["context_used"] as? JsonPrimitive)?.intOrNull
                    val max = (usage["context_max"] as? JsonPrimitive)?.intOrNull
                    val pct = (usage["context_percent"] as? JsonPrimitive)?.intOrNull
                    val comp = (usage["compressions"] as? JsonPrimitive)?.intOrNull
                    _state.update { st ->
                        val cur = st.chat.context
                        val newCtx = if (used != null && max != null && max > 0)
                            com.gravol.hermesclone.model.ContextUsage(
                                categories = cur?.categories ?: emptyList(), used = used, max = max,
                                percent = pct ?: ((used.toDouble() / max * 100).toInt()))
                        else cur
                        st.copy(chat = st.chat.copy(context = newCtx,
                            compressions = comp ?: st.chat.compressions))
                    }
                }
            }
            "message.start" -> {
                // vc131: stream_segments identity — a message.start carrying the SAME turn_id we
                // already have is a re-sent frame of the turn we hold (replay/reconnect), not a
                // new turn: don't settle the live row and open a duplicate.
                val startTurn = (pl?.get("turn_id") as? JsonPrimitive)?.contentOrNull
                val reSent = startTurn != null && startTurn == streamTurnId && _state.value.chat.streaming != null
                if (!reSent) {
                    flushStreamDeltas() // vc135: settle boundary — previous live row must carry its deltas
                    _state.update { st ->
                        val turn = startTurn ?: "${System.nanoTime()}"
                        // vc100: settle any leftover streaming row before opening the next turn's
                        val prev = st.chat.streaming
                        val settled = if (prev != null && (prev.content.isNotEmpty() || prev.reasoning.isNotEmpty()))
                            st.chat.messages + prev.copy(streaming = false) else st.chat.messages
                        st.copy(chat = st.chat.copy(
                            messages = settled,
                            streaming = ChatMsg("s${turn}", "assistant", "", streaming = true,
                                ts = System.currentTimeMillis() / 1000),
                            spinner = "", running = true, error = null,
                            workingSinceMs = System.currentTimeMillis(),
                        ))
                    }
                }
                streamTurnId = startTurn
                streamSeg = 0
                streamSegOffset = 0L
            }
            "thinking.delta" -> {
                val t = (pl?.get("text") as? JsonPrimitive)?.contentOrNull ?: ""
                _state.update { st -> st.copy(chat = st.chat.copy(spinner = t)) }
            }
            "reasoning.delta" -> {
                val t = (pl?.get("text") as? JsonPrimitive)?.contentOrNull ?: ""
                if (t.isNotEmpty()) { pendingReasoning.append(t); scheduleStreamFlush() }
            }
            "tool.start" -> {
                flushStreamDeltas() // vc135: commit boundary — live row must carry every delta
                val card = ToolCard(
                    toolId = (pl?.get("tool_id") as? JsonPrimitive)?.contentOrNull ?: "t${System.nanoTime()}",
                    name = (pl?.get("name") as? JsonPrimitive)?.contentOrNull ?: "?",
                    context = (pl?.get("context") as? JsonPrimitive)?.contentOrNull ?: "",
                )
                // vc100: tool boundary = segment cut. Commit the live row (reasoning + text
                // + this card) and open a fresh row for the next segment, mirroring the
                // official app's per-round-trip rows.
                _state.update { st -> commitLiveSegment(st, card) }
            }
            "tool.complete" -> {
                val tid = (pl?.get("tool_id") as? JsonPrimitive)?.contentOrNull
                val dur = (pl?.get("duration_s") as? JsonPrimitive)?.content?.toDoubleOrNull()
                val exit = (pl?.get("result") as? JsonObject)?.get("exit_code")
                val ok = when {
                    exit is JsonPrimitive && exit.content == "null" -> true
                    exit is JsonPrimitive -> exit.content.toIntOrNull() == 0
                    else -> true
                }
                _state.update { st ->
                    val upd = { m: ChatMsg -> m.copy(tools = m.tools.map {
                        if (it.toolId == tid) it.copy(done = true, durationS = dur, ok = ok) else it
                    }) }
                    val s = st.chat.streaming
                    if (s != null && s.tools.any { it.toolId == tid }) {
                        st.copy(chat = st.chat.copy(streaming = upd(s)))
                    } else {
                        // vc100: the card may already live in a committed row (segment cut
                        // happened between start and complete)
                        val idx = st.chat.messages.indexOfLast { m -> m.tools.any { it.toolId == tid } }
                        if (idx < 0) st else {
                            val msgs = st.chat.messages.toMutableList()
                            msgs[idx] = upd(msgs[idx])
                            st.copy(chat = st.chat.copy(messages = msgs))
                        }
                    }
                }
            }
            "message.delta" -> {
                // vc131: segment-aware identity per stream_segments.py. The payload stamps
                // {turn_id, segment, offset}; offset counts UTF-16 units already sent inside
                // the CURRENT segment and resets after every interim seal — comparing it to
                // the row's cumulative length dropped everything after the first seal.
                val t = (pl?.get("text") as? JsonPrimitive)?.contentOrNull
                val dTurn = (pl?.get("turn_id") as? JsonPrimitive)?.contentOrNull
                val dSeg = (pl?.get("segment") as? JsonPrimitive)?.intOrNull
                val dOff = (pl?.get("offset") as? JsonPrimitive)?.content?.toLongOrNull()
                // Frame for a different turn than the one we hold (stale state after a drop)
                if (dTurn != null && streamTurnId != null && dTurn != streamTurnId) {
                    trace("delta drop:turn want=$dTurn hold=$streamTurnId")
                    return
                }
                // Segment jumped ahead (missed a seal) or fell behind (re-sent seal): resync or drop
                if (dSeg != null) {
                    if (dSeg > streamSeg) { streamSeg = dSeg; streamSegOffset = 0L }
                    else if (dSeg < streamSeg) { trace("delta drop:seg want=$dSeg hold=$streamSeg"); return }
                }
                if (dOff != null) {
                    if (dOff < streamSegOffset) { traceEvent("deltaDropOff"); return } // already applied — drop the re-send
                    if (dOff > streamSegOffset) { trace("delta resync:off adopt $dOff > $streamSegOffset"); streamSegOffset = dOff } // gap: adopt, resync baseline
                }
                if (t == null) { traceEvent("deltaNoText"); return } // segment boundary marker — no text to append
                streamSegOffset += t.length // Kotlin String.length IS UTF-16 code units
                traceEvent("delta")
                synchronized(streamBufLock) { pendingText.append(t) } // vc135: buffered, flushed ≤40ms (vc141)
                scheduleStreamFlush()
            }
            "message.interim" -> {
                // vc131: interim commentary (text beside tool calls) sealed as its own segment.
                // already_streamed=true means our deltas already carry it; false means we never
                // saw it (joined mid-turn / muted presentation) and this seal is its only copy.
                val iTurn = (pl?.get("turn_id") as? JsonPrimitive)?.contentOrNull
                val iSeg = (pl?.get("segment") as? JsonPrimitive)?.intOrNull
                val iText = (pl?.get("text") as? JsonPrimitive)?.contentOrNull
                val streamed = (pl?.get("already_streamed") as? JsonPrimitive)?.booleanOrNull == true
                if (iTurn != null && streamTurnId != null && iTurn != streamTurnId) return
                flushStreamDeltas() // vc135: seal boundary — buffered deltas precede the interim text
                if (iSeg != null) {
                    if (iSeg < streamSeg) return // re-sent seal of a closed segment
                    streamSeg = iSeg + 1 // next delta opens the following segment
                    streamSegOffset = 0L
                }
                if (!streamed && !iText.isNullOrBlank()) _state.update { st ->
                    val s = st.chat.streaming ?: ChatMsg("s${System.nanoTime()}", "assistant", "", streaming = true)
                    val sep = if (s.content.isBlank()) "" else "\n\n"
                    st.copy(chat = st.chat.copy(streaming = s.copy(content = s.content + sep + iText)))
                }
            }
            "message.complete" -> {
                val finalText = (pl?.get("text") as? JsonPrimitive)?.contentOrNull
                flushStreamDeltas() // vc135: settle boundary — fallback content needs buffered deltas
                val usage = pl?.get("usage") as? JsonObject
                //vc143: engine-exact tok/s straight from the serving engine's per-request timings
                //(radiance `timings` block → tui_usage). Prefill = prompt_per_second up to TTFT,
                //decode = predicted_per_second (thinking included; reasoning tokens ride the same
                //generation phase). Absent for non-radiance routes → estimate chip stays the truth.
                val eng = usage?.get("engine_timings") as? JsonObject
                val engLine = eng?.let { e ->
                    val p = (e["prompt_per_second"] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()
                    val d = (e["predicted_per_second"] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull()
                    when {
                        p != null && d != null -> " · P ${p.toInt()} · D ${d.toInt()} tok/s"
                        d != null -> " · D ${d.toInt()} tok/s"
                        p != null -> " · P ${p.toInt()} tok/s"
                        else -> null
                    }
                }
                val line = usage?.let { u ->
                    val m = (u["model"] as? JsonPrimitive)?.contentOrNull ?: ""
                    val tot = (u["total"] as? JsonPrimitive)?.intOrNull
                    when {
                        m.isNotEmpty() && tot != null -> "${m} · ${tot} tok${engLine ?: ""}"
                        m.isNotEmpty() -> m + (engLine ?: "")
                        else -> engLine
                    }
                } ?: engLine
                _state.update { st ->
                    val s = st.chat.streaming
                    val done = (s ?: ChatMsg("s${System.nanoTime()}", "assistant", "")).copy(
                        streaming = false,
                        content = finalText?.takeIf { it.isNotEmpty() } ?: s?.content ?: "",
                        usageLine = line,
                        ts = System.currentTimeMillis() / 1000,
                    )
                    st.copy(chat = st.chat.copy(
                        // vc123: do NOT clear `running` here — message.complete fires per API
                        // round-trip, not per turn. Clearing it made the fold's live flag drop
                        // during every tool gap ("response disappears between messages",
                        // Jeff 2026-12-09). Turn end = session.info(running=false); the grace
                        // timer below is the safety net for a lost event.
                        streaming = null, spinner = "",
                        messages = st.chat.messages + done,
                    ))
                }
                // vc123: settle grace — if session.info(running=false) never arrives (dropped
                // event), release the turn lock 4s after the last chat event so the working
                // bar and the fold can never stick. Tool traffic mid-turn keeps resetting
                // lastChatEventMs, so this only fires on a genuinely quiet chat.
                val graceChat = _state.value.chat.longId
                viewModelScope.launch {
                    delay(4_000)
                    val st = _state.value
                    if (st.chat.running && st.chat.streaming == null && st.chat.longId == graceChat &&
                        (System.nanoTime() - lastChatEventMs) > 4_000_000_000L) {
                        _state.update { it.copy(chat = it.chat.copy(running = false, workingSinceMs = null)) }
                    }
                }
                // vc91: speak the finished reply (skipped while Live Mode owns TTS)
                _state.value.chat.messages.lastOrNull()?.let { speakReply(it.content) }
                // Official behavior (VERIFIED 2026-11-27): after message.complete the
                // official's transcript shows SERVER ROWS — each API round-trip as its own
                // message (Thought line + tool summary + stamp), not our single merged
                // streaming bubble. Refetch history a beat later (read path can lag briefly)
                // and replace, bumping resyncTick so the view re-pins like a resync.
                val settledLong = _state.value.chat.longId
                if (settledLong.isNotBlank()) viewModelScope.launch {
                    delay(1_500)
                    if (_state.value.chat.longId == settledLong) {
                        client?.messages(settledLong)?.onSuccess { msgs ->
                            _state.update { st -> st.copy(chat = st.chat.copy(
                                // vc83: keep the ephemeral overlay rows (slash + memory notes)
                                // across the post-settle refetch, like the resync path does
                                messages = withSlashOverlay(msgs, settledLong), resyncTick = if (st.chat.atBottom) st.chat.resyncTick + 1 else st.chat.resyncTick,
                            )) }
                        }
                    }
                }
                // vc49: flush the client-side queue once the turn settles (official queue bar
                // drains in order; VERIFIED live that a mid-turn submit is "redirected", so we
                // wait for this point before sending).
                if (_state.value.chat.queued.isNotEmpty()) {
                    val first = _state.value.chat.queued.first()
                    _state.update { st -> st.copy(chat = st.chat.copy(queued = st.chat.queued.drop(1))) }
                    persistQueue()
                    sendPrompt(first.text)
                }
            }
            "session.title" -> {
                val t = (pl?.get("title") as? JsonPrimitive)?.contentOrNull
                if (!t.isNullOrBlank()) _state.update { st -> st.copy(chat = st.chat.copy(title = t)) }
            }
            "session.reclaimed" -> _state.update { st ->
                st.copy(chat = st.chat.copy(running = false, workingSinceMs = null, error = "session reclaimed"))
            }
            // vc83: "Memory updates" consumer. REAL producer contract (verified in the
            // gateway source on this host — see util/MemoryNotes.kt): review.summary is
            // emitted on THIS session's stream ONLY when the background review actually
            // saved memory/skill entries; payload {text} carries the formatted
            // "💾 Self-improvement review: …" line. Blank/missing text draws nothing
            // (same rule as the official TUI). The rendering gate (global default +
            // per-chat override) lives in ChatScreen via effPrefs.memoryUpdates, so
            // flipping the toggle hides/shows notes immediately. Keyed on the WS frame
            // seq so a duplicate delivery of the same event never doubles the card.
            // Ephemeral like slash rows: survives reopen via memoryNoteOverlays, dies
            // on app kill (the summary is not in server history).
            MemoryNotes.EVENT -> {
                val text = MemoryNotes.parseText(payload)
                if (text != null) {
                    val key = MemoryNotes.noteKey(sid, seq)
                    _state.update { st ->
                        if (st.chat.messages.any { it.key == key }) st
                        else {
                            val note = ChatMsg(key, MemoryNotes.ROLE, text,
                                ts = System.currentTimeMillis() / 1000, local = true)
                            memoryNoteOverlays[st.chat.longId] =
                                ((memoryNoteOverlays[st.chat.longId] ?: emptyList()) + note)
                                    .distinctBy { it.key }
                            st.copy(chat = st.chat.copy(messages = st.chat.messages + note))
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun profileOfSession(sessionId: String): String? {
        val st = _state.value
        st.groups.entries.forEach { (p, g) ->
            if (g.sessions.any { s -> s.idCandidates.any { matchesId(it, sessionId) } }) return p
        }
        return st.profiles.firstOrNull()?.name
    }

    fun isWorking(row: SessionRow): Boolean =
        _state.value.working.any { wid -> row.idCandidates.any { matchesId(it, wid) } }

    fun workingSinceFor(row: SessionRow): Long? =
        _state.value.workingSince.entries.firstOrNull { e -> row.idCandidates.any { matchesId(it, e.key) } }?.value

    // Official binary has NO prefix/suffix id rule — matching is exact equality only
    // (Llv7;->z used for id comparisons); the short↔long bridge is the session_key
    // field (live-verified 2026-11-24, liveIdMap above).
    private fun matchesId(a: String, b: String): Boolean = a == b

    private fun loadAvatars(profiles: List<String>) {
        val w = ws ?: return
        viewModelScope.launch(Dispatchers.IO) {
            for (p in profiles.take(8)) {
                runCatching {
                    // profiles.get_asset — avatar png base64 (CONTRACT.md; result shape guessed)
                    val res = w.rpc("profiles.get_asset", buildJsonObject {
                        put("name", p) // gateway _resolve_profile wants "name", not "profile"
                        put("asset", "avatar")
                    })
                    val b64 = when (res) {
                        is JsonPrimitive -> res.contentOrNull
                        is JsonObject -> listOf("data", "avatar", "image", "base64", "png")
                            .firstNotNullOfOrNull { (res[it] as? JsonPrimitive)?.contentOrNull }
                        else -> null
                    }
                    val bytes = b64?.let {
                        runCatching {
                            java.util.Base64.getDecoder().decode(it.substringAfterLast(','))
                        }.getOrNull()
                    } ?: return@runCatching
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching
                    withContext(Dispatchers.Main) {
                        _state.update { it.copy(avatars = it.avatars + (p to bmp.asImageBitmap())) }
                    }
                }.onFailure { e ->
                    android.util.Log.d("AvatarFetch", "profile=$p failed: ${e.message}")
                }
            }
        }
    }

    private fun parseNameList(res: JsonElement): List<String> {
        val arr = when (res) {
            is JsonArray -> res
            is JsonObject -> (res["profiles"] ?: res["names"] ?: res["items"]) as? JsonArray
            else -> null
        } ?: return emptyList()
        return arr.mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }
                is JsonObject -> listOf("name", "profile", "id").firstNotNullOfOrNull {
                    (el[it] as? JsonPrimitive)?.contentOrNull
                }
                else -> null
            }
        }
    }

}
