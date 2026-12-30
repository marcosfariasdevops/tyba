package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.storeWrites
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class WebViewSessionStoreTest {
    private val cookies = listOf(WebViewCookie("cf_clearance", "cookie-value", "example.org", secure = true))

    private fun store(graph: TestGraph) = DbWebViewSessionStore("a.ext", emptyList(), null, graph.db.settings(), graph.prefs, graph.storeWrites)

    @Test fun cookiesAreSealedAtRest() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())

        store(graph).replace(cookies, "Agent/1.0")
        graph.storeWrites.await()

        assertFalse("cookie-value" in graph.db.settings().get(webViewCookiesPref("a.ext").key).orEmpty())
        assertEquals(cookies, graph.prefs.prefValue(webViewCookiesPref("a.ext")))
    }

    // why: a load that ran through the first clear puts what it had back in memory
    @Test fun eachClearIsForgottenAndNothingIsSavedAfterTheFirst() = runTest {
        val graph = testGraph()
        var clears = 0
        val store = DbWebViewSessionStore("a.ext", cookies, "Agent/1.0", graph.db.settings(), graph.prefs, graph.storeWrites) { clears }
        assertEquals(cookies, store.snapshot().cookies)

        clears = 1
        // The load that ends now had its cookies from before the clear.
        store.replace(cookies, "Agent/1.0")
        assertEquals(WebViewSessionSnapshot(), store.snapshot())
        store.replace(cookies, "Agent/1.0")
        assertEquals(cookies, store.snapshot().cookies)
        clears = 2
        assertEquals(WebViewSessionSnapshot(), store.snapshot())

        graph.storeWrites.await()
        assertEquals(emptyList(), graph.prefs.prefValue(webViewCookiesPref("a.ext")))
    }

    @Test fun onlyCookiesStillValidAreCounted() = runTest {
        val graph = testGraph(now = 1_000L)
        val expired = WebViewCookie("old", "1", "example.org", expiresAtMillis = 1_000L)
        val kept = WebViewCookie("sid", "2", "example.org", expiresAtMillis = 1_001L)
        graph.prefs.set(webViewCookiesPref("a.ext"), cookies + expired + kept)
        // why: cookies holds one with no end, which lasts until the session is cleared
        assertEquals(WebViewSessionSummary(cookieCount = 2), graph.extensions.observeWebViewSession("a.ext").first())
    }

    @Test fun aFailedCookieSealStillWritesTheUserAgent() = runTest {
        val vault = FakeSecretVault()
        val graph = testGraph(secretVault = vault)
        vault.available = false

        store(graph).replace(cookies, "Agent/1.0")
        graph.storeWrites.await()

        assertNull(graph.db.settings().get(webViewCookiesPref("a.ext").key))
        assertEquals("Agent/1.0", graph.prefs.prefValue(webViewUserAgentPref("a.ext")))
    }
}
