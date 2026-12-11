package com.gravol.hermesclone.ui

import android.app.Activity
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.gravol.hermesclone.R
import com.gravol.hermesclone.model.*
import com.gravol.hermesclone.state.ClonePrefs

val LocalAppPalette = staticCompositionLocalOf { resolvePalette(dark = true) }
private val LocalAppFont = staticCompositionLocalOf { NunitoFamily }

/** vc121: true while the CRT overlay is on — gates neon glow on chat surfaces. */
val LocalCrt = staticCompositionLocalOf { false }

/** vc139: authentic CRT phosphor bloom — smooth wide falloff, no hard line.
 *
 *  COMPOSE FACT (vc138 proved it the hard way): border() is DRAW-ONLY — it
 *  does not inset the element or later modifiers. Consecutive border() calls
 *  all stroke at the SAME bounds edge, each with its own width. "N nested
 *  bands" is fiction: vc138's ten ≤2.75dp rings composited into ONE bright
 *  ~2.75dp line at the edge — blackie11's "just the outside line again." The
 *  widest ring alone sets the visible reach, and the alpha at distance d from
 *  the edge is 1 - Π(1-aᵢ) over every ring with wᵢ ≥ d.
 *
 *  vc139 bands are tuned against that OVERLAP model for a smooth phosphor
 *  decay across ~16dp: composite ≈0.53 at the edge falling to ≈0.06 at 16dp
 *  then zero — brightest where it meets the lit surface, bleeding gently into
 *  the dark, the way tube phosphor actually behaves. Bands stay >=1dp (vc119
 *  sub-dp AA lesson). Cheap crisp vector draws — no per-surface graphicsLayer
 *  blur (vc121 no-blur rule holds). Inert unless CRT is on. */
@Composable
fun Modifier.neonGlow(shape: Shape = RoundedCornerShape(12.dp)): Modifier {
    if (!LocalCrt.current) return this
    // vc142: phosphor color follows the active theme's accent (Neon CRT #39FF14,
    // Yellow CRT #FFD200) instead of a hardcoded green — one code path, any theme.
    val neon = Color(LocalAppPalette.current.accent)
    // Outer -> inner (chain order = draw order; widest strokes bottom-most).
    // Greedy-fit to composite ≈ 0.58·e^(-d/5.5) + 0.015 — see KDoc.
    val rings = listOf(
        16.00f to 0.062f,
        11.75f to 0.048f,
        8.50f to 0.067f,
        6.25f to 0.080f,
        4.50f to 0.089f,
        3.25f to 0.093f,
        2.25f to 0.081f,
        1.75f to 0.066f,
        1.25f to 0.140f,
    )
    var m = this
    for ((widthDp, alpha) in rings) {
        m = m.border(widthDp.dp, neon.copy(alpha = alpha), shape)
    }
    return m
}

/** vc102: shape/layout knobs for the chat surface (Appearance ▸ Shapes & layout).
 *  Defaults reproduce the pre-vc102 hardcoded geometry EXACTLY — the knobs are inert
 *  until the user or the "March to Nous" preset rewrites them. */
data class ChatShape(
    val bubbleRadiusDp: Int = 20,
    val spacingDp: Int = 16,
    val composerRoomy: Boolean = false,
    val composerChip: Boolean = true,
    val stamps: Boolean = false,
    val headerSub: Boolean = false,
    val stripPill: Boolean = true,
    val thoughtRow: Boolean = true,
    val actionRow: Boolean = true,
)
val LocalChatShape = staticCompositionLocalOf { ChatShape() }

// All shared tokens resolve through one immutable palette. Unlike global mutable
// colors, CompositionLocal also scopes nested/live previews without leaking state.
val HmBackground: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.background)
val HmSurface: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.surface)
val HmSheetSurface: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.card)
val HmUserBubble: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.bubble)
val HmTextPrimary: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.text)
val HmTextMuted: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.muted)
val HmPurple: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.accent)
val HmLiveBlue: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.action)
val HmOnAccent: Color @Composable @ReadOnlyComposable get() = Color(textOn(LocalAppPalette.current.action))
val HmBorder: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.border)
val HmCardBorder: Color @Composable @ReadOnlyComposable get() = HmBorder
val HmTreeLine: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.tree)
val HmRowHighlight: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.highlight)
val HmToolPill: Color @Composable @ReadOnlyComposable get() = HmSurface
val HmTurnPill: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.turn)
val HmStopCircle: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.stop)
val HmStopSquare: Color @Composable @ReadOnlyComposable get() = HmTextPrimary
val HmTableHeader: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.tableHeader)
val HmTableBody: Color @Composable @ReadOnlyComposable get() = Color(LocalAppPalette.current.tableBody)
val HmAccentCircle: Color @Composable @ReadOnlyComposable get() = HmRowHighlight
val HmDanger: Color @Composable @ReadOnlyComposable get() = if (LocalAppPalette.current.dark) Color(0xFFFF6B6B) else Color(0xFFB3261E)
// Semantic/status and character colors do not change with the UI accent.
val HmGreen = Color(0xFF66DD4B)
val HmTeal = Color(0xFF4BDDC7)
val HmTurnCheck = Color(0xFF29A551)
val avatarPalette = listOf(Color(0xFF8B5CF6), HmTeal, HmGreen, Color(0xFF5B8DEF), Color(0xFFE45B9A))

