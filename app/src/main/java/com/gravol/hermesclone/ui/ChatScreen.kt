package com.gravol.hermesclone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Link
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import android.net.Uri
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.gravol.hermesclone.model.PendingAttach
import com.gravol.hermesclone.net.EngineStatsClient
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import com.gravol.hermesclone.util.LinkPreviewFetcher
import com.gravol.hermesclone.util.LinkPreviewRules
import com.gravol.hermesclone.util.InlineMedia
import com.gravol.hermesclone.util.MemoryNotes
import androidx.compose.material.icons.outlined.ArrowForwardIos
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gravol.hermesclone.model.ChatMsg
import com.gravol.hermesclone.model.ContextUsage
import com.gravol.hermesclone.model.ModelSheetState
import com.gravol.hermesclone.model.PendingSrq
import com.gravol.hermesclone.model.QueuedPrompt
import com.gravol.hermesclone.model.ToolCard
import com.gravol.hermesclone.state.AppViewModel
import com.gravol.hermesclone.state.ChatState
import com.gravol.hermesclone.state.DictationPhase
import com.gravol.hermesclone.state.UiState

/**
 * Chat surface. Wire contract VERIFIED (capture bundle ev_0e07a669 + live probes 2026-11-24/26):
 * history via GET /api/sessions/<long id>/messages, subscribe via session.resume,
 * send idle via prompt.submit{session_id:<short>, surface:"hermes-android"},
 * stop via session.interrupt, react via message.react, steer via session.steer.
 *
 * vc49 parity pass (2026-11-26), derived from official49-*.png shots + live captures:
 *  - header = inline left row (back | avatar + title | More), no floating pill
 *  - empty chat hero: "What are we working on in <Workspace>?" + hint line
 *  - while a turn runs: Thinking/Writing status bar above the composer with an
 *    elapsed timer; placeholder becomes "Queue a message..."; the mic becomes the
 *    stop square (#402B43 circle + cream square); prompts sent while working collect
 *    in a queue bar (steer / edit / drop)
 *  - finished messages get an action row: date + Copy / React / Branch in new chat
 *    (+ Regenerate on the last assistant reply); user pills get Copy / Edit.
 *    The official has NO long-press menu for message actions anymore.
 *  - markdown tables render as rounded cards; reasoning renders under a collapsible
 *    "Thought" heading
 *  - Session Settings sheet (renamed from Chat Settings) with the context-usage card
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(vm: AppViewModel, onBack: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val chat = st.chat
    var chatMore by remember { mutableStateOf(false) }
    var workspaceSheet by remember { mutableStateOf(false) } // vc52 Choose Workspace
    // vc86: Live Mode needs the mic; dedicated launcher here (the composer's
    // micPermissionLauncher is a different composable and serves dictation)
    val liveMicLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.openLiveMode()
        else Toast.makeText(vm.appContext,
            "Allow microphone for Live Mode", Toast.LENGTH_SHORT).show()
    }
    var attachMenu by remember { mutableStateOf(false) } // vc52 attach popup (hoisted:
    // the outside-tap catcher must sit at screen level, the popup itself in the composer)
    val clipboard = LocalClipboardManager.current
    BackHandler { vm.closeChat(); onBack() }
    BackHandler(enabled = workspaceSheet) { workspaceSheet = false } // vc52

    // vc85: state is keyed on the DURABLE chat.longId, NOT resyncTick. The 2026-11-27
    // state-recreation fix for the wedged-list bug traded a freeze for a visible teleport:
    // every resync (2× per turn settle + every resume) rebuilt the LazyListState, which
    // rendered 1-2 frames at index 0 (thread top, ~45k px away) before the pin effect
    // snapped back — "text moves so fast to a previous message" (Jeff 2026-11-29, VERIFIED
    // in his debug log: KBPIN idx 15→1 dist 45615→54 at 11:08:07.120/.235, twice per
    // settle). The original 11-27 wedge was an out-of-range scrollToItem, already fixed by
    // vc53's rendered-count targeting; and items carry stable keys, so Compose holds the
    // viewport across list replacements natively. Keyed on longId (not shortId — resume
    // mints a new shortId every time) so resume no longer dumps the reader either.
    val listState = remember(chat.longId) { androidx.compose.foundation.lazy.LazyListState() }
    var composerBarH by remember { mutableIntStateOf(0) }
    val streamLen = (chat.streaming?.content?.length ?: 0) + (chat.streaming?.reasoning?.length ?: 0)
    // vc53 FIX (VERIFIED via burst capture 2026-11-27): the LazyColumn renders a FILTERED
    // list (blank tool-only round-trips fold into the turn pill), but every scroll target
    // below used chat.messages.size — an out-of-range index once any row is filtered.
    // LazyListState.scrollToItem with an out-of-range index is a NO-OP, so on tool-heavy
    // turns the view froze at the top of the streaming item with newest text below the
    // fold ("auto scroll isn't working"). Hoist the same filter here and target the REAL
    // rendered count.
    // vc81 session-parity (matched session 20261128_225404_1a496a, official 1.0.0-49):
    // a completed multi-round-trip turn is ONE plain row — "Worked for <user->end> · N
    // messages ›" + divider; every message but the LAST is hidden until expanded, and
    // expansion shows the messages themselves (VERIFIED: official expanded fold renders
    // the hidden assistant bodies inline, not tool rows). Duration is wall-clock from
    // the preceding user row to the turn end (official showed 3 hr, 47 min for a turn
    // our old pill labeled "44 sec · 4 tools"). Streaming turns keep live rendering.
    data class TurnGroup(val anchor: String, val tools: List<ToolCard>,
                         val hidden: List<ChatMsg>, val wallSec: Int?)
    // vc83: effective "Show in this chat" prefs for THIS chat (global + per-chat override),
    // hoisted above the render filter so the "Memory updates" gate can use it.
    // Keyed by the DURABLE long id — session.resume short ids are per-resume and change.
    val effPrefs = st.chatPrefs.withOverrides(st.chatOverrides[chat.longId].orEmpty())
    val (turnMap, hiddenTurnKeys) = remember(chat.messages, chat.streaming != null, chat.running) {
        val map = HashMap<String, TurnGroup>()
        val hiddenKeys = HashSet<String>()
        val msgs = chat.messages
        // vc100: mid-turn the official keeps every text segment as its own row (verified
        // live 2026-12-04: four segment rows + per-call pills while a turn streams) and
        // only folds once the turn settles (vc81 behavior). So WHILE live, the fold hides
        // only blank-content (tool-only/thinking-only) round-trips; text-bearing rows stay
        // visible with their Thought card. Post-settle: unchanged vc81 fold.
        // vc123: `live` must survive the gaps BETWEEN round-trips (tool execution), where
        // streaming is null and message.complete already fired. Jeff (2026-12-09): "most of
        // the response disappears between messages" — the fold recomputed with live=false
        // during every tool gap and hid all committed text until the next message.start.
        // chat.running now stays true for the whole turn (server session.info running=true
        // until turn end), so the fold stays live across round-trips and settles only after.
        val live = chat.streaming != null || chat.running
        var i = 0
        while (i < msgs.size) {
            if (msgs[i].role == "assistant") {
                var j = i
                while (j < msgs.size && msgs[j].role == "assistant") j++
                val run = msgs.subList(i, j).toList()
                val tools = run.flatMap { it.tools }
                if (tools.isNotEmpty() && run.size > 1 && run.none { it.streaming }) {
                    val anchor = run.first().key
                    // vc124: reasoning-only segments count as hidden content too —
                    // Jeff 2026-12-09: previous thinking blocks must stay reachable
                    // inside the expanded fold, not be dropped from it.
                    val hidden = run.dropLast(1).filter { it.content.isNotEmpty() || it.reasoning.isNotEmpty() }
                    val userTs = msgs.getOrNull(i - 1)?.takeIf { it.role == "user" }?.ts
                    val endTs = run.last().ts
                    // ChatMsg.ts is EPOCH SECONDS (server float timestamps parsed
                    // with toLong()) — no /1000 here (the old span code knew)
                    val wallSec = if (userTs != null && endTs != null)
                        (endTs - userTs).toInt().coerceAtLeast(0) else null
                    run.forEach { map[it.key] = TurnGroup(anchor, tools, hidden, wallSec) }
                    // vc145 (Jeff 2026-12-12): no post-settle collapse — the app must read
                    // like the CLI transcript (everything visible; thoughts collapsed to a
                    // preview, tool pill one line), not fold into the official summary pill.
                    // Only blank/tool-only round-trips stay hidden so no bare stamps render.
                    val hideSet = run.dropLast(1).filter { it.content.isEmpty() && it.reasoning.isEmpty() }
                    hideSet.forEach { if (it.key != anchor) hiddenKeys += it.key } // anchor stays rendered (it carries the pill)
                }
                i = j
            } else i++
        }
        map to hiddenKeys
    }
    // official folds tool-only/thinking-only round-trips into the turn summary —
    // blank-content rows render NOTHING unless they carry the turn pill (VERIFIED
    // vs official 2026-11-27: clone was showing bare "Thought" shells per round-trip)
    // vc83: "Memory updates" gate — review.summary note rows (role "system") render only
    // while the effective per-chat preference is ON (global default + this chat's override).
    val renderedMsgs = chat.messages.filter { m ->
        m.key !in hiddenTurnKeys &&
            (m.role != MemoryNotes.ROLE || effPrefs.memoryUpdates) &&
            (
            m.role != "assistant" || m.content.isNotEmpty() || m.streaming ||
                // vc145 (Jeff 2026-12-12): thought rows stay on screen after the turn settles
                // (CLI-style transcript) — collapsed to the 3-line preview, not dropped.
                // While a turn streams they render in full as before (vc100).
                m.reasoning.isNotEmpty() ||
                (turnMap[m.key]?.let { it.anchor == m.key && it.tools.isNotEmpty() } == true))
    }.distinctBy { it.key }
    val totalItems = renderedMsgs.size + if (chat.streaming != null) 1 else 0
    // Follow-the-stream intent. canScrollForward alone is wrong: the list GROWS before the
    // effect runs, so a freshly appended message reads as "user scrolled away" and freezes
    // follow forever (vc37 regression). Track user DRAGS instead; re-arm on reaching bottom.
    // Follow-the-stream: rememberViewportEndOffsetForLastItem reads the PREVIOUS layout pass
    // (effects run before layout), so it tells us where the user actually was when the new
    // delta arrived — at-bottom follows, scrolled-up stays put, dragging back resumes.
    // (canScrollForward is wrong: the list grows before the effect runs, so a fresh message
    // reads as scrolled-away and freezes follow — vc37 regression.)
    // Chat open: land at the bottom once, unconditionally (the incremental follow guard below
    // is correct but useless if the chat opened at the top — vc37/38 regression: initial
    // bottom-scroll relied on racing the effect before first layout, which the emulator lost).
    // vc81 session-parity: the initial bottom-scroll must NOT re-arm on resyncTick.
    // A live session (the parent conversation streams while you read it) resyncs every
    // few seconds; resetting this flag yanked the reader back to the bottom mid-drag
    // (VERIFIED on-device 2026-11-29: drags registered, idx never moved). The official
    // holds the reader's position across silent updates; only OPENING a chat anchors
    // to the bottom (shortId key keeps the vc38 slow-device fix).
    var didInitialScroll by remember(chat.shortId) { mutableStateOf(false) }
    LaunchedEffect(chat.shortId, chat.messages.size) {
        if (!didInitialScroll && chat.messages.isNotEmpty()) {
            listState.scrollToItem((renderedMsgs.size - 1).coerceAtLeast(0), 10_000_000)
            didInitialScroll = true
        }
    }
    // Keyboard raise/lower resizes the transcript viewport but does NOT re-pin it: the newest
    // text hides under the composer. vc53 and earlier keyed this on composerBarH, which NEVER
    // changes here — under adjustResize + edge-to-edge the WINDOW shrinks, the composer keeps
    // its own height (imePadding resolves to 0), so the effect never fired (VERIFIED: zero
    // pin logs on keyboard open). Re-pins on real viewport-height changes (debounced 200ms)
    // when the user was at the bottom BEFORE the resize — user intent is carried ONLY by
    // isScrollInProgress, because a viewport shrink re-anchors the LazyList to its TOP item
    // and post-shrink distance math otherwise misreads an at-bottom view as scrolled away.
    var wasAtBottom by remember { mutableStateOf(true) }
    var lastReportedAtBottom by remember { mutableStateOf(true) } // vc84
    var lastVpH by remember { mutableIntStateOf(0) }
    // vc84: returning to the app with a chat open used to show a stale transcript until a
    // manual pull-to-refresh (missed message.complete + no refetch on resume — Jeff 2026-11-29).
    // LifecycleEventObserver over repeatOnLifecycle: the latter failed to resolve against
    // this toolchain's KMP lifecycle artifacts (3 build cycles), and a new observer is
    // state-synced to ON_RESUME on add — the vm's 5s window dedupes the first-composition hit.
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.refreshChatOnResume()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            // EVERY field inside the lambda: reading info afterwards races the repin's own
            // layout (VERIFIED: post-hoc reads saw the post-repin state and misfollowed).
            KbTrack(
                vpH = info.viewportEndOffset - info.viewportStartOffset,
                scrolling = listState.isScrollInProgress,
                idx = last?.index ?: -1, off = last?.offset ?: 0, size = last?.size ?: 0,
                ti = info.totalItemsCount,
                firstOff = info.visibleItemsInfo.firstOrNull()?.offset ?: 0,
                firstIdx = info.visibleItemsInfo.firstOrNull()?.index ?: 0,
            )
        }.collect { t ->
            if (t.vpH <= 0 || t.idx < 0) return@collect
            val idx = t.idx; val off = t.off; val size = t.size; val ti = t.ti; val vpH = t.vpH
            // TRUE distance from content end: last visible item's bottom vs the bottom of the
            // LAST item, computed from the first visible item's offset + its own offset (exact
            // for rendered items; unrendered ones estimated by average). The old
            // "(ti-1)-lastIdx <= 1" heuristic broke on items TALLER than the viewport: pinned
            // at the bottom of a 1093px item, items below it are unrendered → lastIdx 7 of 10
            // → read as scrolled-away (VERIFIED 19:29 traces).
            val renderedSpan = if (idx > t.firstIdx)
                (off - t.firstOff + size).toDouble() / (idx - t.firstIdx)
            else size.toDouble()
            val endDistance = ((ti - 1 - idx) * renderedSpan).toLong() - off - size + vpH
            val nearEnd = endDistance <= 160L
            val bottomEdgeVisible = off + size <= vpH + 64
            wasAtBottom = when {
                // User intent arrives ONLY through active drags — a viewport resize can never
                // be a scroll, and after a shrink the LazyList re-anchors (keeps the TOP item
                // fixed), so post-shrink distance math reads the old at-bottom view as far
                // from the end (VERIFIED 19:34 trace: dist 4→1296→2166 during the IME anim).
                // Content growth drift is ALSO not intent: a pinned LazyColumn keeps its FIRST
                // visible item fixed, so a growing streaming row pushes the bottom edge above
                // the fold and every edge-based re-check flips a genuinely-at-bottom user to
                // "scrolled away" — freezing follow from the first big burst (VERIFIED 20:10:
                // stuck at the 'Ran 4 commands' pill with the whole essay below the fold).
                // Verdict changes only on drags (where they landed) and is carried across
                // resizes and growth; re-pin effects do the actual pinning.
                t.scrolling -> nearEnd && (bottomEdgeVisible || endDistance <= 0)
                else -> wasAtBottom
            }
            // vc84: report the verdict to the ViewModel on TRANSITIONS ONLY — the vm gates
            // resyncTick state-reset on atBottom so a scrolled-up reader is never dumped to
            // the top of the thread when a resync replaces the list.
            if (wasAtBottom != lastReportedAtBottom) {
                lastReportedAtBottom = wasAtBottom
                vm.setChatAtBottom(wasAtBottom)
            }
            android.util.Log.d("KBPIN", "track scr=${t.scrolling} idx=$idx off=$off size=$size ti=$ti vpH=$vpH dist=$endDistance atB=$wasAtBottom")
            lastVpH = vpH
        }
    }
    LaunchedEffect(listState) {
        var lastVp = -1
        snapshotFlow {
            val vp = listState.layoutInfo
            vp.viewportEndOffset - vp.viewportStartOffset
        }.collect { vp ->
            if (vp == lastVp) return@collect
            lastVp = vp
            delay(200)  // let the IME animation settle
            if (vp != lastVp) return@collect  // changed again during settle
            if (!didInitialScroll) return@collect
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull() ?: return@collect
            // No nearEnd gate here: it needs the same true-distance math as the tracker, and
            // wasAtBottom already encodes "user was at the end" — repinning when at-bottom is
            // a no-op if the view is already pinned.
            if (wasAtBottom && info.totalItemsCount > 0) {
                listState.scrollToItem(info.totalItemsCount - 1, 10_000_000)
            }
        }
    }
    // lastKey in the key set: a resync can REPLACE the list with the SAME size (window
    // slides: oldest item out, newest in) — size-only keys miss that, the LazyColumn keeps
    // the old index and the view freezes mid-list (VERIFIED via resync logging 2026-11-27).
    // vc133: the pin must NOT live inside the restarting effect. vc132's rate gate was dead
    // code: the effect RESTARTS on every delta (~20ms apart) and `delay(60)` never completed,
    // so the body never ran to check the gate — the view stayed frozen mid-thought (Jeff
    // 2026-12-10, second report). Trigger-only effect: check the 300ms throttle in the body
    // (instant, no delay) and launch the actual scroll in the COMPOSITION scope so it is
    // never cancelled by the next delta's restart.
    var lastPinAt by remember { mutableLongStateOf(0L) }
    val followScope = rememberCoroutineScope()
    LaunchedEffect(chat.messages.size, streamLen, chat.messages.lastOrNull()?.key) {
        val now = System.currentTimeMillis()
        if (now - lastPinAt < 300) return@LaunchedEffect
        if (!wasAtBottom) return@LaunchedEffect
        lastPinAt = now
        followScope.launch {
            val ti = listState.layoutInfo.totalItemsCount
            if (ti > 0) listState.scrollToItem(ti - 1, 10_000_000)
        }
    }
    // Dragging back down to the bottom re-arms follow: pin immediately so the newest row is
    // visible without waiting for the next stream delta.
    LaunchedEffect(wasAtBottom) {
        val ti = listState.layoutInfo.totalItemsCount
        if (wasAtBottom && ti > 0 && !listState.isScrollInProgress) {
            listState.scrollToItem(ti - 1, 10_000_000)
        }
    }

    val agentName = if (chat.profile.isBlank() || chat.profile == "default") "Hermes" else chat.profile
    // Workspace label = the official preset names (Ledg;<clinit> @0003 "Chat Folder",
    // @000f "Home Folder", @001a "Custom"). The clone can only observe two of the three
    // today: the profile home renders as "Home Folder", anything else as "Custom".
    val workspaceLabel = chat.currentCwd?.takeIf { it.isNotBlank() }?.let { cwd ->
        if (Regex("^/home/[^/]+$").matches(cwd)) "Home Folder" else "Custom"
    } ?: "Home Folder"

    // vc80: Settings>Chat "Workspace location" consumer — a real header subline under
    // the agent/title. ON = the actual folder the chat works in (session.resume info.cwd).
    // OFF = the chat's project (git_repo_root else cwd from the roster row) — shown ONLY
    // when one actually exists; never a fabricated folder/project, never a placeholder.
    val workspaceSub: String? = if (st.clonePrefs.workspaceLoc) {
        chat.currentCwd?.takeIf { it.isNotBlank() }?.let { folderName(it) }
    } else {
        chat.row?.takeIf { it.gitRepoRoot.isNotBlank() || it.cwd.isNotBlank() }
            ?.let { folderName(it.gitRepoRoot.ifBlank { it.cwd }) }
    }
    // vc80: effective prefs — defined above (hoisted for the vc83 memory-note render gate).

    // vc80: "Open links in Hermes Agent" — link clicks finally have a destination.
    // ON → bounded in-app WebView (no JS, http/https only). OFF → system browser.
    // Session deep links (URLs referencing a KNOWN session id) always route in-app.
    val ctx = LocalContext.current
    var webUrl by remember { mutableStateOf<String?>(null) }
    fun openExternalUrl(u: String) {
        runCatching {
            ctx.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { vm.showToast("No app can open this link") }
    }
    fun openMessageUrl(url: String) {
        // vc93: click path uses normalizeClickable — Tailscale/LAN literal IPs are valid
        // click targets (the SSRF gate in normalize() is for preview FETCHES only).
        val norm = com.gravol.hermesclone.util.LinkPreviewRules.normalizeClickable(url) ?: return
        val sid = runCatching {
            val uri = java.net.URI(norm)
            ((uri.path ?: "") + "/" + (uri.fragment ?: ""))
                .split('/', '?', '&', '=').asSequence()
                .map { it.trim() }.filter { it.length >= 8 }
                .firstNotNullOfOrNull { vm.knownSessionLongId(it) }
        }.getOrNull()
        if (sid != null) { vm.openChatById(sid, chat.profile.ifBlank { "default" }, null); return }
        if (st.clonePrefs.openInHermes) webUrl = norm else openExternalUrl(norm)
    }
    // vc92: long-press on a link is the explicit "give me the browser" gesture, so it
    // always leaves the app — including session deep links and regardless of the
    // "Open links in Hermes Agent" toggle. Tap keeps the existing routing above.
    fun openMessageUrlExternal(url: String) {
        val norm = com.gravol.hermesclone.util.LinkPreviewRules.normalizeClickable(url) ?: return
        openExternalUrl(norm)
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            // vc49 header: inline left row — back | avatar + title | More (no floating pill)
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(HmSurface)
                        .clickable { vm.closeChat(); onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back",
                        tint = HmTextPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                AgentAvatar(name = agentName, bitmap = st.avatars[chat.profile], avatarSize = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.openChatSettings(true) }) {
                    Text(
                        if (chat.messages.isEmpty() && chat.agentLanding) agentName
                        else if (chat.title == "New session") "New Session" else chat.title.ifBlank { agentName },
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        color = HmTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    // vc80 "Workspace location": actual folder (ON) / actual project (OFF,
                    // only when one exists) under the agent's name. Nothing when unknown.
                    if (LocalChatShape.current.headerSub) workspaceSub?.let {
                        Text(it, fontSize = 12.sp, color = HmTextMuted, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                Box {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(HmSurface)
                        .clickable { chatMore = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = "more",
                        tint = HmTextPrimary, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(
                    expanded = chatMore,
                    onDismissRequest = { chatMore = false },
                    containerColor = HmSurface,
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 0.dp,
                    modifier = Modifier.width(234.dp),
                ) {
                    // vc52 (official vc49 crawl 2026-11-27): the More menu has NO
                    // Session Settings row — the header title opens it (off-v50-chatmore.png).
                    // vc86: all three rows are now real (Live Mode voice loop,
                    // Terminal connect sheet, Execution activity sheet).
                    ChatMoreItem(Icons.Filled.Insights, "Live Mode") {
                        chatMore = false
                        if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                            == android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) vm.openLiveMode() else liveMicLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                    HorizontalDivider(color = HmBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                    ChatMoreItem(Icons.Filled.Terminal, "Terminal") {
                        chatMore = false; vm.openTerminal()
                    }
                    ChatMoreItem(Icons.Filled.Code, "Execution") {
                        chatMore = false; vm.openExecution()
                    }
                    HorizontalDivider(color = HmBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                    // vc91: speak each finished reply (same engine as Live Mode)
                    ChatMoreItem(Icons.Filled.VolumeUp,
                        if (st.ttsReplies) "Read replies ✓" else "Read replies") {
                        chatMore = false; vm.toggleTtsReplies()
                    }
                    ChatMoreItem(Icons.Filled.History, "Routines") {
                        chatMore = false; vm.openRoutines()
                    }
                    ChatMoreItem(Icons.Filled.Inventory2, "Artifacts") {
                        chatMore = false; vm.openArtifacts()
                    }
                    HorizontalDivider(color = HmBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                    ChatMoreItem(Icons.Outlined.Archive, "Archive") {
                        chatMore = false
                        chat.row?.let { vm.setArchived(it, true) }
                        vm.closeChat()
                    }
                    ChatMoreItem(Icons.Filled.Delete, "Delete", color = HmDanger) {
                        chatMore = false
                        vm.openDeleteDialog()
                    }
                }
                }
            }
        },
        bottomBar = {
            ChatComposer(
                vm,
                onBarHeight = { composerBarH = it },
                enabled = chat.shortId != null && !chat.sending,
                agentName = agentName,
                running = chat.running,
                writing = !chat.streaming?.content.isNullOrEmpty(),
                workingSinceMs = chat.workingSinceMs,
                // clone-only tok/s (Jeff 2026-11-27): lengths sampled per-second for the rate
                streamLens = Pair(
                    chat.streaming?.reasoning?.length ?: 0,
                    chat.streaming?.content?.length ?: 0,
                ),
                queued = chat.queued,
                spinner = chat.spinner,
                prefill = chat.composerPrefill,
                attachMenu = attachMenu,
                onAttachMenu = { attachMenu = it },
                // vc63: official shows the active model in the composer action row;
                // title-cased slug like the official ("...ud-iq2_xs" → "Ud Iq2 Xs")
                modelName = chat.model?.split('-', '_', '.')
                    ?.filter { it.isNotBlank() }
                    ?.joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercaseChar() } }
                    ?: "",
                onModelClick = { vm.openModelSheet() },
            )
        },
        containerColor = HmBackground,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (chat.error != null) {
                Text(
                    chat.error!!,
                    color = HmDanger, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (chat.loading) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HmLiveBlue, modifier = Modifier.size(28.dp))
                }
            } else if (chat.messages.isEmpty() && chat.streaming == null) {
                // vc49 new-chat hero (shot official49-newchat.png):
                // "What are we working on in <Workspace>?" + hint line
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp)
                        .padding(top = if (chat.agentLanding) 48.dp else 84.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    if (chat.agentLanding) {
                        EmptyChatMascot(size = 64.dp)
                        Spacer(Modifier.height(20.dp))
                    }
                    // vc52: workspace name is a clickable chip that opens the
                    // Choose Workspace sheet (off-v50-hero.png: chip + muted "?").
                    // Compose 1.7.6 has no SpanStyle.ClickabilityStyle — detect the
                    // tap position and hit-test the chip's character range instead.
                    val wsPrefix = "What are we working on\nin "
                    var wsLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
                    Text(
                        if (chat.agentLanding) AnnotatedString("What are we working on?") else buildAnnotatedString {
                            withStyle(SpanStyle(color = HmTextPrimary)) {
                                append(wsPrefix)
                            }
                            withStyle(SpanStyle(color = HmTextPrimary, fontWeight = FontWeight.Bold,
                                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)) {
                                append(workspaceLabel)
                            }
                            withStyle(SpanStyle(color = HmTextPrimary)) { append("?") }
                        },
                        fontSize = if (chat.agentLanding) 20.sp else 22.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = if (chat.agentLanding) 27.sp else 30.sp,
                        textAlign = TextAlign.Center,
                        onTextLayout = { wsLayout = it },
                        modifier = Modifier.pointerInput(workspaceLabel) {
                            detectTapGestures { offset ->
                                val layout = wsLayout ?: return@detectTapGestures
                                val idx = layout.getOffsetForPosition(offset)
                                if (idx in wsPrefix.length until wsPrefix.length + workspaceLabel.length)
                                    workspaceSheet = true
                            }
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (chat.agentLanding) "Ask a question, share an idea, or give your agent something to do."
                        else "Tap the name to work in a project or another folder.",
                        color = HmTextMuted, fontSize = if (chat.agentLanding) 17.sp else 13.sp,
                        lineHeight = 20.sp, textAlign = TextAlign.Center,
                    )
                }
            } else {
                // Official turn grouping (verified 2026-11-24): consecutive assistant
                // rows between user rows are ONE turn; all their tool calls collapse
                // into a single pill anchored at the first tool-bearing row.
                // turnMap + renderedMsgs hoisted above the effects (vc53) so scroll
                // targets use the REAL rendered count, not chat.messages.size.
                val lastAssistantKey = chat.messages.lastOrNull { it.role == "assistant" }?.key
                // vc55c: THE gap bug. A viewport-tall LazyColumn anchors content to its TOP, so
                // whenever the conversation is shorter than the screen the composer floats under
                // hundreds of px of dead space (ROWH trace: content 918px < viewport 1882px —
                // scrollToItem was a no-op, nothing to scroll; every "gap" screenshot was this).
                // stackFromEnd doesn't exist on the LazyColumn overload that takes an explicit
                // state in foundation 1.8.2 (verified against the AAR bytecode), so anchor the
                // wrap-content list to the bottom of a weight(1f) Box instead — chat pinned near
                // the composer; once content overflows the Box fills and scrolling behaves as before.
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(LocalChatShape.current.spacingDp.dp),
                ) {
                    items(renderedMsgs, key = { it.key }) { msg ->
                        val turn = turnMap[msg.key]
                        val isAnchor = turn != null && turn.anchor == msg.key
                        MessageRow(
                            msg,
                            turnTools = if (isAnchor) turn!!.tools else emptyList(),
                            turnDurationSec = if (isAnchor) turn!!.wallSec else null,
                            turnHidden = if (isAnchor) turn!!.hidden else emptyList(),
                            showTools = (turn == null || isAnchor) && effPrefs.showToolCalls,
                            showActions = !(msg.role == "assistant" && msg.content.isEmpty()),
                            showThinking = effPrefs.showThinking,
                            defaultExpandTurn = !effPrefs.foldFinishedTurns,
                            chatStyle = st.clonePrefs.chatStyle,
                            streamReplies = st.clonePrefs.streamReplies,
                            linkPreviews = effPrefs.linkPreviews,
                            onUrl = ::openMessageUrl,
                            onUrlLong = ::openMessageUrlExternal,
                            showRegenerate = msg.key == lastAssistantKey,
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.content))
                                vm.showToast("Copied")
                            },
                            onReact = { vm.openReactionSheet(msg.key) },
                            onBranch = {
                                vm.branchChat(chat.messages.indexOf(msg).takeIf { it >= 0 }?.plus(1))
                            },
                            onRegenerate = { vm.openRegenerateDialog(true) },
                            onEdit = { vm.editMessage(msg) },
                        )
                    }
                    val s = chat.streaming
                    if (s != null) {
                        item(key = "streaming") {
                            // vc137: TAIL-CAP the live row. OOM trace 2026-12-10 11:49 (export
                            // hermex-debug-123341 WS log: reasoning.delta x614 in 1s) showed each
                            // coalesced flush re-parses + re-lays-out the WHOLE growing row — O(n^2)
                            // churn + a multi-MB live AnnotatedString blew the 256MB heap. Render
                            // only the tail (line-boundary aligned); full text lands at
                            // message.complete via the server refetch. Silent, per Jeff.
                            MessageRow(s.liveTail(),
                                showTools = effPrefs.showToolCalls,
                                showThinking = effPrefs.showThinking,
                                chatStyle = st.clonePrefs.chatStyle,
                                streamReplies = st.clonePrefs.streamReplies,
                                linkPreviews = effPrefs.linkPreviews,
                                onUrl = ::openMessageUrl,
                                onUrlLong = ::openMessageUrlExternal,
                                defaultExpandTurn = !effPrefs.foldFinishedTurns)
                        }
                    }
                }
                } // vc55c: end of bottom-anchor Box
            }
            // Phase 3: pending approval/clarify cards for THIS session, pinned above the composer
            val srqs = st.pendingSrqs.filter {
                chat.shortId != null && (it.sessionId == chat.shortId || it.sessionId == chat.longId)
            }
            if (srqs.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    srqs.forEach { SrqCard(vm, it) }
                }
            }
        }
    }

    if (st.modelSheet.open) ModelSheet(vm, st.modelSheet)
    // vc52: outside-tap catcher for the attach popup (PopupProperties in this Compose
    // version has no onDismissRequest). Registered after the Scaffold so it overlays
    // the transcript; the popup window itself draws above it.
    if (attachMenu) {
        BackHandler { attachMenu = false }
        Box(Modifier.fillMaxSize().clickable { attachMenu = false })
    }
    if (chat.settingsSheet) VisualSessionSettingsSheet(vm, st, chat, workspaceLabel)
    if (workspaceSheet) WorkspacePickerSheet(workspaceLabel, onDismiss = { workspaceSheet = false })
    // vc80: in-app browser ("Open links in Hermes Agent" ON). Rendered last so it
    // covers the transcript+composer; its own BackHandler wins (registered later).
    webUrl?.let { u ->
        InAppBrowser(initialUrl = u, onClose = { webUrl = null }, onOpenExternal = ::openExternalUrl)
    }
    if (chat.renameTarget) ChatRenameDialog(vm, chat.title)

    // vc147: official mid-turn send sheet — a message typed while Hermes is working
    // offers Steer / Send later / Stop and send instead of silently queueing.
    chat.sendChoicePrompt?.let { pending ->
        ModalBottomSheet(onDismissRequest = { vm.sendChoice("cancel", pending) }, containerColor = HmSurface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text("Hermes is working", color = HmTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(pending, color = HmTextMuted, fontSize = 14.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
                androidx.compose.material3.FilledTonalButton(
                    onClick = { vm.sendChoice("steer", pending) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = HmLiveBlue.copy(alpha = 0.16f), contentColor = HmLiveBlue),
                ) { Text("Steer current task", fontWeight = FontWeight.SemiBold) }
                androidx.compose.material3.OutlinedButton(
                    onClick = { vm.sendChoice("queue", pending) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) { Text("Send later", color = HmTextPrimary) }
                TextButton(onClick = { vm.sendChoice("stop", pending) },
                    modifier = Modifier.fillMaxWidth()) {
                    Text("Stop and send", color = HmDanger, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // vc49: "Add Reaction" emoji sheet (official49-react-picker.png)
    chat.reactionTargetKey?.let { key ->
        ReactionSheet(
            onDismiss = { vm.openReactionSheet(null) },
            onPick = { emoji -> vm.openReactionSheet(null); vm.react(key, emoji) },
            frequent = vm.frequentReactions,
        )
    }

    // vc49: Regenerate confirm (undo + resubmit the last user prompt — NOTES: the
    // official has no distinct regenerate wire method; session.undo is VERIFIED)
    if (chat.regenerateDialog) {
        AlertDialog(
            onDismissRequest = { vm.openRegenerateDialog(false) },
            containerColor = HmSheetSurface,
            title = { Text("Regenerate this reply?", color = HmTextPrimary, fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold) },
            text = { Text("The reply is replaced with a new answer.",
                color = HmTextMuted, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = { vm.regenerateLastReply() }) {
                    Text("Regenerate", color = HmLiveBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.openRegenerateDialog(false) }) { Text("Cancel", color = HmTextMuted) }
            },
        )
    }

    // official delete confirm (copy verified 2026-11-24)
    if (st.deleteDialog && chat.row != null) {
        AlertDialog(
            onDismissRequest = { vm.closeDeleteDialog() },
            containerColor = HmSheetSurface,
            title = { Text("Delete this conversation?", color = HmTextPrimary, fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold) },
            text = { Text("Its transcript is removed from the server. Archiving keeps it.",
                color = HmTextMuted, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = { vm.deleteSession(chat.row!!); vm.closeChat() }) {
                    Text("Delete", color = HmDanger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.closeDeleteDialog() }) { Text("Cancel", color = HmLiveBlue) }
            },
        )
    }

    // toast snackbar on chat screen too (archive / copied / branch errors)
    st.toast?.let { msg ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp).padding(top = 96.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF0F2A24))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = HmTurnCheck,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(msg, color = HmTextPrimary, fontSize = 15.sp)
            }
        }
    }
}

// Snapshot of the LazyList layout for the keyboard re-pin tracker. Every field is captured
// INSIDE the snapshotFlow lambda — reading layoutInfo afterwards races the re-pin's own layout.
private data class KbTrack(
    val vpH: Int, val scrolling: Boolean,
    val idx: Int, val off: Int, val size: Int, val ti: Int,
    val firstOff: Int, val firstIdx: Int,
)

@Composable
private fun ChatMoreItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
                         color: androidx.compose.ui.graphics.Color = HmTextPrimary, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = color, fontSize = 17.sp) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) },
        onClick = onClick,
    )
}

// Session settings/details presentation lives in SessionSettingsVisual.kt.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspacePickerSheet(workspaceLabel: String, onDismiss: () -> Unit) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    LaunchedEffect(Unit) { sheetState.expand() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = HmSurface,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle(color = HmTextMuted) },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).padding(bottom = 28.dp)
            .heightIn(min = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 160).dp)
            .verticalScroll(rememberScrollState())) {
            Text("Choose Workspace", color = HmTextPrimary, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth()
                    .padding(bottom = 14.dp), textAlign = TextAlign.Center)
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
                    .background(HmBackground).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = HmTextMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("Projects and folders", color = HmTextMuted, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .clickable { onDismiss() }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(workspaceLabel, color = HmTextPrimary, fontSize = 16.sp)
                    Text("Work without a project", color = HmTextMuted, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Projects", color = HmTextMuted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .clickable { /* render-only: project creation not wired */ }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = HmTextPrimary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(14.dp))
                Text("New Project…", color = HmTextPrimary, fontSize = 16.sp)
            }
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = HmBorder.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .clickable { /* render-only: server folder browse not wired */ }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Choose Folder…", color = HmTextPrimary, fontSize = 16.sp)
                    Text("Browse the server's folders", color = HmTextMuted, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun ToggleLine(label: String, desc: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = HmTextPrimary, fontSize = 15.sp)
            Text(desc, color = HmTextMuted, fontSize = 12.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Switch(checked = checked, onCheckedChange = onChecked,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedTrackColor = HmLiveBlue, checkedThumbColor = HmOnAccent,
                uncheckedTrackColor = HmRowHighlight, uncheckedThumbColor = HmTextMuted,
                uncheckedBorderColor = Color.Transparent,
            ))
    }
}

