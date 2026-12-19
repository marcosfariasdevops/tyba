package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_BODY_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopWebViewTest {
    private val proxies = AppNetwork(OkHttpNetworkEngine).let { WebViewProxies(it, SocketLoopbackProxies(it)) }

    @Test fun detectDesktopOsHandlesLinuxWindowsMacAndOther() {
        assertEquals(DesktopOs.LINUX, detectDesktopOs("Linux"))
        assertEquals(DesktopOs.WINDOWS, detectDesktopOs("Windows 11"))
        assertEquals(DesktopOs.MACOS, detectDesktopOs("Mac OS X"))
        assertEquals(DesktopOs.MACOS, detectDesktopOs("Darwin"))
        assertEquals(DesktopOs.OTHER, detectDesktopOs("FreeBSD"))
    }

    @Test fun protocolRoundTripAndScriptHelpers() {
        val cmd = HelperCommand(
            mode = "headless",
            extensionId = "ext.one",
            url = "https://example.org/watch",
            title = "Ext",
            proxyHost = "127.0.0.1",
            proxyPort = 8080,
            proxyUser = "tyba",
            proxyPassword = "secret",
            domains = listOf("example.org"),
            exactHosts = listOf("nas"),
            headers = mapOf("Accept" to "text/html"),
            waitForSelector = "#player",
            script = "document.title",
            intercept = listOf(".m3u8"),
            captureResponseBody = true,
            timeoutMillis = 5_000L,
            cookies = listOf(WebViewCookie("sid", "123", "example.org")),
            storageDir = "/tmp/wv",
        )
        val encoded = helperJson.encodeToString(HelperCommand.serializer(), cmd)
        val decoded = helperJson.decodeFromString(HelperCommand.serializer(), encoded)
        assertEquals(cmd, decoded)
        assertTrue(decoded.captureResponseBody)
        val policy = decoded.toPolicy()
        assertTrue(policy.isUrlAllowed("https://sub.example.org/a"))
        assertTrue(policy.isHostAllowed("nas"))
        assertFalse(policy.isUrlAllowed("https://evil.org/"))

        assertEquals("Boolean(document.querySelector(\"#player\"))", selectorPollScript("#player"))
        assertTrue("navigator.userAgent" in extractPageScript("document.title"))
        assertTrue("document.title" in extractPageScript("document.title"))
        assertTrue("async () =>" in extractPageScript("Promise.resolve(1)"))
        assertTrue("navigator.userAgent" in extractPageScript(null))
        assertTrue("__tybaTakeIntercepted" in extractPageScript(null))
        assertTrue("document.cookie" in extractPageScript(null))
        assertTrue("delete globalThis" in extractPageScript("Promise.resolve(1)"))
        assertTrue(WEBVIEW_SCRIPT_PENDING in extractPageScript("Promise.resolve(1)"))
        assertTrue("__tybaHooked" in interceptHookScript())
        val configured = interceptHookScript(
            domains = listOf("example.org"),
            exactHosts = listOf("nas"),
            patterns = listOf(".m3u8"),
            captureResponseBody = true,
        )
        assertTrue("example.org" in configured && "nas" in configured && ".m3u8" in configured)
        assertTrue("captureBodies = true" in configured && "XMLHttpRequest" in configured && "response.clone" in configured)
        assertTrue(helperProcessCommand("/bin/java", "app.jar").contains("io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewHelperKt"))
        assertEquals(
            listOf(WebViewCookie("a", "1", "example.org"), WebViewCookie("b", "2=3", "example.org")),
            parseCookieHeaderPairs("a=1; b=2=3; bad", "Example.org"),
        )
        assertEquals(emptyList(), parseCookieHeaderPairs(null, "example.org"))
        assertEquals(emptyList(), parseCookieHeaderPairs("a=1", ""))
    }

    @Test fun wkWebViewAvailabilityRequiresMacOS14OrLater() {
        assertFalse(WkWebViewDriver.isMacOS14OrLater("13.6.9"))
        assertFalse(WkWebViewDriver.isMacOS14OrLater("10.15"))
        assertFalse(WkWebViewDriver.isMacOS14OrLater("14.x"))
        assertFalse(WkWebViewDriver.isMacOS14OrLater(""))
        assertFalse(WkWebViewDriver.isMacOS14OrLater("Darwin"))
        assertTrue(WkWebViewDriver.isMacOS14OrLater("14.0"))
        assertTrue(WkWebViewDriver.isMacOS14OrLater("14.6.1"))
        assertTrue(WkWebViewDriver.isMacOS14OrLater("15.1"))
    }

    @Test fun executeHelperCommandHandlesSuccessAndBadJsonOrUnsupportedOs() {
        val cmd = HelperCommand("headless", "ext", "https://example.org", "Ext", "127.0.0.1", 1234, "tyba", "pw", storageDir = "/tmp")
        val json = helperJson.encodeToString(HelperCommand.serializer(), cmd)
        val ok = executeHelperCommand(json, DesktopOs.LINUX) { os, c ->
            assertEquals(DesktopOs.LINUX, os)
            HelperResult(ok = true, url = c.url, html = "<html/>")
        }
        assertTrue(ok.ok)
        assertEquals("<html/>", ok.html)

        val badJson = executeHelperCommand("{not json", DesktopOs.LINUX)
        assertFalse(badJson.ok)
        assertTrue(!badJson.error.isNullOrBlank())

        val unsupported = executeHelperCommand(json, DesktopOs.OTHER)
        assertFalse(unsupported.ok)
        assertTrue("Unsupported" in unsupported.error.orEmpty())
    }

    @Test fun driverHelpersBuildFailClosedProxyConfigsAndValidateLoopbackAuth() {
        val cmd = HelperCommand("headless", "ext.id", "https://example.org", "Ext", "127.0.0.1", 9999, "tyba", "pw", storageDir = "/tmp")
        assertEquals("http://tyba:pw@127.0.0.1:9999", WebKitGtkDriver.webKitProxyUri(cmd))
        assertEquals(listOf("webkitgtk-6.0", "webkit2gtk-4.1"), WebKitGtkDriver.webKitLibraryCandidates().map { it.webkit })

        assertEquals("--proxy-server=http://127.0.0.1:9999 --proxy-bypass-list=<-loopback>", WebView2Driver.webView2BrowserArgs("127.0.0.1", 9999))
        assertTrue(WebView2Driver.isWindowsLoopbackAuth("http://127.0.0.1:9999", "127.0.0.1", 9999))
        assertFalse(WebView2Driver.isWindowsLoopbackAuth("https://example.org:9999", "127.0.0.1", 9999))
        assertFalse(WebView2Driver.isWindowsLoopbackAuth(null, "127.0.0.1", 9999))
        val winScript = WebView2Driver.buildWebView2Script(
            cmd.copy(
                domains = listOf("example.org"),
                headers = mapOf("X-Test" to "1"),
                waitForSelector = "#ready",
                script = "1+1",
                intercept = listOf(".m3u8"),
                captureResponseBody = true,
            ),
        )
        assertTrue("CreateCoreWebView2EnvironmentWithOptions" in winScript)
        assertTrue("WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS" in winScript)
        assertTrue("--proxy-server=http://127.0.0.1:9999" in winScript)
        assertTrue("NavigateWithWebResourceRequest" in winScript)
        assertTrue("CreateWebResourceRequest" in winScript)
        assertTrue("'headers'" in winScript)
        assertTrue("BasicAuthenticationRequested" in winScript)
        assertTrue("__tybaScriptPending" in winScript)
        assertTrue("XMLHttpRequest" in winScript && "setRequestHeader" in winScript && "response.clone" in winScript)
        assertTrue("captureBodies = true" in winScript && "example.org" in winScript && ".m3u8" in winScript)
        assertFalse("pw" in winScript)
        assertFalse("X-Test" in winScript)

        assertEquals(WkWebViewDriver.macDataStoreUuid("ext.id"), WkWebViewDriver.macDataStoreUuid("ext.id"))
        assertEquals("127.0.0.1:9999", WkWebViewDriver.macProxyEndpoint(cmd))
        val macScript = WkWebViewDriver.buildWkWebViewScript(
            cmd.copy(
                mode = "interactive",
                domains = listOf("example.org"),
                headers = mapOf("X-Test" to "1"),
                waitForSelector = "#ready",
                intercept = listOf(".m3u8"),
                captureResponseBody = true,
            ),
        )
        assertTrue("nw_proxy_config_create_http_connect" in macScript)
        assertTrue("WKWebsiteDataStore" in macScript)
        assertTrue("decidePolicyForNavigationAction" in macScript)
        assertTrue("allHTTPHeaderFields" in macScript)
        assertTrue("cmd.headers" in macScript)
        assertTrue("__tybaScriptPending" in macScript)
        assertTrue("XMLHttpRequest" in macScript && "setRequestHeader" in macScript && "response.clone" in macScript)
        assertTrue("captureBodies = true" in macScript && "example.org" in macScript && ".m3u8" in macScript)
        assertFalse("pw" in macScript)
        assertFalse("X-Test" in macScript)
        assertFalse(WebView2Driver.isAvailable() && DesktopOs.current() == DesktopOs.LINUX)
        assertFalse(WkWebViewDriver.isAvailable() && DesktopOs.current() == DesktopOs.LINUX)
    }

    @Test fun processRunnerExchangesJsonAndHandlesErrorsAndTimeouts() = runTest {
        val cmd = HelperCommand("headless", "ext.one", "https://example.org", "Ext", "127.0.0.1", 8080, "tyba", "pw", storageDir = "/tmp")
        val okRunner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "cat >/dev/null; printf '%s\\n' '{\"ok\":true,\"url\":\"https://example.org\",\"html\":\"<b>ok</b>\"}'") },
        )
        val ok = okRunner.run(cmd, 5_000L)
        assertTrue(ok.ok)
        assertEquals("<b>ok</b>", ok.html)

        val errRunner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "cat >/dev/null; echo 'boom' >&2; exit 2") },
        )
        val err = assertFailsWith<ExtensionRejected> { errRunner.run(cmd, 5_000L) }
        assertTrue("boom" in err.message.orEmpty())

        // A page larger than the pipe buffer still comes back instead of stalling the helper
        val bigRunner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "cat >/dev/null; printf '{\"ok\":true,\"html\":\"'; head -c 300000 /dev/zero | tr '\\0' a; printf '\"}'") },
        )
        assertEquals(300_000, bigRunner.run(cmd, 5_000L).html.length)
    }

    @Test fun desktopBackendFiltersAllowlistAndPropagatesCookiesAndCancellations() = runTest {
        val root = createTempDirectory("tyba-desktop-wv").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            var seenCmd: HelperCommand? = null
            val backend = DesktopWebViewBackend(
                cacheDir = root,
                osProvider = { DesktopOs.LINUX },
                engineAvailable = { true },
                runner = DesktopWebViewRunner { cmd, _ ->
                    seenCmd = cmd
                    HelperResult(
                        ok = true,
                        url = "https://evil.org/phish",
                        html = "<video/>",
                        scriptResult = "42",
                        intercepted = listOf(
                            InterceptedRequest("https://cdn.example.org/stream.m3u8"),
                            InterceptedRequest("https://evil.org/tracker.m3u8"),
                        ),
                        cookies = listOf(
                            WebViewCookie("sid", "ok", "example.org"),
                            WebViewCookie("leak", "no", "evil.org"),
                        ),
                        userAgent = "WebKitGTK/1.0",
                    )
                },
            )
            assertTrue(backend.available)
            val storageDir = File(root, "ext-one").toOkioPath()
            val outcome = proxies.open(policy).use { proxy ->
                backend.loadHeadless(
                    policy = policy,
                    proxy = proxy,
                    request = WebViewRequest("https://example.org/watch", intercept = listOf(".m3u8"), timeoutMillis = 4_000L),
                    cookies = listOf(WebViewCookie("old", "1", "example.org"), WebViewCookie("bad", "2", "evil.org")),
                    storageDir = storageDir,
                )
            }
            assertEquals("headless", seenCmd?.mode)
            assertEquals(listOf(WebViewCookie("old", "1", "example.org")), seenCmd?.cookies)
            // Disallowed redirect URL falls back to request.url, and disallowed intercepted/cookies are stripped
            assertEquals("https://example.org/watch", outcome.result.url)
            assertEquals(listOf(InterceptedRequest("https://cdn.example.org/stream.m3u8")), outcome.result.intercepted)
            assertEquals(listOf(WebViewCookie("sid", "ok", "example.org")), outcome.cookies)
            assertEquals("WebKitGTK/1.0", outcome.userAgent)

            // Interactive flow & cancellation
            val interactive = proxies.open(policy).use { proxy ->
                backend.openInteractive(policy, proxy, "https://example.org/login", "Ext", emptyList(), storageDir)
            }
            assertFalse(interactive.cancelled)
            assertEquals(listOf(WebViewCookie("sid", "ok", "example.org")), interactive.cookies)

            val cancelledBackend = DesktopWebViewBackend(
                cacheDir = root,
                osProvider = { DesktopOs.LINUX },
                engineAvailable = { true },
                runner = DesktopWebViewRunner { _, _ -> HelperResult(ok = true, cancelled = true) },
            )
            val cancelled = proxies.open(policy).use { proxy ->
                cancelledBackend.openInteractive(policy, proxy, "https://example.org/login", "Ext", emptyList(), storageDir)
            }
            assertTrue(cancelled.cancelled)
            assertTrue(cancelled.cookies.isEmpty())
            assertNull(cancelled.userAgent)

            // clearStorage removes directory
            assertTrue(storageDir.toFile().exists())
            backend.clearStorage("ext.one", storageDir)
            assertFalse(storageDir.toFile().exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun desktopBackendFallsBackToPageCookiesAndKeepsOnlyRequestedIntercepts() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-page").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            val backend = DesktopWebViewBackend(root, { DesktopOs.WINDOWS }, { true }) { _, _ ->
                HelperResult(
                    ok = true,
                    url = "https://www.example.org/watch",
                    intercepted = listOf(
                        InterceptedRequest("https://cdn.example.org/a.m3u8"),
                        InterceptedRequest("https://cdn.example.org/app.js"),
                    ),
                    pageCookie = "sid=1; theme=dark",
                    cookieJarRead = false,
                )
            }
            val seeded = listOf(
                WebViewCookie("auth", "secret", "example.org", httpOnly = true),
                WebViewCookie("sid", "old", ".example.org"),
            )
            val outcome = proxies.open(policy).use { proxy ->
                backend.loadHeadless(policy, proxy, WebViewRequest("https://example.org/watch", intercept = listOf(".m3u8")), seeded, root.toOkioPath())
            }
            assertEquals(listOf(InterceptedRequest("https://cdn.example.org/a.m3u8")), outcome.result.intercepted)
            // HttpOnly cookies the page cannot see survive; the page's values replace same-named ones
            assertEquals(listOf("auth" to "secret", "sid" to "1", "theme" to "dark"), outcome.cookies.map { it.name to it.value })

            val interactive = proxies.open(policy).use { proxy ->
                backend.openInteractive(policy, proxy, "https://example.org/login", "Ext", seeded, root.toOkioPath())
            }
            assertEquals(listOf("auth", "sid", "theme"), interactive.cookies.map { it.name })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun desktopBackendFailsClosedWhenEngineMissingOrHelperErrors() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-fail").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            val unavailable = DesktopWebViewBackend(root, { DesktopOs.OTHER }, ::isNativeEngineAvailable) { _, _ -> error("unused") }
            assertFalse(unavailable.available)
            proxies.open(policy).use { proxy ->
                assertFailsWith<ExtensionRejected> {
                    unavailable.loadHeadless(policy, proxy, WebViewRequest("https://example.org"), emptyList(), root.toOkioPath())
                }
                assertFailsWith<ExtensionRejected> {
                    unavailable.openInteractive(policy, proxy, "https://example.org", "Ext", emptyList(), root.toOkioPath())
                }
            }

            val failing = DesktopWebViewBackend(root, { DesktopOs.LINUX }, { true }) { _, _ -> HelperResult(ok = false, error = "boom") }
            proxies.open(policy).use { proxy ->
                val e = assertFailsWith<ExtensionRejected> {
                    failing.loadHeadless(policy, proxy, WebViewRequest("https://example.org"), emptyList(), root.toOkioPath())
                }
                assertTrue("boom" in e.message.orEmpty())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun desktopBackendForwardsHeadersAndCapsOptInResponseBodies() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-bodies").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            var seen: HelperCommand? = null
            val huge = "x".repeat(MAX_WEBVIEW_INTERCEPT_BODY_CHARS + 20)
            val backend = DesktopWebViewBackend(root, { DesktopOs.LINUX }, { true }) { cmd, _ ->
                seen = cmd
                HelperResult(
                    ok = true,
                    url = "https://example.org/watch",
                    intercepted = listOf(
                        InterceptedRequest("https://cdn.example.org/a.m3u8", "POST", mapOf("X-Test" to "1"), 200, huge, false),
                        InterceptedRequest("https://cdn.example.org/other.js", "GET", emptyMap(), 200, "drop", false),
                        InterceptedRequest("https://evil.org/a.m3u8", "GET", emptyMap(), 200, "leak", false),
                    ),
                )
            }
            val outcome = proxies.open(policy).use { proxy ->
                backend.loadHeadless(
                    policy = policy,
                    proxy = proxy,
                    request = WebViewRequest(
                        "https://example.org/watch",
                        headers = mapOf("X-Test" to "1"),
                        intercept = listOf(".m3u8"),
                        captureResponseBody = true,
                    ),
                    cookies = emptyList(),
                    storageDir = root.toOkioPath(),
                )
            }
            assertEquals(mapOf("X-Test" to "1"), seen?.headers)
            assertTrue(seen?.captureResponseBody == true)
            val entry = outcome.result.intercepted.single()
            assertEquals("https://cdn.example.org/a.m3u8", entry.url)
            assertEquals("POST", entry.method)
            assertEquals(mapOf("X-Test" to "1"), entry.headers)
            assertEquals(MAX_WEBVIEW_INTERCEPT_BODY_CHARS, entry.responseBody?.length)
            assertTrue(entry.responseBodyTruncated)

            val offBackend = DesktopWebViewBackend(root, { DesktopOs.LINUX }, { true }) { _, _ ->
                HelperResult(
                    ok = true,
                    url = "https://example.org/watch",
                    intercepted = listOf(InterceptedRequest("https://cdn.example.org/a.m3u8", "GET", emptyMap(), 200, "secret", false)),
                )
            }
            val off = proxies.open(policy).use { proxy ->
                offBackend.loadHeadless(
                    policy = policy,
                    proxy = proxy,
                    request = WebViewRequest("https://example.org/watch", intercept = listOf(".m3u8")),
                    cookies = emptyList(),
                    storageDir = root.toOkioPath(),
                )
            }
            assertNull(off.result.intercepted.single().responseBody)
            assertFalse(off.result.intercepted.single().responseBodyTruncated)
        } finally {
            root.deleteRecursively()
        }
    }
}
