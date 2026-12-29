package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CHECK_PAGE = """<html><head><title>Just a moment...</title></head><body><script>window._cf_chl_opt={cvId:'3'};</script></body></html>"""

class WebViewDiagnosticsTest {
    // why: the fake backends never connect through the proxy, so no socket is opened for it
    private val proxies = WebViewProxies(AppNetwork { FakeNetworkEngine() }, FakeLoopbackProxies())

    private fun extension(body: String) = VerifiedExtension(
        manifest().copy(capabilities = setOf(Capability.SEARCH, Capability.WEBVIEW)),
        """globalThis.extension = { async search() { $body } };""",
    )

    private fun backend(result: WebViewResult) = FakeWebViewBackend(onLoadHeadless = { _, _, _, cookies, _ -> WebViewLoadOutcome(result, cookies, "UA/1") })

    private suspend fun load(extension: VerifiedExtension, backend: FakeWebViewBackend) = ExtensionRuntime.load(extension, { error("unused") }, MemoryStore(), webView = backend, webViewProxies = proxies)

    @Test fun onlyABrowserCheckPageIsReportedOnAWebViewLoad() {
        val found = ChallengeDetector.detectPage("ext", "https://example.org/a", CHECK_PAGE)
        assertEquals(ChallengeKind.VERIFY, found?.kind)
        assertEquals("https://example.org/a", found?.url)
        // why: Cloudflare adds a script from cdn-cgi/challenge-platform to ordinary pages too
        assertNull(ChallengeDetector.detectPage("ext", "https://example.org/a", """<title>Shows</title><script src="/cdn-cgi/challenge-platform/scripts/jsd/main.js"></script>"""))
        assertNull(ChallengeDetector.detectPage("ext", "https://example.org/a", """<title>Just a moment...</title><p>A film of that name</p>"""))
    }

    @Test fun aWebViewLoadThatEndsOnABrowserCheckFailsAsOne() = runTest {
        val page = WebViewResult(url = "https://example.org/app", html = CHECK_PAGE)
        load(extension("""await webview.load("https://example.org/app"); return { items: [] };"""), backend(page)).use { rt ->
            val e = assertFailsWith<ExtensionChallengeException> { rt.search("q") }
            assertEquals("https://example.org/app", e.url)
        }
    }

    // why: a load says nothing about being signed in, since a sign-in wall is not looked for on it
    @Test fun aWebViewLoadKeepsANotedSignInAndClearsANotedCheck() = runTest {
        val ext = extension("""await webview.load("https://example.org/app"); return { items: [] };""")
        val pacers = Pacers { 0 }
        ExtensionRuntime.load(ext, { error("unused") }, MemoryStore(), webView = backend(WebViewResult(url = "https://example.org/app")), webViewProxies = proxies, pacers = pacers).use { rt ->
            pacers.challenged(ext.manifest.id, ChallengeKind.SIGN_IN, "https://example.org/login")
            rt.search("q")
            assertEquals(ChallengeKind.SIGN_IN, pacers.challenge(ext.manifest.id))
            pacers.challenged(ext.manifest.id, ChallengeKind.VERIFY, "https://example.org/app")
            rt.search("q")
            assertNull(pacers.challenge(ext.manifest.id))
        }
    }

    @Test fun theScriptGetsItsErrorTheResponseHeadersAndTheInitScriptReachesTheBackend() = runTest {
        val result = WebViewResult(
            url = "https://example.org/app",
            scriptError = "boom",
            intercepted = listOf(
                InterceptedRequest(
                    "https://example.org/list.json",
                    responseHeaders = mapOf("x-next" to "2", "Set-Cookie" to "secret=1"),
                ),
            ),
        )
        val fake = backend(result)
        val code = """
            const res = await webview.load("https://example.org/app", { initScript: "window.x = 1", intercept: ["list"], captureResponseBody: true });
            return { items: [{ id: res.scriptError + "|" + Object.keys(res.intercepted[0].responseHeaders).join(","), type: "video", title: "t", url: "https://example.org/v" }] };
        """
        load(extension(code), fake).use { rt ->
            assertEquals("boom|x-next", rt.search("q").items.single().id)
        }
        assertEquals("window.x = 1", fake.headlessCalls.single().request.initScript)
    }

    @Test fun anInitScriptOverTheLimitIsRefused() = runTest {
        val code = """await webview.load("https://example.org/app", { initScript: "x".repeat(${MAX_WEBVIEW_INIT_SCRIPT_CHARS + 1}) }); return { items: [] };"""
        load(extension(code), backend(WebViewResult(url = "https://example.org/app"))).use { rt ->
            val e = assertFails { rt.search("q") }
            assertTrue("initScript" in e.message.orEmpty(), e.message)
        }
    }
}
