package com.gravol.hermesclone.model

import org.junit.Assert.*
import org.junit.Test

class SavedThemesTest {
    private fun snap(a: Int = 0, ac: Int = 1, lb: Int = 1, db: Int = 2, ts: Float = 0.8f,
        tf: Int = 3, dc: String = "{\"background\":\"#123456\"}", lc: String = "") =
        ThemeSnapshot(a, ac, lb, db, ts, tf, dc, lc)

    @Test fun snapshotRoundTripsEveryDimension() {
        val t = SavedTheme("id-1", "Midnight Teal", snap())
        val decoded = decodeSavedThemes(encodeSavedThemes(listOf(t)))
        assertEquals(1, decoded.size)
        assertEquals(t.id, decoded[0].id)
        assertEquals(t.name, decoded[0].name)
        assertEquals(t.snapshot, decoded[0].snapshot)
    }

    @Test fun multipleThemesKeepOrderAndStableIds() {
        val themes = listOf(SavedTheme("b", "B", snap()), SavedTheme("a", "A", snap(ts = 0.2f)))
        val decoded = decodeSavedThemes(encodeSavedThemes(themes))
        assertEquals(listOf("b", "a"), decoded.map { it.id })
        assertEquals(listOf("B", "A"), decoded.map { it.name })
        assertEquals(0.2f, decoded[1].snapshot.textSize, 0.001f)
    }

    @Test fun builtInIsNeverStoredAndAlwaysVisibleFirst() {
        val raw = encodeSavedThemes(listOf(officialBaselineTheme(), SavedTheme("x", "X", snap())))
        assertEquals(1, decodeSavedThemes(raw).size)
        assertEquals("x", decodeSavedThemes(raw)[0].id)
        val visible = visibleThemes(decodeSavedThemes(raw))
        assertEquals(OFFICIAL_THEME_ID, visible[0].id)
        assertTrue(visible[0].builtIn)
        // vc82: all curated presets are built-in, pinned before user themes, and "x" survives last
        assertTrue(visible.dropLast(1).all { it.builtIn })
        assertEquals("x", visible.last().id)
        assertFalse(visible.last().builtIn)
    }

    @Test fun officialBaselineResolvesToMeasuredOfficialPalette() {
        val s = officialBaselineTheme().snapshot
        val p = resolvePalette(isDarkAppearance(s.appearance, false), s.accent, s.darkBg, s.darkColors)
        assertEquals(0xFF000022L, p.background)
        assertEquals(0xFF0C1A3CL, p.surface)
        assertEquals(0xFF8B5CF6L, p.accent)
        assertEquals(0xFF447CFFL, p.action)
        assertEquals(1f, appearanceScale(s.textSize), 0.001f)
    }

    @Test fun invalidStorageYieldsEmptyListNeverThrows() {
        for (raw in listOf(null, "", "   ", "not json", "[]", "null", "{}", "{\"v\":1}",
            "{\"v\":99,\"themes\":[]}", "{\"v\":\"one\",\"themes\":[]}", "{\"themes\":[{}]}")) {
            assertEquals("must fail closed for: $raw", emptyList<SavedTheme>(), decodeSavedThemes(raw))
        }
    }

    @Test fun brokenEntryDroppedGoodEntriesSurvive() {
        val mixed = """{"v":1,"themes":[
            {"id":"good","name":"Good","appearance":2,"accent":0,"light_bg":0,"dark_bg":0,
             "text_size":0.5,"typeface":0,"dark_colors":"","light_colors":""},
            {"name":"NoId"}, {"id":"x","name":"  "}, {"id":"official-baseline","name":"Spoof"}]}"""
        val decoded = decodeSavedThemes(mixed)
        assertEquals(listOf("good"), decoded.map { it.id })
    }

    @Test fun corruptTextSizeAndColorsSanitizeNotDrop() {
        val raw = """{"v":1,"themes":[{"id":"s","name":"S","text_size":"big","dark_colors":"garbage["}]}"""
        val decoded = decodeSavedThemes(raw)
        assertEquals(1, decoded.size)
        assertEquals(0.5f, decoded[0].snapshot.textSize, 0.001f)
        assertEquals("", decoded[0].snapshot.darkColors)
    }

