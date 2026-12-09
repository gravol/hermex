package com.gravol.hermesclone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * vc119: CRT effect overlay for the Neon CRT theme — phosphor scanlines plus a
 * subtle green edge vignette. Purely decorative and touch-transparent: it carries
 * no pointer input, so every tap below passes through untouched.
 */
@Composable
fun CrtOverlay(modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            // 4px period: 2px dark gap + 2px faint green phosphor row. drawRect bands
            // stay crisp; a 1px drawLine gets AA-split to ~4% and vanishes on dark bg.
            val gap = Color(0x2E000000)    // 18% black
            val phosphor = Color(0x0A39FF14) // 4% neon green
            var y = 0f
            while (y < size.height) {
                drawRect(gap, Offset(0f, y), Size(size.width, 2f))
                drawRect(phosphor, Offset(0f, y + 2f), Size(size.width, 2f))
                y += 4f
            }
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(0x0039FF14), Color(0x0039FF14), Color(0x2E39FF14)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxOf(size.width, size.height) * 0.72f,
            ))
        }
    }
}