@Composable
private fun ChatRenameDialog(vm: AppViewModel, current: String) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = { vm.openChatRename(false) },
        containerColor = HmSurface,
        title = { Text("Rename session", color = HmTextPrimary) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it },
                singleLine = true, colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = HmTextPrimary, unfocusedTextColor = HmTextPrimary,
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                ))
        },
        confirmButton = {
            TextButton(onClick = { vm.renameChat(text) }) { Text("Save", color = HmLiveBlue) }
        },
        dismissButton = {
            TextButton(onClick = { vm.openChatRename(false) }) { Text("Cancel", color = HmTextMuted) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSheet(vm: AppViewModel, ms: ModelSheetState) {
    ModalBottomSheet(onDismissRequest = { vm.closeModelSheet() }, containerColor = HmSurface) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("Model", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = HmTextPrimary,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            // vc98: current-model card (official parity) — model name + provider + chevron.
            // vc149: the tap cycles the reasoning effort (low->high->xhigh->off);
            // the provider accordion below is tapped from the provider row.
            if (ms.currentModel.isNotBlank()) {
                val currentSlug = ms.providers.firstOrNull { it.isCurrent }?.slug
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HmSheetSurface)
                        .border(1.dp, HmCardBorder, RoundedCornerShape(12.dp))
                        .neonGlow(RoundedCornerShape(12.dp))
                        .clickable(enabled = currentSlug != null) { vm.cycleReasoning() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(modelDisplayName(ms.currentModel), fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, color = HmTextPrimary)
                        val lv = ms.levers
                        val effort = (lv.reasoningEffort.ifBlank { "provider default" })
                            .let { if (it == "none") "thinking off" else it }
                        Text("${ms.currentProvider} · ${modelDisplayName(effort)}", fontSize = 12.sp, color = HmTextMuted)
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null,
                        tint = HmTextMuted, modifier = Modifier.size(18.dp))
                }
            }
            // vc98 levers: state comes from session.info (server truth), never guessed.
            if (ms.levers.model.isNotBlank()) {
                val lv = ms.levers
                val thinkingOn = lv.reasoningEffort != "none"
                Text("Thinking", fontSize = 12.sp, color = HmTextMuted,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                EffortSlider(active = lv.reasoningEffort, enabled = thinkingOn && !ms.busy,
                    onPick = { vm.setReasoningEffort(it) })
                if (lv.reasoningEffort.isBlank())
                    Text("Provider default", fontSize = 11.sp, color = HmTextMuted,
                        modifier = Modifier.padding(top = 2.dp))
                if (thinkingOn && lv.reasoningEffort.isNotBlank() &&
                    lv.reasoningEffortWire.isNotBlank() && lv.reasoningEffortWire != lv.reasoningEffort)
                    Text("This route sends \u201c${modelDisplayName(lv.reasoningEffortWire)}\u201d",
                        fontSize = 11.sp, color = HmPurple, modifier = Modifier.padding(top = 2.dp))
                val caps = vm.currentModelCaps()
                val fastApplicable = caps?.fast ?: true
                Row(Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LeverChip("Thinking", if (thinkingOn) "On" else "Off",
                        active = thinkingOn, danger = false, enabled = !ms.busy,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleThinking() })
                    LeverChip("Fast", when {
                        !fastApplicable -> "n/a"
                        lv.fast -> "On"
                        else -> "Off"
                    }, active = lv.fast && fastApplicable, danger = false,
                        enabled = fastApplicable && !ms.busy,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleFast() })
                    LeverChip("Approve", if (lv.yolo) "YOLO" else "Manual",
                        active = lv.yolo, danger = true, enabled = !ms.busy,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleYolo() })
                }
            }
            // confirm_required lands here mid-list: the note+button used to render only at
            // the very bottom of the scroll, so a tap on any row above the fold looked like
            // "nothing happened". Pin the confirm block under the header so it is always seen.
            if (ms.pending != null) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    ms.note?.let { Text(it, fontSize = 12.sp, color = HmPurple) }
                    TextButton(
                        onClick = { vm.confirmPendingModel() },
                        enabled = !ms.busy,
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("Confirm switch", fontSize = 13.sp, color = HmLiveBlue) }
                }
            }
            if (ms.loading) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HmLiveBlue, modifier = Modifier.size(24.dp))
                }
            }
            ms.providers.forEach { p ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { vm.toggleProvider(p.slug) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontSize = 14.sp, color = HmTextPrimary)
                        Text("${p.models.size} models", fontSize = 11.sp, color = HmTextMuted)
                    }
                    if (p.isCurrent) Text("current", fontSize = 11.sp, color = HmLiveBlue)
                    Spacer(Modifier.width(6.dp))
                    Text(if (ms.expanded == p.slug) "▴" else "▾",
                        fontSize = 14.sp, color = HmTextMuted)
                }
                if (ms.expanded == p.slug) {
                    p.models.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth()
                                .padding(start = 16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !ms.busy) { vm.pickModel(p, m) }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                m, fontSize = 13.sp,
                                color = if (m == ms.currentModel) HmLiveBlue else HmTextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (m == ms.currentModel)
                                Icon(Icons.Filled.Check, contentDescription = null,
                                    tint = HmLiveBlue, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            if (ms.busy) {
                Row(
                    Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(color = HmLiveBlue, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("Switching\u2026", fontSize = 12.sp, color = HmTextMuted)
                }
            }
            // warning notes (endpoint unreachable etc.) stay at the bottom; pending
            // confirmations render pinned under the header (see above) — no double render.
            if (ms.pending == null) ms.note?.let {
                Text(it, fontSize = 12.sp,
                    color = HmDanger,
                    modifier = Modifier.padding(vertical = 6.dp))
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Official effort levels (fc2 enum, VERIFIED decompiled vc49): the wire values are
 *  minimal|low|medium|high|xhigh|max|ultra; display labels Min..Ultra. "Off" is the
 *  Thinking chip (reasoning none), not a slider stop. */
private val EFFORT_LEVELS = listOf(
    "minimal" to "Min", "low" to "Low", "medium" to "Med", "high" to "High",
    "xhigh" to "XHigh", "max" to "Max", "ultra" to "Ultra",
)

/** "unsloth-qwen38-flashnext-ud-iq2_xs" -> "Unsloth Qwen38 Flashnext Ud Iq2 Xs" (official card style) */
private fun modelDisplayName(id: String): String =
    id.split(Regex("[._\\-]+")).filter { it.isNotBlank() }
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

@Composable
private fun EffortSlider(active: String, enabled: Boolean, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(34.dp)) {
            Box(
                Modifier.fillMaxWidth().height(10.dp).align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (enabled) HmSurface else HmSurface.copy(alpha = 0.5f)),
            )
            Row(Modifier.fillMaxSize()) {
                EFFORT_LEVELS.forEach { (lvl, _) ->
                    val isActive = lvl == active && enabled
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .clickable(enabled = enabled) { onPick(lvl) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isActive) {
                            Box(
                                Modifier.size(26.dp).clip(CircleShape)
                                    .background(HmLiveBlue)
                                    .border(2.dp, HmPurple.copy(alpha = 0.6f), CircleShape),
                            )
                        } else {
                            Box(
                                Modifier.size(7.dp).clip(CircleShape)
                                    .background(HmTextMuted.copy(alpha = if (enabled) 0.55f else 0.25f)),
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            EFFORT_LEVELS.forEach { (lvl, label) ->
                val isActive = lvl == active && enabled
                Text(label, fontSize = 11.sp,
                    color = if (isActive) HmLiveBlue else HmTextMuted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = enabled) { onPick(lvl) }
                        .padding(vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun LeverChip(
    title: String,
    sub: String,
    active: Boolean,
    danger: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        danger && active -> HmDanger.copy(alpha = 0.22f)
        active -> HmLiveBlue.copy(alpha = 0.16f)
        else -> HmSheetSurface
    }
    val border = when {
        danger && active -> HmDanger
        active -> HmLiveBlue
        else -> HmCardBorder
    }
    val onColor = when {
        danger && active -> HmDanger
        active -> HmLiveBlue
        else -> HmTextMuted
    }
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .neonGlow(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = if (danger && active) HmDanger else HmTextPrimary)
        Text(sub, fontSize = 11.sp, color = onColor)
    }
}

@Composable
private fun SrqCard(vm: AppViewModel, srq: PendingSrq) {
    var remaining by remember(srq.id) { mutableStateOf(srq.timeoutS) }
    LaunchedEffect(srq.id) {
        while (remaining > 0) { kotlinx.coroutines.delay(1_000); remaining-- }
        vm.dismissSrq(srq.id) // the server auto-times-out the request itself; just clear the card
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HmSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (srq.method) {
            "approval" -> ApprovalBody(vm, srq, remaining)
            "clarify" -> ClarifyBody(vm, srq)
        }
    }
}

@Composable
private fun ApprovalBody(vm: AppViewModel, srq: PendingSrq, remaining: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Approval requested", color = HmLiveBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text("${remaining}s", color = HmTextMuted, fontSize = 11.sp)
    }
    Text(
        srq.command,
        color = HmTextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
        maxLines = 3, overflow = TextOverflow.Ellipsis,
    )
    if (srq.description.isNotBlank()) {
        Text(srq.description, color = HmTextMuted, fontSize = 11.sp)
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        srq.choices.filterNot { it == "always" && !srq.allowPermanent }.forEach { c ->
            val label = when (c) {
                "deny" -> "Deny"
                "once" -> "Allow Once"
                "session" -> "Allow for Session"
                "always" -> "Always Allow"
                else -> c
            }
            TextButton(
                onClick = { vm.answerApproval(srq.id, c) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp, 4.dp),
            ) {
                Text(
                    label, fontSize = 11.sp,
                    color = if (c == "deny") HmDanger else HmLiveBlue,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClarifyBody(vm: AppViewModel, srq: PendingSrq) {
    val answered = remember(srq.id) { mutableStateListOf<String>() }
    val q = srq.questions.firstOrNull { it.qid !in answered } ?: srq.questions.firstOrNull() ?: return
    var custom by remember(srq.id + q.qid) { mutableStateOf("") }
    val selected = remember(srq.id + q.qid) { mutableStateListOf<String>() }

    Text("Clarify", color = HmLiveBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    Text(q.question, color = HmTextPrimary, fontSize = 14.sp)

    if (q.choices.isNotEmpty()) {
        if (q.multiSelect) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                q.choices.forEach { ch ->
                    FilterChip(
                        selected = ch in selected,
                        onClick = { if (ch in selected) selected.remove(ch) else selected.add(ch) },
                        label = { Text(ch, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HmRowHighlight,
                            labelColor = HmTextPrimary,
                            selectedLabelColor = HmTextPrimary,
                        ),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = {
                        val ans = (selected.toList() + custom.takeIf { it.isNotBlank() }.orEmpty())
                            .joinToString(", ")
                        if (ans.isNotBlank()) {
                            answered.add(q.qid)
                            vm.answerClarify(srq.id, q.qid, ans)
                        }
                    },
                ) { Text("Submit", fontSize = 12.sp, color = HmLiveBlue) }
            }
        } else {
            // single select: tapping a choice answers immediately (official behavior)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                q.choices.forEach { ch ->
                    Text(
                        ch,
                        color = HmLiveBlue, fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(HmToolPill)
                            .clickable {
                                answered.add(q.qid)
                                vm.answerClarify(srq.id, q.qid, ch)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.Bottom) {
        OutlinedTextField(
            value = custom,
            onValueChange = { custom = it },
            placeholder = { Text("Other…", fontSize = 12.sp, color = HmTextMuted) },
            modifier = Modifier.weight(1f),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = HmLiveBlue, unfocusedBorderColor = HmBorder,
                focusedTextColor = HmTextPrimary, unfocusedTextColor = HmTextPrimary,
            ),
        )
        Spacer(Modifier.width(6.dp))
        TextButton(
            onClick = {
                if (custom.isNotBlank()) {
                    answered.add(q.qid)
                    vm.answerClarify(srq.id, q.qid, custom.trim())
                }
            },
            enabled = custom.isNotBlank(),
        ) { Text("Send", fontSize = 12.sp, color = if (custom.isNotBlank()) HmLiveBlue else HmTextMuted) }
    }
}


// vc150: the vc142/vc145 ANR fixes stopped re-CONSTRUCTING regexes per line and
// kept stable keys per block — but each rendered line still ran up to four ICU
// regex CALLS inside the Compose measure pass, AND the whole line-walk re-ran
// whenever its scope recomposed. 2026-12-13 crash trace (fresh vc149 install +
// dex2oat busy): main thread parked in MatcherNative.setInputImpl (ICU JNI
// ReleaseStringChars) behind RE_HEADING_FULL.find at ChatScreen.kt:1519. Fix:
// character-walk parsing (no regex on the hot path) + parse results memoized per
// block via remember(block), so an unchanged block never re-parses.
/** Parse a non-fenced markdown block into typed chunks — pure string work, no regex. */
private sealed interface MdChunk {
    data class Heading(val level: Int, val text: String) : MdChunk
    data class ItemList(val items: List<Pair<String, String>>) : MdChunk // marker -> body
    data class Para(val text: String) : MdChunk
    data class Table(val header: List<String>, val body: List<List<String>>) : MdChunk
    // vc152: `MEDIA:/abs/path` line -> inline image card (custom addition, not parity)
    data class Media(val path: String) : MdChunk
}

/** vc150: "^#{1,6}\s+rest$" without regex — level 1..6, then at least ONE whitespace
 *  (the old pattern's \s+; '#foo' has no whitespace after the hashes and stays prose),
 *  then the heading text. */
private fun headingLine(l: String): Pair<Int, String>? {
    var k = 0
    while (k < l.length && l[k] == '#') k++
    if (k == 0 || k > 6) return null
    var p = k
    while (p < l.length && (l[p] == ' ' || l[p] == '\t')) p++
    return if (p > k) k to l.substring(p) else null  // empty remainder allowed, old regex semantics
}

/** vc150: vc118 list-marker detection, character-walked (was two regexes, one call
 *  PER line of every displayed message). "-"/"*"/"+" bullets, "N."/"N)" numbered —
 *  exact parity with "^[-*+]\s+" / "^(\d+)[.)]\s+": at least one whitespace char
 *  must DIRECTLY follow the marker (so "1.5 km" stays prose, not a list item). */
private fun listMarker(line: String): String? {
    val c = line.getOrNull(0) ?: return null
    if ((c == '-' || c == '*' || c == '+') && line.length > 1 && (line[1] == ' ' || line[1] == '\t')) return "•"
    var k = 0
    while (k < line.length && line[k] in '0'..'9') k++
    val p = k + 1
    if (k > 0 && k < line.length && (line[k] == '.' || line[k] == ')') &&
        p < line.length && (line[p] == ' ' || line[p] == '\t'))
        return line.substring(0, k) + "."
    return null
}

/** vc150: strips one list marker plus its following whitespace(s) — parity with
 *  RE_LIST_ITEM_STRIP's "^([-*+]|\d+[.)])\s+" removal. */
private fun stripListMarker(line: String): String {
    val c = line.getOrNull(0) ?: return line
    if ((c == '-' || c == '*' || c == '+') && line.length > 1 && (line[1] == ' ' || line[1] == '\t'))
        return line.drop(2).trimStart()
    var k = 0
    while (k < line.length && line[k] in '0'..'9') k++
    val p = k + 1
    if (k > 0 && k < line.length && (line[k] == '.' || line[k] == ')') &&
        p < line.length && (line[p] == ' ' || line[p] == '\t'))
        return line.drop(p).trimStart()
    return line
}

/** vc150: "^:---+:?" cell validator without regex (table-separator check). */
private fun isSepCell(s0: String): Boolean {
    val s = s0.trim()
    var i = 0
    if (s.isNotEmpty() && s[0] == ':') i = 1
    var j = i
    while (j < s.length && s[j] == '-') j++
    if (j - i < 2) return false
    return j == s.length || (j == s.length - 1 && s[j] == ':')
}

/** vc150: the language-tag check for the first line of a fenced block (was one regex
 *  call per code block). Same ASCII set as the old [a-zA-Z0-9+#-]* pattern. */
private fun isFenceLangTag(l: String): Boolean =
    if (l.isEmpty()) true else l.all { (it in 'a'..'z') || (it in 'A'..'Z') || (it in '0'..'9') || it in "+#-" }

/** vc150: pure line-walk replacing the composable-body walk (ANR hot path). */
private fun mdChunks(block: String): List<MdChunk> {
    val lines = block.lines()
    val out = mutableListOf<MdChunk>()
    var j = 0
    while (j < lines.size) {
        val l = lines[j].trim()
        if (l.startsWith("|") && j + 1 < lines.size && isTableSep(lines[j + 1].trim())) {
            val header = splitTableRow(l)
            j += 2
            val body = mutableListOf<List<String>>()
            while (j < lines.size && lines[j].trim().startsWith("|")) {
                body.add(splitTableRow(lines[j].trim()))
                j++
            }
            out.add(MdChunk.Table(header, body))
            continue
        }
        if (l.isBlank()) { j++; continue }
        // vc152: `MEDIA:/abs/path` -> inline image. startsWith guard first (one string
        // compare on non-matching lines), tolerating a leading tick like InlineMedia does.
        val m0 = if (l.startsWith("`")) l.removePrefix("`").trimStart() else l
        if (m0.startsWith("MEDIA:")) {
            val mp = InlineMedia.pathOf(l)
            if (mp != null) { out.add(MdChunk.Media(mp)); j++; continue }
        }
        val h = headingLine(l)
        if (h != null) {
            out.add(MdChunk.Heading(h.first, h.second)); j++; continue
        }
        val marker = listMarker(l)
        if (marker != null) {
            val items = mutableListOf<Pair<String, String>>()
            var k2 = j
            while (k2 < lines.size) {
                val m = listMarker(lines[k2].trim()) ?: break
                items.add(m to stripListMarker(lines[k2].trim()))
                k2++
            }
            out.add(MdChunk.ItemList(items)); j = k2; continue
        }
        // vc150: paragraph = consecutive plain lines joined into one Text; a heading
        // line always starts a new paragraph (vc150: any leading '#', matching the
        // old RE_HEADING_PREFIX break semantics closely enough for real replies).
        val para = StringBuilder()
        var k3 = j
        while (k3 < lines.size) {
            val pl = lines[k3].trim()
            if (pl.isBlank() || listMarker(pl) != null ||
                (pl.startsWith("#") && headingLine(pl) != null) || pl.startsWith("|")) break
            // vc152: a MEDIA line splits the paragraph (renders as an image card)
            if (pl.removePrefix("`").trimStart().startsWith("MEDIA:") && InlineMedia.pathOf(pl) != null) break
            if (para.isNotEmpty()) para.append('\n')
            para.append(pl)
            k3++
        }
        // vc150: the walk MUST make forward progress every iteration. A line starting
        // with "|" that fails the separator test (table not confirmed) used to break
        // the paragraph loop immediately with k3 == j — infinite ANR loop in the walk
        // (both old and new versions carried it). If no chunk was consumed, skip one line.
        if (k3 <= j) k3 = j + 1
        else out.add(MdChunk.Para(para.toString()))
        j = k3
    }
    return out
}

/** vc150: render the memoized parse — no string walking inside the composition. */
@Composable
private fun MdChunks(chunks: List<MdChunk>, onUrl: (String) -> Unit, onUrlLong: (String) -> Unit) {
    chunks.forEach { chunk ->
        when (chunk) {
            is MdChunk.Table -> { TableCard(chunk.header, chunk.body); Spacer(Modifier.height(4.dp)) }
            is MdChunk.Heading -> LinkableText(inlineMd(chunk.text), onUrl, onUrlLong, color = HmTextPrimary,
                fontSize = (19 - chunk.level).coerceIn(14, 18).sp,
                fontWeight = FontWeight.Bold, lineHeight = 24.sp,
                modifier = Modifier.padding(top = 4.dp))
            is MdChunk.ItemList -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chunk.items.forEach { (mk, body) ->
                    Row(Modifier.fillMaxWidth()) {
                        ListMarkerCell(mk)
                        LinkableText(inlineMd(body), onUrl, onUrlLong, color = HmTextPrimary,
                            fontSize = 17.sp, lineHeight = 25.5.sp,
                            modifier = Modifier.weight(1f))
                    }
                }
            }
            is MdChunk.Para -> LinkableText(inlineMd(chunk.text), onUrl, onUrlLong, color = HmTextPrimary,
                fontSize = 17.sp, lineHeight = 25.5.sp)
            is MdChunk.Media -> MediaLineCard(chunk.path)
        }
    }
}

/** vc152: `MEDIA:` line -> bordered image card; tap opens the fullscreen viewer.
 *  Bytes come from the gateway (/api/files/download, same source as artifact
 *  thumbnails), decoded on Dispatchers.IO with a sampled cap. Failure -> honest
 *  "unavailable" row instead of an empty box. Custom addition — the official
 *  app shows an artifact chip only. */
@Composable
private fun MediaLineCard(path: String) {
    // vc159: non-image extensions get the tap-to-download file card instead.
    if (!com.gravol.hermesclone.util.InlineMedia.isImageExt(path)) { FileLineCard(path); return }
    var state by remember(path) { mutableStateOf<InlineMediaSpec>(InlineMediaSpec.Loading) }
    LaunchedEffect(path) {
        state = InlineMediaSpec.Loading
        // vc152 streaming guard: while a reply is still streaming the MEDIA line grows
        // char-by-char (new path string -> LaunchedEffect restarts). The tiny delay lets
        // the line settle so we fetch ONCE instead of one 404 per flush tick.
        kotlinx.coroutines.delay(400)
        val bmp = withContext(Dispatchers.IO) {
            com.gravol.hermesclone.util.InlineMedia.fetchBitmap(path)
        }
        state = bmp?.let { InlineMediaSpec.Loaded(it) } ?: InlineMediaSpec.Failed
    }
    when (val s = state) {
        InlineMediaSpec.Loading -> Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(HmToolPill).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp,
                color = HmTextMuted, trackColor = Color.Transparent)
            Spacer(Modifier.width(10.dp))
            Text("Loading image…", color = HmTextMuted, fontSize = 13.sp)
        }
        is InlineMediaSpec.Loaded -> {
            var viewer by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .border(1.dp, HmBorder, RoundedCornerShape(12.dp))
                .background(HmToolPill)
                .clickable { viewer = true }) {
                Image(s.bmp.asImageBitmap(),
                    contentDescription = "Image: ${path.substringAfterLast('/')}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth())
            }
            if (viewer) MediaViewerDialog(s.bmp, path, onDismiss = { viewer = false })
        }
        InlineMediaSpec.Failed -> Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(HmToolPill).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Image, null, tint = HmTextMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Image unavailable: ${path.substringAfterLast('/')}",
                color = HmTextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        else -> {} // sealed exhaustiveness
    }
}

/** vc159: non-image `MEDIA:` line -> file chip. Tap fetches the bytes from the
 *  gateway, caches them locally, and hands them to the Android share sheet so Jeff
 *  can open/save/forward anywhere. Custom addition beyond official parity. */
@Composable
private fun FileLineCard(path: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileName = path.substringAfterLast('/').ifBlank { path }
    var busy by remember(path) { mutableStateOf(false) }
    var error by remember(path) { mutableStateOf<String?>(null) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(HmToolPill)
            .clickable(enabled = !busy) {
                busy = true; error = null
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        com.gravol.hermesclone.util.InlineMedia.fetchBytes(path)
                    }
                    if (bytes == null) {
                        busy = false; error = "download failed"; return@launch
                    }
                    // cache under cacheDir/hermex_files so FileProvider can hand a URI out
                    val dir = java.io.File(ctx.cacheDir, "hermex_files").apply { mkdirs() }
                    val f = java.io.File(dir, fileName)
                    val ok = runCatching { f.writeBytes(bytes); true }.getOrDefault(false)
                    if (!ok) { busy = false; error = "save failed"; return@launch }
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                    val mime = android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, "Open $fileName")) }
                    busy = false
                }
            }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp,
                color = HmTextMuted, trackColor = Color.Transparent)
        } else {
            Icon(Icons.Filled.InsertDriveFile, null, tint = HmTextMuted, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(fileName, color = HmTextPrimary, fontSize = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(error ?: if (busy) "Downloading…" else "Tap to download",
                color = if (error != null) Color(0xFFE57373) else HmTextMuted, fontSize = 12.sp)
        }
    }
}
/** vc154: fullscreen viewer — pinch to zoom, drag to pan, tap or X to close.
 *  Pan is clamped to the drawn image bounds (accounting for ContentScale.Fit
 *  letterboxing) so you can never drag the picture off into the black. Custom,
 *  none in official. */
@Composable
private fun MediaViewerDialog(bmp: android.graphics.Bitmap, path: String, onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    var scale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize().background(Color.Black)) {
            val vw = constraints.maxWidth.toFloat()
            val vh = constraints.maxHeight.toFloat()
            // Drawn size of the Fit-letterboxed image at scale 1.
            val k = minOf(vw / bmp.width, vh / bmp.height)
            val drawnW = bmp.width * k
              .let { if (it <= 0f) 1f else it } // avoid 0/0 if a 1px tile ever lands here
            val drawnH = bmp.height * k
            // vc155 FIX: bounds must be computed LIVE from the current scale state at
            // each event — a val captured at composition time stays pinned to the
            // scale=1 letterbox value (maxPan=0) and pan was coerceIn'd back to zero.
            fun liveMaxPanX(s: Float) = ((drawnW * s - vw).coerceAtLeast(0f)) / 2f
            fun liveMaxPanY(s: Float) = ((drawnH * s - vh).coerceAtLeast(0f)) / 2f
            // vc158: over-pan margin (Jeff: zoomed image should be able to rise off the
            // bottom edge, leaving blank space below it). 20% of the smaller dimension
            // gives room to park the image off-edge; NOT spring-loaded — the bounds are
            // live per-event, so async springs would fight the gesture mid-pinch.
            val overPad = 0.2f * minOf(vw, vh)
            // vc157: NO async clamping — it fought the synchronous focal adjustment
            // mid-pinch and snapped the image (the "jumps around"). Reset at zoom-out
            // happens inline in the gesture loop instead.
            Image(bmp.asImageBitmap(), contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = panX; translationY = panY
                    })
            // Pointer handling: >=2 fingers pinch (scale); 1 finger drags (pan).
            // A clean tap (no move, no pinch) closes. Any drag keeps zoom.
            Box(Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var lastDist = 0f
                        var pinched = false
                        var moved = false
                        var downX = 0f
                        var downY = 0f
                        var lastPanX = 0f
                        var lastPanY = 0f
                        var hadPan = false
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                pinched = true
                                val dx = pressed[0].position.x - pressed[1].position.x
                                val dy = pressed[0].position.y - pressed[1].position.y
                                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                                if (lastDist > 0f && d > 0f) {
                                    // vc156 FIX: focal zoom — the pinch midpoint stays FIXED
                                    // across the scale change. Old behavior scaled around the
                                    // screen center, so pinching anywhere off-center teleported
                                    // the image to a "random spot" (then clamp snapped it).
                                    val s0 = scale
                                    val s1 = (s0 * d / lastDist).coerceIn(1f, 6f)
                                    if (s1 != s0) {
                                        val cx = vw / 2f; val cy = vh / 2f
                                        val mx = (pressed[0].position.x + pressed[1].position.x) / 2f
                                        val my = (pressed[0].position.y + pressed[1].position.y) / 2f
                                        // vc157 FIX: full inverse of the center-origin scale.
                                        // Keeping viewport point p visually fixed means
                                        // t1 = t0 + (p - c)(s0 - s1). vc156 used (1 - s1/s0),
                                        // which is only right at s0=1; every zoomed pinch left
                                        // residual drift that accumulated into "jumps around"
                                        // and pinned the far edge out of reach.
                                        panX += (mx - cx) * (s0 - s1)
                                        panY += (my - cy) * (s0 - s1)
                                        scale = s1
                                    }
                                }
                                lastDist = d
                                if (scale <= 1.05f) { panX = 0f; panY = 0f }
                                else {
                                    // synchronous clamp — bounds shrink as you zoom back out
                                    val bx = liveMaxPanX(scale) + overPad; val by = liveMaxPanY(scale) + overPad
                                    panX = panX.coerceIn(-bx, bx)
                                    panY = panY.coerceIn(-by, by)
                                }
                            } else {
                                val p = ev.changes[0].position
                                // single finger down-or-continue: track drag for pan + tap test
                                if (downX == 0f && downY == 0f && !hadPan) { downX = p.x; downY = p.y }
                                if (hadPan) {
                                    // continued drag => pan delta (clamp to LIVE bounds + over-pan pad)
                                    val mx = liveMaxPanX(scale) + overPad; val my = liveMaxPanY(scale) + overPad
                                    panX = (panX + (p.x - lastPanX)).coerceIn(-mx, mx)
                                    panY = (panY + (p.y - lastPanY)).coerceIn(-my, my)
                                }
                                val tdx = p.x - downX; val tdy = p.y - downY
                                if (tdx * tdx + tdy * tdy > 144) moved = true
                                lastPanX = p.x; lastPanY = p.y; hadPan = true
                            }
                        }
                        // finger-up: close only on a plain tap (never pinched, never moved).
                        if (!pinched && !moved) onDismiss()
                    }
                })
            Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .background(Color(0x99000000))) {
                Box(Modifier.fillMaxWidth()) {
                    Text(path.substringAfterLast('/'), color = Color.White, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterStart)
                            .padding(start = 12.dp, end = 48.dp))
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterEnd)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close image viewer",
                            tint = Color.White)
                    }
                }
                Text("${"%.0f".format(scale * 100)}% · pinch/drag to move · tap to close",
                    color = Color(0xAAFFFFFF), fontSize = 11.sp,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
            }
        }
    }
}

