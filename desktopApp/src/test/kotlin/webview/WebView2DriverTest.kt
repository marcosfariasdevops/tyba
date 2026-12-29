package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPTED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_HEADERS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_URL_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.boundedInterceptedRequests
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WebView2DriverTest {
    private fun command(intercept: List<String> = listOf(".m3u8")) = HelperCommand(
        mode = "headless",
        extensionId = "ext.one",
        url = "https://example.org/watch",
        title = "Ext",
        proxyHost = "127.0.0.1",
        proxyPort = 4321,
        proxyUser = "tyba",
        proxyPassword = "secret",
        domains = listOf("example.org"),
        intercept = intercept,
        captureResponseBody = true,
        storageDir = "/tmp/wv",
    )

    @Test fun webView2InstallsSupportedNativeWebResourceRequestedBeforeNavigation() {
        val script = WebView2Driver.buildWebView2Script()

        fun callPositions(pattern: String): List<Int> = Regex(pattern).findAll(script).map { it.range.first }.toList()

        val addEvent = callPositions("""\.add_WebResourceRequested\s*\(""")
        val addFilter = callPositions("""\.AddWebResourceRequestedFilter\s*\(""")
        val navigate = callPositions("""\.Navigate\s*\(""")
        val navigateWithRequest = callPositions("""\.NavigateWithWebResourceRequest\s*\(""")
        val firstNavigation = assertNotNull(
            (navigate + navigateWithRequest).minOrNull(),
            "WebView2 script must still navigate",
        )

        assertTrue(addEvent.isNotEmpty(), "WebView2 must install WebResourceRequested")
        assertTrue(addFilter.isNotEmpty(), "WebView2 must filter WebResourceRequested by intercept patterns")
        assertTrue(addEvent.max() < firstNavigation, "WebResourceRequested must be installed before navigation")
        assertTrue(addFilter.max() < firstNavigation, "WebResourceRequested filters must be installed before navigation")
        assertTrue(
            Regex("""\[\s*['"]intercept['"]\s*\]""").containsMatchIn(script),
            "WebView2 host must receive the command's intercept patterns",
        )
    }

    @Test fun webView2NativeMetadataMergesWithBoundedHookResponsePayloadWithoutDuplicates() {
        val policy = WebViewPolicy("ext.one", listOf("example.org"))
        val patterns = listOf(".m3u8")
        val hugeHeaders = mapOf("X-Long" to "x".repeat(5_000)) +
            (0 until 80).associate { "X-N$it" to "v$it" }

        val native = listOf(
            InterceptedRequest(
                url = "https://cdn.example.org/overlap.m3u8",
                method = "post",
                headers = mapOf("X-Native" to "1", "X-Drop" to "y".repeat(5_000), "Proxy-Authorization" to "local only"),
            ),
            InterceptedRequest(
                url = "https://cdn.example.org/native.m3u8",
                method = "GET",
                headers = hugeHeaders,
            ),
            InterceptedRequest("https://evil.org/a.m3u8", "GET", mapOf("X-Leak" to "no")),
            InterceptedRequest("https://cdn.example.org/app.js", "GET", mapOf("X-Script" to "no")),
            InterceptedRequest(
                url = "https://cdn.example.org/" + "a".repeat(MAX_WEBVIEW_INTERCEPT_URL_CHARS) + ".m3u8",
                method = "GET",
                headers = mapOf("X-Too-Long-Url" to "no"),
            ),
        )
        val hook = listOf(
            InterceptedRequest(
                url = "https://cdn.example.org/overlap.m3u8",
                method = "POST",
                headers = mapOf("X-Hook" to "1"),
                responseStatus = 200,
                responseBody = "overlap-body",
                responseBodyTruncated = false,
            ),
            InterceptedRequest(
                url = "https://cdn.example.org/hook.m3u8",
                method = "GET",
                headers = mapOf("X-Hook" to "2"),
                responseStatus = 206,
                responseBody = "hook-body",
                responseBodyTruncated = true,
            ),
        )

        val requests = ListSerializer(InterceptedRequest.serializer())
        val payload = buildJsonObject {
            put("ok", true)
            put("nativeIntercepted", helperJson.encodeToJsonElement(requests, native))
            put("intercepted", helperJson.encodeToJsonElement(requests, hook))
        }
        val merged = boundedInterceptedRequests(
            WebView2Driver.decodeResult(payload.toString()).intercepted,
            policy,
            patterns,
            captureResponseBody = true,
        )

        assertEquals(
            listOf(
                "https://cdn.example.org/overlap.m3u8",
                "https://cdn.example.org/hook.m3u8",
                "https://cdn.example.org/native.m3u8",
            ),
            merged.map { it.url },
        )
        assertEquals(merged.size, merged.map { it.url to it.method }.distinct().size)

        val overlap = merged.single { it.url.endsWith("/overlap.m3u8") }
        assertEquals("POST", overlap.method)
        assertEquals(mapOf("X-Native" to "1", "X-Hook" to "1"), overlap.headers)
        assertEquals(200, overlap.responseStatus)
        assertEquals("overlap-body", overlap.responseBody)
        assertFalse(overlap.responseBodyTruncated)

        val nativeOnly = merged.single { it.url.endsWith("/native.m3u8") }
        assertEquals(MAX_WEBVIEW_INTERCEPT_HEADERS, nativeOnly.headers.size)
        assertFalse("X-Long" in nativeOnly.headers)
        assertFalse("X-Too-Long-Url" in nativeOnly.headers)

        val hookOnly = merged.single { it.url.endsWith("/hook.m3u8") }
        assertEquals(mapOf("X-Hook" to "2"), hookOnly.headers)
        assertEquals(206, hookOnly.responseStatus)
        assertEquals("hook-body", hookOnly.responseBody)
        assertTrue(hookOnly.responseBodyTruncated)
    }

    @Test fun webView2HookResponseSurvivesFullNativeInterceptListAfterSharedLimits() {
        val policy = WebViewPolicy("ext.one", listOf("example.org"))
        val patterns = listOf(".m3u8")
        val native = (0 until MAX_WEBVIEW_INTERCEPTED).map { index ->
            InterceptedRequest(
                url = "https://cdn.example.org/native-$index.m3u8",
                method = "GET",
                headers = mapOf("X-Native" to index.toString()),
            )
        }
        val hook = listOf(
            InterceptedRequest(
                url = "https://cdn.example.org/hook-only.m3u8",
                method = "GET",
                headers = mapOf("X-Hook" to "1"),
                responseStatus = 206,
                responseBody = "hook-only-body",
                responseBodyTruncated = false,
            ),
        )

        val requests = ListSerializer(InterceptedRequest.serializer())
        val payload = buildJsonObject {
            put("ok", true)
            put("nativeIntercepted", helperJson.encodeToJsonElement(requests, native))
            put("intercepted", helperJson.encodeToJsonElement(requests, hook))
        }
        val decoded = WebView2Driver.decodeResult(payload.toString()).intercepted
        val bounded = boundedInterceptedRequests(decoded, policy, patterns, captureResponseBody = true)

        assertEquals(MAX_WEBVIEW_INTERCEPTED, bounded.size)
        assertEquals("https://cdn.example.org/hook-only.m3u8", bounded.first().url)
        val hookOnly = bounded.single { it.url.endsWith("/hook-only.m3u8") }
        assertEquals(206, hookOnly.responseStatus)
        assertEquals("hook-only-body", hookOnly.responseBody)
        assertFalse(hookOnly.responseBodyTruncated)
        assertEquals(MAX_WEBVIEW_INTERCEPTED - 1, bounded.count { it.url.contains("/native-") })
    }

    /** A ComImport interface starts its own table, so one that extends another would call the wrong method of the engine. */
    @Test fun webView2InterfacesReserveTheMethodsOfTheVersionsBeforeThem() {
        val script = WebView2Driver.buildWebView2Script()

        fun slotOf(type: String, method: String): Int {
            val body = script.substringAfter("public interface $type {").substringBefore("\n    }")
            return Regex("""\b(\w+)\(""").findAll(body).map { it.groupValues[1] }.filter { it != "MarshalAs" }.indexOf(method) + 1
        }

        // The places in WebView2.h of the SDK the loader comes from.
        assertEquals(6, slotOf("ICoreWebView2Environment2", "CreateWebResourceRequest"))
        assertEquals(27, slotOf("ICoreWebView2", "ExecuteScript"))
        assertEquals(53, slotOf("ICoreWebView2", "add_WebResourceRequested"))
        assertEquals(61, slotOf("ICoreWebView2_2", "NavigateWithWebResourceRequest"))
        assertEquals(95, slotOf("ICoreWebView2_10", "add_BasicAuthenticationRequested"))
        assertEquals(4, slotOf("ICoreWebView2HttpRequestHeaders", "SetHeader"))
        assertFalse(Regex("""public interface \w+ : """).containsMatchIn(script))
        assertFalse(Regex("""UnmanagedType\.IUnknown\)\] object (eventHandler|environmentCreatedHandler)""").containsMatchIn(script))
    }

    @Test fun wkWebViewStaysOnFetchAndXhrHookOnly() {
        val script = WkWebViewDriver.buildWkWebViewScript(command())

        assertTrue("__tybaHooked" in script && "XMLHttpRequest" in script && "globalThis.fetch" in script)
        assertFalse("WebResourceRequested" in script)
        assertFalse("AddWebResourceRequestedFilter" in script)
        assertFalse("WebResourceResponseReceived" in script)
    }
}
