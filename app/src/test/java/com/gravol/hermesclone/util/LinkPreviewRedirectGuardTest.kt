package com.gravol.hermesclone.util

import java.io.IOException
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vc81 regressions for the two review findings:
 * 1) public→private LITERAL-IP redirects bypassed the Dns guard (OkHttp skips Dns for
 *    numeric hosts). These tests drive the REAL client interceptor seam (redirectGuard)
 *    with a fake chain — no live requests to any private address.
 * 2) fetch() must validate the initial URL itself, not trust the caller.
 */
class LinkPreviewRedirectGuardTest {

    /** Minimal fake chain: records every proceed() request, returns canned responses. */
    private class FakeChain(first: Request, vararg redirects: Response) : Interceptor.Chain {
        val requests = mutableListOf<Request>() // proceed() records every request actually sent
        private val initial = first
        private val responses = redirects.toMutableList()
        override fun request(): Request = initial
        override fun proceed(request: Request): Response {
            requests += request
            return responses.removeAt(0)
        }
        override fun connection(): Connection? = null
        override fun call(): Call = throw UnsupportedOperationException("not reached")
        override fun connectTimeoutMillis(): Int = 5000
        override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 5000
        override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 5000
        override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit): Interceptor.Chain = this
    }

    private fun redirect(from: String, location: String) =
        Response.Builder()
            .request(Request.Builder().url(from).build())
            .protocol(Protocol.HTTP_1_1)
            .code(302)
            .message("Found")
            .header("Location", location)
            .body("".toResponseBody(null))
            .build()

    private fun ok(url: String) =
        Response.Builder()
            .request(Request.Builder().url(url).build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("content-type", "text/html")
            .body("<html><title>x</title></html>".toResponseBody(null))
            .build()

    @Test fun publicRedirectToPrivateCgnatLiteralIsRefusedBeforeProceed() {
        val chain = FakeChain(
            Request.Builder().url("https://public.example/").build(),
            redirect("https://public.example/", "http://100.99.88.77/secret"),
        )
        val e = assertThrows(IOException::class.java) {
            LinkPreviewFetcher.redirectGuard.intercept(chain)
        }
        assertTrue("expected blocked message, got: ${e.message}",
            e.message?.contains("blocked") == true)
        // the private destination must NEVER have been handed to proceed()
        assertEquals(1, chain.requests.size)
        assertEquals("https://public.example/", chain.requests[0].url.toString())
    }

    @Test fun publicRedirectToSiteLocalAndLoopbackLiteralsRefused() {
        listOf("http://10.0.0.1/x", "http://127.0.0.1/x", "http://192.168.1.1/x", "http://169.254.1.1/x")
            .forEach { loc ->
                val chain = FakeChain(
                    Request.Builder().url("https://public.example/").build(),
                    redirect("https://public.example/", loc),
                )
                assertThrows(loc, IOException::class.java) {
                    LinkPreviewFetcher.redirectGuard.intercept(chain)
                }
                assertEquals("$loc must not proceed", 1, chain.requests.size)
            }
    }

    @Test fun publicRedirectToPrivateIpv6LiteralRefused() {
        val chain = FakeChain(
            Request.Builder().url("https://public.example/").build(),
            redirect("https://public.example/", "http://[fd12:3456::78]/x"),
        )
        assertThrows(IOException::class.java) {
            LinkPreviewFetcher.redirectGuard.intercept(chain)
        }
        assertEquals(1, chain.requests.size)
    }

    @Test fun allowedPublicLiteralRedirectStillProceeds() {
        // 8.8.8.8 = public; guard must NOT over-block allowed public literal IPs
        val chain = FakeChain(
            Request.Builder().url("https://public.example/").build(),
            redirect("https://public.example/", "http://8.8.8.8/page"),
            ok("http://8.8.8.8/page"),
        )
        val resp = LinkPreviewFetcher.redirectGuard.intercept(chain)
        assertEquals(200, resp.code)
        assertEquals(2, chain.requests.size)
        assertEquals("http://8.8.8.8/page", chain.requests[1].url.toString())
    }

    @Test fun redirectWithCredentialsOrBadSchemeRefused() {
        listOf("http://user:pass@public.example/", "file:///etc/passwd", "javascript:alert(1)")
            .forEach { loc ->
                val chain = FakeChain(
                    Request.Builder().url("https://public.example/").build(),
                    redirect("https://public.example/", loc),
                )
                assertThrows(loc, IOException::class.java) {
                    LinkPreviewFetcher.redirectGuard.intercept(chain)
                }
                assertEquals("$loc must not proceed", 1, chain.requests.size)
            }
    }

    @Test fun relativePrivateRedirectRefused() {
        // Location can be relative — resolution happens client-side, then policy applies
        val chain = FakeChain(
            Request.Builder().url("http://1.1.1.1/start").build(), // public literal origin
            redirect("http://1.1.1.1/start", "//100.64.0.1/admin"), // protocol-relative → private CGNAT
        )
        assertThrows(IOException::class.java) {
            LinkPreviewFetcher.redirectGuard.intercept(chain)
        }
        assertEquals(1, chain.requests.size)
    }

    @Test fun fetchValidatesInitialLiteralPrivateIpItself() {
        // no caller pre-check, no network: normalize refuses before any call is issued
        val o = runBlocking { LinkPreviewFetcher.fetch("http://100.99.88.77/") }
        assertEquals(LinkPreviewFetcher.Outcome.Blocked, o)
        val o2 = runBlocking { LinkPreviewFetcher.fetch("http://127.0.0.1:9119/api/sessions") }
        assertEquals(LinkPreviewFetcher.Outcome.Blocked, o2)
    }

    @Test fun normalizeStillRefusesLiteralPrivateHostsDirectly() {
        // sanity: the policy seam itself (public literal must stay allowed)
        org.junit.Assert.assertNull(LinkPreviewRules.normalize("http://100.64.0.1/"))
        org.junit.Assert.assertNull(LinkPreviewRules.normalize("http://[fc00::1]/"))
        org.junit.Assert.assertNotNull(LinkPreviewRules.normalize("http://8.8.8.8/"))
    }
}