private sealed interface InlineMediaSpec {
    data object Loading : InlineMediaSpec
    data class Loaded(val bmp: android.graphics.Bitmap) : InlineMediaSpec
    data object Failed : InlineMediaSpec
}

private fun isTableSep(line: String): Boolean =
    line.startsWith("|") && line.endsWith("|") &&
        line.trim('|').split('|').all { isSepCell(it) }

/** Minimal markdown: fenced ``` blocks, **bold**, `inline code`, and — vc49 —
 *  pipe tables rendered as rounded cards (header #131331 / body #070727, centered
 *  columns) instead of raw pipe text (shot official49-chat-scroll2.png). */
@Composable
private fun MdText(raw: String, onUrl: (String) -> Unit = {}, onUrlLong: (String) -> Unit = onUrl) {
    // vc142: stream-growth ANR fix. Streaming invalidates this group every flush
    // tick (~25-40ms); before this, the WHOLE block list re-rendered each tick —
    // SlotTable clear/gap-fill over thousands of slots per message = the 2026-12-11
    // ANR trace (ComposerImpl.end → clearSlotGap → Arrays.fill @ MdText). Parse here
    // stays O(content) cheap string work, but each block renders under a stable
    // content key, so unchanged blocks skip recomposition entirely during growth;
    // only the last (appending) block re-renders per tick.
    val blocks = remember(raw) { raw.split("```") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEachIndexed { i, block ->
            key(i, block) {
            if (i % 2 == 1) {
                // fenced code block — first line may be the language tag
                val lines = block.lines()
                val code = if (lines.firstOrNull()?.let { isFenceLangTag(it) } == true)
                    lines.drop(1).joinToString("\n") else block.trim()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HmToolPill)
                        .padding(10.dp),
                ) {
                    Text(code, color = HmTextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            } else {
                // vc150: parse under remember(block) — ANR-class hot path: the line
                // walk + chunk build runs ONCE per distinct block text instead of
                // every recomposition of every displayed message (2026-12-13 trace:
                // main thread in ICU regex JNI behind inner-measure MessageRow).
                val chunks = remember(block) { mdChunks(block) }
                MdChunks(chunks, onUrl, onUrlLong)
            }
            } // key(i, block) — vc142 stable-content render boundary
        }
    }
}