    @Test fun storedColorsAreRevalidatedOnDecode() {
        val t = SavedTheme("v", "V", snap(dc = encodeThemeOverrides(mapOf("background" to "#123456", "evil" to "#abcdef"))))
        val decoded = decodeSavedThemes(encodeSavedThemes(listOf(t)))
        assertEquals(mapOf("background" to "#123456"), themeOverrides(decoded[0].snapshot.darkColors))
    }

    @Test fun emptyAndWhitespaceNamesRejected() {
        for (name in listOf("", "   ", "\t\n")) assertNull(normalizeThemeName(name))
        assertEquals("Teal", normalizeThemeName("  Teal  "))
        assertEquals(40, normalizeThemeName("x".repeat(99))!!.length)
    }

    @Test fun duplicateNamesRejectedCaseInsensitivelyIncludingBuiltIn() {
        val themes = listOf(SavedTheme("u", "Midnight", snap()))
        val visible = visibleThemes(themes)
        assertNotNull(validateThemeName("midnight", visible))
        assertNotNull(validateThemeName("Official Baseline", visible))
        assertNull(validateThemeName("Dusk", visible))
        // rename excludes the theme's own id so keeping its own name is legal
        assertNull(validateThemeName("Midnight", visible, excludeId = "u"))
        assertNotNull(validateThemeName("Official baseline", visible, excludeId = "u"))
    }

    @Test fun applyWritesExactlyTheNineAppearanceKeys() {
        val keys = snap().prefValues().keys
        assertEquals(setOf("cp_appearance", "cp_accent", "cp_light_bg", "cp_dark_bg",
            "cp_text_size", "cp_typeface", "cp_dark_colors", "cp_light_colors",
            "cp_crt_overlay"), keys)
        // no chat/gateway/notification key can ever be touched by an apply
        assertTrue(keys.none { it.startsWith("hm_") || it.contains("gw") || it.contains("notif") })
    }

    @Test fun snapshotSanitizesTextSizeAndReencodesColors() {
        val s = themeSnapshot(0, 0, 0, 0, Float.NaN, 0, "junk", "{\"text\":\"#AABBCC\"}")
        assertEquals(0.5f, s.textSize, 0.001f)
        assertEquals("", s.darkColors)
        assertEquals(mapOf("text" to "#AABBCC"), themeOverrides(s.lightColors))
        assertEquals(1f, themeSnapshot(0, 0, 0, 0, 9f, 0, "", "").textSize, 0.001f)
        assertEquals(0f, themeSnapshot(0, 0, 0, 0, -3f, 0, "", "").textSize, 0.001f)
    }

    @Test fun decodeRoundTripsThroughEncodeTwice() {
        val once = decodeSavedThemes(encodeSavedThemes(listOf(SavedTheme("r", "R", snap()))))
        val twice = decodeSavedThemes(encodeSavedThemes(once))
        assertEquals(once, twice)
    }

    @Test fun crtFlagRoundTripsAndLegacySnapshotsDefaultFalse() {
        val t = SavedTheme("crt", "C", ThemeSnapshot(2, 0, 0, 0, 0.5f, 0, "", "", crt = true))
        val decoded = decodeSavedThemes(encodeSavedThemes(listOf(t)))
        assertTrue(decoded[0].snapshot.crt)
        val legacy = """{"v":1,"themes":[{"id":"l","name":"L","appearance":2,"accent":0,
            "light_bg":0,"dark_bg":0,"text_size":0.5,"typeface":0,
            "dark_colors":"","light_colors":""}]}"""
        assertFalse(decodeSavedThemes(legacy)[0].snapshot.crt)
        // applying a crt snapshot writes the overlay pref as 1
        assertEquals(1, t.snapshot.prefValues()["cp_crt_overlay"])
    }
}
