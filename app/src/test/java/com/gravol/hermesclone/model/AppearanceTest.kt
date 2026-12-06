package com.gravol.hermesclone.model

import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun acceptsOpaqueHexOnly() {
        assertEquals(0xFF447CFFL, parseThemeColor("#447cff"))
        assertEquals(0xFFAABBCCL, parseThemeColor("  AABBCC  "))
        listOf(null, "", "#123", "#GGGGGG", "#11223344", "1234567", "rgb(1,2,3)").forEach {
            assertNull("Must reject $it", parseThemeColor(it))
        }
    }
    @Test fun normalizesCaseAndLeadingZeroes() {
        assertEquals("#000022", themeHex(0xFF000022L))
        assertEquals("#AABBCC", themeHex(parseThemeColor("aabbcc")!!))
    }
    @Test fun officialDarkTokensArePreserved() {
        val p = resolvePalette(true)
        assertEquals(0xFF0A0A0AL, p.background)
        assertEquals(0xFF141414L, p.surface)
        assertEquals(0xFF262626L, p.card)
        assertEquals(0xFF2D4A35L, p.bubble)
        assertEquals(0xFF3A7D44L, p.action)
        assertEquals(0xFF8B5CF6L, p.accent)
    }
    @Test fun lightModeHasItsOwnReadablePalette() {
        val p = resolvePalette(false)
        assertEquals(0xFFFFFFFFL, p.background)
        assertTrue(themeContrast(p.text, p.background) >= 4.5)
        assertTrue(themeContrast(p.text, p.bubble) >= 4.5)
    }
    @Test fun systemModeActuallyFollowsSystem() {
        assertTrue(isDarkAppearance(0, true)); assertFalse(isDarkAppearance(0, false))
        assertFalse(isDarkAppearance(1, true)); assertTrue(isDarkAppearance(2, false))
    }
    @Test fun backgroundsAndAccentAreApplied() {
        assertEquals(0xFF000000L, resolvePalette(true, backgroundIndex = 1).background)
        assertEquals(0xFF1E1E24L, resolvePalette(true, backgroundIndex = 2).background)
        assertEquals(0xFFF4EFE6L, resolvePalette(false, backgroundIndex = 1).background)
        assertEquals(appearanceAccents[3], resolvePalette(true, 3).action)
    }
    @Test fun malformedStorageFallsBackToDefaults() {
        for (raw in listOf("", "broken", "[]", "null", "{\"text\":false}")) {
            assertEquals(resolvePalette(true), resolvePalette(true, overrides = raw))
        }
        assertEquals(resolvePalette(true), resolvePalette(true, accentIndex = 999, backgroundIndex = 999))
    }
    @Test fun customRolesRoundTripWithoutUnknownKeys() {
        val raw = encodeThemeOverrides(mapOf("background" to "123456", "accent" to "#eeff00", "password" to "abcdef"))
        assertEquals(mapOf("background" to "#123456", "accent" to "#EEFF00"), themeOverrides(raw))
        val p = resolvePalette(true, overrides = raw)
        assertEquals(0xFF123456L, p.background)
        assertEquals(0xFFEEFF00L, p.action); assertEquals(p.action, p.accent)
        assertEquals(resolvePalette(true).card, p.card)
    }
    @Test fun everyExposedRoleResolvesAndOverrides() {
        val p = resolvePalette(true)
        for (key in appearanceRoles.keys) {
            val custom = p.overridden(mapOf(key to "#123456"))
            assertEquals(0xFF123456L, custom.role(key))
        }
    }
    @Test fun customPalettesDoNotLeakBetweenModes() {
        val dark = resolvePalette(true, overrides = "{\"background\":\"#123456\"}")
        val light = resolvePalette(false)
        assertNotEquals(dark.background, light.background)
        assertEquals(0xFFFFFFFFL, light.background)
    }
    @Test fun textScaleDefaultBoundsAndCorruption() {
        assertEquals(1f, appearanceScale(0.5f), 0.001f)
        assertEquals(0.70f, appearanceScale(-2f), 0.001f)
        assertEquals(1.30f, appearanceScale(4f), 0.001f)
        assertEquals(1f, appearanceScale(Float.NaN), 0.001f)
    }
    @Test fun contrastAndForegroundSelection() {
        assertEquals(1.0, themeContrast(0xFF123456L, 0xFF123456L), 0.001)
        assertEquals(21.0, themeContrast(0xFF000000L, 0xFFFFFFFFL), 0.001)
        for (color in appearanceAccents) assertTrue(themeContrast(textOn(color), color) >= 4.5)
    }
}