// vc150: isTableSep now lives above the MdText body, character-walked (duplicate
// deleted here — RE_TABLE_SEP_CELL is gone).

/** vc67: downsample attachment bytes to ~300px for the composer chip thumbnail. */
private fun decodeThumbBitmap(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? =
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 300 || bounds.outHeight / sample > 300) sample *= 2
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample },
        ).asImageBitmap()
    }.getOrNull()

private fun splitTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

/** vc49 markdown table card: rounded, header row #131331, body #070727, columns centered. */
@Composable
private fun TableCard(header: List<String>, body: List<List<String>>) {
    val cols = header.size
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().background(HmTableHeader)) {
            header.forEach { cell ->
                Text(cell, color = HmTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(10.dp))
            }
        }
        body.forEach { row ->
            Row(Modifier.fillMaxWidth().background(HmTableBody)) {
                (0 until cols).forEach { c ->
                    Text(row.getOrElse(c) { "" }, color = HmTextPrimary, fontSize = 13.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(10.dp))
                }
            }
        }
    }
}

/** vc150: listMarker was moved above, char-walked (regex-free hot path — old version
 *  here still referenced the deleted RE_BULLET_MARKER/RE_NUMBER_MARKER and shadowed
 *  the new one anyway; nothing else needed it). */

/** vc118: hanging-indent marker column — gray dot for bullets, number for lists. */
@Composable
private fun ListMarkerCell(marker: String) {
    Box(
        Modifier.width(22.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (marker == "•") {
            // composable theme getters can't be read inside DrawScope — capture first
            val dot = HmTextMuted
            Canvas(Modifier.size(6.dp)) { drawCircle(dot) }
        } else {
            Text(marker, color = HmTextPrimary, fontSize = 15.sp, lineHeight = 25.5.sp)
        }
    }
}

/** vc80: string-annotation tag for clickable links inside message text. */
private const val TAG_URL = "hmurl"

@Composable
private fun inlineMd(line: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < line.length) {
        when {
            // [label](url) → label in blue + clickable (vc80: real destination —
            // Settings ▸ Chat ▸ "Open links in Hermes Agent" decides in-app vs browser)
            line[i] == '[' -> {
                val close = line.indexOf("](", i + 1)
                val end = if (close > 0) line.indexOf(')', close + 2) else -1
                if (end > 0) {
                    val url = com.gravol.hermesclone.util.LinkPreviewRules
                        .normalizeClickable(line.substring(close + 2, end))
                    val start = length
                    withStyle(SpanStyle(color = HmLiveBlue)) { append(line.substring(i + 1, close)) }
                    if (url != null) addStringAnnotation(TAG_URL, url, start, length)
                    i = end + 1
                } else { append(line[i]); i++ }
            }
            // bare http(s) URL → blue + clickable
            line[i] == 'h' && com.gravol.hermesclone.util.LinkPreviewRules.bareUrlAt(line, i) != null -> {
                val bare = com.gravol.hermesclone.util.LinkPreviewRules.bareUrlAt(line, i)!!
                val url = com.gravol.hermesclone.util.LinkPreviewRules.normalizeClickable(bare.first)
                val start = length
                withStyle(SpanStyle(color = HmLiveBlue)) { append(line.substring(i, bare.second)) }
                if (url != null) addStringAnnotation(TAG_URL, url, start, length)
                i = bare.second
            }
            line.startsWith("**", i) -> {
                val end = line.indexOf("**", i + 2)
                if (end > 0) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(line.substring(i + 2, end))
                    }
                    i = end + 2
                } else { append(line[i]); i++ }
            }
            line[i] == '`' -> {
                val end = line.indexOf('`', i + 1)
                if (end > 0) {
                    withStyle(SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = HmToolPill,
                    )) { append(line.substring(i + 1, end)) }
                    i = end + 1
                } else { append(line[i]); i++ }
            }
            else -> { append(line[i]); i++ }
        }
    }
}

