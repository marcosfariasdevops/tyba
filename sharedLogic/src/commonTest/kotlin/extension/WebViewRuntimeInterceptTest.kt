package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebViewRuntimeInterceptTest {
    private val proxies = WebViewProxies(AppNetwork { FakeNetworkEngine() }, FakeLoopbackProxies())
    private val manifest = Manifest(
        "test.ext",
        "Test",
        "1.0.0",
        "2.0.0",
        listOf("example.org"),
        setOf(Capability.SEARCH, Capability.WEBVIEW),
        false,
        audience = Audience.GENERAL,
    )

    private fun code(options: String): String = "globalThis.extension = { async search() { " +
        "const res = await webview.load(\"https://example.org/app\", " + options + "); " +
        "const intercepted = res.intercepted || []; " +
        "const rows = intercepted.map(i => [i.url, i.method || \"GET\", (i.headers || {})[\"X-Test\"] || \"\", " +
        "i.responseStatus === undefined ? null : i.responseStatus, " +
        "i.responseBody === undefined || i.responseBody === null ? -1 : i.responseBody.length, " +
        "i.responseBodyTruncated === true]); " +
        "return { items: [{ id: JSON.stringify(rows), type: \"video\", title: String(intercepted.length), url: \"https://example.org/v\" }] }; } };"

    @Test fun runtimeFiltersCapsAndOptsInResponseBodies() = runTest {
        val hugeBody = "x".repeat(MAX_WEBVIEW_INTERCEPT_BODY_CHARS + 100)
        var seen: WebViewRequest? = null
        val fake = FakeWebViewBackend(
            onLoadHeadless = { _, _, request, _, _ ->
                seen = request
                WebViewLoadOutcome(
                    result = WebViewResult(
                        url = "https://example.org/app",
                        intercepted = listOf(
                            InterceptedRequest("https://cdn.example.org/a.m3u8", "POST", mapOf("X-Test" to "1"), 201, hugeBody, false),
                            InterceptedRequest("https://cdn.example.org/app.js", "GET", emptyMap(), 200, "no", false),
                            InterceptedRequest("https://evil.org/a.m3u8", "GET", emptyMap(), 200, "leak", false),
                            InterceptedRequest("https://example.org@evil.org/a.m3u8", "GET", emptyMap(), 200, "leak", false),
                            InterceptedRequest("https://example.org/a.m3u8", "GET", emptyMap(), 200, "ok", false),
                        ),
                    ),
                    userAgent = "UA",
                )
            },
        )
        ExtensionRuntime.load(
            VerifiedExtension(manifest, code("{ intercept: [\".m3u8\"], captureResponseBody: true, headers: { \"X-Test\": \"1\" } }")),
            { error("unused") },
            MemoryStore(),
            webView = fake,
            webViewProxies = proxies,
        ).use { rt ->
            val item = rt.search("q").items.single()
            val request = checkNotNull(seen)
            assertTrue(request.captureResponseBody)
            assertEquals(mapOf("X-Test" to "1"), request.headers)
            assertEquals(
                "[[\"https://cdn.example.org/a.m3u8\",\"POST\",\"1\",201,${MAX_WEBVIEW_INTERCEPT_BODY_CHARS},true],[\"https://example.org/a.m3u8\",\"GET\",\"\",200,2,false]]",
                item.id,
            )
            assertEquals("2", item.title)
        }
    }

    @Test fun runtimeStripsBodiesUnlessOptedInAndCapsEntryCountAndPatterns() = runTest {
        var seen: WebViewRequest? = null
        val fake = FakeWebViewBackend(
            onLoadHeadless = { _, _, request, _, _ ->
                seen = request
                val entries = (0 until 600).map { i ->
                    if (i == 0) {
                        InterceptedRequest("https://example.org/a.m3u8", "GET", emptyMap(), 200, "secret", false)
                    } else {
                        InterceptedRequest("https://example.org/v$i.m3u8", "GET", emptyMap())
                    }
                }
                WebViewLoadOutcome(WebViewResult("https://example.org/app", intercepted = entries), userAgent = "UA")
            },
        )
        ExtensionRuntime.load(
            VerifiedExtension(manifest, code("{ intercept: [\".m3u8\"] }")),
            { error("unused") },
            MemoryStore(),
            webView = fake,
            webViewProxies = proxies,
        ).use { rt ->
            val item = rt.search("q").items.single()
            assertFalse(seen?.captureResponseBody == true)
            assertEquals("500", item.title)
            assertTrue("\"https://example.org/a.m3u8\",\"GET\",\"\",200,-1,false" in item.id)
        }

        val noPatterns = FakeWebViewBackend(
            onLoadHeadless = { _, _, _, _, _ ->
                WebViewLoadOutcome(
                    WebViewResult("https://example.org/app", intercepted = listOf(InterceptedRequest("https://example.org/a.m3u8"))),
                    userAgent = "UA",
                )
            },
        )
        ExtensionRuntime.load(
            VerifiedExtension(manifest, code("{}")),
            { error("unused") },
            MemoryStore(),
            webView = noPatterns,
            webViewProxies = proxies,
        ).use { rt ->
            val item = rt.search("q").items.single()
            assertEquals("[]", item.id)
            assertEquals("0", item.title)
            assertNull(noPatterns.headlessCalls.single().request.captureResponseBody.takeIf { it })
        }
    }
}
