package com.gravol.hermesclone.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * vc140: '80s tube character — living noise, unstable brightness, restless raster.
 * vc141: owner verdict 'faint, looks good — amp it up 20% across the board':
 * single master gain (AMP=1.2) on every DYNAMIC term — flicker depths, sag,
 * grain weight, raster wobble, band shimmer.
 * 2026-12-18: Neon CRT only — AMP=0.84, grain 96→67, edge halo 0x38→0x27
 * (~30% reductions). Other palettes keep vc141; static scanline base/gaps/vignette
 * remain untouched.
 *
 * Owner directive: real CRTs — '80s sets especially — "never have perfect straight
 * lines or perfect brightness consistency." vc138's overlay had the right pieces
 * but they sat static: ONE fixed grain tile (a texture, not noise), a gentle 77s
 * brightness ripple, perfectly straight uniform scanlines. Three upgrades:
 *
 *  1. TEMPORAL GRAIN — five noise tiles built once, cycled at ~8-14fps (random,
 *     non-metronomic delays) with per-tile random offsets riding the slow drift.
 *     Analog video noise was frame-correlated; it shimmered, it never sat still.
 *     Clusters bumped (42, brighter) + speckle alpha up: '80s amp noise ran
 *     heavier than vc138's fine speckle.
 *  2. BRIGHTNESS INSTABILITY — slow organic beat (7s/11s, kept) + mid-rate hum
 *     (~2.1s / ~0.9s components) + random hold-sag events every 6-14s: a
 *     130-250ms dip of -2..-5% with attack/hold/release envelope — the way a
 *     tired flyback or sagging B+ rail stumbles. Typical swing ~±4%, worst-case
 *     dip ~−8%. Never settles into an obvious pulse.
 *  3. RESTLESS RASTER — every 4px band gets a deterministic prime-hash wobble
 *     phase + amplitude (0.45-1.3px, traveling wave over 13s) and per-band
 *     brightness shimmer at independent phases. Wobble amplitude spikes during
 *     sag events — horizontal-hold instability moves geometry and brightness
 *     together, like the real thing.
 *
 * No per-frame allocation (tiles built once; band params are pure index
 * arithmetic — prime-mod hashes, no arrays). Purely decorative and
 * touch-transparent (no pointer input). Bands stay >=2px fills (vc119 sub-dp AA
 * lesson); wobble is draw-offset only, the 4px grid never accumulates off.
 *
 * vc142: phosphor color is no longer hardcoded green — every tint (grain family,
 * scanlines, edge halo) derives from the active theme's accent, so the Yellow CRT
 * preset (#FFD200 amber) reuses this entire overlay unchanged.
 */
@Composable
fun CrtOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "crt")
    val flickA by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "crt-flick-a",
    )
    val flickB by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),
        label = "crt-flick-b",
    )
    val drift by transition.animateFloat(
        initialValue = 0f, targetValue = 128f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "crt-drift",
    )
    val wobblePhase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(13000, easing = LinearEasing)),
        label = "crt-wobble",
    )
    val twoPi = (2 * PI).toFloat()
    // 2026-12-18 Neon CRT tune: soften the tube-edge halo, background breathing,
    // and grain by ~30%. Palette signature keeps Yellow CRT and custom palettes
    // on the existing vc141 settings.
    val palette = LocalAppPalette.current
    val isNeonCrt = palette.background == 0xFF020A04L && palette.accent == 0xFF39FF14L
    val AMP = if (isNeonCrt) 0.84f else 1.2f
    val GRAIN_ALPHA = if (isNeonCrt) 67 else 96       // 96 * 0.70 = 67.2
    val EDGE_GLOW_ALPHA = if (isNeonCrt) 0x27L else 0x38L // 56 -> 39 ≈ 30% less

    // Hold-sag events: random every 6-14s, 130-250ms, -2..-5% brightness,
    // attack/hold/release envelope. Reads as flyback/B+ instability, not a pulse.
    var sagDepth by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val rng = Random(System.currentTimeMillis())
        while (true) {
            delay(6000L + rng.nextInt(8000))
            val depth = -(0.02f + rng.nextFloat() * 0.03f)
            val steps = 8 + rng.nextInt(8)
            repeat(steps) { i ->
                val t = i.toFloat() / steps
                val env = when {
                    t < 0.2f -> t / 0.2f
                    t < 0.6f -> 1f
                    else -> 1f - (t - 0.6f) / 0.4f
                }
                sagDepth = depth * env.coerceIn(0f, 1f)
                delay(16)
            }
            sagDepth = 0f
        }
    }

    // Multi-rate brightness ripple: slow organic beat + mid-rate hum + sag.
    val flicker = 1f + AMP * (
              0.020f * sin(twoPi * flickA)
            + 0.014f * sin(twoPi * flickB * 2f + 1.7f)
            + 0.009f * sin(twoPi * flickA * 3f + 3.9f)
            + 0.012f * sin(twoPi * flickA * 3.3f + 0.8f)
            + 0.008f * sin(twoPi * flickB * 12f + 2.6f)
            + sagDepth)

    // vc142: phosphor family derived from the theme accent (0xAARRGGBB Long):
    // main phosphor, hot speckle (40% blend to white), dark tint (0.22x),
    // near-black (0.08x), black. Theme-agnostic — Neon CRT and Yellow CRT share it.
    val accent = palette.accent
    val ar = ((accent shr 16) and 0xFF).toInt()
    val ag = ((accent shr 8) and 0xFF).toInt()
    val ab = (accent and 0xFF).toInt()
    // Grain tiles: five variants, built ONCE per accent. Fine phosphor speckle +
    // scattered brighter static clusters ('80s amp noise ran heavier than vc138's).
    val grainTiles = remember(accent, GRAIN_ALPHA) {
        val tile = 160
        val rng = Random(20261210)
        val colors = intArrayOf(
            (accent and 0x00FFFFFFL).toInt(),
            ((ar + (0.40f * (255 - ar)).toInt()) shl 16) or
                ((ag + (0.40f * (255 - ag)).toInt()) shl 8) or
                (ab + (0.40f * (255 - ab)).toInt()),
            ((ar * 0.22f).toInt() shl 16) or ((ag * 0.22f).toInt() shl 8) or (ab * 0.22f).toInt(),
            ((ar * 0.08f).toInt() shl 16) or ((ag * 0.08f).toInt() shl 8) or (ab * 0.08f).toInt(),
            0x000000,
        )
        (0 until 5).map {
            val bmp = Bitmap.createBitmap(tile, tile, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(tile * tile)
            var i = 0
            while (i < pixels.size) {
                val a = rng.nextInt(100)
                pixels[i] = if (a < 56) 0
                else (colors[rng.nextInt(colors.size)] and 0x00FFFFFF) or ((26 + rng.nextInt(68)) shl 24)
                i++
            }
            repeat(42) {
                val cx = rng.nextInt(tile)
                val cy = rng.nextInt(tile)
                val r = 2 + rng.nextInt(5)
                val n = 6 + rng.nextInt(10)
                repeat(n) {
                    val px = ((cx + rng.nextInt(2 * r + 1) - r) % tile + tile) % tile
                    val py = ((cy + rng.nextInt(2 * r + 1) - r) % tile + tile) % tile
                    val idx = py * tile + px
                    val newA = minOf(255, (pixels[idx] ushr 24) + 65 + rng.nextInt(85))
                    pixels[idx] = (pixels[idx] and 0x00FFFFFF) or (newA shl 24)
                }
            }
            bmp.setPixels(pixels, 0, tile, 0, 0, tile, tile)
            val paint = Paint().apply {
                isFilterBitmap = false   // keep the grain high-frequency and crisp
                isAntiAlias = false
                shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                alpha = GRAIN_ALPHA        // per-frame alpha ripples with `flicker`
            }
            Triple(paint, Matrix(), Offset(rng.nextInt(tile).toFloat(), rng.nextInt(tile).toFloat()))
        }
    }
    // Temporal shimmer: cycle tiles at ~8-14fps, random delays (never metronomic).
    var tileIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val rng = Random(System.currentTimeMillis() + 7)
        while (true) {
            delay(70L + rng.nextInt(50))
            tileIdx = (tileIdx + 1) % grainTiles.size
        }
    }

    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            // Restless raster: per-band prime-hash wobble + brightness shimmer.
            // Wobble amp spikes during sag events (hold instability moves
            // geometry and brightness together). Draw-offset only — the 4px
            // accumulation grid is untouched.
            val wobbleScale = 1f + abs(sagDepth) * 40f
            val gapAlpha = 0x4D // 30% black
            val gap = Color(gapAlpha shl 24 or 0x000000)
            var band = 0
            var y = 0f
            while (y < size.height) {
                val ph1 = ((band * 73 + 29) % 251) / 251f * twoPi
                val amp = (0.45f + ((band * 37 + 11) % 89) / 100f) * AMP * wobbleScale
                val dy = amp * sin(ph1 + twoPi * wobblePhase)
                val varAmp = (0.08f + ((band * 53 + 7) % 120) / 1000f) * AMP
                val varPh = ((band * 91 + 3) % 211) / 211f * twoPi
                val phosphorAlpha = ((0.085f + 0.02f * AMP * sin(twoPi * flickA)) * flicker
                        * (1f + varAmp * sin(varPh + twoPi * flickB * 2f)))
                    .coerceIn(0.03f, 0.16f)
                val phosphor = Color((phosphorAlpha * 255).toInt() shl 24 or (accent and 0x00FFFFFFL).toInt())
                drawRect(gap, Offset(0f, y + dy), Size(size.width, 2f))
                drawRect(phosphor, Offset(0f, y + dy + 2f), Size(size.width, 2f))
                y += 4f
                band++
            }
            // Living grain — current tile at its own base offset + slow drift.
            drawIntoCanvas { canvas ->
                val (paint, matrix, baseOff) = grainTiles[tileIdx]
                matrix.setTranslate(baseOff.x + drift, baseOff.y + drift * 0.6f)
                val shader = paint.shader
                if (shader != null) shader.setLocalMatrix(matrix)
                paint.alpha = (GRAIN_ALPHA * flicker).toInt()
                canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
            }
            // Barely-there corner vignette (vc138 value — kept; adds tube-edge
            // character WITHOUT muting the screen-edge glow drawn on top).
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(0x00000000), Color(0x00000000), Color(0x12000000)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxOf(size.width, size.height) * 0.82f,
            ))
            // Phosphor bleed at the tube edge. Neon CRT uses the 2026-12-18
            // reduced halo; other palettes keep the vc138/vc121 strength.
            val edgeRgb = accent and 0x00FFFFFFL
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(edgeRgb), Color(edgeRgb), Color((EDGE_GLOW_ALPHA shl 24) or edgeRgb)),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxOf(size.width, size.height) * 0.72f,
            ))
        }
    }
}