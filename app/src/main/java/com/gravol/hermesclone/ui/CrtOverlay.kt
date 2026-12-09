package com.gravol.hermesclone.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.sin

/**
 * vc119: CRT effect overlay for the Neon CRT theme — phosphor scanlines plus a
 * subtle green edge vignette. Purely decorative and touch-transparent: it carries
 * no pointer input, so every tap below passes through untouched.
 * vc121: stronger bands + slow phosphor flicker for the neon-CRT pop.
 */
@Composable
fun CrtOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "crt")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5000, easing = LinearEasing)),
        label = "crt-phase",
    )
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            // 4px period: 2px dark gap + 2px faint green phosphor row. drawRect bands
            // stay crisp; a 1px drawLine gets AA-split to ~4% and vanishes on dark bg.
            // Phosphor alpha breathes slowly so the screen reads as lit, not printed.
            val gapAlpha = 0x4D // 30% black
            val phosphorAlpha = (0.09f + 0.025f * sin(phase * 2f * PI.toFloat())).coerceIn(0.05f, 0.14f)
            val gap = Color(gapAlpha shl 24 or 0x000000)
            val phosphor = Color((phosphorAlpha * 255).toInt() shl 24 or 0x39FF14)
            var y = 0f
            while (y < size.height) {
                drawRect(gap, Offset(0f, y), Size(size.width, 2f))
                drawRect(phosphor, Offset(0f, y + 2f), Size(size.width, 2f))
                y += 4f
            }
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(0x0039FF14), Color(0x0039FF14), Color(0x3839FF14)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxOf(size.width, size.height) * 0.72f,
            ))
        }
    }
}
