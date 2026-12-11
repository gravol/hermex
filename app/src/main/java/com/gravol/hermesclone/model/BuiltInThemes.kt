package com.gravol.hermesclone.model

/**
 * vc82: curated read-only built-in appearance presets.
 *
 * Each preset is a full ThemeSnapshot expressed through the EXISTING palette
 * machinery (role overrides via cp_dark_colors/cp_light_colors) — no separate
 * theme engine. Presets capture appearance dimensions only (mode, palettes,
 * accent, typeface default, text size); applying one never touches chats,
 * gateways or other preferences. All built-in IDs are reserved: they are never
 * serialized, never decoded from user storage, and cannot be renamed/deleted.
 *
 * Palette values are the actual published palettes (Nord, Dracula/Gruvbox,
 * Catppuccin, Solarized) or coherent hand-built looks; every preset passes
 * contrast tests: text/bg and text/bubble >= 4.5, muted/bg and accent/bg >= 3.
 */

/** Reserved prefix: any id starting with this is a built-in, never user-stored. */
const val BUILT_IN_THEME_PREFIX = "builtin-"

fun isBuiltInThemeId(id: String): Boolean =
    id == OFFICIAL_THEME_ID || id.startsWith(BUILT_IN_THEME_PREFIX)

private fun presetDark(id: String, name: String, background: String, surface: String,
    card: String, bubble: String, text: String, muted: String, accent: String,
    extraRoles: Map<String, String> = emptyMap(), crt: Boolean = false) = SavedTheme(
    id = BUILT_IN_THEME_PREFIX + id, name = name,
    snapshot = ThemeSnapshot(appearance = 2, accent = 0, lightBg = 0, darkBg = 0,
        textSize = 0.5f, typeface = 0,
        darkColors = encodeThemeOverrides(mapOf(
            "background" to background, "surface" to surface, "card" to card,
            "bubble" to bubble, "text" to text, "muted" to muted, "accent" to accent) + extraRoles),
        lightColors = "", crt = crt))

private fun presetLight(id: String, name: String, background: String, surface: String,
    card: String, bubble: String, text: String, muted: String, accent: String) = SavedTheme(
    id = BUILT_IN_THEME_PREFIX + id, name = name,
    snapshot = ThemeSnapshot(appearance = 1, accent = 0, lightBg = 0, darkBg = 0,
        textSize = 0.5f, typeface = 0, darkColors = "",
        lightColors = encodeThemeOverrides(mapOf(
            "background" to background, "surface" to surface, "card" to card,
            "bubble" to bubble, "text" to text, "muted" to muted, "accent" to accent))))

/** Official baseline first, then dark presets, then light presets. */
fun builtInThemes(): List<SavedTheme> = listOf(
    officialBaselineTheme(),
    presetDark("midnight-black", "Midnight Black",
        "#000000", "#0E0E12", "#17171C", "#222228", "#EDEDED", "#9BA0AC", "#447CFF"),
    presetDark("nord", "Nord",
        "#2E3440", "#3B4252", "#434C5E", "#434C5E", "#ECEFF4", "#C2CBD9", "#88C0D0"),
    presetDark("dracula", "Dracula",
        "#282A36", "#343746", "#3E4255", "#44475A", "#F8F8F2", "#9AA6C8", "#BD93F9"),
    presetDark("gruvbox-dark", "Gruvbox Dark",
        "#282828", "#32302F", "#3C3836", "#504945", "#EBDBB2", "#B5A991", "#FE8019"),
    presetDark("catppuccin-mocha", "Catppuccin Mocha",
        "#1E1E2E", "#313244", "#45475A", "#45475A", "#CDD6F4", "#A6ADC8", "#89B4FA"),
    presetDark("solarized-dark", "Solarized Dark",
        "#002B36", "#073642", "#0A4353", "#073642", "#EEE8D5", "#8F9FAA", "#268BD2"),
    // vc119: one-click cyberpunk — near-black green-tinted surfaces, phosphor text,
    // #39FF14 neon accent through every structural role, CRT scanline overlay on.
    presetDark("neon-crt", "Neon CRT",
        "#020A04", "#071409", "#0B1D0E", "#112916", "#D9FFD9", "#6FBF7F", "#39FF14",
        extraRoles = mapOf("border" to "#39FF14", "highlight" to "#12351B", "tree" to "#1E4D28",
            "turn" to "#0F3D1E", "stop" to "#123A20", "tableHeader" to "#0F3D1E",
            "tableBody" to "#081A0C"),
        crt = true),
    // vc142: Yellow CRT — amber-phosphor sibling of Neon CRT. Same structure:
    // warm near-black surfaces, pale amber text, main yellow through every
    // structural role, CRT scanline overlay on.
    // vc143: owner retune — main yellow brightened #FFB000 -> #FFD200 (255,210,0).
    presetDark("yellow-crt", "Yellow CRT",
        "#0A0602", "#140D04", "#1D1306", "#291C08", "#FFE8C2", "#BF9A5F", "#FFD200",
        extraRoles = mapOf("border" to "#FFD200", "highlight" to "#35230B", "tree" to "#4D3A1E",
            "turn" to "#3D280F", "stop" to "#3A2A12", "tableHeader" to "#3D280F",
            "tableBody" to "#1A1008"),
        crt = true),
    presetLight("light-paper", "Light Paper",
        "#FAF7F0", "#F1EDE3", "#FFFFFF", "#E9E2D3", "#2B2A26", "#6B675E", "#6D4AE0"),
    presetLight("catppuccin-latte", "Catppuccin Latte",
        "#EFF1F5", "#E6E9EF", "#FFFFFF", "#DCDFE4", "#4C4F69", "#6C6F7E", "#1E66F5"),
    presetLight("solarized-light", "Solarized Light",
        "#FDF6E3", "#EEE8D5", "#FFFDF4", "#E8E1CE", "#073642", "#586E75", "#268BD2"),
    presetLight("nord-light", "Nord Light",
        "#ECEFF4", "#E5E9F0", "#FFFFFF", "#D8DEE9", "#2E3440", "#4C566A", "#5E81AC"),
)

/** Built-ins first (Official pinned), user themes in save order. */
fun visibleThemes(userThemes: List<SavedTheme>): List<SavedTheme> =
    builtInThemes() + userThemes.filterNot { isBuiltInThemeId(it.id) }