/**
 * vc80: Text with clickable link annotations. Compose 1.7.6 has no SpanStyle click
 * style (same pattern as the vc52 hero workspace chip): capture the layout, hit-test
 * the tap offset, look up the "hmurl" string annotation at that character.
 *
 * vc92: long-press a link → always the system browser, regardless of the
 * "Open links in Hermes Agent" setting (tap keeps honouring it). The gesture is only
 * claimed when the DOWN lands on a link annotation — a press that starts on ordinary
 * text is left unconsumed so SelectionContainer's long-press-to-select still works.
 */
@Composable
private fun LinkableText(
    text: AnnotatedString,
    onUrl: (String) -> Unit,
    onUrlLong: (String) -> Unit = onUrl,
    color: androidx.compose.ui.graphics.Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight? = null,
    modifier: Modifier = Modifier,
) {
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight,
        onTextLayout = { layout = it },
        modifier = modifier.pointerInput(text) {
            val longMs = viewConfiguration.longPressTimeoutMillis
            val slop2 = viewConfiguration.touchSlop * viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(false)
                val l = layout ?: return@awaitEachGesture
                val hit = l.getOffsetForPosition(down.position)
                val url = text.getStringAnnotations(TAG_URL, hit, hit).firstOrNull()?.item
                    ?: return@awaitEachGesture   // not a link: leave it to text selection
                val x0 = down.position.x
                val y0 = down.position.y
                val startMs = down.uptimeMillis
                var firedLong = false
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) {                 // lifted: a tap unless long already fired
                        if (!firedLong) { ch.consume(); onUrl(url) }
                        break
                    }
                    if (ch.isConsumed) break
                    val dx = ch.position.x - x0
                    val dy = ch.position.y - y0
                    if (dx * dx + dy * dy > slop2) break
                    if (!firedLong && ch.uptimeMillis - startMs >= longMs) {
                        firedLong = true
                        ch.consume()
                        onUrlLong(url)
                    }
                }
            }
        },
    )
}

/** basename of a folder path with the same Home mapping as SessionRow.project. */
private fun folderName(path: String): String {
    val base = path.trimEnd('/').substringAfterLast('/')
    return when {
        base.isBlank() || base == "/" || base.equals("jeff", true) -> "Home"
        else -> base
    }
}

/**
 * vc80 "Link previews": real metadata card for one web link in a completed assistant
 * reply. Fetch is off-main, cancellable (LaunchedEffect), cached (LruCache 50) and only
 * ever runs while the toggle is on. Error / blocked / non-html → NOTHING renders (never
 * a fake preview). The card itself opens the link through the same openMessageUrl path.
 */
