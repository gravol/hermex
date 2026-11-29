package com.gravol.hermesclone.model

import org.junit.Assert.*
import org.junit.Test

/** vc82: catalog integrity — stable IDs, real families, no silent renumbering. */
class FontCatalogTest {

    @Test fun idsAreUniqueAndLegacy0To3KeepTheirMeaning() {
        assertEquals(fontCatalog.size, fontCatalog.map { it.id }.distinct().size)
        assertEquals(0, fontCatalog[0].id); assertEquals("Rounded", fontCatalog[0].label)
        assertEquals(1, fontCatalog.first { it.id == 1 }.id)
        assertEquals("System", fontCatalog.first { it.id == 1 }.label)
        assertEquals("Serif", fontCatalog.first { it.id == 2 }.label)
        assertEquals("Mono", fontCatalog.first { it.id == 3 }.label)
    }

    @Test fun atLeastSixteenRealNamedFamiliesAcrossAllCategories() {
        // IDs >= 4 are real downloaded families; 0-3 are Android aliases/system default.
        assertTrue("bundled families: ${bundledFontIds.size}", bundledFontIds.size >= 16)
        for (c in FontCategory.entries) {
            assertTrue("category $c needs >= 2 families",
                fontCatalog.count { it.category == c } >= 2)
        }
        // The Omarchy default and the pre-existing bundled family are present.
        assertTrue(fontCatalog.any { it.label == "JetBrainsMono Nerd Font" && it.category == FontCategory.Mono })
        assertEquals("Rounded", fontSpec(0).label)
    }

    @Test fun omarchyDefaultIsNamedFromActualFontMetadataNotGenericMono() {
        // Verified from the TTF name table on the build machine (work/fonts-themes-vc82/FONT-METADATA.md):
        // typographic family "JetBrainsMono Nerd Font", version 3.5.1 — not "Monospace".
        val jb = fontCatalog.first { it.id == 19 }
        assertEquals("JetBrainsMono Nerd Font", jb.label)
        assertNotEquals("Mono", jb.label)
    }

    @Test fun unknownOrLegacyTypefaceFallsBackToRounded() {
        assertEquals(0, normalizeTypeface(-1))
        assertEquals(0, normalizeTypeface(9999))
        assertEquals(19, normalizeTypeface(19))
        assertEquals(fontCatalog[0], fontSpec(-5))
    }
}
