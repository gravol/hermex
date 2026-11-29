package com.gravol.hermesclone.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gravol.hermesclone.state.AppViewModel
import com.gravol.hermesclone.state.LivePhase
import com.gravol.hermesclone.state.UiState

// ---------------------------------------------------------------------------
// vc86: Live Mode — official voice-conversation parity (verified on-device
// 2026-11-29): glowing orb, "Your turn", "Say something — a pause sends it",
// mic + close buttons. Phases from the VM loop: LISTENING (pulse),
// TRANSCRIBING/WAITING_REPLY (slow glow), SPEAKING (fast pulse), PAUSED.

private val LiveOrbCore = Color(0xFF6C4DFF)
private val LiveOrbEdge = Color(0xFF2E1A6B)

@Composable
fun LiveModeScreen(st: UiState, vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val phase = st.livePhase
    val caption = when (phase) {
        LivePhase.LISTENING -> "Say something — a pause sends it"
        LivePhase.TRANSCRIBING -> "Listening…"
        LivePhase.WAITING_REPLY -> "Thinking…"
        LivePhase.SPEAKING -> "Speaking…"
        LivePhase.PAUSED -> "Paused — tap the mic to resume"
    }
    val headline = when (phase) {
        LivePhase.LISTENING -> "Your turn"
        LivePhase.TRANSCRIBING -> "…"
        LivePhase.WAITING_REPLY -> "Hermes is working"
        LivePhase.SPEAKING -> "Hermes"
        LivePhase.PAUSED -> "Paused"
    }
    val pulseSpeed = when (phase) {
        LivePhase.SPEAKING -> 600
        LivePhase.LISTENING -> 1400
        LivePhase.PAUSED -> 4000
        else -> 2200
    }
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse by transition.animateFloat(
        initialValue = 0.92f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(pulseSpeed), RepeatMode.Reverse),
        label = "pulse",
    )

    Box(Modifier.fillMaxSize().background(Color(0xFF0A0614))) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "close live mode",
                        tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.weight(0.4f))
            // the orb
            Box(
                Modifier.size(180.dp).scale(pulse).clip(CircleShape).background(
                    Brush.radialGradient(
                        listOf(LiveOrbCore.copy(alpha = 0.95f), LiveOrbEdge.copy(alpha = 0.75f), Color(0xFF0A0614)),
                    )
                ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = if (phase == LivePhase.SPEAKING) 0.9f else 0.25f)),
                )
            }
            Spacer(Modifier.height(28.dp))

            Text(headline, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center)
            Text(caption, color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))

            // vc87/88: live input meter + raw numbers. Linear scaling hid
            // normal speech (rms 300-1000 = 2-13 px of 200); sqrt scale makes
            // speech obvious. The rms/threshold readout settles remote mic
            // diagnosis without another guessing round.
            if (phase == LivePhase.LISTENING || phase == LivePhase.PAUSED) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.padding(top = 18.dp)
                            .width(200.dp).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.10f)),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(
                                (kotlin.math.sqrt(st.liveLevel) * 1.6f).coerceIn(0.02f, 1f),
                            )
                                .height(6.dp).clip(RoundedCornerShape(3.dp))
                                .background(if (st.liveLevel > 0.03f) HmLiveBlue else Color(0xFFFFB74D)),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(
                            "rms ${st.liveRms} · send at ${st.liveThr}",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 11.sp,
                        )
                        Text(
                            if (st.liveTuneOpen) " hide tune" else "  tune",
                            color = if (st.liveTuneOpen) HmLiveBlue else Color.White.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { vm.toggleLiveTune() }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    // vc90: VAD tuning — Auto (calibrated) or Manual (fixed threshold),
                    // plus the auto multiplier as noise tolerance. Persisted.
                    if (st.liveTuneOpen) {
                        Column(
                            Modifier.padding(top = 10.dp).width(260.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(false to "Auto", true to "Manual").forEach { (manual, label) ->
                                    val sel = st.liveVadManual == manual
                                    Text(
                                        label,
                                        color = if (sel) Color(0xFF0E1118) else Color.White.copy(alpha = 0.7f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) HmLiveBlue else Color.White.copy(alpha = 0.10f))
                                            .clickable { vm.setLiveVadManual(manual) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            if (st.liveVadManual) {
                                Text("Fixed threshold: ${st.liveVadThr}", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                                Slider(
                                    value = st.liveVadThr.toFloat(),
                                    onValueChange = { vm.setLiveVadThr(it.toInt()) },
                                    valueRange = 200f..10000f,
                                    colors = SliderDefaults.colors(thumbColor = HmLiveBlue, activeTrackColor = HmLiveBlue),
                                )
                                Text("Raise it until road noise sits below the bar; speak and watch it cross.", color = Color.White.copy(alpha = 0.40f), fontSize = 10.sp)
                            } else {
                                Text("Noise tolerance: x${"%.1f".format(st.liveVadMult)}", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                                Slider(
                                    value = st.liveVadMult,
                                    onValueChange = { vm.setLiveVadMult(it) },
                                    valueRange = 1.5f..6f,
                                    colors = SliderDefaults.colors(thumbColor = HmLiveBlue, activeTrackColor = HmLiveBlue),
                                )
                                Text("Higher = ignores louder noise, needs louder speech.", color = Color.White.copy(alpha = 0.40f), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            if (!st.liveNote.isNullOrBlank()) {
                Text(st.liveNote, color = Color(0xFFFFB74D), fontSize = 13.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            }

            Spacer(Modifier.weight(0.5f))

            // transcript + reply captions
            if (st.liveTranscript.isNotBlank()) {
                Text("“${st.liveTranscript}”", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp))
            }
            if (st.liveReply.isNotBlank() &&
                (phase == LivePhase.SPEAKING || phase == LivePhase.LISTENING || phase == LivePhase.PAUSED)) {
                Text(st.liveReply, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                    maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp))
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape)
                        .background(if (phase == LivePhase.PAUSED) Color(0xFF4CAF50)
                        else Color.White.copy(alpha = 0.12f))
                        .clickable { vm.livePauseToggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (phase == LivePhase.PAUSED) Icons.Filled.Mic else Icons.Filled.MicOff,
                        contentDescription = if (phase == LivePhase.PAUSED) "resume" else "pause",
                        tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}
