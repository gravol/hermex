package com.gravol.hermesclone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gravol.hermesclone.model.ExecProcess
import com.gravol.hermesclone.model.ExecSubagent
import com.gravol.hermesclone.model.ExecTask
import com.gravol.hermesclone.model.humanizeUptime
import com.gravol.hermesclone.state.AppViewModel
import com.gravol.hermesclone.state.UiState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// ---------------------------------------------------------------------------
// vc86: Execution — official "No Execution Activity" parity sheet (verified
// on-device 2026-11-29). Sections: Goal / Tasks / Subagents / Processes.
// Empty sheet renders the official empty text exactly.

@Composable
fun ExecutionScreen(st: UiState, vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ex = st.execution
    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(HmAccentCircle.copy(alpha = 0.45f))
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "back",
                        tint = HmTextPrimary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(16.dp))
                Text("Execution", color = HmTextPrimary, fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(HmAccentCircle.copy(alpha = 0.45f))
                        .clickable { vm.loadExecution() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "refresh",
                        tint = HmLiveBlue, modifier = Modifier.size(20.dp))
                }
            }
        },
        containerColor = Color.Transparent,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!st.executionNote.isNullOrBlank()) {
                Text(st.executionNote, color = HmDanger, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            if (st.executionLoading && ex.isEmpty) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HmLiveBlue, strokeWidth = 2.dp)
                }
            } else if (ex.isEmpty) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text("No Execution Activity", color = HmTextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.Medium)
                    Text("goals, tasks, subagents, processes", color = HmTextMuted, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ex.goal?.let { g ->
                        item(key = "goal") {
                            Card(title = "Goal", icon = { Icon(Icons.Filled.AutoAwesome, null,
                                tint = HmLiveBlue, modifier = Modifier.size(17.dp)) }) {
                                Text(g.title, color = HmTextPrimary, fontSize = 15.sp)
                                val turns = if (g.maxTurns != null && g.maxTurns > 0)
                                    "${g.status} · turn ${g.turnsUsed}/${g.maxTurns}" else g.status
                                Text(turns, color = HmTextMuted, fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 3.dp))
                                g.subgoals.forEach { s ->
                                    Text("• $s", color = HmTextMuted, fontSize = 13.sp,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                        }
                    }
                    if (ex.tasks.isNotEmpty()) {
                        item(key = "tasks-h") { SectionHeader("Tasks",
                            { Icon(Icons.AutoMirrored.Filled.Assignment, null,
                                tint = HmLiveBlue, modifier = Modifier.size(17.dp)) }) }
                        items(ex.tasks, key = { "task-${it.content.hashCode()}" }) { t -> TaskRow(t) }
                    }
                    if (ex.subagents.isNotEmpty()) {
                        item(key = "sub-h") { SectionHeader("Subagents",
                            { Icon(Icons.Filled.AutoAwesome, null,
                                tint = HmLiveBlue, modifier = Modifier.size(17.dp)) }) }
                        items(ex.subagents, key = { "sub-${it.id}" }) { s -> SubagentRow(s) }
                    }
                    if (ex.processes.isNotEmpty()) {
                        item(key = "proc-h") { SectionHeader("Processes",
                            { Icon(Icons.Filled.Terminal, null,
                                tint = HmLiveBlue, modifier = Modifier.size(17.dp)) }) }
                        items(ex.processes, key = { "proc-${it.id}" }) { p -> ProcessRow(p) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: @Composable () -> Unit) {
    Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Text("  $title", color = HmTextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Card(title: String, icon: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(HmSurface.copy(alpha = 0.75f))
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            icon()
            Text("  $title", color = HmTextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

private val taskStatusColor: (String) -> Color = { s ->
    when (s) {
        "completed" -> Color(0xFF4CAF50)
        "in_progress", "active" -> Color(0xFF42A5F5)
        else -> Color(0xFFBDBDBD)
    }
}

@Composable
private fun TaskRow(t: ExecTask) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HmSurface.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        val done = t.status == "completed"
        Text(if (done) "✓" else "○", color = taskStatusColor(t.status), fontSize = 15.sp,
            modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(10.dp))
        Text(t.content, color = if (done) HmTextMuted else HmTextPrimary, fontSize = 14.sp,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SubagentRow(s: ExecSubagent) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HmSurface.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.AutoAwesome, null, tint = HmLiveBlue, modifier = Modifier.size(16.dp).padding(top = 2.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(s.goal.ifBlank { s.id }, color = HmTextPrimary, fontSize = 14.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = buildString {
                append(s.status)
                if (s.toolCount > 0) append(" · ${s.toolCount} tools")
                if (s.lastTool.isNotBlank()) append(" · ${s.lastTool}")
                s.startedAt?.let { append(" · ${humanizeUptime((System.currentTimeMillis() / 1000.0) - it)}") }
            }
            Text(line, color = HmTextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun ProcessRow(p: ExecProcess) {
    var expanded by remember(p.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HmSurface.copy(alpha = 0.55f))
            .clickable { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.HourglassEmpty, null, tint = HmTextMuted, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
            Text(p.command, color = HmTextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(" ${p.status} · ${humanizeUptime(p.uptimeSeconds)}", color = HmTextMuted, fontSize = 11.sp)
        }
        if (expanded && p.outputTail.isNotBlank()) {
            Text(p.outputTail.take(4000), color = HmTextMuted, fontSize = 11.sp,
                fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
