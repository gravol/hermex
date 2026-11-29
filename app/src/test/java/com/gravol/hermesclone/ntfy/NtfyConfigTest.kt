package com.gravol.hermesclone.ntfy

import com.gravol.hermesclone.model.NtfyConfig
import com.gravol.hermesclone.model.NtfyTopicEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** vc77: config validation — fail-closed rules, private-host cleartext scoping, topics. */
class NtfyConfigTest {

    @Test fun `empty server is rejected`() {
        assertNotNull(NtfyConfig.validateServerUrl(""))
        assertNotNull(NtfyConfig.validateServerUrl("   "))
    }

    @Test fun `non-http schemes are rejected`() {
        assertNotNull(NtfyConfig.validateServerUrl("ws://host:8080"))
        assertNotNull(NtfyConfig.validateServerUrl("ftp://host"))
        assertNotNull(NtfyConfig.validateServerUrl("host:8080"))
    }

    @Test fun `https accepted for any host`() {
        assertNull(NtfyConfig.validateServerUrl("https://ntfy.example.com"))
        assertNull(NtfyConfig.validateServerUrl("https://example.com:443"))
        assertNull(NtfyConfig.validateServerUrl("https://8.8.8.8"))
    }

    @Test fun `cleartext allowed only for provably private IPs`() {
        assertNull(NtfyConfig.validateServerUrl("http://127.0.0.1:8080"))
        assertNull(NtfyConfig.validateServerUrl("http://localhost:8080"))
        assertNull(NtfyConfig.validateServerUrl("http://10.0.0.5:8080"))
        assertNull(NtfyConfig.validateServerUrl("http://192.168.1.10:8080"))
        assertNull(NtfyConfig.validateServerUrl("http://172.16.0.1:8080"))
        assertNull(NtfyConfig.validateServerUrl("http://100.64.0.1:8080")) // tailnet CGNAT
        assertNotNull(NtfyConfig.validateServerUrl("http://172.32.0.1:8080")) // not RFC1918
        assertNotNull(NtfyConfig.validateServerUrl("http://100.128.0.1:8080")) // outside CGNAT
        assertNotNull(NtfyConfig.validateServerUrl("http://8.8.8.8")) // public
        assertNotNull(NtfyConfig.validateServerUrl("http://ntfy.example.com")) // needs DNS
    }

    @Test fun `credentials and query are rejected`() {
        assertNotNull(NtfyConfig.validateServerUrl("https://user:pass@host"))
        assertNotNull(NtfyConfig.validateServerUrl("https://host?next=x"))
        assertNotNull(NtfyConfig.validateServerUrl("https://host#frag"))
    }

    @Test fun `normalization lowercases scheme host only and strips trailing slash`() {
        assertEquals("https://ntfy.example.com:8080",
            NtfyConfig.normalizedServerUrl("HTTPS://Ntfy.Example.COM:8080/"))
    }

    @Test fun `normalization preserves case-sensitive path case and encoding`() {
        // URL PATHS are case-sensitive: lowercasing them breaks servers mounted under
        // a mixed-case base path (e.g. https://host/Ntfy).
        assertEquals("https://host/Ntfy/Path%20X",
            NtfyConfig.normalizedServerUrl("HTTPS://Host/Ntfy/Path%20X/"))
        assertEquals("wss://host/Ntfy/a/ws",
            NtfyConfig.wsUrl("https://Host/Ntfy", listOf(NtfyTopicEntry("a", null)), null))
    }

    @Test fun `path dot-segments and encoded traversal are rejected`() {
        assertNotNull(NtfyConfig.validateServerUrl("https://host/../etc"))
        assertNotNull(NtfyConfig.validateServerUrl("https://host/a/./b"))
        assertNotNull(NtfyConfig.validateServerUrl("https://host/%2e%2e/x"))
        assertNotNull(NtfyConfig.validateServerUrl("http://10.0.0.1:8080/a/%2e%2e/b"))
        assertNull(NtfyConfig.validateServerUrl("https://host/Ntfy"))
    }

