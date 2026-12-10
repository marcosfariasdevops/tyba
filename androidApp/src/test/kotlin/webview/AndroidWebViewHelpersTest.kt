package io.gitlab.marcosfariasdev.tyba.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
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

    @Test fun selectorAndUnquoteHelpersHandleJsonStrings() {
        assertEquals("Boolean(document.querySelector(\"#video > source\"))", selectorWaitScript("#video > source"))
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
}