@OptIn(ExperimentalTextApi::class)
internal val NunitoFamily = FontFamily(
    *listOf(400, 500, 600, 700, 800, 900).flatMap { w -> listOf(
        Font(R.font.nunito, weight = FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))),
        Font(R.font.nunito_italic, weight = FontWeight(w), style = FontStyle.Italic,
            variationSettings = FontVariation.Settings(FontVariation.weight(w))),
    ) }.toTypedArray(),
)
val HmFontFamily: FontFamily @Composable @ReadOnlyComposable get() = LocalAppFont.current

private fun typography(font: FontFamily): Typography {
    val base = TextStyle(fontFamily = font)
    return Typography(
        displayLarge = base, displayMedium = base, displaySmall = base,
        headlineLarge = base, headlineMedium = base, headlineSmall = base,
        titleLarge = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
        titleMedium = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        titleSmall = base.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
        bodyLarge = base.copy(fontSize = 16.sp), bodyMedium = base.copy(fontSize = 15.sp), bodySmall = base.copy(fontSize = 13.sp),
        labelLarge = base.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
        labelMedium = base.copy(fontSize = 12.sp), labelSmall = base.copy(fontSize = 11.sp),
    )
}

@Composable
fun HermesCloneTheme(prefs: ClonePrefs = ClonePrefs(), content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = isDarkAppearance(prefs.appearance, systemDark)
    val palette = remember(prefs.appearance, prefs.accent, prefs.darkBg, prefs.lightBg,
        prefs.darkColors, prefs.lightColors, dark) {
        resolvePalette(dark, prefs.accent, if (dark) prefs.darkBg else prefs.lightBg,
            if (dark) prefs.darkColors else prefs.lightColors)
    }
    val font = remember(prefs.typeface) { AppFonts.family(prefs.typeface) }
    val type = remember(font) { typography(font) }
    val oldDensity = LocalDensity.current
    val density = Density(oldDensity.density * uiScaleFactor(prefs.uiScale),
        oldDensity.fontScale * appearanceScale(prefs.textSize))
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalAppPalette provides palette, LocalAppFont provides font, LocalDensity provides density,
        LocalCrt provides prefs.crtOverlay,
        LocalChatShape provides ChatShape(
            bubbleRadiusDp = prefs.shapeBubbleRadius, spacingDp = prefs.shapeSpacing,
            composerRoomy = prefs.shapeComposerRoomy, composerChip = prefs.shapeComposerChip,
            stamps = prefs.shapeStamps, headerSub = prefs.shapeHeaderSub,
            stripPill = prefs.shapeStripPill, thoughtRow = prefs.shapeThoughtRow,
            actionRow = prefs.shapeActionRow)) {
        val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = HmLiveBlue, onPrimary = HmOnAccent, primaryContainer = HmRowHighlight,
            onPrimaryContainer = HmTextPrimary, secondary = HmPurple, onSecondary = Color(textOn(palette.accent)),
            secondaryContainer = HmRowHighlight, onSecondaryContainer = HmTextPrimary,
            background = HmBackground, onBackground = HmTextPrimary,
            surface = HmSheetSurface, onSurface = HmTextPrimary,
            surfaceVariant = HmSurface, onSurfaceVariant = HmTextMuted,
            surfaceContainer = HmSheetSurface, surfaceContainerHigh = HmSheetSurface,
            surfaceContainerHighest = HmSurface, surfaceContainerLow = HmSheetSurface,
            surfaceContainerLowest = HmBackground, surfaceBright = HmSurface, surfaceDim = HmBackground,
            inverseSurface = HmSurface, inverseOnSurface = HmTextPrimary,
            outline = HmBorder, outlineVariant = HmBorder, error = HmDanger,
        )
        Box(Modifier.fillMaxSize()) {
            MaterialTheme(colorScheme = colors, typography = type, content = content)
            // vc119: CRT scanline/glow overlay for the Neon CRT preset (touch-transparent).
            if (prefs.crtOverlay) CrtOverlay(Modifier.matchParentSize())
        }
    }
}