@Composable
private fun LinkPreviewCard(url: String, onOpen: (String) -> Unit) {
    var outcome by remember(url) {
        mutableStateOf<LinkPreviewFetcher.Outcome?>(com.gravol.hermesclone.util.LinkPreviewFetcher.peek(url))
    }
    LaunchedEffect(url) {
        if (outcome == null) outcome = com.gravol.hermesclone.util.LinkPreviewFetcher.fetch(url)
    }
    val p = (outcome as? LinkPreviewFetcher.Outcome.Ok)?.preview ?: return
    Column(
        Modifier.fillMaxWidth().padding(top = 2.dp)
            .clip(RoundedCornerShape(12.dp)).background(HmSurface)
            .border(1.dp, HmBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable { onOpen(url) }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Link, null, tint = HmLiveBlue, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(p.siteName ?: p.host, color = HmTextMuted, fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        p.title?.let {
            Text(it, color = HmTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        p.description?.let {
            Text(it, color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// vc137: live-row tail cap. See the OOM note at the "streaming" item call site.
// Only the LIVE row is capped; committed rows render in full (history is bounded
// separately). Cut is line-boundary aligned so a half-line fence/table header at
// the window's top edge doesn't mis-parse the whole visible tail.
const val LIVE_TAIL_CHARS = 8_000

fun ChatMsg.liveTail(tail: Int = LIVE_TAIL_CHARS): ChatMsg {
    if (!streaming) return this
    if (content.length <= tail && reasoning.length <= tail) return this
    fun cut(s: String): String {
        if (s.length <= tail) return s
        val start = s.length - tail
        val nl = s.indexOf('\n', start)
        return if (nl in 0 until s.length) s.substring(nl + 1) else s.substring(start)
    }
    return copy(content = cut(content), reasoning = cut(reasoning))
}

@Composable
private fun MessageRow(
    msg: ChatMsg,
    turnTools: List<ToolCard> = emptyList(),
    turnDurationSec: Int? = null,
    turnHidden: List<ChatMsg> = emptyList(),
    showTools: Boolean = true,
    showThinking: Boolean = true,
    defaultExpandTurn: Boolean = false,
    showActions: Boolean = false,
    showRegenerate: Boolean = false,
    // vc79: Settings>Chat consumers. chatStyle 0=Standard (plain, official default),
    // 1=Bubbles (assistant body in a chat card). streamReplies=false suppresses the
    // growing answer text until message.complete — the whole reply appears at once.
    chatStyle: Int = 0,
    streamReplies: Boolean = true,
    // vc80: "Link previews" gate + link-click destination callback
    linkPreviews: Boolean = true,
    onUrl: (String) -> Unit = {},
    onUrlLong: (String) -> Unit = onUrl,
    onCopy: () -> Unit = {},
    onReact: () -> Unit = {},
    onBranch: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onEdit: () -> Unit = {},
) {
    // vc83: "Memory updates" note row (review.summary). The producer text already carries
    // the 💾 glyph and the honest summary ("💾 Self-improvement review: …") — we render it
    // verbatim, muted, like the official TUI's system line. Never grouped into a turn,
    // no action row, no link previews (it's a local note, not a reply).
    if (msg.role == MemoryNotes.ROLE) {
        Text(
            msg.content,
            color = HmTextMuted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        )
        return
    }
    if (msg.role == "user") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Box(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .neonGlow(RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    // vc138: CRT mode drops the hard stroke — the glow's innermost
                    // band is the readable edge (soft falloff, no neon line).
                    .then(if (LocalCrt.current) Modifier else Modifier.border(1.dp, HmBorder, RoundedCornerShape(24.dp)))
                    .background(HmUserBubble)
                    .padding(horizontal = 15.dp, vertical = 10.dp),
            ) {
                // vc78: substring selection + system Copy inside the user pill
                // (long-press → handles → Copy). The whole-message Copy action row
                // below is unchanged.
                SelectionContainer {
                    Text(msg.content, color = HmTextPrimary, fontSize = 17.sp, lineHeight = 24.sp)
                }
            }
            if (msg.reactions.isNotEmpty()) ReactionChips(msg.reactions.map { it.emoji })
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)) {
                if (showActions && LocalChatShape.current.actionRow) {
                    MsgAction("Copy", Icons.Filled.ContentCopy, onCopy)
                    MsgAction("Edit", Icons.Filled.Edit, onEdit)
                }
                if (LocalChatShape.current.stamps) msg.ts?.let {
                    Text(userStamp(it), color = HmTextMuted, fontSize = 11.sp,
                        modifier = Modifier.padding(start = 2.dp))
                }
            }
        }
        return
    }
    // vc109: never render a bare stamp — an assistant row with no body (blank content,
    // no tools, not streaming) has nothing to show; the official folds these away.
    // vc145: reasoning-only rows now DO have a body (the collapsed 3-line Thought).
    if (!msg.streaming && msg.content.isBlank() && turnTools.isEmpty() && msg.reasoning.isBlank()) return
    // assistant
    Column(Modifier.fillMaxWidth()) {
        // vc49: thoughts render inline under a collapsible "Thought" heading (gray),
        // not a separate card (shot official49-chat-scroll2.png). Default collapsed.
        if (showThinking && LocalChatShape.current.thoughtRow && msg.reasoning.isNotBlank() && (msg.content.isNotEmpty() || msg.streaming || turnTools.isNotEmpty() || !msg.streaming)) {
            // vc130 (Jeff 2026-12-10): CLI-style chronological layout. While a thought
            // streams it shows IN FULL — no cap, the transcript follows the bottom; when
            // the segment commits it collapses to a TWO-LINE preview; tap anywhere on the
            // block to expand the full text, tap again to collapse. Supersedes the vc38
            // 78dp-capped auto-scroll card.
            val thinking = msg.streaming
            var open by remember(msg.key) { mutableStateOf(thinking) }
            LaunchedEffect(thinking) { if (!thinking) open = false }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .clickable { open = !open },
            ) {
                Row(
                    Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null, tint = HmTextMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thought", color = HmTextMuted, fontSize = 13.sp)
                }
                AnimatedVisibility(visible = open) {
                    Text(
                        msg.reasoning,
                        color = HmTextMuted, fontSize = 12.sp, fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
                    )
                }
                if (!open) {
                    // vc130: collapsed = preview of the thought (tap expands). vc145 (Jeff
                    // 2026-12-12): three lines instead of two — his explicit dial for the
                    // app to read like a CLI transcript while staying glance-sized.
                    Text(
                        msg.reasoning,
                        color = HmTextMuted, fontSize = 12.sp, fontStyle = FontStyle.Italic,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
                    )
                }
            }
        }
        if (showTools && (turnTools.isNotEmpty() || msg.tools.isNotEmpty())) {
            TurnPill(if (turnTools.isNotEmpty()) turnTools else msg.tools,
                key = msg.key, defaultExpanded = defaultExpandTurn, durationSec = turnDurationSec,
                hiddenMsgs = turnHidden, showThinking = showThinking, onUrl = onUrl, onUrlLong = onUrlLong,
                modifier = Modifier.padding(bottom = 6.dp))
        }
        // vc79: streamReplies=Off → the growing answer is not painted until the turn
        // completes (whole reply appears at once). Thinking/tool rows and the composer
        // activity bar are untouched — the user still sees that Hermes is working.
        // vc81: the fold anchor's own body lives INSIDE the expanded pill (official);
        // the row itself paints only the plain summary row.
        if (msg.content.isNotEmpty() && turnHidden.isEmpty() && !(msg.streaming && !streamReplies)) {
            // vc78: selectable body — paragraphs, headings, inline code, tables and
            // fenced code blocks all live inside ONE SelectionContainer per message.
            // Skipped while streaming (token-by-token replacement makes handles
            // thrash); the finished message is selectable the moment it settles.
            val body: @Composable () -> Unit = {
                if (msg.streaming) MdText(msg.content, onUrl, onUrlLong)
                else SelectionContainer { MdText(msg.content, onUrl, onUrlLong) }
            }
            if (msg.role == "assistant" && chatStyle == 1) {
                // Bubbles: official assistant chat card (measured #272740 on the
                // Official palette → theme-aware HmSheetSurface.card token).
                Column(
                    Modifier.fillMaxWidth()
                        .neonGlow(RoundedCornerShape(LocalChatShape.current.bubbleRadiusDp.dp))
                        .clip(RoundedCornerShape(LocalChatShape.current.bubbleRadiusDp.dp))
                        // vc138: CRT mode drops the hard stroke — the glow's innermost
                        // band is the readable edge (soft falloff, no neon line).
                        .then(if (LocalCrt.current) Modifier else Modifier.border(1.dp, HmBorder, RoundedCornerShape(LocalChatShape.current.bubbleRadiusDp.dp)))
                        .background(HmSheetSurface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) { body() }
            } else body()
        }
        // vc80 "Link previews": real preview cards for web links in the COMPLETED
        // assistant text (code excluded, ≤3 per message). Off or failed fetch → zero
        // cards and zero network. User clicks on the link text/card always work.
        if (msg.role == "assistant" && !msg.streaming && linkPreviews && msg.content.isNotBlank()) {
            val links = remember(msg.content) { LinkPreviewRules.extractLinks(msg.content).take(3) }
            if (links.isNotEmpty()) {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    links.forEach { LinkPreviewCard(it, onUrl) }
                }
            }
        }
        // Live activity belongs only above the composer. Keep the writing cursor,
        // but never duplicate the Thinking/tool caption or empty-row spinner here.
        if (msg.streaming && msg.content.isNotEmpty()) {
            val blink by rememberInfiniteTransition(label = "cursor").animateFloat(
                initialValue = 1f, targetValue = 0.15f,
                animationSpec = infiniteRepeatable(
                    tween(530, easing = FastOutSlowInEasing), RepeatMode.Reverse,
                ),
                label = "blink",
            )
            Text("▌", color = HmLiveBlue.copy(alpha = blink), fontSize = 14.sp)
        }
        if (msg.usageLine != null) {
            // Official collapsed-turn row: "Worked for Ns · M tools  >" + divider.
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { /* expand turn detail: phase 4 (NOTES) */ }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(msg.usageLine, color = HmTextMuted, fontSize = 13.sp,
                        modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.ArrowForwardIos, contentDescription = null,
                        tint = HmTextMuted, modifier = Modifier.size(12.dp))
                }
                HorizontalDivider(color = HmBorder.copy(alpha = 0.35f), thickness = 1.dp)
            }
        }
        if (msg.reactions.isNotEmpty()) ReactionChips(msg.reactions.map { it.emoji })
        if (((showActions && LocalChatShape.current.actionRow) ||
                    (LocalChatShape.current.stamps && msg.ts != null)) && !msg.streaming) {
            // vc49 assistant action row: date + Copy / React / Branch in new chat
            // (+ Regenerate on the last assistant message). Accessibility labels are
            // exactly these strings (verified on official 2026-11-26). vc102: the
            // stamp and the icons gate INDEPENDENTLY (Shapes & layout knobs).
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)) {
                if (LocalChatShape.current.stamps)
                    Text(msg.ts?.let { userStamp(it) } ?: "", color = HmTextMuted, fontSize = 11.sp,
                        modifier = Modifier.padding(end = 6.dp))
                if (showActions && LocalChatShape.current.actionRow) {
                    MsgAction("Copy", Icons.Filled.ContentCopy, onCopy)
                    MsgAction("React", Icons.Filled.EmojiEmotions, onReact)
                    MsgAction("Branch in new chat", Icons.Filled.CallSplit, onBranch)
                    if (showRegenerate) MsgAction("Regenerate", Icons.Filled.Refresh, onRegenerate)
                }
            }
        }
    }
}

/** Small icon action with the exact official accessibility label. */
@Composable
private fun MsgAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(icon, contentDescription = label, tint = HmTextMuted, modifier = Modifier.size(16.dp))
    }
}

/** Reaction chips under a message (persisted via display_metadata.reactions). */
@Composable
private fun ReactionChips(emojis: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 4.dp)) {
        emojis.distinct().forEach { e ->
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(HmSurface)
                .padding(horizontal = 7.dp, vertical = 3.dp)) {
                Text(e, fontSize = 13.sp)
            }
        }
    }
}

/** Official user-row stamp: "Nov 23, 8:59 PM" */
private fun userStamp(epochSec: Long): String =
    java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.US)
        .format(java.util.Date(epochSec * 1000))

/**
 * Official collapses a finished turn's tool calls into ONE row:
 * green check circle + "Ran N commands and made M tool calls" + chevron;
 * tap expands the individual tool rows. Live turns show a blue spinner.
 * (commands = terminal calls; everything else counts as a tool call)
 */
@Composable
private fun TurnPill(tools: List<ToolCard>, key: String, defaultExpanded: Boolean = false,
                     durationSec: Int? = null, hiddenMsgs: List<ChatMsg> = emptyList(),
                     showThinking: Boolean = true,
                     onUrl: (String) -> Unit = {}, onUrlLong: (String) -> Unit = onUrl,
                     modifier: Modifier = Modifier) {
    var expanded by remember(key) { mutableStateOf(defaultExpanded) }
    val commands = tools.count { it.name == "terminal" }
    val others = tools.size - commands
    val allDone = tools.all { it.done }
    // vc81 official-fold variant (matched session, official 1.0.0-49): plain muted row,
    // no capsule, no check icon; caption counts HIDDEN MESSAGES, duration is wall-clock
    // user->turn-end ("Worked for 3 hr, 47 min · 4 messages" VERIFIED); chevron sits
    // right after the text (› collapsed, ⌄ expanded) with a divider under the row;
    // expanding paints the hidden assistant bodies inline, not tool rows.
    if (hiddenMsgs.isNotEmpty() && tools.isEmpty()) {
        val dur = durationSec?.let {
            when {
                it >= 3600 -> "%d hr, %d min".format(it / 3600, (it % 3600) / 60)
                it >= 60 -> "%d min, %d sec".format(it / 60, it % 60)
                else -> "%d sec".format(it)
            }
        }
        val n = hiddenMsgs.size
        val label = "Worked for ${dur ?: "…"} · $n ${if (n == 1) "message" else "messages"}"
        // vc102 strip-style knob: the official app's CURRENT fold row is a capsule pill
        // (HmTurnPill bg, rounded ends); the vc81 plain muted row + divider stays as the
        // alternate. Default (false) = vc81 look; preset "March to Nous" flips it.
        val pill = LocalChatShape.current.stripPill
        Column(modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .then(if (pill) Modifier
                        .clip(RoundedCornerShape(50)).background(HmTurnPill)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                    else Modifier
                        .clip(RoundedCornerShape(8.dp)).padding(vertical = 6.dp))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, color = HmTextMuted, fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                // vc102: official's collapsed pill chevron points DOWN (⌄ = ExpandMore);
                // the plain vc81 row keeps its › / ⌄ pair. (Outlined ExpandLess isn't in
                // this project's icons artifact, and ⌄ is what we need anyway.)
                Icon(if (pill || expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ArrowForwardIos,
                    contentDescription = null, tint = HmTextMuted, modifier = Modifier.size(12.dp))
            }
            if (!pill) HorizontalDivider(color = HmBorder.copy(alpha = 0.35f), thickness = 1.dp)
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    // vc124: hidden segments keep their Thought blocks — Jeff
                    // 2026-12-09: previous thinking must stay reachable in app.
                    hiddenMsgs.forEach { HiddenTurnMsg(it, showThinking, onUrl, onUrlLong) }
                }
            }
        }
        return
    }
    // Legacy single-message/live pill: official pre-fold phrasing "Worked for 5 min,
    // 58 sec · 6 tools" (VERIFIED 2026-11-27); expanded detail card keeps the
    // "Ran N commands..." rows.
    val label = buildString {
        append("Ran ")
        append(if (commands == 1) "1 command" else "$commands commands")
        if (others > 0) {
            append(" and made ")
            append(if (others == 1) "a tool call" else "$others tool calls")
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(HmGreen.copy(alpha = 0.10f))
                .border(1.dp, HmGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .neonGlow(RoundedCornerShape(16.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (allDone) {
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(HmGreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null,
                        tint = Color(0xFF06210B), modifier = Modifier.size(14.dp))
                }
            } else {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = HmGreen)
            }
            Spacer(Modifier.width(10.dp))
            Text(label, color = HmTextPrimary, fontSize = 14.sp,
                modifier = Modifier.weight(1f))
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null, tint = HmTextMuted, modifier = Modifier.size(20.dp))
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.padding(top = 8.dp, start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tools.forEach { ToolPill(it) }
                // vc124: Thought blocks survive the fold (see vc81 variant above).
                hiddenMsgs.forEach { HiddenTurnMsg(it, showThinking, onUrl, onUrlLong) }
            }
        }
    }
}

