package com.gravol.hermesclone.ui

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*
import com.gravol.hermesclone.R
import com.gravol.hermesclone.model.normalizeTypeface

/**
 * vc82: maps stable catalog IDs to real FontFamily objects.
 *
 * Every variable font gets explicit FontVariation.Settings(weight) per declared
 * weight — the Nunito default-200 regression class. Static families declare
 * Regular(400)+Bold(700); Compose synthesizes/picks nearest for 500/600.
 */
@OptIn(ExperimentalTextApi::class)
private fun variable(resId: Int, weights: List<Int> = listOf(400, 500, 600, 700)) =
    FontFamily(weights.map { w ->
        Font(resId, weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    })

@OptIn(ExperimentalTextApi::class)
private fun static2(regular: Int, bold: Int) = FontFamily(
    Font(regular, weight = FontWeight.Normal),
    Font(bold, weight = FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
private val AppFontFamilies: Map<Int, FontFamily> = mapOf(
    4 to variable(R.font.inter_var),
    5 to variable(R.font.roboto_var),
    6 to variable(R.font.opensans_var),
    7 to static2(R.font.lato_regular, R.font.lato_bold),
    8 to variable(R.font.sourcesans3_var),
    9 to static2(R.font.atkinson_regular, R.font.atkinson_bold),
    10 to variable(R.font.ibmplexsans_var),
    11 to static2(R.font.firasans_regular, R.font.firasans_bold),
    12 to variable(R.font.quicksand_var),
    13 to FontFamily(Font(R.font.varelaround_regular)),
    14 to static2(R.font.ibmplexserif_regular, R.font.ibmplexserif_bold),
    15 to variable(R.font.sourceserif4_var),
    16 to variable(R.font.lora_var),
    17 to static2(R.font.ibmplexmono_regular, R.font.ibmplexmono_bold),
    18 to variable(R.font.firacode_var),
    19 to static2(R.font.jetbrainsmononerd_regular, R.font.jetbrainsmononerd_bold),
    20 to static2(R.font.dejavusans_regular, R.font.dejavusans_bold),
    21 to static2(R.font.dejavuserif_regular, R.font.dejavuserif_bold),
    22 to static2(R.font.dejavusansmono_regular, R.font.dejavusansmono_bold),
    23 to static2(R.font.liberationsans_regular, R.font.liberationsans_bold),
    24 to static2(R.font.liberationserif_regular, R.font.liberationserif_bold),
    25 to static2(R.font.liberationmono_regular, R.font.liberationmono_bold),
    26 to static2(R.font.freesans_regular, R.font.freesans_bold),
    27 to static2(R.font.freeserif_regular, R.font.freeserif_bold),
    28 to static2(R.font.freemono_regular, R.font.freemono_bold),
)

@OptIn(ExperimentalTextApi::class)
object AppFonts {
    /** Resolve a catalog ID; 0-3 keep the pre-vc82 system-font meanings. */
    fun family(typefaceId: Int): FontFamily = when (normalizeTypeface(typefaceId)) {
        1 -> FontFamily.SansSerif
        2 -> FontFamily.Serif
        3 -> FontFamily.Monospace
        else -> AppFontFamilies[normalizeTypeface(typefaceId)] ?: NunitoFamily
    }
}
