package com.gravol.hermesclone.model

import kotlinx.serialization.json.*
import kotlin.math.pow

/** Opaque ARGB tokens. Pure model: no Android/Compose dependencies. */
data class AppPalette(
    val dark: Boolean,
    val background: Long,
    val surface: Long,
    val card: Long,
    val bubble: Long,
    val text: Long,
    val muted: Long,
    val accent: Long,
    val action: Long,
    val border: Long,
    val highlight: Long,
    val tree: Long,
    val turn: Long,
    val stop: Long,
    val tableHeader: Long,
    val tableBody: Long,
) {
    fun role(key: String): Long = when (key) {
        "background" -> background; "surface" -> surface; "card" -> card
        "bubble" -> bubble; "text" -> text; "muted" -> muted; "accent" -> action
        else -> error("Unknown appearance role: $key")
    }
    fun overridden(values: Map<String, String>): AppPalette {
        fun color(key: String, fallback: Long) = parseThemeColor(values[key]) ?: fallback
        return copy(background = color("background", background), surface = color("surface", surface),
            card = color("card", card), bubble = color("bubble", bubble), text = color("text", text),
            muted = color("muted", muted), accent = color("accent", accent), action = color("accent", action))
    }
}

val appearanceRoles = linkedMapOf(
    "background" to "Background", "surface" to "Composer & menus", "card" to "Cards & sheets",
    "bubble" to "User bubbles", "text" to "Main text", "muted" to "Muted text", "accent" to "Accent",
)
val appearanceAccents = listOf(0xFF8B5CF6L, 0xFF447CFFL, 0xFF5B5BD6L, 0xFF4BDDC7L,
    0xFF66DD4BL, 0xFFE8C547L, 0xFFE8884BL, 0xFFE45B5BL, 0xFFE45B9AL)

fun parseThemeColor(raw: String?): Long? {
    val hex = raw?.trim()?.removePrefix("#") ?: return null
    if (!Regex("[0-9a-fA-F]{6}").matches(hex)) return null
    return 0xFF000000L or hex.toLong(16)
}
fun themeHex(color: Long): String = "#%06X".format(color and 0xFFFFFFL)
fun themeOverrides(raw: String): Map<String, String> = runCatching {
    Json.parseToJsonElement(raw).jsonObject.mapNotNull { (k, v) ->
        val hex = (v as? JsonPrimitive)?.content
        if (k in appearanceRoles && parseThemeColor(hex) != null) k to themeHex(parseThemeColor(hex)!!) else null
    }.toMap()
}.getOrDefault(emptyMap())
fun encodeThemeOverrides(values: Map<String, String>): String = buildJsonObject {
    values.filterKeys { it in appearanceRoles }.forEach { (k, v) ->
        parseThemeColor(v)?.let { put(k, themeHex(it)) }
    }
}.toString()
fun isDarkAppearance(mode: Int, systemDark: Boolean): Boolean = when (mode) {
    1 -> false; 2 -> true; else -> systemDark
}
fun appearanceScale(value: Float): Float =
    1.0f + ((if (value.isFinite()) value else 0.5f).coerceIn(0f, 1f) - 0.5f) * 0.6f

fun resolvePalette(dark: Boolean, accentIndex: Int = 0, backgroundIndex: Int = 0, overrides: String = ""): AppPalette {
    val normalizedAccent = accentIndex.takeIf { it in appearanceAccents.indices } ?: 0
    val chosen = appearanceAccents[normalizedAccent]
    val p = if (dark) AppPalette(true,
        // vc104: default dark palette = official (Nous) neutral-on-black + green accents,
        // so the chat reads clean like the official app out of the box. Dial later via
        // Settings ▸ Look & Feel (accent / background / custom colors).
        listOf(0xFF0A0A0AL, 0xFF000000L, 0xFF1E1E24L).getOrElse(backgroundIndex) { 0xFF0A0A0AL },
        0xFF141414L, 0xFF262626L, 0xFF2D4A35L, 0xFFF4F1EBL, 0xFFABA9A5L,
        chosen, if (normalizedAccent == 0) 0xFF3A7D44L else chosen,
        0xFF2A2A2AL, 0xFF1E1E1EL, 0xFF2A2A2AL, 0xFF2A2A2AL, 0xFF3A7D44L, 0xFF1A1A1AL, 0xFF141414L)
    else AppPalette(false,
        if (backgroundIndex == 1) 0xFFF4EFE6L else 0xFFFFFFFFL,
        0xFFF0F2F8L, 0xFFF8F9FDL, 0xFFE4E8F2L, 0xFF181B28L, 0xFF5A6070L,
        if (normalizedAccent == 0) 0xFF7040D0L else chosen,
        if (normalizedAccent == 0) 0xFF285CC8L else chosen,
        0xFFD4D8E3L, 0xFFE3E8F8L, 0xFFB5BDD0L, 0xFFE2F2EBL, 0xFFF0DFE8L, 0xFFE7EBF5L, 0xFFF2F4F9L)
    return p.overridden(themeOverrides(overrides))
}
fun themeContrast(a: Long, b: Long): Double {
    fun luminance(c: Long): Double {
        fun channel(shift: Int): Double {
            val s = ((c shr shift) and 255).toDouble() / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
    val x = luminance(a); val y = luminance(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}
fun textOn(color: Long): Long = if (themeContrast(0xFF000000L, color) > themeContrast(0xFFFFFFFFL, color)) 0xFF000000L else 0xFFFFFFFFL