    @Test fun `topics parse with optional explicit category`() {
        val (entries, errors) = NtfyConfig.parseTopics(
            "qa-topic, second_topic=agent , third=approvals")
        assertTrue(errors.isEmpty())
        assertEquals(listOf(
            NtfyTopicEntry("qa-topic", null),
            NtfyTopicEntry("second_topic", "agent"),
            NtfyTopicEntry("third", "approvals")), entries)
    }

    @Test fun `bad topic names and unknown categories are reported`() {
        val (entries, errors) = NtfyConfig.parseTopics("ok1, bad name, x=banana")
        assertEquals(listOf("ok1"), entries.map { it.name })
        assertEquals(2, errors.size)
    }

    @Test fun `topic names are case-sensitive foo and Foo are distinct`() {
        val (entries, errors) = NtfyConfig.parseTopics("foo,Foo")
        assertTrue(errors.isEmpty())
        assertEquals(listOf("foo", "Foo"), entries.map { it.name })
    }

    @Test fun `exact duplicate topics reported`() {
        val (_, errors) = NtfyConfig.parseTopics("dup,dup")
        assertEquals(1, errors.size)
    }

    @Test fun `isComplete fails closed on every incomplete combination`() {
        assertFalse(NtfyConfig.isComplete("", ""))
        assertFalse(NtfyConfig.isComplete("https://x", ""))
        assertFalse(NtfyConfig.isComplete("http://8.8.8.8", "t"))
        assertFalse(NtfyConfig.isComplete("https://x", "t, bad name"))
        assertTrue(NtfyConfig.isComplete("https://x", "t"))
        assertTrue(NtfyConfig.isComplete("http://100.64.0.1:8080", "t=agent"))
    }

    @Test fun `ws url joins all topics on one path with since param`() {
        val topics = listOf(NtfyTopicEntry("a", null), NtfyTopicEntry("b", "agent"))
        assertEquals("wss://ntfy.example.com/a,b/ws?since=1000",
            NtfyConfig.wsUrl("https://ntfy.example.com/", topics, 1000L))
        assertEquals("ws://100.64.0.1:8080/a,b/ws?since=5",
            NtfyConfig.wsUrl("http://100.64.0.1:8080", topics, 5L))
    }

    @Test fun `first connect pins since=now never replays retained history`() {
        val url = NtfyConfig.wsUrlFresh("https://h", listOf(NtfyTopicEntry("t", null)), 1234567890L)
        assertEquals("wss://h/t/ws?since=1234567890", url)
    }

    @Test fun `poll url is a non-publishing read of first topic`() {
        assertEquals("https://h/t/json?poll=1&since=1m",
            NtfyConfig.pollUrl("https://h", NtfyTopicEntry("t", null)))
    }

    @Test fun `serverId is sha256-based stable and server-distinct`() {
        val id = NtfyConfig.serverId("https://Ntfy.Example.COM/")
        assertEquals(NtfyConfig.serverId("https://ntfy.example.com"), id)
        assertEquals(16, id.length)
        assertTrue(id.matches(Regex("[0-9a-f]{16}")))
        // Formerly String.hashCode: "polysemous"/"browbeat"-style collisions were
        // possible; two DIFFERENT servers must never share cursor/dedupe state.
        assertNotEquals(id, NtfyConfig.serverId("https://ntfy.example.org"))
        assertNotEquals(NtfyConfig.serverId("http://10.0.0.1:8080"),
            NtfyConfig.serverId("http://10.0.0.2:8080"))
        // case-sensitive paths are different servers by design
        assertNotEquals(NtfyConfig.serverId("https://h/Ntfy"),
            NtfyConfig.serverId("https://h/ntfy"))
    }

    @Test fun `maskSecret masks token and password keys with synthetic fixture`() {
        // Conspicuously SYNTHETIC fixture — not a real credential anywhere.
        val fixture = "SYNTHETIC-FIXTURE-TOKEN-NOT-A-REAL-SECRET-1234"
        assertEquals("***", NtfyConfig.maskSecret("ntfy_token", fixture))
        assertEquals("***", NtfyConfig.maskSecret("gateway_PASSWORD", fixture))
        assertEquals("https://h", NtfyConfig.maskSecret("ntfy_server", "https://h"))
        assertEquals("t1,t2", NtfyConfig.maskSecret("ntfy_topics", "t1,t2"))
    }
}
