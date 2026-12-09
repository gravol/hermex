package com.gravol.hermesclone.model

import kotlinx.serialization.json.*
import java.util.UUID

/**
 * vc76: in-app Saved Themes. A SavedTheme is a complete snapshot of the
 * appearance dimensions only (mode, both custom palettes, accent/bg presets,
 * typeface, text size) — never chat/gateway prefs. Storage is device-local,
 * versioned JSON in hm_local ("saved_themes_v1"); decoding is total: any
 * corruption yields an empty list, never an exception, and never overwrites
 * the raw stored string on read.
 */

/** The complete set of appearance dimensions a theme captures. */
data class ThemeSnapshot(
    val appearance: Int,      // 0 System 1 Light 2 Dark
    val accent: Int,
    val lightBg: Int,
    val darkBg: Int,
    val textSize: Float,
    val typeface: Int,
    val darkColors: String,   // encoded override JSON (validated on decode)
    val lightColors: String,
    val crt: Boolean = false, // vc119: CRT scanline/glow overlay (Neon CRT preset)
) {
    /** Exactly the cp_* preference keys an apply writes — nothing else. */
    fun prefValues(): Map<String, Any> = linkedMapOf(
        "cp_appearance" to appearance, "cp_accent" to accent,
        "cp_light_bg" to lightBg, "cp_dark_bg" to darkBg,
        "cp_text_size" to textSize, "cp_typeface" to typeface,
        "cp_dark_colors" to darkColors, "cp_light_colors" to lightColors,
        "cp_crt_overlay" to if (crt) 1 else 0,
    )
}

data class SavedTheme(val id: String, val name: String, val snapshot: ThemeSnapshot) {
    /** Built-in presets (Official + curated palettes) are synthesized, never stored. */
    val builtIn: Boolean get() = isBuiltInThemeId(id)
}

const val OFFICIAL_THEME_ID = "official-baseline"
const val OFFICIAL_THEME_NAME = "Official baseline"
const val SAVED_THEMES_PREF_KEY = "saved_themes_v1"
private const val STORAGE_VERSION = 1L
const val THEME_NAME_MAX = 40

/** Pinned, read-only built-in: the measured official dark look. */
fun officialBaselineTheme() = SavedTheme(
    id = OFFICIAL_THEME_ID, name = OFFICIAL_THEME_NAME,
    snapshot = ThemeSnapshot(appearance = 2, accent = 0, lightBg = 0, darkBg = 0,
        textSize = 0.5f, typeface = 0, darkColors = "", lightColors = ""),
)

fun newThemeId(): String = UUID.randomUUID().toString()

/** Canonical override JSON: empty map stores as "" (not "{}"), revalidated hex only. */
private fun normalizeOverrideJson(raw: String): String =
    encodeThemeOverrides(themeOverrides(raw)).takeIf { it != "{}" } ?: ""

fun themeSnapshot(appearance: Int, accent: Int, lightBg: Int, darkBg: Int,
    textSize: Float, typeface: Int, darkColors: String, lightColors: String,
    crt: Boolean = false) = ThemeSnapshot(
    appearance, accent, lightBg, darkBg,
    if (textSize.isFinite()) textSize.coerceIn(0f, 1f) else 0.5f,
    typeface, normalizeOverrideJson(darkColors), normalizeOverrideJson(lightColors), crt)

/** Trim; null when the name is empty/whitespace-only; cap length. */
fun normalizeThemeName(raw: String): String? =
    raw.trim().takeIf { it.isNotEmpty() }?.take(THEME_NAME_MAX)?.ifBlank { null }

fun themeNameTaken(themes: List<SavedTheme>, name: String, excludeId: String? = null): Boolean =
    themes.any { it.id != excludeId && it.name.equals(name.trim(), ignoreCase = true) }

/** Pure save/rename validation: null = OK, else the user-facing error. */
fun validateThemeName(raw: String, themes: List<SavedTheme>, excludeId: String? = null): String? {
    val name = normalizeThemeName(raw) ?: return "Enter a name for this theme"
    if (themeNameTaken(themes, name, excludeId)) return "A theme named \u201C${name}\u201D already exists"
    return null
}

/** Built-in first, user themes in save order. */
// vc82: visibleThemes now lives in BuiltInThemes.kt (all built-ins, not just Official).


fun encodeSavedThemes(themes: List<SavedTheme>): String = buildJsonObject {
    put("v", STORAGE_VERSION)
    putJsonArray("themes") {
        themes.filterNot { it.builtIn }.forEach { t ->
            addJsonObject {
                put("id", t.id); put("name", t.name)
                with(t.snapshot) {
                    put("appearance", appearance); put("accent", accent)
                    put("light_bg", lightBg); put("dark_bg", darkBg)
                    put("text_size", textSize); put("typeface", typeface)
                    put("dark_colors", darkColors); put("light_colors", lightColors)
                    put("crt", crt)
                }
            }
        }
    }
}.toString()

/** Total decode: malformed JSON, unknown version or bad fields yield fewer or no
 *  themes but never throw. Individual broken entries are dropped, not fatal. */
fun decodeSavedThemes(raw: String?): List<SavedTheme> {
    if (raw.isNullOrBlank()) return emptyList()
    val root = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return emptyList()
    if ((root["v"] as? JsonPrimitive)?.longOrNull != STORAGE_VERSION) return emptyList()
    val arr = root["themes"] as? JsonArray ?: return emptyList()
    return arr.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val id = (o["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        if (isBuiltInThemeId(id)) return@mapNotNull null // built-ins are never stored
        val name = normalizeThemeName((o["name"] as? JsonPrimitive)?.contentOrNull ?: "") ?: return@mapNotNull null
        val size = (o["text_size"] as? JsonPrimitive)?.floatOrNull
        SavedTheme(id, name, ThemeSnapshot(
            appearance = (o["appearance"] as? JsonPrimitive)?.intOrNull ?: 0,
            accent = (o["accent"] as? JsonPrimitive)?.intOrNull ?: 0,
            lightBg = (o["light_bg"] as? JsonPrimitive)?.intOrNull ?: 0,
            darkBg = (o["dark_bg"] as? JsonPrimitive)?.intOrNull ?: 0,
            textSize = size?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f,
            typeface = (o["typeface"] as? JsonPrimitive)?.intOrNull ?: 0,
            darkColors = normalizeOverrideJson((o["dark_colors"] as? JsonPrimitive)?.contentOrNull ?: ""),
            lightColors = normalizeOverrideJson((o["light_colors"] as? JsonPrimitive)?.contentOrNull ?: ""),
            crt = (o["crt"] as? JsonPrimitive)?.booleanOrNull ?: false,
        ))
    }
}
