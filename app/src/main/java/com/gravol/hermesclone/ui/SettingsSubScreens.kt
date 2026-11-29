package com.gravol.hermesclone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.gravol.hermesclone.state.AppViewModel
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// vc52 RENDER-ONLY ports of the official v1.0.0-49 settings sub-screens.
// Ground truth: off-v50-lookfeel/chatsettings(+2)/notifications/security/
// agents(+2).png captured 2026-11-27 on the Pixel 8. No persistence, no
// backend: switches/swatches/segments are local state so the controls render
// and move; nothing they select changes app behavior yet.
// ---------------------------------------------------------------------------

@Composable
internal fun SubSectionHeader(text: String) {
    Text(text, color = HmTextMuted, fontSize = 13.sp,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 6.dp))
}

@Composable
private fun ToggleRow(label: String, desc: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = HmTextPrimary, fontSize = 15.sp)
            Text(desc, color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedTrackColor = HmLiveBlue,
                checkedThumbColor = HmOnAccent,
                uncheckedTrackColor = HmSurface,
                uncheckedThumbColor = HmTextMuted,
                uncheckedBorderColor = HmBorder,
            ))
    }
}

// ---------------------------------------------------------------------------
// Look & Feel (off-v50-lookfeel.png)
// ---------------------------------------------------------------------------

@Composable
internal fun LookFeelSettingsScreen(vm: AppViewModel, onBack: () -> Unit) =
    AppearanceSettingsScreen(vm, onBack)

// ---------------------------------------------------------------------------
// Chat (off-v50-chatsettings(+2).png)
// ---------------------------------------------------------------------------

