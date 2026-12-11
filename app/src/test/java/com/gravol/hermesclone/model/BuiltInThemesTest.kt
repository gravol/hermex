package com.gravol.hermesclone.model

import org.junit.Assert.*
import org.junit.Test

/** vc82: curated built-in presets — reserved IDs, contrast, migration, no persistence. */
class BuiltInThemesTest {

    @Test fun presetsCoverDarkAndLightAndIdsAreReservedAndUnique() {
        val builtIns = builtInThemes()
        assertTrue("official pinned first", builtIns.first().id == OFFICIAL_THEME_ID)
        assertEquals(builtIns.size, builtIns.map { it.id }.distinct().size)
        val dark = builtIns.count { it.snapshot.appearance == 2 }
        val light = builtIns.count { it.snapshot.appearance == 1 }
        assertTrue("need >= 5 dark presets", dark >= 5)
        assertTrue("need >= 3 light presets", light >= 3)
        assertTrue(builtIns.all { it.builtIn })
        assertTrue(builtIns.drop(1).all { it.id.startsWith(BUILT_IN_THEME_PREFIX) })
        // names must be human labels, not ids
        assertTrue(builtIns.all { !it.name.startsWith(BUILT_IN_THEME_PREFIX) })
    }

    @Test fun everyPresetResolvesToItsActualPaletteValues() {
        val nord = builtInThemes().first { it.name == "Nord" }
        val p = resolvePalette(dark = true, nord.snapshot.accent, nord.snapshot.darkBg, nord.snapshot.darkColors)
        assertEquals(0xFF2E3440L, p.background)
        assertEquals(0xFFECEFF4L, p.text)
        assertEquals(0xFF88C0D0L, p.accent)
        assertEquals(0xFF88C0D0L, p.action) // accent override feeds both roles
        val latte = builtInThemes().first { it.name == "Catppuccin Latte" }
        val lp = resolvePalette(dark = false, latte.snapshot.accent, latte.snapshot.lightBg, latte.snapshot.lightColors)
        assertEquals(0xFFEFF1F5L, lp.background)
        assertEquals(0xFF4C4F69L, lp.text)
    }

    @Test fun everyPresetPassesReadabilityContrast() {
        for (t in builtInThemes()) {
            val s = t.snapshot
            val dark = s.appearance == 2
            val p = resolvePalette(dark, s.accent, if (dark) s.darkBg else s.lightBg,
                if (dark) s.darkColors else s.lightColors)
            val tb = themeContrast(p.text, p.background)
            val tu = themeContrast(p.text, p.bubble)
            val mb = themeContrast(p.muted, p.background)
            val ab = themeContrast(p.action, p.background)
            assertTrue("${t.name} text/bg=%.1f".format(tb), tb >= 4.5)
            assertTrue("${t.name} text/bubble=%.1f".format(tu), tu >= 4.5)
            assertTrue("${t.name} muted/bg=%.1f".format(mb), mb >= 3.0)
            assertTrue("${t.name} accent/bg=%.1f".format(ab), ab >= 3.0)
        }
    }

    @Test fun builtInIdsAreNeverStoredOrDecoded() {
        val forged = builtInThemes().map { SavedTheme(it.id, "Spoof ${it.name}", it.snapshot) } +
            SavedTheme("u", "User", ThemeSnapshot(2, 0, 0, 0, 0.5f, 0, "", ""))
        val stored = decodeSavedThemes(encodeSavedThemes(forged))
        assertEquals(listOf("u"), stored.map { it.id })
        val raw = """{"v":1,"themes":[{"id":"builtin-nord","name":"My Nord","appearance":2,
            "accent":0,"light_bg":0,"dark_bg":0,"text_size":0.5,"typeface":0,
            "dark_colors":"","light_colors":""}]}"""
        assertEquals(emptyList<SavedTheme>(), decodeSavedThemes(raw))
    }

    @Test fun builtinNamesCannotBeTakenAndPresetsSurviveUserSaveCollision() {
        val visible = visibleThemes(listOf(SavedTheme("u", "Dracula-ish",
            ThemeSnapshot(2, 0, 0, 0, 0.5f, 0, "", ""))))
        assertNotNull(validateThemeName("dracula", visible))
        assertNotNull(validateThemeName("Official baseline", visible))
        assertNull(validateThemeName("Dracula-ish II", visible))
    }

