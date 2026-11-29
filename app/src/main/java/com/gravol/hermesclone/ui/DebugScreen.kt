package com.gravol.hermesclone.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gravol.hermesclone.state.AppViewModel
import com.gravol.hermesclone.util.DebugLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * vc71: in-app Debug screen (Jeff: "debug menu … selectable export options").
 * Checkboxes pick which diagnostic sections go into ONE plain-text file, saved
 * via SAF (CreateDocument) — no storage permission, user picks the location.
 */

private data class DebugSection(val key: String, val label: String, val desc: String)

private val debugSections = listOf(
    DebugSection("state", "App state", "connection, gateway, working set, chat, dictation"),
    DebugSection("dictation", "Dictation log", "mic record → upload → transcribe steps"),
    DebugSection("rpc", "RPC log", "every call: method, params, result, latency"),
    DebugSection("ws", "WS events", "inbound events (token deltas counted)"),
    DebugSection("app", "App log", "connect / reconnect / close events"),
    DebugSection("sessions", "Sessions", "current roster rows"),
    DebugSection("settings", "Settings", "all prefs as stored (passwords masked)"),
    DebugSection("gateways", "Gateways", "saved gateway entries (masked)"),
    DebugSection("logcat", "Logcat (app)", "this app's own logcat tail"),
    DebugSection("crashes", "Crashes", "captured uncaught exceptions"),
)

@Composable
internal fun DebugScreen(vm: AppViewModel, onBack: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val selected = remember {
        mutableStateOf(debugSections.map { it.key }.toSet())
    }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val sections = selected.value
        scope.launch {
            val text = withContext(Dispatchers.Default) { vm.debugReport(sections) }
            runCatching {
                vm.appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray())
                } ?: error("no stream")
            }.onSuccess {
                note = "saved ${text.length / 1024}KB — ${sections.size} sections"
            }.onFailure {
                note = "save failed: ${it.message}"
            }
        }
    }

    SettingsSubScreenScaffold("Debug", onBack) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            SubSectionHeader("Export sections")
            Text(
                "Selected sections are written to one plain-text file. " +
                    "Passwords, tokens and message content are never included.",
                color = HmTextMuted, fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            SettingCard {
                debugSections.forEachIndexed { i, s ->
                    if (i > 0) SettingDivider()
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                selected.value = selected.value.toMutableSet().apply {
                                    if (!add(s.key)) remove(s.key)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = s.key in selected.value,
                            onCheckedChange = {
                                selected.value = selected.value.toMutableSet().apply {
                                    if (!add(s.key)) remove(s.key)
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = HmLiveBlue),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(s.label, color = HmTextPrimary, fontSize = 15.sp)
                            val lines = vm.debugLineCount(s.key)
                            Text(
                                if (lines >= 0) "${s.desc} · ${lines} lines" else s.desc,
                                color = HmTextMuted, fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.padding(6.dp))
            SettingCard {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                    Column(
                        Modifier.weight(1f)
                            .clickable {
                                val name = "hermex-debug-" +
                                    SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".txt"
                                saveLauncher.launch(name)
                            }
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.SaveAlt, null, tint = HmLiveBlue)
                        Text("Export selected", color = HmTextPrimary, fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                    Column(
                        Modifier.weight(1f).clickable {
                            vm.clearDebugLogs()
                            note = "logs cleared"
                        }.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, null, tint = HmTextMuted)
                        Text("Clear logs", color = HmTextMuted, fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            note?.let {
                Text(it, color = HmLiveBlue, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.padding(8.dp))
            SubSectionHeader("About")
            SettingCard {
                SettingRow(Icons.Outlined.BugReport, "Phase", st.phase.name,
                    trailingIcon = Icons.Outlined.BugReport) {}
            }
            Spacer(Modifier.padding(24.dp))
        }
    }
}