@Composable
internal fun ChatSettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    // vc70: persisted. vc80: "In New Chats" toggles write the GLOBAL ChatPrefs defaults;
    // the Session Settings sheet writes per-chat overrides (hm_chat "chat_overrides",
    // keyed by session short id) — matching the caption below, which is now true.
    val st by vm.state.collectAsStateWithLifecycle()
    val cp = st.clonePrefs
    val chat = st.chatPrefs
    val style = cp.chatStyle
    val dismissKb = cp.dismissKb
    val workspaceLoc = cp.workspaceLoc
    val streamReplies = cp.streamReplies
    val toolCalls = chat.showToolCalls
    val deviceActions = chat.deviceActions
    val thinking = chat.showThinking
    val foldTurns = chat.foldFinishedTurns
    val linkPreviews = chat.linkPreviews
    val memoryUpdates = chat.memoryUpdates
    val openInHermes = cp.openInHermes
    val activityEmoji = cp.activityEmoji
    SettingsSubScreenScaffold("Chat", onBack) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            SubSectionHeader("Chat Style")
            SettingCard {
                Row(Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("Standard", "Bubbles").forEachIndexed { i, label ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(HmBackground)
                                .border(if (style == i) 2.dp else 1.dp,
                                    if (style == i) HmLiveBlue else HmBorder.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp))
                                .clickable { vm.setClonePref("chat_style", i) }
                                .padding(10.dp),
                        ) {
                            // mini message previews (official shows sample bubbles in each card)
                            Text("Your day is all planned.", color = HmTextPrimary, fontSize = 11.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(if (style == i && label == "Bubbles") HmUserBubble else Color.Transparent)
                                    .padding(4.dp))
                            Text("Sounds good!", color = HmTextPrimary, fontSize = 11.sp,
                                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (label == "Bubbles") HmUserBubble else Color.Transparent)
                                    .padding(4.dp))
                            Text("I'll take care of it.", color = HmTextPrimary, fontSize = 11.sp,
                                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (label == "Bubbles") HmUserBubble else Color.Transparent)
                                    .padding(4.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(label, fontSize = 13.sp, color = if (style == i) HmLiveBlue else HmTextMuted)
                        }
                    }
                }
                Text("Choose how messages appear in all your conversations.",
                    color = HmTextMuted, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
            }
            SubSectionHeader("Keyboard")
            SettingCard {
                ToggleRow("Dismiss keyboard after sending",
                    "Off keeps the keyboard ready for your next message.", dismissKb) { vm.setClonePref("dismiss_kb", it) }
            }
            SubSectionHeader("Header")
            SettingCard {
                ToggleRow("Workspace location",
                    "Shows the folder each chat works in under the agent's name. Off shows the chat's project, when it has one.",
                    workspaceLoc) { vm.setClonePref("workspace_loc", it) }
            }
            SubSectionHeader("Replies")
            SettingCard {
                ToggleRow("Stream replies",
                    "Shows each reply as Hermes writes it. Off shows the whole reply once it's finished.",
                    streamReplies) { vm.setClonePref("stream_replies", it) }
            }
            SubSectionHeader("In New Chats")
            SettingCard {
                ToggleRow("Tool calls", "Shows the tools Hermes uses between messages.",
                    toolCalls) { vm.setChatPref("tool_calls", it) }
                SettingDivider()
                ToggleRow("Device actions",
                    "Shows calendar, health and other device requests between messages. " +
                        "Your gateway has no device-request events yet, so nothing shows today.",
                    deviceActions) { vm.setChatPref("device_actions", it) }
                SettingDivider()
                ToggleRow("Thinking",
                    "Shows the model's reasoning before it answers, when the model provides it.",
                    thinking) { vm.setChatPref("thinking", it) }
                SettingDivider()
                ToggleRow("Fold finished turns",
                    "Collapses tool calls and thinking into one row once Hermes has answered.",
                    foldTurns) { vm.setChatPref("fold_turns", it) }
                SettingDivider()
                ToggleRow("Link previews",
                    "Shows a preview card for each web page a reply links to. Previews are loaded by this phone.",
                    linkPreviews) { vm.setChatPref("link_previews", it) }
                SettingDivider()
                ToggleRow("Memory updates",
                    "Shows a note when Hermes updates its memory or skills after a turn.",
                    memoryUpdates) { vm.setChatPref("memory_updates", it) }
            }
            Text("Each chat can change these in its own settings. Chats you already changed keep their choice.",
                color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            SubSectionHeader("Links")
            SettingCard {
                ToggleRow("Open links in Hermes Agent",
                    "Off opens web pages in your default browser.", openInHermes) { vm.setClonePref("open_in_hermes", it) }
            }
            SubSectionHeader("Activity")
            SettingCard {
                ToggleRow("Activity emoji",
                    "Show an emoji in a group chat's header for what its agents are doing. " +
                        "Your gateway has no group chats or activity events yet, so nothing shows today.",
                    activityEmoji) { vm.setClonePref("activity_emoji", it) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Notifications (off-v50-notifications.png)
//
// vc77 TRANSPORT POLICY (intentional — do not "restore" native push):
// This clone lineage NEVER contained Nous/FCM native push — no Firebase dependency,
// FirebaseMessagingService, token registration or push receiver has ever existed in
// this repo (verified audit: work/notification-ntfy-plan.md §1; the official
// ai.nousresearch.hermes.mobile app is a separate product where push lives, and it is
// untouched). Background delivery here is ntfy-ONLY, via the app's own subscription
// service configured below: fail closed, user-entered server/topics, no compiled-in
// defaults, no public-topic fallback. The category toggles gate ONLY topics the user
// explicitly assigned (`topic=category` in the Topics field); generic topics are
// delivered ungated and honestly labelled.
// ---------------------------------------------------------------------------

@Composable
internal fun NotificationsSettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    // vc70: persisted. Since vc77 the category toggles have a real consumer — the ntfy
    // subscription service gates category-assigned topics on these cp_notif_* values.
    val st by vm.state.collectAsStateWithLifecycle()
    val cp = st.clonePrefs
    val agentReplies = cp.notifAgentReplies
    val approvals = cp.notifApprovals
    val automations = cp.notifAutomations
    val gatewayStatus = cp.notifGatewayStatus
    val showSource = cp.notifShowSource
    val workingAgents = cp.notifWorkingAgents
    val ctx = LocalContext.current
    SettingsSubScreenScaffold("Notifications", onBack) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            SubSectionHeader("On This Device")
            SettingCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Notifications allowed", color = HmTextPrimary, fontSize = 15.sp)
                    Text("Allow Hermes Agent to show messages and requests from paired instances.",
                        color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 3.dp))
                    Text("Open Android settings", color = HmLiveBlue, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 10.dp).clickable {
                            runCatching {
                                ctx.startActivity(android.content.Intent(
                                    android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,
                                        ctx.packageName))
                            }
                        })
                }
            }
            NtfyDeliverySection(vm)
            NtfySessionLinksSection(vm)
            SubSectionHeader("Categories on This Device")
            SettingCard {
                ToggleRow("Agent Replies", "Applies to topics assigned category=agent.",
                    agentReplies) { vm.setClonePref("notif_agent", it) }
                SettingDivider()
                ToggleRow("Approvals & Questions", "Applies to topics assigned category=approvals.",
                    approvals) { vm.setClonePref("notif_approvals", it) }
                SettingDivider()
                ToggleRow("Automations & Deliveries", "Applies to topics assigned category=automations.",
                    automations) { vm.setClonePref("notif_automations", it) }
                SettingDivider()
                ToggleRow("Gateway Status", "Applies to topics assigned category=gateway.",
                    gatewayStatus) { vm.setClonePref("notif_gateway", it) }
            }
            Text("Choose sounds, vibration and how notifications appear on this device.",
                color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            SubSectionHeader("Appearance")
            SettingCard {
                ToggleRow("Show Source",
                    "Shows which app a message came from, such as Telegram or WhatsApp. Applies to new notifications. Event details and routine names are always shown.",
                    showSource) { vm.setClonePref("notif_source", it) }
            }
            SubSectionHeader("Working Agents")
            SettingCard {
                ToggleRow("Working Agents",
                    "Show which agents are working, for how long, what they are doing and any question waiting for you, in an ongoing notification while Hermes Agent is in the background. Turning this off removes it from this device.",
                    workingAgents) { vm.setClonePref("notif_working", it) }
            }
            SubSectionHeader("Instances")
            SettingCard {
                SettingRow(Icons.Outlined.Hub, "Instances", null)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// vc77: ntfy Delivery — configurable app-native subscriber (Settings section)
// ---------------------------------------------------------------------------

@Composable
private fun NtfyDeliverySection(vm: AppViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var pendingEnable by remember { mutableStateOf(false) }
    var tokenDraft by remember { mutableStateOf("") }
    // Re-read the service's sanitized status whenever this screen recomposes.
    LaunchedEffect(Unit) { vm.refreshNtfyStatus() }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingEnable) { pendingEnable = false; vm.setNtfyEnabled(true) }
        else if (!granted) { pendingEnable = false; vm.refreshNtfyStatus() }
    }
    val serverErr = if (st.ntfyServer.isBlank()) null
        else com.gravol.hermesclone.model.NtfyConfig.validateServerUrl(st.ntfyServer)
    val (_, topicErrs) = com.gravol.hermesclone.model.NtfyConfig.parseTopics(st.ntfyTopics)
    SubSectionHeader("ntfy Delivery")
    Text("Background delivery via your own ntfy server. No vendor push exists in this app; " +
        "nothing subscribes until you configure a server and topics yourself.",
        color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
    SettingCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Enabled", color = HmTextPrimary, fontSize = 15.sp)
                    Text("Runs a foreground subscription service while this app has been opened.",
                        color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp)
                }
                Switch(checked = st.ntfyEnabled, onCheckedChange = { want ->
                    if (!want) { vm.setNtfyEnabled(false); return@Switch }
                    if (androidx.core.content.ContextCompat.checkSelfPermission(
                            ctx, android.Manifest.permission.POST_NOTIFICATIONS) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED) vm.setNtfyEnabled(true)
                    else { pendingEnable = true; permLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                }, colors = SwitchDefaults.colors(
                    checkedTrackColor = HmLiveBlue, checkedThumbColor = HmOnAccent,
                    uncheckedTrackColor = HmSurface, uncheckedThumbColor = HmTextMuted,
                    uncheckedBorderColor = HmBorder))
            }
            Text(
                when {
                    !st.ntfyEnabled && st.ntfyStatus.isBlank() -> "Status: off"
                    !st.ntfyEnabled -> "Status: ${st.ntfyStatus}"
                    else -> "Status: ${st.ntfyStatus.ifBlank { "starting…" }}"
                } + (st.ntfyLastError?.let { " · last error: $it" } ?: ""),
                color = if (st.ntfyStatus == "connected") HmLiveBlue else HmTextMuted, fontSize = 13.sp)
            OutlinedTextField(
                value = st.ntfyServer, onValueChange = { vm.setNtfyServer(it) },
                singleLine = true, isError = serverErr != null,
                label = { Text("Server URL (https:// or http:// for LAN/tailnet IP)") },
                supportingText = { Text(serverErr ?: "e.g. https://ntfy.example.com or http://100.64.0.1:8080") })
            OutlinedTextField(
                value = st.ntfyTopics, onValueChange = { vm.setNtfyTopics(it) },
                singleLine = false, isError = topicErrs.isNotEmpty(),
                label = { Text("Topics (comma-separated)") },
                supportingText = {
                    Text(topicErrs.firstOrNull() ?: "Optional category: topic=agent|approvals|automations|gateway")
                })
            // Write-only token field: the stored token is never shown, only its presence.
            OutlinedTextField(
                value = tokenDraft, onValueChange = { tokenDraft = it },
                singleLine = true,
                label = { Text(if (st.ntfyTokenSet) "Access token (saved •••••)" else "Access token (optional)") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                supportingText = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (st.ntfyTokenSet) "Stored — type to replace" else "Sent as Bearer header only")
                        if (st.ntfyTokenSet) Text("Clear", color = HmLiveBlue,
                            modifier = Modifier.clickable {
                                vm.setNtfyToken(""); tokenDraft = ""
                            })
                    }
                })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(enabled = !testing, onClick = {
                    testing = true; testResult = "testing…"
                    scope.launch {
                        val (ok, msg) = vm.testNtfyConnection()
                        testResult = (if (ok) "OK — " else "FAILED — ") + msg
                        testing = false
                        vm.refreshNtfyStatus()
                    }
                }) { Text(if (testing) "Testing…" else "Test Connection") }
            }
            testResult?.let {
                Text(it, color = if (it.startsWith("OK")) HmLiveBlue else HmTextMuted,
                    fontSize = 12.sp, lineHeight = 16.sp)
            }
            Text("Test Connection only proves the server is reachable and your token can " +
                "read a topic. It is not proof a push reaches this phone.",
                color = HmTextMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// vc78: Session links — user-configured gateway/profile association for
// hermex://session/<id> notification deep links (see docs/ntfy-delivery.md).
// The click URI carries ONLY a session id; identity NEVER comes from the first
// saved gateway or from message text. Unset = taps open the app with a toast.
// ---------------------------------------------------------------------------

@Composable
private fun NtfySessionLinksSection(vm: AppViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    SubSectionHeader("Session Links")
    Text("Turn-finished pushes carry a session link. Choose which saved gateway (and profile) " +
        "opens those sessions and receives notification replies. Nothing is guessed — with no " +
        "choice here, taps only open the app and replies are not offered.",
        color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
    SettingCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (st.gateways.isEmpty()) {
                Text("No saved gateways yet — add one in Settings first.",
                    color = HmTextMuted, fontSize = 13.sp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { vm.setNtfyLinkGateway("") }) {
                    Column(Modifier.weight(1f)) {
                        Text("None", color = HmTextPrimary, fontSize = 15.sp)
                        Text("Taps open the app only; no inline reply.",
                            color = HmTextMuted, fontSize = 12.sp)
                    }
                    if (st.ntfyLinkGw.isEmpty()) Icon(Icons.Filled.Check, contentDescription = null,
                        tint = HmLiveBlue, modifier = Modifier.size(18.dp))
                }
                st.gateways.forEach { gw ->
                    SettingDivider()
                    val selected = st.ntfyLinkGw == gw.id
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { vm.setNtfyLinkGateway(gw.id) }) {
                        Column(Modifier.weight(1f)) {
                            Text(gw.host, color = HmTextPrimary, fontSize = 15.sp)
                            Text("Sessions open here; replies submit through this gateway.",
                                color = HmTextMuted, fontSize = 12.sp)
                        }
                        if (selected) Icon(Icons.Filled.Check, contentDescription = null,
                            tint = HmLiveBlue, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (st.ntfyLinkGw.isNotEmpty()) {
                OutlinedTextField(
                    value = st.ntfyLinkProfile, onValueChange = { vm.setNtfyLinkProfile(it) },
                    singleLine = true,
                    label = { Text("Profile (agent) — blank = default") },
                    supportingText = { Text("Must own the linked session; a wrong profile fails honestly, it is never guessed.") })
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Security (off-v50-security.png)
// ---------------------------------------------------------------------------

@Composable
internal fun SecuritySettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    // vc70: persisted; enforcement still needs a lock activity — stored for it.
    val st by vm.state.collectAsStateWithLifecycle()
    val requireLock = st.clonePrefs.requireLock
    SettingsSubScreenScaffold("Security", onBack) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            SettingCard {
                ToggleRow("Require Screen Lock", "Required each time the app opens.",
                    requireLock) { vm.setClonePref("require_lock", it) }
            }
            Text("Open Security Settings", color = HmLiveBlue, fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp).clickable { })
            Text("This device has no screen lock or biometrics set up. Add one in Android Settings to use the lock.",
                color = HmTextMuted, fontSize = 12.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Agents (off-v50-agents(+2).png): avatar carousel + per-agent cards.
// RENDER-ONLY — counts that need server queries are shown blank rather than
// invented; row taps do nothing yet.
// ---------------------------------------------------------------------------

@Composable
internal fun AgentsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val profiles = st.profiles.map { it.name }
    var selected by remember { mutableStateOf(0) }
    val selName = profiles.getOrElse(selected) { "Hermes" }
        .let { if (it.isBlank() || it == "default") "Hermes" else it }
    SettingsSubScreenScaffold(
        "Agents", onBack,
        actions = {
            Box(Modifier.size(44.dp).clip(CircleShape).background(HmSurface)
                .clickable { /* render-only: agent creation not wired */ },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = "New Agent",
                    tint = HmTextPrimary, modifier = Modifier.size(20.dp))
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                items(profiles.size) { i ->
                    val name = profiles[i].let { if (it.isBlank() || it == "default") "Hermes" else it }
                    Box(modifier = Modifier.clickable { selected = i }) {
                        AgentAvatar(name = name, bitmap = st.avatars[profiles[i]],
                            avatarSize = if (i == selected) 84.dp else 52.dp)
                    }
                }
            }
            Text(selName, color = HmTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                textAlign = TextAlign.Center)
            SettingCard {
                SettingRow(Icons.Outlined.ChatBubbleOutline, "Name", selName)
                SettingDivider()
                SettingRow(Icons.Outlined.Memory, "Model", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Key, "Providers", null)
                SettingDivider()
                SettingRow(Icons.Outlined.School, "Skills", null)
            }
            SubSectionHeader("Integrations")
            SettingCard {
                SettingRow(Icons.Outlined.Hub, "Connections", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Extension, "Plugins", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Power, "MCP", null)
            }
            SubSectionHeader("Work")
            SettingCard {
                SettingRow(Icons.Outlined.Folder, "Projects", null)
                SettingDivider()
                SettingRow(Icons.Outlined.History, "Routines", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Inventory2, "Artifacts", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Window, "Kanban", null)
            }
            SubSectionHeader("Agent")
            SettingCard {
                SettingRow(Icons.Outlined.AutoAwesome, "Soul", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Storage, "Memory", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Tune, "Usage", null)
                SettingDivider()
                SettingRow(Icons.Outlined.Tune, "Advanced", null)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
