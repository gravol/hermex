package com.gravol.hermesclone.model

/**
 * vc82: broad bundled font catalog. Pure model — no Android/Compose deps.
 *
 * Stable integer IDs: 0-3 keep the exact pre-vc82 meanings (Rounded Nunito,
 * System, Serif, Mono) so existing cp_typeface prefs and saved-theme snapshots
 * remain valid. New families get appended IDs >= 4 and are never renumbered.
 *
 * Every bundled family was verified from actual TTF name-table metadata
 * (family/subfamily/usWeightClass/wght axis) — see
 * work/fonts-themes-vc82/FONT-METADATA.md — and its license is in
 * docs/assets/fonts/licenses/. IDs 1-3 ("System"/"Serif"/"Mono") are Android
 * fallback aliases, not downloaded families; ID 0 ("Rounded") is the REAL
 * bundled Nunito that shipped before vc82.
 */
enum class FontCategory { Sans, Rounded, Serif, Mono }

data class FontSpec(val id: Int, val label: String, val category: FontCategory)

/** The full picker catalog. `bundled` families ship real TTF assets. */
val fontCatalog: List<FontSpec> = listOf(
    FontSpec(0, "Rounded", FontCategory.Rounded),           // Nunito (pre-existing)
    FontSpec(1, "System", FontCategory.Sans),               // Android sans-serif alias
    FontSpec(2, "Serif", FontCategory.Serif),               // Android serif alias
    FontSpec(3, "Mono", FontCategory.Mono),                 // Android monospace alias
    FontSpec(4, "Inter", FontCategory.Sans),
    FontSpec(5, "Roboto", FontCategory.Sans),
    FontSpec(6, "Open Sans", FontCategory.Sans),
    FontSpec(7, "Lato", FontCategory.Sans),
    FontSpec(8, "Source Sans 3", FontCategory.Sans),
    FontSpec(9, "Atkinson Hyperlegible", FontCategory.Sans),
    FontSpec(10, "IBM Plex Sans", FontCategory.Sans),
    FontSpec(11, "Fira Sans", FontCategory.Sans),
    FontSpec(12, "Quicksand", FontCategory.Rounded),
    FontSpec(13, "Varela Round", FontCategory.Rounded),
    FontSpec(14, "IBM Plex Serif", FontCategory.Serif),
    FontSpec(15, "Source Serif 4", FontCategory.Serif),
    FontSpec(16, "Lora", FontCategory.Serif),
    FontSpec(17, "IBM Plex Mono", FontCategory.Mono),
    FontSpec(18, "Fira Code", FontCategory.Mono),
    FontSpec(19, "JetBrainsMono Nerd Font", FontCategory.Mono), // Omarchy default
    FontSpec(20, "DejaVu Sans", FontCategory.Sans),
    FontSpec(21, "DejaVu Serif", FontCategory.Serif),
    FontSpec(22, "DejaVu Sans Mono", FontCategory.Mono),
    FontSpec(23, "Liberation Sans", FontCategory.Sans),
    FontSpec(24, "Liberation Serif", FontCategory.Serif),
    FontSpec(25, "Liberation Mono", FontCategory.Mono),
    FontSpec(26, "FreeSans", FontCategory.Sans),
    FontSpec(27, "FreeSerif", FontCategory.Serif),
    FontSpec(28, "FreeMono", FontCategory.Mono),
)

/** IDs 1-3 are Android aliases; ID 0 is the bundled Nunito ("Rounded", pre-vc82);
 *  IDs >= 4 are the vc82 bundled families. (Set used by tests only — behavior unchanged.) */
val bundledFontIds: Set<Int> = fontCatalog.filter { it.id >= 4 }.map { it.id }.toSet()

/** Unknown/legacy values fall back to 0 (Rounded), matching pre-vc82 behavior. */
fun normalizeTypeface(id: Int): Int = if (id in fontCatalog.map { it.id }) id else 0

fun fontSpec(id: Int): FontSpec = fontCatalog.firstOrNull { it.id == id } ?: fontCatalog[0]
