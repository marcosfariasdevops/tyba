package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebViewInterceptTest {
    private val policy = WebViewPolicy("test.ext", listOf("example.org"), exactHosts = listOf("nas"))

    @Test fun boundsKeepOnlyAllowedMatchingRequestsAndCapBodies() {
        val overCap = "x".repeat(MAX_WEBVIEW_INTERCEPT_BODY_CHARS + 50)
        val raw = listOf(
            InterceptedRequest(
                url = "https://cdn.example.org/master.m3u8",
                method = "post",
                headers = mapOf("X-Token" to "1", "bad\nname" to "drop"),
                responseStatus = 201,
                responseBody = overCap,
                responseBodyTruncated = false,
            ),
            InterceptedRequest("https://cdn.example.org/app.js", "GET", emptyMap(), responseBody = "ignored"),
            InterceptedRequest("https://evil.org/master.m3u8", "GET", emptyMap(), responseBody = "leak"),
            InterceptedRequest("https://example.org@evil.org/master.m3u8", "GET", emptyMap()),
            InterceptedRequest("https://example.org/master.m3u8?token=1", "GET", emptyMap(), responseStatus = 999, responseBody = "ok"),
        )
        val kept = boundedInterceptedRequests(raw, policy, listOf(".m3u8"), captureResponseBody = true)
        assertEquals(2, kept.size)
        val first = kept[0]
        assertEquals("https://cdn.example.org/master.m3u8", first.url)
        assertEquals("POST", first.method)
        assertEquals(mapOf("X-Token" to "1"), first.headers)
        assertEquals(201, first.responseStatus)
        assertEquals(MAX_WEBVIEW_INTERCEPT_BODY_CHARS, first.responseBody?.length)
        assertTrue(first.responseBodyTruncated)
        assertNull(kept[1].responseStatus)
        assertEquals("ok", kept[1].responseBody)
        assertFalse(kept[1].responseBodyTruncated)
    }

    @Test fun responseBodiesAreStrippedUnlessOptedInAndTotalCapIsEnforced() {
        val raw = (0 until 5).map { i ->
            InterceptedRequest(
                "https://example.org/v$i.m3u8",
                "GET",
                emptyMap(),
                responseStatus = 200,
                responseBody = "a".repeat(MAX_WEBVIEW_INTERCEPT_BODY_CHARS),
            )
        }
        val off = boundedInterceptedRequests(raw, policy, listOf(".m3u8"), captureResponseBody = false)
        assertEquals(5, off.size)
        assertTrue(off.all { it.responseBody == null && !it.responseBodyTruncated })
        assertTrue(off.all { it.responseStatus == 200 })

        val on = boundedInterceptedRequests(raw, policy, listOf(".m3u8"), captureResponseBody = true)
        assertEquals(5, on.size)
        assertEquals(MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS, on.sumOf { it.responseBody?.length ?: 0 })
        assertFalse(on[0].responseBodyTruncated)
        assertFalse(on[3].responseBodyTruncated)
        assertEquals("", on[4].responseBody)
        assertTrue(on[4].responseBodyTruncated)
    }

    @Test fun entryCountAndPatternsAreBounded() {
        val many = (0 until MAX_WEBVIEW_INTERCEPTED + 25).map { i ->
            InterceptedRequest("https://example.org/v$i.m3u8")
        }
        val kept = boundedInterceptedRequests(many, policy, listOf(".m3u8"), captureResponseBody = false)
        assertEquals(MAX_WEBVIEW_INTERCEPTED, kept.size)
        assertEquals("https://example.org/v${MAX_WEBVIEW_INTERCEPTED - 1}.m3u8", kept.last().url)
        assertTrue(boundedInterceptedRequests(many, policy, emptyList(), captureResponseBody = false).isEmpty())
        assertFalse(policy.matchesIntercept("https://evil.org/a.m3u8", listOf(".m3u8")))
    }

    @Test fun mergesNativeAndScriptCapturesWithoutDoubleReporting() {
        val native = listOf(
            InterceptedRequest("https://cdn.example.org/a.m3u8", "GET", mapOf("Accept" to "*/*", "Referer" to "https://example.org/")),
            InterceptedRequest("https://cdn.example.org/b.ts", "GET", emptyMap()),
        )
        val script = listOf(
            InterceptedRequest(
                "https://cdn.example.org/a.m3u8#fragment",
                "get",
                mapOf("X-Token" to "1"),
                responseStatus = 200,
                responseBody = "{\"ok\":true}",
                responseBodyTruncated = false,
            ),
            InterceptedRequest("https://cdn.example.org/c.m3u8", "POST", mapOf("X-Token" to "2")),
        )
        val merged = mergeInterceptedRequests(native, script)
        assertEquals(3, merged.size)
        val first = merged[0]
        assertEquals("https://cdn.example.org/a.m3u8#fragment", first.url)
        assertEquals("GET", first.method)
        assertEquals(mapOf("Accept" to "*/*", "Referer" to "https://example.org/", "X-Token" to "1"), first.headers)
        assertEquals(200, first.responseStatus)
        assertEquals("{\"ok\":true}", first.responseBody)
        assertEquals("https://cdn.example.org/b.ts", merged[1].url)
        assertEquals("https://cdn.example.org/c.m3u8", merged[2].url)
        assertEquals("POST", merged[2].method)
    }

    @Test fun requestHeadersAreSanitizedAgainstInjectionAndBounds() {
        val huge = "v".repeat(5_000)
        val sanitized = sanitizeWebViewRequestHeaders(
            mapOf(
                "X-Test" to "1",
                "Bad\nName" to "x",
                "Bad:Name" to "x",
                "X-CRLF" to "a\r\nb",
                "X-Huge" to huge,
                " " to "x",
            ),
        )
        assertEquals(mapOf("X-Test" to "1"), sanitized)
        val many = (0 until 100).associate { "X-Header-$it" to "$it" }
        assertEquals(64, sanitizeWebViewRequestHeaders(many).size)
    }
}
