package com.gravol.hermesclone.ui

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// Official Nous thinking indicator: a green dot-cloud sphere that spins.
// Transcribed from Jeff's 2026-12-07 screenshot of the Nous app (green dot
// cluster, mean #3C824F, bright #62D982). The dot lattice is a Fibonacci
// sphere; rotation about the vertical axis reads as the official "spin".
// Depth (post-rotation z) drives dot size + brightness so the cloud has volume.

private val ORB_DOT_BRIGHT = Color(0xFF62D982)
private val ORB_DOT_MID = Color(0xFF3CA85C)
private val ORB_DOT_DIM = Color(0xFF2A6B3E)

// Full rotation period (ms). Official reads as a slow, steady spin.
private const val ORB_SPIN_PERIOD_MS = 5200f

private data class OrbDot(val x: Float, val y: Float, val z: Float, val sizeJitter: Float)

private fun fibonacciSphere(count: Int): List<OrbDot> {
    val dots = ArrayList<OrbDot>(count)
    val rnd = java.util.Random(0xC0FFEE)
    val golden = PI.toFloat() * (3f - sqrt(5f))
    for (i in 0 until count) {
        val y = 1f - (2f * i) / (count - 1f)
        val r = sqrt((1f - y * y).coerceAtLeast(0f))
        val theta = golden * i
        dots.add(
            OrbDot(
                x = (cos(theta) * r),
                y = y,
                z = (sin(theta) * r),
                sizeJitter = 0.55f + rnd.nextFloat() * 0.75f,
            ),
        )
    }
    return dots
}

@Composable
internal fun ThinkingOrb(modifier: Modifier = Modifier, orbSize: Dp = 22.dp) {
    val ctx = LocalContext.current
    val reduced = remember {
        try {
            android.provider.Settings.Global.getFloat(
                ctx.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) < 0.5f
        } catch (e: Exception) {
            false
        }
    }
    val dots = remember { fibonacciSphere(96) }
    var angle by remember { mutableFloatStateOf(0f) }
    if (!reduced) {
        LaunchedEffect(Unit) {
            var start = -1L
            while (true) {
                withInfiniteAnimationFrameNanos { nanos ->
                    if (start < 0L) start = nanos
                    val elapsedMs = (nanos - start) / 1_000_000L
                    angle = (elapsedMs % ORB_SPIN_PERIOD_MS) / ORB_SPIN_PERIOD_MS * 2f * PI.toFloat()
                }
            }
        }
    }
    Canvas(modifier = modifier.size(orbSize)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val radius = minOf(w, h) / 2f * 0.86f
        val ca = cos(angle)
        val sa = sin(angle)
        val baseDot = minOf(w, h) * 0.052f
        // draw back-to-front so nearer dots overlay farther ones
        val projected = dots.map { d ->
            val rx = d.x * ca + d.z * sa
            val rz = -d.x * sa + d.z * ca
            Triple(d, rx, rz)
        }.sortedBy { it.third }
        for ((d, px, pz) in projected) {
            val depth = (pz + 1f) / 2f // 0 = back, 1 = front
            val sx = cx + px * radius
            val sy = cy + d.y * radius
            val dotR = baseDot * d.sizeJitter * (0.55f + 0.75f * depth)
            val color = when {
                depth > 0.72f -> ORB_DOT_BRIGHT
                depth > 0.4f -> ORB_DOT_MID
                else -> ORB_DOT_DIM
            }
            drawCircle(color = color, radius = dotR.coerceAtLeast(0.4f), center = Offset(sx, sy))
        }
    }
}