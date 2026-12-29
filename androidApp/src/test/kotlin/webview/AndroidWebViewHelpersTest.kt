package io.gitlab.marcosfariasdev.tyba.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPTED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_BODY_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPagePayload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.appendInterceptedRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidWebViewHelpersTest {
    @Test fun loopbackProxyChallengeOnlyAcceptsLoopbackAndTybaRealm() {
        assertTrue(isLoopbackProxyChallenge("127.0.0.1", "tyba"))
        assertTrue(isLoopbackProxyChallenge("127.0.0.1:8080", "tyba"))
        assertFalse(isLoopbackProxyChallenge("example.com", "tyba"))
        assertFalse(isLoopbackProxyChallenge("127.0.0.1", "other"))
        assertFalse(isLoopbackProxyChallenge(null, "tyba"))
        assertFalse(isLoopbackProxyChallenge("127.0.0.1", null))
    }

    @Test fun parseCookieHeaderSplitsPairsAndSkipsInvalidOnes() {
        val parsed = parseCookieHeader("sid=abc=123; theme=dark; ; =bad", "Example.COM")
        assertEquals(
            listOf(
                WebViewCookie("sid", "abc=123", "example.com"),
                WebViewCookie("theme", "dark", "example.com"),
            ),
            parsed,
        )
        assertEquals(emptyList(), parseCookieHeader(null, "example.com"))
        assertEquals(emptyList(), parseCookieHeader("a=1", ""))
    }

    @Test fun aLoadHandsOnWhatThePageSaidOfTheScript() {
        val result = pageLoadResult(WebViewPagePayload(html = "<p>", scriptError = "boom"), "https://example.org/", emptyList(), "UA/1")
        assertEquals("boom", result.scriptError)
        assertEquals("<p>", result.html)
    }

    @Test fun unquoteHelperHandlesJsonStrings() {
        assertNull(unquoteEvalResult(null))
        assertNull(unquoteEvalResult("null"))
        assertEquals("hello \"world\"", unquoteEvalResult("\"hello \\\"world\\\"\""))
        assertEquals("true", unquoteEvalResult("true"))
    }

    @Test fun allowedCookieOriginsFiltersAndIncludesHttpForExactHosts() {
        val policy = WebViewPolicy("ext", listOf("example.org"), exactHosts = listOf("nas"))
        assertEquals(
            listOf("https://example.org", "https://nas", "http://nas", "https://sub.example.org"),
            allowedCookieOrigins(policy, listOf("sub.example.org", "evil.com")),
        )
    }

    @Test fun pageExtractScriptAwaitsPromiseResultsAndUsesStateKey() {
        val script = pageExtractScript("await Promise.resolve('ok')", "android-state")
        assertTrue("android-state" in script)
        assertTrue("await Promise.resolve('ok')" in script)
        assertTrue("async () =>" in script)
        assertTrue("delete globalThis" in script)
        assertTrue(WEBVIEW_SCRIPT_PENDING in script)
        assertTrue("document.documentElement" in script)
        assertTrue("__tybaTakeIntercepted" in script)
        assertTrue("__tybaHooked" !in script)
        val none = pageExtractScript(null)
        assertTrue("navigator.userAgent" in none)
        assertTrue("Promise.resolve('ok')" !in none)
    }

    @Test fun interceptHookScriptEmbedsAllowlistPatternsAndBodyCaptureCaps() {
        val policy = WebViewPolicy("ext", listOf("example.org"), exactHosts = listOf("nas"))
        val on = interceptHookScript(policy, listOf(".m3u8"), captureResponseBody = true)
        assertTrue("example.org" in on && "nas" in on && ".m3u8" in on)
        assertTrue("captureBodies = true" in on)
        assertTrue("${MAX_WEBVIEW_INTERCEPT_BODY_CHARS}" in on)
        assertTrue("${MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS}" in on)
        assertTrue("XMLHttpRequest" in on && "setRequestHeader" in on && "response.clone" in on)
        assertTrue("isHostAllowed" in on && "matchesPattern" in on)
        assertTrue("__tybaHooked" in on && "__tybaTakeIntercepted" in on)
        val off = interceptHookScript(policy, listOf(".m3u8"), captureResponseBody = false)
        assertTrue("captureBodies = false" in off)
    }

    @Test fun parsePagePayloadReadsInterceptedAndDefaults() {
        val raw = """{"url":"https://example.org/p","html":"<html/>","scriptResult":"ok","userAgent":"UA","intercepted":[{"url":"https://cdn.example.org/a.m3u8","method":"POST","headers":{"X-Test":"1"},"responseStatus":201,"responseBody":"body","responseBodyTruncated":true}]}"""
        val parsed = parsePagePayload(raw)
        assertEquals(
            WebViewPagePayload(
                url = "https://example.org/p",
                html = "<html/>",
                scriptResult = "ok",
                userAgent = "UA",
                intercepted = listOf(InterceptedRequest("https://cdn.example.org/a.m3u8", "POST", mapOf("X-Test" to "1"), 201, "body", true)),
            ),
            parsed,
        )
        assertEquals(WebViewPagePayload(), parsePagePayload("""{}"""))
        assertNull(parsePagePayload("{not json"))
    }

    @Test fun nativeCaptureStopsAt500EntriesAndSanitizesHeaders() {
        val policy = WebViewPolicy("ext", listOf("example.org"))
        val intercepted = mutableListOf<InterceptedRequest>()
        val headers = (0 until 80).associate { "X-H$it" to "v$it" } + ("X-Long" to "x".repeat(5_000))
        appendInterceptedRequest(intercepted, policy, listOf(".m3u8"), "https://cdn.example.org/first.m3u8", "post") { headers }
        repeat(600) { i ->
            appendInterceptedRequest(intercepted, policy, listOf(".m3u8"), "https://cdn.example.org/v$i.m3u8", "GET") {
                mapOf("X-Test" to "$i")
            }
        }
        assertEquals(MAX_WEBVIEW_INTERCEPTED, intercepted.size)
        val first = intercepted.first()
        assertEquals("POST", first.method)
        assertEquals(64, first.headers.size)
        assertFalse("X-Long" in first.headers)
        assertEquals("https://cdn.example.org/v498.m3u8", intercepted.last().url)

        val longOnly = mutableListOf<InterceptedRequest>()
        appendInterceptedRequest(longOnly, policy, listOf(".m3u8"), "https://cdn.example.org/" + "a".repeat(9_000), "GET") {
            mapOf("X-Test" to "1")
        }
        assertTrue(longOnly.isEmpty())
    }
}
