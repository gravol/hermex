package com.gravol.hermesclone.util

import com.gravol.hermesclone.state.ChatPrefs
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** vc80: pure policy rules behind Settings>Chat "Link previews" + link opening. */
class LinkPreviewRulesTest {

    @Test fun markdownAndBareLinksExtractedInOrderDeduped() {
        val text = "See [Example](https://example.com/a) and https://nousresearch.com/docs, " +
            "plus [again](https://example.com/a) done."
        assertEquals(
            listOf("https://example.com/a", "https://nousresearch.com/docs"),
            LinkPreviewRules.extractLinks(text),
        )
    }

    @Test fun fencedAndInlineCodeExcluded() {
        val text = "```https://evil.example/fence```\nUse `https://evil.example/inline` here; " +
            "real: https://ok.example/page"
        assertEquals(listOf("https://ok.example/page"), LinkPreviewRules.extractLinks(text))
    }

    @Test fun trailingPunctuationTrimmedAndNonHttpIgnored() {
        assertEquals(
            listOf("https://ex.example/path"),
            LinkPreviewRules.extractLinks("visit https://ex.example/path. file:///etc/passwd"),
        )
    }

    @Test fun normalizeRejectsNonHttpAndCredentials() {
        assertNull(LinkPreviewRules.normalize("file:///etc/passwd"))
        assertNull(LinkPreviewRules.normalize("intent://scan/#Intent;scheme=x;end"))
        assertNull(LinkPreviewRules.normalize("https://user:pass@ex.example/"))
        assertNull(LinkPreviewRules.normalize("https:///nohost"))
        assertEquals("https://ex.example/x", LinkPreviewRules.normalize("https://ex.example/x"))
    }

    @Test fun normalizeClickableKeepsPrivateAndTailscaleIpsClickable() {
        // vc93: clicks are the user's authorized action — Tailscale/LAN links must be
        // clickable even though preview FETCHES of them are blocked (SSRF gate).
        val clickables = listOf(
            "http://100.80.204.66:8899/bin4_iso.png",   // CGNAT (Tailscale)
            "http://192.168.1.70:8095/",                // LAN
            "http://10.0.0.1/x",                        // RFC1918
        )
        clickables.forEach { u ->
            assertEquals(u, LinkPreviewRules.normalizeClickable(u))
            assertNull("fetch path must still block $u", LinkPreviewRules.normalize(u))
        }
        // structural rules still apply on the click path
        assertNull(LinkPreviewRules.normalizeClickable("file:///etc/passwd"))
        assertNull(LinkPreviewRules.normalizeClickable("https://user:pass@ex.example/"))
        assertNull(LinkPreviewRules.normalizeClickable("https:///nohost"))
    }

    @Test fun bareUrlAtOnlyMatchesAtPosition() {
        val line = "go https://a.example now"
        val hit = LinkPreviewRules.bareUrlAt(line, 3)!!
        assertEquals("https://a.example" to 20, hit)
        assertNull(LinkPreviewRules.bareUrlAt(line, 0))
        assertNull(LinkPreviewRules.bareUrlAt("hello", 0))
    }

    @Test fun ssrfPolicyBlocksPrivateAndSpecialRanges() {
        val blocked = listOf(
            "127.0.0.1", "127.8.8.8", "10.0.0.1", "172.16.5.4", "192.168.1.1",
            "169.254.1.1", "0.0.0.0", "100.64.0.1", "100.127.255.255", "198.18.0.1",
            "::1", "fe80::1", "fc00::1", "fd12:3456::78", "ff02::1",
        )
        blocked.forEach { ip ->
            assertFalse("$ip must be blocked", LinkPreviewRules.isPubliclyRoutable(InetAddress.getByName(ip)))
        }
        val allowed = listOf("8.8.8.8", "1.1.1.1", "93.184.215.14", "2606:2800:220:1::a")
        allowed.forEach { ip ->
            assertTrue("$ip must be allowed", LinkPreviewRules.isPubliclyRoutable(InetAddress.getByName(ip)))
        }
    }

    @Test fun validatedAddressesRefusesPrivateHosts() {
        // literals resolve without DNS; any private result must throw, never return addrs
        runCatching { LinkPreviewRules.validatedAddresses("127.0.0.1") }.onSuccess {
            throw AssertionError("loopback must be refused")
        }
        runCatching { LinkPreviewRules.validatedAddresses("100.99.88.77") }.onSuccess {
            throw AssertionError("Tailscale CGNAT range must be refused")
        }
        assertTrue(LinkPreviewRules.validatedAddresses("8.8.8.8").isNotEmpty())
    }

    @Test fun metaParsePrefersOgAndUnescapes() {
        val html = """<html><head><title>Plain &amp; Title</title>
            |<meta property="og:title" content="OG Title"/>
            |<meta name="description" content="Desc &#39;quoted&#39;">
            |<meta content="Example Site" property="og:site_name">
            |</head><body></body></html>
        """.trimMargin()
        val m = LinkPreviewRules.parseMeta(html)
        assertEquals("OG Title", m.title)
        assertEquals("Desc 'quoted'", m.description)
        assertEquals("Example Site", m.siteName)
    }

    @Test fun metaParseFallsBackToTitleAndHandlesEmpty() {
        val m = LinkPreviewRules.parseMeta("<html><title>Only Title</title></html>")
        assertEquals("Only Title", m.title)
        assertNull(m.description)
        val none = LinkPreviewRules.parseMeta("<html><body>hi</body></html>")
        assertNull(none.title); assertNull(none.description); assertNull(none.siteName)
    }

    @Test fun metaParseIgnoresScriptContent() {
        val m = LinkPreviewRules.parseMeta(
            "<html><head><title>Real</title></head>" +
                "<script>document.write('fake title')</script></html>",
        )
        assertEquals("Real", m.title)
        assertTrue(m.description == null)
    }

    @Test fun chatPrefsOverrideMerge() {
        val base = ChatPrefs()
        val merged = base.withOverrides(mapOf("link_previews" to false, "show_thinking" to false))
        assertFalse(merged.linkPreviews)
        assertFalse(merged.showThinking)
        // untouched keys keep the global default
        assertTrue(merged.showToolCalls)
        assertTrue(merged.deviceActions)
        assertTrue(merged.foldFinishedTurns)
        assertTrue(merged.memoryUpdates)
        // unknown keys ignored; empty map = identity
        assertEquals(base, base.withOverrides(mapOf("bogus" to true)))
        assertEquals(base, base.withOverrides(emptyMap()))
    }

    @Test fun normalizeRejectsLiteralPrivateIps() {
        // literal IPs bypass OkHttp's Dns hook — normalize must gate them (vc80 on-device catch)
        assertNull(LinkPreviewRules.normalize("http://100.99.88.77/"))   // CGNAT/Tailscale
        assertNull(LinkPreviewRules.normalize("http://10.0.0.1/x"))       // site-local
        assertNull(LinkPreviewRules.normalize("http://127.0.0.1:8080/"))  // loopback
        assertNull(LinkPreviewRules.normalize("http://[::1]/"))           // IPv6 loopback
        assertNull(LinkPreviewRules.normalize("http://192.168.1.1/admin"))
        // public literals and names still pass
        assertNotNull(LinkPreviewRules.normalize("http://8.8.8.8/"))
        assertNotNull(LinkPreviewRules.normalize("https://example.com/"))
    }
}
