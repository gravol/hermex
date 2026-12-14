package com.gravol.hermesclone.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InlineMediaTest {
    @Test fun plainPath() = assertEquals("/home/jeff/x.png", InlineMedia.pathOf("MEDIA:/home/jeff/x.png"))

    @Test fun tildeAndRelative() {
        assertEquals("~/shot.jpg", InlineMedia.pathOf("MEDIA:~/shot.jpg"))
        assertEquals("./local.png", InlineMedia.pathOf("MEDIA:./local.png"))
    }

    @Test fun quotingAndWrapping() {
        assertEquals("/a/b.png", InlineMedia.pathOf("`MEDIA:/a/b.png`"))
        assertEquals("/a/b.png", InlineMedia.pathOf("MEDIA: /a/b.png"))
        assertEquals("/a/b.png", InlineMedia.pathOf("MEDIA:'/a/b.png'"))
    }

    @Test fun trailingPunctuationStripped() {
        assertEquals("/a/b.png", InlineMedia.pathOf("MEDIA:/a/b.png."))
        assertEquals("/a/b.png", InlineMedia.pathOf("MEDIA:/a/b.png, ok."))
    }

    @Test fun proseIsNotAPath() {
        // "MEDIA:some idea" -> no leading / ~ . => not a path
        assertNull(InlineMedia.pathOf("MEDIA:some idea here"))
    }

    @Test fun notAMediaLine() {
        assertNull(InlineMedia.pathOf("media:/lower.png"))
        assertNull(InlineMedia.pathOf("- point with MEDIA:/x.png mid-sentence"))
        assertNull(InlineMedia.pathOf("MEDIA:"))
    }
}