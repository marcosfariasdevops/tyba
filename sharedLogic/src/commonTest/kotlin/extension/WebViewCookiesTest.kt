package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import io.ktor.http.Url
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebViewCookiesTest {
    @Test fun splitSetCookieHeadersPreservesExpiresCommas() {
        val raw = "a=1; Expires=Thu, 10 Dec 2026 12:00:00 GMT; Path=/, b=2; HttpOnly; Secure"
        assertEquals(
            listOf(
                "a=1; Expires=Thu, 10 Dec 2026 12:00:00 GMT; Path=/",
                "b=2; HttpOnly; Secure",
            ),
            splitSetCookieHeaders(raw),
        )
        assertEquals(emptyList(), splitSetCookieHeaders("   "))
    }

    @Test fun parseSetCookieHandlesAttributesDeletionAndRejectsSupercookies() {
        val url = Url("https://sub.example.org/videos/watch")
        val now = 1_700_000_000_000L

        val parsed = parseSetCookie("sid=xyz; Domain=.example.org; Path=/videos; Max-Age=3600; Secure; HttpOnly", url, now)
        assertNotNull(parsed)
        assertFalse(parsed.delete)
        assertEquals(WebViewCookie("sid", "xyz", "example.org", "/videos", now + 3_600_000L, secure = true, httpOnly = true), parsed.cookie)

        val defaultHost = parseSetCookie("k=v", url, now)
        assertEquals("sub.example.org", defaultHost?.cookie?.domain)
        assertEquals("/videos", defaultHost?.cookie?.path)

        val deleted = parseSetCookie("sid=gone; Max-Age=0", url, now)
        assertNotNull(deleted)
        assertTrue(deleted.delete)

        val expired = parseSetCookie("sid=old; Expires=Thu, 01 Jan 1970 00:00:00 GMT", url, now)
        assertNotNull(expired)
        assertTrue(expired.delete)

        // Reject supercookie and mismatched domain
        assertNull(parseSetCookie("bad=1; Domain=org", url, now))
        assertNull(parseSetCookie("bad=1; Domain=evil.org", url, now))
        assertNull(parseSetCookie("=novalue", url, now))
    }

    @Test fun cookieMatchingAndHeaderMergingRespectRfc6265Rules() {
        val now = 1_700_000_000_000L
        val secureCookie = WebViewCookie("sid", "1", "example.org", "/app", now + 10_000L, secure = true)
        assertTrue(cookieMatchesUrl(secureCookie, Url("https://sub.example.org/app/page"), now))
        assertFalse(cookieMatchesUrl(secureCookie, Url("http://sub.example.org/app/page"), now))
        assertFalse(cookieMatchesUrl(secureCookie, Url("https://sub.example.org/other"), now))
        assertFalse(cookieMatchesUrl(secureCookie, Url("https://evil-example.org/app"), now))
        assertFalse(cookieMatchesUrl(secureCookie, Url("https://sub.example.org/app"), now + 20_000L))

        assertEquals("explicit=1; sid=2", mergeCookieHeader("explicit=1", listOf(WebViewCookie("explicit", "old", "example.org"), WebViewCookie("sid", "2", "example.org"))))
        assertNull(mergeCookieHeader(null, emptyList()))
    }

    @Test fun cookieJarHttpSendsMatchingCookiesAndAppliesSetCookieDeletions() = runTest {
        val policy = WebViewPolicy("test.ext", listOf("example.org"))
        val session = MemoryWebViewSessionStore(
            initialCookies = listOf(WebViewCookie("a", "1", "example.org", "/")),
            initialUserAgent = "JarUA/1.0",
        )
        var step = 0
        val recordedCookies = mutableListOf<String?>()
        val jarHttp = CookieJarHttp(
            policy = policy,
            session = session,
            inner = HttpFetcher { req ->
                recordedCookies += req.headers["Cookie"]
                assertEquals("JarUA/1.0", req.headers["User-Agent"])
                when (step++) {
                    0 -> HttpResponse(req.url, 200, emptyMap(), "1", setCookies = listOf("b=2; Path=/", "c=3; Domain=evil.org"))
                    else -> HttpResponse(req.url, 200, mapOf("set-cookie" to "a=; Max-Age=0; Path=/"), "2")
                }
            },
            clock = { 1_000_000L },
        )

        jarHttp.fetchWithoutRedirects(HttpRequest("https://example.org/one"))
        jarHttp.fetchWithoutRedirects(HttpRequest("https://example.org/two"))
        jarHttp.fetchWithoutRedirects(HttpRequest("https://example.org/three"))

        assertEquals(listOf<String?>("a=1", "a=1; b=2", "b=2"), recordedCookies)
        assertEquals(listOf(WebViewCookie("b", "2", "example.org", "/")), session.snapshot().cookies)
    }

    @Test fun parseSetCookieNeverThrowsOnArbitraryInput() = runTest {
        val url = Url("https://example.org/a/b")
        checkAll(props(60), Arb.string()) { raw ->
            splitSetCookieHeaders(raw)
            parseSetCookie(raw, url, 1_000_000L)
        }
    }

    @Test fun parseSetCookieGuardsNegativeAndOverflowMaxAge() {
        val url = Url("https://example.org/watch")
        val now = 1_700_000_000_000L
        assertTrue(parseSetCookie("a=1; Max-Age=-1", url, now)?.delete == true)
        assertTrue(parseSetCookie("a=1; Max-Age=-999999999999999999", url, now)?.delete == true)
        assertEquals(Long.MAX_VALUE, parseSetCookie("a=1; Max-Age=999999999999999999", url, now)?.cookie?.expiresAtMillis)
    }
}
