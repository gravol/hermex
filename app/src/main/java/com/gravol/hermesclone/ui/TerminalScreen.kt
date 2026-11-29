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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gravol.hermesclone.state.AppViewModel
import com.gravol.hermesclone.state.UiState

// ---------------------------------------------------------------------------
// vc86: Terminal — official "Connect a Terminal" parity (verified on-device
// 2026-11-29): header "SSH or Mosh into the working folder for this session",
// a host card (host + working folder), and copyable ssh/mosh command lines.
// The terminal itself lives in the user's SSH/Mosh client — same as official.

@Composable
fun TerminalScreen(st: UiState, vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val host = vm.terminalHost()
    val user = vm.terminalUser()
    val cwd = vm.terminalCwd()
    val ssh = "ssh $user@$host"
    val mosh = "mosh $user@$host"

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
                Column(Modifier.weight(1f)) {
                    Text("Connect a Terminal", color = HmTextPrimary, fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold)
                    Text("SSH or Mosh into the working folder for this session",
                        color = HmTextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(HmAccentCircle.copy(alpha = 0.45f))
                        .clickable { vm.terminalNote("Extra hosts beyond this session's gateway come later") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "add host",
                        tint = HmLiveBlue, modifier = Modifier.size(22.dp))
                }
            }
        },
        containerColor = Color.Transparent,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
        if (!st.terminalNote.isNullOrBlank()) {
            Text(st.terminalNote, color = HmDanger, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(HmSurface.copy(alpha = 0.75f))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Terminal, null, tint = HmLiveBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(host, color = HmTextPrimary, fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    Text("working folder: $cwd", color = HmTextMuted, fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 6.dp, start = 26.dp))
                }
            }
            item { CopyRow("ssh", ssh, clip, ctx) }
            item { CopyRow("mosh", mosh, clip, ctx) }
            item {
                Text("Mosh needs UDP 60000 reachable from this device; if mosh fails, use ssh.",
                    color = HmTextMuted.copy(alpha = 0.7f), fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            }
        }
        }
    }
}

@Composable
private fun CopyRow(label: String, command: String,
                    clip: androidx.compose.ui.platform.ClipboardManager,
                    ctx: android.content.Context) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(HmSurface.copy(alpha = 0.75f))
            .clickable {
                clip.setText(AnnotatedString(command))
                android.widget.Toast.makeText(ctx, "$label copied", android.widget.Toast.LENGTH_SHORT).show()
            }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label.uppercase(), color = HmTextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(command, color = HmTextPrimary, fontSize = 14.sp, fontFamily = FontFamily.Monospace,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Filled.ContentCopy, contentDescription = "copy $label command",
            tint = HmTextMuted, modifier = Modifier.size(18.dp))
    }
}
