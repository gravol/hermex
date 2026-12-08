package com.gravol.hermesclone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gravol.hermesclone.model.ContextCategory
import com.gravol.hermesclone.model.ContextUsage
import com.gravol.hermesclone.state.AppViewModel
import com.gravol.hermesclone.state.ChatState
import com.gravol.hermesclone.state.UiState

/** Presentation-only vc49 pass. Uses existing context/resume state; no new backend calls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VisualSessionSettingsSheet(vm: AppViewModel, st: UiState, chat: ChatState, workspace: String) {
    var details by remember { mutableStateOf(false) }
    // vc80: "Show in this chat" is genuinely per-chat now — effective = global default
    // + this chat's override (hm_chat "chat_overrides"); writes target the DURABLE long
    // id (resume short ids change per session.resume).
    val prefs = st.chatPrefs.withOverrides(st.chatOverrides[chat.longId].orEmpty())
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler(details) { details = false }
    ModalBottomSheet(onDismissRequest = { vm.openChatSettings(false) },
        sheetState = sheet, containerColor = HmSheetSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = HmTextMuted) }) {
        Column(Modifier.height((LocalConfiguration.current.screenHeightDp - 179).dp)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                if (details) IconButton(onClick = { details = false }, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = HmTextPrimary)
                }
                Text(if (details) "Session Details" else "Session Settings", color = HmTextPrimary,
                    fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.offset(y = (-8).dp))
            }
            if (details) {
                SectionCaption("Context")
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.5.dp)) {
                    ContextSummary(chat.context, chat.contextLoading)
                }
                chat.context?.categories?.forEach { category ->
                    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(category)))
                        Spacer(Modifier.width(12.dp))
                        Text(category.label, color = HmTextPrimary, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Text(compactTokens(category.tokens), color = HmTextMuted, fontSize = 17.sp)
                    }
                }
                // vc119: compaction count from session.usage "compressions" (null = route has no
                // compressor or the read failed — "—", never an invented zero).
                VisualInfoRow(Icons.Outlined.History, "Compactions", chat.compressions?.toString() ?: "—")
                SectionCaption("Model")
                SettingCard {
                    VisualInfoRow(Icons.Outlined.Memory, "Model", chat.model ?: "Not loaded")
                    SettingDivider()
                    VisualInfoRow(Icons.Outlined.Hub, "Provider", chat.provider ?: "Not loaded")
                    SettingDivider()
                    VisualInfoRow(Icons.Outlined.DataUsage, "Context window", chat.context?.max?.let(::compactTokens) ?: "—")
                }
                SectionCaption("Usage")
                SettingCard {
                    // No usage counters are loaded by the existing settings data path.
                    // Never substitute invented zeroes for backend work deferred by Jeff.
                    VisualInfoRow(Icons.Outlined.Tag, "Calls", "—")
                    SettingDivider()
                    VisualInfoRow(Icons.Outlined.Input, "Input", "—")
                    SettingDivider()
                    VisualInfoRow(Icons.Outlined.Output, "Output", "—")
                }
                Text("Usage counters not loaded yet", color = HmTextMuted, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
            } else {
                Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(18.dp)).border(1.dp, HmCardBorder, RoundedCornerShape(18.dp))
                    .clickable { details = true }.padding(16.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { ContextSummary(chat.context, chat.contextLoading) }
                            Icon(Icons.Outlined.ChevronRight, "Session details", tint = HmTextMuted)
                        }
                        // vc119: compaction count right under the ctx summary (session.usage).
                        chat.compressions?.let {
                            Text(if (it == 1) "1 compaction" else "$it compactions",
                                color = HmTextMuted, fontSize = 13.sp,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                SettingCard {
                    Row(Modifier.fillMaxWidth().clickable { vm.openChatRename(true) }
                        .padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = HmTextPrimary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Title", color = HmTextPrimary, fontSize = 17.sp)
                            Text(chat.title.ifBlank { "Conversation" }, color = HmTextMuted, fontSize = 13.sp)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = HmTextMuted)
                    }
                    SettingDivider()
                    VisualInfoRow(Icons.Outlined.Folder, "Workspace", workspace, chevron = true)
                    SettingDivider()
                    VisualInfoRow(Icons.Outlined.SmartToy, "Profile",
                        chat.profile.takeUnless { it.isBlank() || it == "default" } ?: "Hermes", chevron = true)
                }
                SectionCaption("Show in this chat")
                SettingCard {
                    SessionToggle(Icons.Outlined.Build, "Tool calls", "Shows the tools Hermes uses between messages.",
                        prefs.showToolCalls) { vm.setChatPref("tool_calls", it, chat.longId) }
                    SettingDivider()
                    SessionToggle(Icons.Outlined.PhoneAndroid, "Device actions", "Shows calendar, health and other device requests between messages. Your gateway has no device-request events yet, so nothing shows today.",
                        prefs.deviceActions) { vm.setChatPref("device_actions", it, chat.longId) }
                    SettingDivider()
                    SessionToggle(Icons.Outlined.Psychology, "Thinking", "Shows the model’s reasoning before it answers, when the model provides it.",
                        prefs.showThinking) { vm.setChatPref("thinking", it, chat.longId) }
                    SettingDivider()
                    SessionToggle(Icons.Outlined.UnfoldLess, "Fold finished turns", "Collapses tool calls and thinking into one row once Hermes has answered.",
                        prefs.foldFinishedTurns) { vm.setChatPref("fold_turns", it, chat.longId) }
                    SettingDivider()
                    SessionToggle(Icons.Outlined.Link, "Link previews", "Shows a preview card for each web page a reply links to. Previews are loaded by this phone.",
                        prefs.linkPreviews) { vm.setChatPref("link_previews", it, chat.longId) }
                    SettingDivider()
                    SessionToggle(Icons.Outlined.AutoAwesome, "Memory updates", "Shows a note when Hermes updates its memory or skills after a turn.",
                        prefs.memoryUpdates) { vm.setChatPref("memory_updates", it, chat.longId) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SectionCaption(text: String) {
    Text(text, color = HmTextMuted, fontSize = 13.sp, lineHeight = 18.sp,
        modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))
}

@Composable
private fun VisualInfoRow(icon: ImageVector, label: String, value: String, chevron: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 67.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = HmTextPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = HmTextPrimary, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text(value, color = HmTextMuted, fontSize = 16.sp, maxLines = 2,
            modifier = Modifier.widthIn(max = 200.dp))
        if (chevron) {
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Outlined.ChevronRight, null, tint = HmTextMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SessionToggle(icon: ImageVector, label: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 9.5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = HmTextPrimary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = HmTextPrimary, fontSize = 17.sp, lineHeight = 23.sp)
            Text(description, color = HmTextMuted, fontSize = 17.sp, lineHeight = 20.sp)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = HmOnAccent, checkedTrackColor = HmLiveBlue,
            uncheckedThumbColor = HmTextMuted, uncheckedTrackColor = Color.Transparent,
            uncheckedBorderColor = HmTextMuted))
    }
}

@Composable
private fun ContextSummary(context: ContextUsage?, loading: Boolean) {
    if (context == null) {
        Text(if (loading) "Loading usage…" else "Context not loaded", color = HmTextMuted, fontSize = 15.sp)
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(compactTokens(context.used), color = HmTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(" of ${compactTokens(context.max)}", color = HmTextMuted, fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 3.dp))
        Spacer(Modifier.weight(1f))
        Text("${context.percent}%", color = HmTextPrimary, fontSize = 16.sp)
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(HmCardBorder)) {
        // Official vc49 uses equal category dots, not proportional token segments.
        context.categories.filter { it.tokens > 0 }.forEach { cat ->
            Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(cat)))
            Spacer(Modifier.width(3.5.dp))
        }
    }
}

private fun compactTokens(n: Int): String = when {
    n >= 10_000 -> "${kotlin.math.round(n / 1000f).toInt()}K"
    n >= 1000 -> String.format(java.util.Locale.US, "%.1fK", n / 1000f).replace(".0K", "K")
    else -> "$n"
}
private fun categoryColor(category: ContextCategory): Color {
    if (category.color.startsWith("#")) runCatching { return Color(android.graphics.Color.parseColor(category.color)) }
    return when {
        category.label.contains("System", true) -> Color(0xFF8E8E93)
        category.label.contains("Tool", true) -> Color(0xFFFF9F0A)
        category.label.contains("Subagent", true) -> Color(0xFF63E6E2)
        category.label.contains("Memory", true) -> Color(0xFF30D158)
        else -> Color(0xFF0A84FF)
    }
}