/** vc124: one hidden segment inside an expanded turn fold — its Thought block
 *  (collapsed to a two-line preview by default, tap to open, same look as the
 *  inline Thought row — vc130) followed by its message body. Reasoning-only
 *  segments render just the Thought. `showThinking=false` hides the Thought
 *  block but keeps the body. */
@Composable
private fun HiddenTurnMsg(msg: ChatMsg, showThinking: Boolean,
                          onUrl: (String) -> Unit, onUrlLong: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (showThinking && msg.reasoning.isNotBlank()) {
            var open by remember(msg.key) { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .clickable { open = !open },
            ) {
                Row(
                    Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null, tint = HmTextMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thought", color = HmTextMuted, fontSize = 13.sp)
                }
                AnimatedVisibility(visible = open) {
                    Text(
                        msg.reasoning,
                        color = HmTextMuted, fontSize = 12.sp, fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
                    )
                }
                if (!open) {
                    Text(
                        msg.reasoning,
                        color = HmTextMuted, fontSize = 12.sp, fontStyle = FontStyle.Italic,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
                    )
                }
            }
        }
        if (msg.content.isNotEmpty()) {
            SelectionContainer { MdText(msg.content, onUrl, onUrlLong) }
        }
    }
}

@Composable
private fun ToolPill(t: ToolCard) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        // left tree connector (official indents tool rows under the summary pill)
        Box(Modifier.width(2.dp).height(36.dp).background(HmBorder))
        Spacer(Modifier.width(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(HmGreen.copy(alpha = 0.10f))
                .border(1.dp, HmGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .neonGlow(RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(if (t.name == "terminal") Icons.Filled.Terminal else Icons.Filled.Build,
                contentDescription = null, tint = HmGreen, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(toolLabel(t), color = HmTextPrimary, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold)
            if (t.context.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(t.context, color = HmTextMuted, fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun toolLabel(t: ToolCard): String = when {
    t.name == "terminal" -> if (t.done) "Ran command" else "Running command"
    t.name == "execute_code" || t.name == "code" -> "Execute code"
    t.done -> "Ran ${t.name}"
    else -> "Using ${t.name}"
}

/**
 * vc49 composer (official49-chat2.png / official49-chat-idle.png):
 *  - above the pill, while running: full-width status bar (no fill) — spinner +
 *    "Thinking…"/"Writing…" + elapsed timer
 *  - above the pill: queue bar for prompts collected while a turn runs
 *    (steer-now / edit / drop controls)
 *  - placeholder "Message <agent>…" idle → "Queue a message..." while running
 *  - the mic button becomes the stop square (#402B43 circle + cream square) while
 *    running; send circle hidden while running (the stop square is the action)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatComposer(
    vm: AppViewModel,
    onBarHeight: (Int) -> Unit = {},
    enabled: Boolean,
    agentName: String,
    running: Boolean,
    writing: Boolean,
    workingSinceMs: Long?,
    streamLens: Pair<Int, Int> = 0 to 0,
    queued: List<QueuedPrompt>,
    spinner: String,
    prefill: String?,
    attachMenu: Boolean = false,
    onAttachMenu: (Boolean) -> Unit = {},
    modelName: String = "",
    onModelClick: () -> Unit = {},
) {
    var text by remember { mutableStateOf("") }
    // Foundation 1.8.1 persists the text field's scroller (WITH its orientation) via
    // rememberSaveable. A turn that ends while the app is backgrounded restores the
    // horizontal (single-line) scroller into the now multi-line composer and
    // CoreTextField throws "Mismatching scroller orientation" on the first
    // composition (14x launch crash, Pixel 10a; repro'd on Pixel 8 vc96).
    // key(running) gives the field a fresh saveable slot on every mode flip, so a
    // stale scroller can never restore into the opposite mode. Focus is re-requested
    // after the flip so the IME survives a turn ending mid-type.
    val composerFocus = androidx.compose.ui.focus.FocusRequester()
    var composerHadFocus by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(running) {
        if (composerHadFocus) runCatching { composerFocus.requestFocus() }
    }
    val composerView = androidx.compose.ui.platform.LocalView.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var barHPx by remember { mutableIntStateOf(0) }
    var barWPx by remember { mutableIntStateOf(0) }
    // ---- vc66: + menu pickers (gateway image.attach_bytes / pdf.attach / file.attach) ----
    val ctx = LocalContext.current
    val chatUi by vm.state.collectAsStateWithLifecycle()
    val pendAttach = chatUi.chat.pendingAttachments
    var camFile by remember { mutableStateOf<java.io.File?>(null) }
    fun readUriB64(uri: Uri): String? = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }
    }.getOrNull()
    fun displayName(uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else uri.lastPathSegment ?: "file"
        } ?: (uri.lastPathSegment ?: "file")
    }.getOrElse { uri.lastPathSegment ?: "file" }
    fun launchCamera(launcher: androidx.activity.result.ActivityResultLauncher<Uri>) {
        val f = java.io.File.createTempFile("hermex_", ".jpg", ctx.cacheDir)
        camFile = f
        launcher.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f))
    }
    // vc69: dictation transcript lands in the composer (append, keep existing draft)
    LaunchedEffect(chatUi.pendingDictation) {
        val t = chatUi.pendingDictation ?: return@LaunchedEffect
        text = if (text.isBlank()) t else "$text ${t.trim()}"
        vm.consumePendingDictation()
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startDictation()
        else Toast.makeText(ctx, "Allow microphone to dictate", Toast.LENGTH_SHORT).show()
    }
    val startOrAskMic = {
        if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) vm.startDictation()
        else micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camFile
        if (ok && f != null && f.exists()) {
            runCatching { Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) }
                .onSuccess { vm.attachImage(it, f.name) }
                .onFailure { Toast.makeText(ctx, "could not read photo", Toast.LENGTH_SHORT).show() }
        }
    }
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camFile
        if (ok && f != null && f.exists()) {
            runCatching { Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) }
                .onSuccess { vm.attachImage(it, "scan-${f.name}") }
                .onFailure { Toast.makeText(ctx, "could not read photo", Toast.LENGTH_SHORT).show() }
        }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val b = readUriB64(uri)
            if (b != null) vm.attachImage(b, displayName(uri))
            else Toast.makeText(ctx, "could not read image", Toast.LENGTH_SHORT).show()
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = displayName(uri)
            val b = readUriB64(uri)
            when {
                b == null -> Toast.makeText(ctx, "could not read file", Toast.LENGTH_SHORT).show()
                name.substringAfterLast('.', "").lowercase() in
                    listOf("jpg", "jpeg", "png", "gif", "bmp", "webp") -> vm.attachImage(b, name)
                name.lowercase().endsWith(".pdf") -> vm.attachPdf(b, name)
                else -> {
                    val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                    vm.attachFile("data:$mime;base64,$b", name)
                }
            }
        }
    }
    // ---- vc57 slash autocomplete (official parity: VERIFIED on official 1.0.0-54 —
    // "N matches" card floats above the composer; rows = icon, blue /name, gray desc,
    // category badge; data is the complete.slash RPC verbatim) ----
    var slashItems by remember { mutableStateOf<List<com.gravol.hermesclone.util.SlashItem>>(emptyList()) }
    var slashReplaceFrom by remember { mutableIntStateOf(0) }
    var slashDismissed by remember { mutableStateOf(false) }
    var slashLastToken by remember { mutableStateOf("") }
    // the "/" token under edit = first whitespace-delimited segment (position-0 command mode)
    val slashToken = text.takeWhile { !it.isWhitespace() }
    // vc59 P1 fix (Jeff: "impossible to use"): VERIFIED on official 1.0.0-54 — the popup
    // closes the instant a space completes the command word ("/steer " -> gone, stays gone
    // while typing the argument). We used to keep it open whenever the FIRST word was a
    // slash, so the outside-tap catcher sat over the send button for the whole message.
    // vc79: the `&& enabled` clause is GONE — the official app intercepts slash locally
    // BEFORE any session/ws gating (/help works with no session), and the popup is pure
    // local UI. Previously a session-less draft or an in-flight send killed the popup.
    val slashOpen = !slashDismissed && slashToken.startsWith("/") &&
        text.none { it.isWhitespace() } && slashItems.isNotEmpty()
    LaunchedEffect(text) {
        // vc59: reset dismissal only when the TOKEN changes — the old unconditional reset
        // re-opened the popup right after accepting a row (token "/ste" -> "/steer"),
        // which read as the flicker/reopen loop Jeff hit.
        if (slashToken != slashLastToken) slashDismissed = false
        slashLastToken = slashToken
        if (!slashToken.startsWith("/")) { slashItems = emptyList(); return@LaunchedEffect }
        delay(180) // official popup lands a beat after typing — debounce keeps WS quiet
        if (text.takeWhile { !it.isWhitespace() } != slashToken) return@LaunchedEffect
        vm.warmSlashCatalog()
        var (items, rf) = vm.slashCompletions(slashToken)
        if (text.takeWhile { !it.isWhitespace() } != slashToken) return@LaunchedEffect
        if (items.isEmpty()) {
            // vc79 hardening: an empty first result used to keep the popup DEAD until
            // the token changed — if the WS was mid-reconnect the user saw "no popup at
            // all" and typing more couldn't recover it. Retry once after a beat.
            delay(600)
            if (text.takeWhile { !it.isWhitespace() } != slashToken) return@LaunchedEffect
            val retry = vm.slashCompletions(slashToken)
            if (text.takeWhile { !it.isWhitespace() } == slashToken) { items = retry.first; rf = retry.second }
        }
        if (text.takeWhile { !it.isWhitespace() } == slashToken) {
            slashItems = items
            slashReplaceFrom = rf ?: slashToken.length
        }
    }
    // vc52 popup lesson: PopupProperties has no onDismissRequest in this Compose —
    // back + outside-tap catcher close it.
    // vc61 P1 (Jeff, reproduced on vc60 with real Gboard taps): the full-screen
    // catcher Popup window sat OVER the keyboard — every keystroke tap hit the
    // catcher instead of Gboard, so the letter was lost AND the popup closed.
    // The catcher is gone; the card popup itself now does dismissOnClickOutside.
    if (slashOpen) {
        BackHandler { slashDismissed = true }
    }
    // replace-from semantics mirror desktop slash-input.ts applyCompletion
    fun applyCompletionTo(value: String, item: com.gravol.hermesclone.util.SlashItem): String {
        val rf = slashReplaceFrom.coerceIn(0, value.length)
        val row = if (rf > 0 && value[rf - 1] == '/' && item.text.startsWith("/"))
            item.text.drop(1) else item.text
        return value.substring(0, rf) + row
    }
    fun acceptSlash(item: com.gravol.hermesclone.util.SlashItem) {
        text = applyCompletionTo(text, item)
        // keep slashLastToken in sync so the token-change reset in LaunchedEffect doesn't
        // immediately re-open the popup under the just-accepted command (vc59)
        slashLastToken = text.takeWhile { !it.isWhitespace() }
        slashDismissed = true
    }
    fun submitCurrent() {
        val t = text.trim()
        if (t.isEmpty() && vm.state.value.chat.pendingAttachments.isEmpty()) return
        if (slashOpen) {
            val top = slashItems.first()
            val next = applyCompletionTo(text, top)
            // Desktop whitespace-delta rule (slash-input.ts): accept only when the
            // completion actually changes the token, else fall through to submit.
            // VERIFIED 2026-11-28: the official mobile app swallows send forever while
            // its popup is open (infinite accept loop) — we deliberately avoid that trap.
            if (next != text && next.trimEnd() != text.trimEnd()) {
                text = next
                slashLastToken = text.takeWhile { !it.isWhitespace() }
                slashDismissed = true; return
            }
        }
        // vc66: staged attachments ride along — images/PDFs are already queued
        // server-side (their sendText is the gateway's "[User attached ...]" line);
        // files contribute their @file: ref. Chips clear on submit.
        val pend = vm.state.value.chat.pendingAttachments
        val finalText = (listOf(t) + pend.map { it.sendText })
            .filter { it.isNotBlank() }.joinToString("\n")
        if (finalText.isBlank()) return
        vm.sendPrompt(finalText, userInitiated = true)
        vm.clearPendingAttachments()
        text = ""
        slashItems = emptyList()
        // vc70: honor the persisted Chat setting "Dismiss keyboard after sending".
        // LocalSoftwareKeyboardController.hide() is a no-op on many IMEs (verified:
        // keyboard stayed); InputMethodManager with the view token actually works.
        if (vm.state.value.clonePrefs.dismissKb) {
            // Gboard re-shows the IME while the field still holds focus — clear focus
            // first, then hide (both needed; hide alone was a no-op in QA).
            focusManager.clearFocus()
            val imm = ctx.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(composerView.windowToken, 0)
        }
    }
    // Edit (queued or user pill) pushes text back into the composer
    LaunchedEffect(prefill) {
        if (!prefill.isNullOrEmpty()) { text = prefill; vm.consumeComposerPrefill() }
    }
    // elapsed timer for the working-status bar
    var now by remember(workingSinceMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(workingSinceMs) {
        if (workingSinceMs != null) {
            while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }
        }
    }
    // clone-only tok/s readout (Jeff 2026-11-27): sample streaming reasoning/content lengths
    // every 500ms, chars/4 → tok/s, EMA-smoothed (alpha 0.35) so bursts don't jitter.
    // Phase = which channel grew most recently: purple "thinking" vs blue decode — matches
    // the HermexV4 chip semantics. Hidden when nothing is flowing (tool-running gaps).
    var tokPerSec by remember { mutableFloatStateOf(0f) }
    var thinkPhase by remember { mutableStateOf(true) }
    // vc144: engine-live tok/s from the radiance engine's own /metrics endpoint —
    // the SAME source the webui's Decode/Prefill tiles read (radiance:decode_/prefill_
    // tokens_per_second). The phone talks to the engine over Tailscale directly, so
    // the gateway is not involved; if the engine is unreachable these stay null and
    // the chars/4 estimate below remains the fallback. Host is the active gateway's
    // host with the engine-web port (18109), the port the webui is served on.
    var engineP by remember { mutableStateOf<Float?>(null) }
    var engineD by remember { mutableStateOf<Float?>(null) }
    val engineUrl = remember(vm.state.value.activeGateway?.baseUrl) {
        vm.state.value.activeGateway?.baseUrl?.replace(Regex(":\\d+$"), "")?.let { "$it:18109" }
    }
    LaunchedEffect(running, engineUrl) {
        if (!running || engineUrl == null) { engineP = null; engineD = null; return@LaunchedEffect }
        try {
            while (true) {
                val s = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    EngineStatsClient.fetch(engineUrl)
                }
                if (s != null) {
                    engineP = s.prefillTps?.toFloat()
                    engineD = s.decodeTps?.toFloat()
                } else {
                    engineP = null; engineD = null
                }
                delay(700)
            }
        } catch (_: kotlinx.coroutines.CancellationException) { }
    }
    // streamLens is a plain param — the ticker must read the LATEST value, not the one
    // captured at effect start: mirror it into state on every recomposition.
    var lensR by remember { mutableIntStateOf(0) }
    var lensC by remember { mutableIntStateOf(0) }
    lensR = streamLens.first; lensC = streamLens.second
    LaunchedEffect(running) {
        if (!running) { tokPerSec = 0f; return@LaunchedEffect }
        var lastR = lensR
        var lastC = lensC
        var first = true
        while (true) {
            delay(500)
            val r = lensR; val c = lensC
            if (!first) {
                val dR = (r - lastR).coerceAtLeast(0)
                val dC = (c - lastC).coerceAtLeast(0)
                if (dR > 0 || dC > 0) {
                    val inst = ((dR + dC) / 4f) * 2f
                    tokPerSec = tokPerSec * 0.65f + inst * 0.35f
                    thinkPhase = dR >= dC
                } else {
                    tokPerSec *= 0.6f // quiet (tool running / between phases): decay toward 0
                }
            }
            first = false
            lastR = r; lastC = c
        }
    }
    // vc138: edge-to-edge composer sat flush in the screen's rounded corners / gesture
    // area when the keyboard is down. Lift the bar by the nav inset + a small margin in
    // that case; with the keyboard up, imePadding already clears everything (no double lift).
    val __density = LocalDensity.current
    val __imeBottomPx = WindowInsets.ime.getBottom(__density)
    val __liftPx = if (__imeBottomPx > 0) 0 else
        WindowInsets.navigationBars.getBottom(__density) + with(__density) { 12.dp.roundToPx() }
    Column(
        Modifier.fillMaxWidth().imePadding().background(HmBackground)
            .onSizeChanged { onBarHeight(it.height); barHPx = it.height; barWPx = it.width }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .padding(bottom = with(__density) { __liftPx.toDp() }),
    ) {
        // vc52: "+" opens the official 6-row attach popup card above the composer
        // (off-v50-attachmenu.png: Camera / Scan Document / Photo Library / Files /
        // Drawing / Voice Message). RENDER-ONLY — rows dismiss the menu; pickers not wired.
        if (attachMenu) {
            // vc60: same rule as the slash card — Popups over the composer stay
            // focusable=false so they can never steal IME focus.
            androidx.compose.ui.window.Popup(
                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
                alignment = Alignment.BottomStart,
                offset = androidx.compose.ui.unit.IntOffset(36, -(barHPx + 8)),
            ) {
                Column(
                    Modifier
                        .width(188.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(HmSurface)
                        .padding(vertical = 10.dp),
                ) {
                    val rows = listOf(
                        Icons.Outlined.PhotoCamera to "Camera",
                        Icons.Outlined.DocumentScanner to "Scan Document",
                        Icons.Outlined.PhotoLibrary to "Photo Library",
                        Icons.Outlined.Folder to "Files",
                        Icons.Outlined.Draw to "Drawing",
                        Icons.Outlined.GraphicEq to "Voice Message",
                    )
                    rows.forEach { (icon, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onAttachMenu(false)
                                    when (label) {
                                        "Camera" -> launchCamera(cameraLauncher)
                                        "Scan Document" -> launchCamera(scanLauncher)
                                        "Photo Library" -> photoLauncher.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        "Files" -> fileLauncher.launch(arrayOf("*/*"))
                                        // Drawing canvas + voice recorder/transcription are
                                        // not ported yet — honest notice, not a dead row.
                                        else -> Toast.makeText(ctx,
                                            "$label coming soon", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, contentDescription = label, tint = HmTextPrimary,
                                modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(15.dp))
                            Text(label, color = HmTextPrimary, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
        // vc57: slash popup card floats above the composer (off-hel-popup/off-bare-slash2:
        // "N matches" header right-aligned, rows = ⚡/⌘ icon, blue /name, gray one-line
        // description, outlined category badge). Full composer width, ~8 rows visible.
        if (slashOpen) {
            // vc60 P1 (Jeff: "/u -> popup drops, press u again and it types"): THIS card
            // Popup was focusable=true by default and stole IME focus from the composer,
            // so the first keystroke after it opened/closed went nowhere. vc59 only fixed
            // the catcher Popup — every Popup over the composer must be focusable=false.
            androidx.compose.ui.window.Popup(
                onDismissRequest = { slashDismissed = true },
                properties = androidx.compose.ui.window.PopupProperties(
                    focusable = false,
                    dismissOnClickOutside = true,
                ),
                alignment = Alignment.BottomStart,
                offset = androidx.compose.ui.unit.IntOffset(26, -(barHPx + 8)),
            ) {
                val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
                Column(
                    Modifier
                        .width(screenW - 68.dp)  // official card: ~34dp margins each side
                        .clip(RoundedCornerShape(18.dp))
                        .background(HmSurface)
                        .padding(top = 10.dp, bottom = 6.dp),
                ) {
                    Text("${slashItems.size} matches", color = HmTextMuted, fontSize = 12.sp,
                        textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(end = 14.dp))
                    Spacer(Modifier.height(4.dp))
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        slashItems.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { acceptSlash(item) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (item.kind == "skill") Icons.Outlined.Bolt else Icons.Outlined.Tune,
                                    contentDescription = null, tint = HmTextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(item.text, color = HmLiveBlue, fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
                                Spacer(Modifier.width(10.dp))
                                Text(item.meta, color = HmTextMuted, fontSize = 13.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f))
                                val badge = vm.slashCategoryBadge(item.text)
                                    ?: if (item.kind == "skill") "SKILLS" else null
                                if (badge != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        Modifier.clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, Color(0xFF3A3F5E))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(badge, color = HmTextMuted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // queue bar (official: prompts sent while working collect here)
        if (queued.isNotEmpty()) {
            Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // resources.arsc chat_queued_count: "%d queued message" / "%d queued messages"
                Text(if (queued.size == 1) "1 queued message" else "${queued.size} queued messages",
                    color = HmTextMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
                queued.forEach { q ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(HmSurface.copy(alpha = 0.65f))
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(q.text, color = HmTextPrimary, fontSize = 13.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = { vm.steerQueued(q.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send now",
                                tint = HmLiveBlue, modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = { vm.editQueued(q.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit",
                                tint = HmTextMuted, modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = { vm.dropQueued(q.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove",
                                tint = HmTextMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
        // working-status bar: spinner + Thinking/Writing + elapsed, no fill
        if (running) {
            val secs = ((now - (workingSinceMs ?: now)) / 1000).coerceAtLeast(0)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThinkingOrb(Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                // official Lyv2;->P: label = the activity caption truncated to 120 chars
                // (Lwwf;->m1(0x78, s) @00d1), else the literal "Writing" @00f1 — no ellipsis
                Text(spinner.ifBlank { if (writing) "Writing" else "Thinking" }.take(120),
                    color = HmTextPrimary, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                // clone-only tok/s chip. vc144: when the engine reports (radiance
                // /metrics — same source as the webui tiles) show BOTH engine numbers;
                // otherwise fall back to the chars/4 streaming estimate below.
                if (engineP != null || engineD != null) {
                    if (engineP != null) Text("P ${engineP!!.toInt()}",
                        color = HmPurple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (engineP != null && engineD != null) Spacer(Modifier.width(8.dp))
                    if (engineD != null) Text("D ${engineD!!.toInt()} tok/s",
                        color = HmLiveBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                } else if (tokPerSec >= 1.5f) {
                    Text("${tokPerSec.toInt()} tok/s",
                        color = if (thinkPhase) HmPurple else HmLiveBlue,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                }
                Text(if (secs >= 60) "${secs / 60}m %02ds".format(secs % 60) else "${secs}s",
                    color = HmTextMuted, fontSize = 13.sp)
            }
        }
        // vc66/67: staged attachments above the bubble — images show a mini preview
        // with an X badge top-right (Jeff), pdf/file keep the name chip
        if (pendAttach.isNotEmpty()) {
            Row(
                Modifier.padding(start = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pendAttach.forEach { a ->
                    val thumb = if (a.kind == "image") a.thumbBytes else null
                    if (thumb != null) {
                        val bmp = remember(a.id) { decodeThumbBitmap(thumb) }
                        if (bmp != null) {
                            Box(Modifier.padding(end = 3.dp, top = 3.dp)) {
                                Box(
                                    Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                                        .background(HmSurface),
                                ) {
                                    Image(bmp, contentDescription = a.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize())
                                }
                                Box(
                                    Modifier.size(18.dp).clip(CircleShape)
                                        .background(Color(0xB3000000))
                                        .align(Alignment.TopEnd)
                                        .clickable { vm.detachAttachment(a) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.Close,
                                        contentDescription = "Remove ${a.label}",
                                        tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                            return@forEach
                        }
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(HmSurface)
                            .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(a.label, fontSize = 12.sp, color = HmTextMuted, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp))
                        Box(
                            Modifier.size(20.dp).clip(CircleShape)
                                .clickable { vm.detachAttachment(a) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove ${a.label}",
                                tint = HmTextMuted, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // vc65 (Jeff): circles live INSIDE the bubble — cleaner look — but with
            // real inner padding + gaps so they no longer hug the edges (vc63 complaint).
            // vc102 shape knobs: compact = the official single-row composer
            // ([+] · field · circle inline); roomy (default) = vc65 stacked text area
            // over the controls row. Pieces are local composables so both layouts
            // share one implementation — no duplicated circles/field to drift apart.
            // vc111: always the Nous stacked composer (field on top, controls row below
            // with [+] + chip left, mic/send right). The single-row compact layout is
            // retired — it put the chip inline beside the text, which is not the Nous look.
            val compact = false
            Column(
                modifier = Modifier
                    .weight(1f)
                    .neonGlow(RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.dp, HmBorder, RoundedCornerShape(28.dp))
                    .background(HmSurface)
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp,
                        bottom = if (compact) 4.dp else 12.dp),
            ) {
                @Composable fun fieldComp(mod: Modifier) {
                    androidx.compose.runtime.key(running) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = {
                                Text(when {
                                    chatUi.dictationPhase == DictationPhase.RECORDING ->
                                        "Listening… ${chatUi.dictationSeconds}s"
                                    chatUi.dictationPhase == DictationPhase.TRANSCRIBING -> "Transcribing…"
                                    running -> "Queue a message..."
                                    else -> "Message $agentName…"
                                },
                                    color = HmTextMuted, fontSize = 15.sp)
                            },
                            // official queues via the keyboard's send action while a turn runs
                            // (the in-pill button is the stop square, so Enter is the queue key).
                            // NOTE: this compose version's KeyboardOptions factory takes positional
                            // (capitalization, autoCorrect, ...); named imeOptions only resolves positionally.
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                                autoCorrect = true,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                                imeAction = if (running)
                                    androidx.compose.ui.text.input.ImeAction.Send
                                else androidx.compose.ui.text.input.ImeAction.Default,
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onSend = { submitCurrent() },
                            ),
                            singleLine = running,
                            modifier = mod
                                .heightIn(max = if (compact) 110.dp else 140.dp)
                                .focusRequester(composerFocus)
                                .onFocusEvent { composerHadFocus = it.isFocused },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                cursorColor = HmPurple,
                                focusedTextColor = HmTextPrimary,
                                unfocusedTextColor = HmTextPrimary,
                            ),
                            shape = RoundedCornerShape(22.dp),
                            maxLines = if (compact) 3 else 5,
                        )
                    }
                }
                // vc65 action row inside the bubble: [+] · model chip · mic/send/stop
                @Composable fun attachComp() {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(HmAccentCircle.copy(alpha = 0.55f))
                            .clickable { onAttachMenu(!attachMenu) }, // vc52
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add attachment",
                            tint = HmTextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                @Composable fun chipComp() {
                    // vc110: always show the model chip (Nous-style) when a model is set;
                    // the old stored "off" pref must not hide it
                    if (modelName.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onModelClick() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // official shows the provider glyph; clone approximates with a
                            // purple sparkle (no provider icon assets ported)
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null,
                                tint = HmPurple, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(modelName, color = HmTextMuted, fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false))
                            // vc136: ctx dot — live context-% ring beside the model name
                            // (Jeff 2026-12-10). Kept fresh by session.usage events (no
                            // extra RPC); tap opens the session settings details. Ring fills
                            // proportional to usage; blue -> amber at the 80% compaction
                            // threshold -> red at 95%. Hidden entirely when ctx unknown.
                            val ctxU = chatUi.chat.context
                            if (ctxU != null && ctxU.max > 0) {
                                Spacer(Modifier.width(8.dp))
                                val frac = ctxU.percent.coerceIn(0, 100) / 100f
                                val ring = when {
                                    ctxU.percent >= 95 -> HmDanger
                                    ctxU.percent >= 80 -> Color(0xFFFF9F0A)
                                    else -> HmLiveBlue
                                }
                                Box(Modifier.size(24.dp).clip(CircleShape)
                                    .clickable { vm.openChatSettings(true) },
                                    contentAlignment = Alignment.Center) {
                                    Canvas(Modifier.size(24.dp)) {
                                        val stroke = 2.5f.dp.toPx()
                                        val pad = stroke / 2
                                        val sz = Size(24.dp.toPx() - stroke, 24.dp.toPx() - stroke)
                                        drawArc(color = ring.copy(alpha = 0.25f), startAngle = 0f,
                                            sweepAngle = 360f, useCenter = false,
                                            topLeft = Offset(pad, pad), size = sz,
                                            style = Stroke(width = stroke))
                                        if (frac > 0f) drawArc(color = ring, startAngle = -90f,
                                            sweepAngle = 360f * frac, useCenter = false,
                                            topLeft = Offset(pad, pad), size = sz,
                                            style = Stroke(width = stroke, cap = StrokeCap.Round))
                                    }
                                    Text("${ctxU.percent}", color = ring, fontSize = 8.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                @Composable fun rightComp() {
                if (running) {
                    // vc49: mic becomes the stop square — #402B43 circle + cream square
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(HmStopCircle)
                            .clickable { vm.stopTurn() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(13.dp).clip(RoundedCornerShape(3.dp)).background(HmStopSquare))
                    }
                } else if (text.isNotBlank()) {
                    // official has NO send circle outside the pill — the right-edge
                    // circle becomes the send action when the field has text
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(HmLiveBlue)
                            .alpha(if (enabled) 1f else 0.55f)
                            .clickable {
                                if (enabled) submitCurrent()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send",
                            tint = HmOnAccent, modifier = Modifier.size(19.dp))
                    }
                } else {
                    // vc69: composer dictation — idle blue mic starts a capture; while
                    // recording the circle goes red with a stop square (tap = stop &
                    // transcribe, long-press = discard); transcribing shows a spinner.
                    when (chatUi.dictationPhase) {
                        DictationPhase.RECORDING -> Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE5484D))
                                .combinedClickable(
                                    onClick = { vm.stopDictation() },
                                    onLongClick = { vm.cancelDictation() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop dictation",
                                tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        DictationPhase.TRANSCRIBING -> Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(HmLiveBlue)
                                .alpha(0.85f),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = HmOnAccent, strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp))
                        }
                        DictationPhase.IDLE -> Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(HmLiveBlue)
                                .clickable { startOrAskMic() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = "Start dictation",
                                tint = HmOnAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                } // rightComp (stop / send / dictation circle)
                if (compact) {
                    // vc102 compact: official single-row composer — [+] field circle inline
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        attachComp()
                        Spacer(Modifier.width(6.dp))
                        // vc110: model chip sits right after [+] like the Nous app
                        chipComp()
                        fieldComp(Modifier.weight(1f))
                        rightComp()
                    }
                } else {
                    // vc65 roomy (default): text area stacked over the controls row
                    fieldComp(Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        attachComp()
                        Spacer(Modifier.width(6.dp))
                        chipComp()
                        Spacer(Modifier.weight(1f))
                        rightComp()
                    }
                }
            } // vc102 bubble column (roomy stacked / compact single-row)
        }
    }
}