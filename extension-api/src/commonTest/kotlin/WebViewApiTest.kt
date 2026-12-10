package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class WebViewApiTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun apiVersionAndCapabilityRoundTrip() {
        assertEquals("1.39.0", API_VERSION)
        assertEquals("\"webview\"", json.encodeToString(Capability.serializer(), Capability.WEBVIEW))
        val m = json.decodeFromString(
            Manifest.serializer(),
            """{"id":"a","name":"A","version":"1.0.0","minApi":"1.39.0","domains":["a.example"],"capabilities":["webview"],"webViewUrl":"https://a.example/login"}""",
        )
        assertEquals(setOf(Capability.WEBVIEW), m.capabilities)
        assertEquals("https://a.example/login", m.webViewUrl)
        val withoutUrl = json.decodeFromString(
            Manifest.serializer(),
            """{"id":"a","name":"A","version":"1.0.0","minApi":"1.39.0","domains":["a.example"],"capabilities":["webview"]}""",
        )
        assertNull(withoutUrl.webViewUrl)
    }

    @Test fun webViewModelsRoundTripAndHaveDefaults() {
        val reqBare = json.decodeFromString(WebViewRequest.serializer(), """{"url":"https://a.example/v"}""")
        assertEquals(WebViewRequest("https://a.example/v", emptyMap(), null, null, emptyList(), null), reqBare)
        val reqFull = WebViewRequest("https://a.example/v", mapOf("X-Test" to "1"), "#player", "document.title", listOf(".m3u8"), 10_000L)
        assertEquals(reqFull, json.decodeFromString(WebViewRequest.serializer(), json.encodeToString(WebViewRequest.serializer(), reqFull)))

        val interceptedBare = json.decodeFromString(InterceptedRequest.serializer(), """{"url":"https://a.example/master.m3u8"}""")
        assertEquals(InterceptedRequest("https://a.example/master.m3u8", "GET", emptyMap()), interceptedBare)
        val interceptedFull = InterceptedRequest("https://a.example/master.m3u8", "POST", mapOf("Referer" to "https://a.example/"))
        assertEquals(interceptedFull, json.decodeFromString(InterceptedRequest.serializer(), json.encodeToString(InterceptedRequest.serializer(), interceptedFull)))

        val cookieBare = json.decodeFromString(WebViewCookie.serializer(), """{"name":"sid","value":"abc","domain":"a.example"}""")
        assertEquals(WebViewCookie("sid", "abc", "a.example", "/", null, false, false), cookieBare)
        assertFalse(cookieBare.secure)
        val cookieFull = WebViewCookie("sid", "abc", ".a.example", "/api", 9_999L, secure = true, httpOnly = true)
        assertEquals(cookieFull, json.decodeFromString(WebViewCookie.serializer(), json.encodeToString(WebViewCookie.serializer(), cookieFull)))

        val resBare = json.decodeFromString(WebViewResult.serializer(), """{"url":"https://a.example/v"}""")
        assertEquals(WebViewResult("https://a.example/v", "", null, emptyList(), null), resBare)
        val resFull = WebViewResult("https://a.example/v", "<html></html>", "\"ok\"", listOf(interceptedFull), "Mozilla/5.0")
        assertEquals(resFull, json.decodeFromString(WebViewResult.serializer(), json.encodeToString(WebViewResult.serializer(), resFull)))
    }
}
