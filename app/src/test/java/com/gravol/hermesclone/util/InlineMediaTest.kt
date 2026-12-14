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

    @Test fun vc160_spacesInPath() {
        // the note-send bug: "download failed" on any filename with spaces
        assertEquals("/vault/my note.md", InlineMedia.pathOf("MEDIA:/vault/my note.md"))
        assertEquals("/a/my report.pdf", InlineMedia.pathOf("MEDIA:/a/my report.pdf"))
        assertEquals("/a/b c.png", InlineMedia.pathOf("`MEDIA:/a/b c.png`"))
        assertEquals("/a/b c.png", InlineMedia.pathOf("MEDIA:'/a/b c.png'"))
        // prose tail after a spaced path still splits at ", "
        assertEquals("/a/b c.png", InlineMedia.pathOf("MEDIA:/a/b c.png, ok"))
        assertEquals("/a/b.png", InlineMedia.pathOf("MEDIA:/a/b.png, here you go."))
    }

    @Test fun vc159_imageExtensionSplit() {
        // inline-rendered
        assertEquals(true, InlineMedia.isImageExt("/a/b.png"))
        assertEquals(true, InlineMedia.isImageExt("/a/b.JPG"))
        assertEquals(true, InlineMedia.isImageExt("~/photo.jpeg"))
        assertEquals(true, InlineMedia.isImageExt("MEDIA:x.webp"))
        // tap-to-download file card
        assertEquals(false, InlineMedia.isImageExt("/a/b.pdf"))
        assertEquals(false, InlineMedia.isImageExt("/a/b.md"))
        assertEquals(false, InlineMedia.isImageExt("/a/b"))          // no ext -> file
        assertEquals(false, InlineMedia.isImageExt("/a/b."))         // trailing dot edge
        assertEquals(false, InlineMedia.isImageExt("/dir.png/file")) // dot in dir name -> ext is "png/file" -> file card (correct)
    }
}