    @Test fun legacyV1StoreWithOldTypefaceIdsDecodesAndRoundTrips() {
        // Seed exactly what vc76-vchc81 wrote: version 1, typeface ids 0-3 only.
        val legacy = """{"v":1,"themes":[{"id":"8f2c","name":"My Dark","appearance":2,"accent":1,
            "light_bg":0,"dark_bg":1,"text_size":0.7,"typeface":2,
            "dark_colors":"{\"accent\":\"#4BDDC7\"}","light_colors":""}]}"""
        val decoded = decodeSavedThemes(legacy)
        assertEquals(1, decoded.size)
        val t = decoded[0]
        assertEquals(2, t.snapshot.typeface) // Serif keeps its meaning in vc82
        assertFalse(t.builtIn)
        // re-encode after the upgrade must preserve the user theme untouched
        val again = decodeSavedThemes(encodeSavedThemes(visibleThemes(decoded)))
        assertEquals(1, again.size)
        assertEquals(t, again[0])
        // applying it still resolves the legacy serif typeface
        assertEquals(2, again[0].snapshot.prefValues()["cp_typeface"])
    }

    @Test fun userThemesNeverDuplicateBuiltinEntriesInStore() {
        val users = listOf(SavedTheme("a", "Mine", ThemeSnapshot(2, 0, 0, 0, 0.5f, 4, "", "")))
        val encoded = encodeSavedThemes(visibleThemes(users))
        assertFalse(encoded.contains("builtin-"))
        assertFalse(encoded.contains(OFFICIAL_THEME_ID))
        assertEquals(users, decodeSavedThemes(encoded))
    }

    @Test fun neonCrtPresetOverridesFullPaletteAndEnablesCrt() {
        val crt = builtInThemes().first { it.id == "builtin-neon-crt" }
        assertTrue(crt.snapshot.crt)
        val p = resolvePalette(dark = true, crt.snapshot.accent, crt.snapshot.darkBg, crt.snapshot.darkColors)
        assertEquals(0xFF020A04L, p.background)
        assertEquals(0xFF39FF14L, p.accent)
        assertEquals(0xFF39FF14L, p.action) // accent override feeds both roles
        assertEquals(0xFF39FF14L, p.border) // vc142: border role honors its override (preset puts accent through every structural role); this assertion was stale
        assertEquals(0xFF12351BL, p.highlight)
        assertEquals(0xFF1E4D28L, p.tree)
        assertEquals(0xFF0F3D1EL, p.turn)
        assertEquals(0xFF123A20L, p.stop)
        assertEquals(0xFF0F3D1EL, p.tableHeader)
        assertEquals(0xFF081A0CL, p.tableBody)
        // vc142: the only CRT opt-ins are the two phosphor presets
        val crtIds = setOf(crt.id, "builtin-yellow-crt")
        assertFalse(builtInThemes().filterNot { it.id in crtIds }.any { it.snapshot.crt })
    }

    @Test fun yellowCrtPresetOverridesFullPaletteAndEnablesCrt() {
        val crt = builtInThemes().first { it.id == "builtin-yellow-crt" }
        assertTrue(crt.snapshot.crt)
        val p = resolvePalette(dark = true, crt.snapshot.accent, crt.snapshot.darkBg, crt.snapshot.darkColors)
        assertEquals(0xFF0A0602L, p.background)
        assertEquals(0xFFFFD200L, p.accent)
        assertEquals(0xFFFFD200L, p.action) // accent override feeds both roles
        assertEquals(0xFFFFE8C2L, p.text)
        assertEquals(0xFFBF9A5FL, p.muted)
        assertEquals(0xFF35230BL, p.highlight)
        assertEquals(0xFF4D3A1EL, p.tree)
        assertEquals(0xFF3D280FL, p.turn)
        assertEquals(0xFF3A2A12L, p.stop)
        assertEquals(0xFF3D280FL, p.tableHeader)
        assertEquals(0xFF1A1008L, p.tableBody)
    }
}
