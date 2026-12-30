package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV39Test {
    // why: the fake backends never connect through the proxy, so no socket is opened for it
    private val proxies = WebViewProxies(AppNetwork { FakeNetworkEngine() }, FakeLoopbackProxies())

    private fun webViewManifest(webViewUrl: String? = null) = manifest().copy(
        capabilities = setOf(Capability.SEARCH, Capability.WEBVIEW),
        webViewUrl = webViewUrl,
    )

    @Test fun minApiAndManifestValidation() {
        requireLoadable(webViewManifest())
        requireLoadable(webViewManifest(webViewUrl = "https://sub.example.org/login"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest().copy(webViewUrl = "https://example.org")) }
        assertFailsWith<ExtensionRejected> { requireLoadable(webViewManifest(webViewUrl = "https://evil.org/login")) }
        assertFailsWith<ExtensionRejected> { requireLoadable(webViewManifest(webViewUrl = "file:///etc/passwd")) }
        assertFailsWith<ExtensionRejected> { requireLoadable(webViewManifest(webViewUrl = "https://user:pass@example.org/")) }

        val json = lenientJson.encodeToString(webViewManifest().copy(minApi = "2.1.0"))
        val e = assertFailsWith<ExtensionRejected> { requireApiOf(json, api = "2.0.0") }
        assertTrue("update the app" in e.message.orEmpty())
    }

    @Test fun webViewGlobalOnlyExposedWhenCapabilityDeclared() = runTest {
        val code = """globalThis.extension = { async search() { return { items: [{ id: typeof webview, type: "video", title: "t", url: "https://example.org/1" }] }; } };"""
        ExtensionRuntime.load(VerifiedExtension(manifest(), code), { error("unused") }, MemoryStore()).use { rt ->
            assertEquals("undefined", rt.search("q").items.single().id)
        }
        ExtensionRuntime.load(VerifiedExtension(webViewManifest(), code), { error("unused") }, MemoryStore(), webView = FakeWebViewBackend(), webViewProxies = proxies).use { rt ->
            assertEquals("object", rt.search("q").items.single().id)
        }
    }

    @Test fun aWebViewBackendWithoutProxiesIsReportedAsAWiringBug() = runTest {
        val code = """globalThis.extension = { async search() { await webview.load({ url: "https://example.org/" }); return { items: [] }; } };"""
        ExtensionRuntime.load(VerifiedExtension(webViewManifest(), code), { error("unused") }, MemoryStore(), webView = FakeWebViewBackend()).use { rt ->
            val e = assertFails { rt.search("q") }
            assertTrue("no WebView proxies" in e.message.orEmpty(), e.message)
        }
    }

    @Test fun headlessLoadCapturesHtmlScriptInterceptedAndCapsTimeout() = runTest {
        val fake = FakeWebViewBackend(
            onLoadHeadless = { _, _, req, _, _ ->
                WebViewLoadOutcome(
                    result = WebViewResult(
                        url = "https://evil.org/redirect",
                        html = "<div id='ready'>ok</div>",
                        scriptResult = "extracted-token",
                        intercepted = listOf(
                            InterceptedRequest("https://cdn.example.org/master.m3u8"),
                            InterceptedRequest("https://evil.org/ad.m3u8"),
                        ),
                        userAgent = "CustomAgent/1.0",
                    ),
                    cookies = listOf(
                        WebViewCookie("cf_clearance", "v1", "example.org", secure = true),
                        WebViewCookie("leak", "no", "evil.org"),
                    ),
                    userAgent = "CustomAgent/1.0",
                )
            },
        )
        val seenHeaders = mutableListOf<Map<String, String>>()
        val http = HttpFetcher { req ->
            seenHeaders += req.headers
            HttpResponse(req.url, 200, emptyMap(), "ok")
        }
        val code = """
            globalThis.extension = {
              async search() {
                const res = await webview.load("https://example.org/app", {
                  headers: { "X-Custom": "1" },
                  waitForSelector: "#ready",
                  script: "window.__token",
                  intercept: [".m3u8"],
                  timeoutMillis: 999999,
                });
                await http.get("https://example.org/api");
                const jar = webview.cookies("https://example.org/api");
                const ua = webview.userAgent();
                webview.clearCookies();
                const afterClear = webview.cookies("https://example.org/api");
                return {
                  items: [{
                    id: res.scriptResult + "|" + res.intercepted.length + "|" + res.intercepted[0].url + "|" + jar.length + "|" + ua + "|" + afterClear.length + "|" + res.url,
                    type: "video",
                    title: res.html,
                    url: "https://example.org/v",
                  }],
                };
              },
            };
        """
        ExtensionRuntime.load(
            VerifiedExtension(webViewManifest(), code),
            http,
            MemoryStore(),
            callTimeoutMillis = 5_000L,
            webView = fake,
            webViewProxies = proxies,
        ).use { rt ->
            val item = rt.search("q").items.single()
            assertEquals("extracted-token|1|https://cdn.example.org/master.m3u8|1|CustomAgent/1.0|0|https://example.org/app", item.id)
            assertEquals("<div id='ready'>ok</div>", item.title)
            assertEquals(5_000L, fake.headlessCalls.single().request.timeoutMillis)
            assertEquals("cf_clearance=v1", seenHeaders.single()["Cookie"])
            assertEquals("CustomAgent/1.0", seenHeaders.single()["User-Agent"])
        }
    }

    @Test fun webViewRejectsDisallowedUrlsSchemesAndUserInfo() = runTest {
        val fake = FakeWebViewBackend()
        val code = """
            globalThis.extension = {
              async search(q) {
                if (q === "cookies") return { items: [{ id: String(webview.cookies("https://evil.org/").length), type: "video", title: "t", url: "https://example.org" }] };
                await webview.load(q);
                return { items: [] };
              },
            };
        """
        ExtensionRuntime.load(VerifiedExtension(webViewManifest(), code), { error("unused") }, MemoryStore(), webView = fake, webViewProxies = proxies).use { rt ->
            for (bad in listOf(
                "https://evil.org/",
                "https://evil-example.org/",
                "file:///etc/passwd",
                "javascript:alert(1)",
                "data:text/html,hi",
                "about:blank",
                "https://example.org@evil.org/",
            )) {
                val ex = assertFails { rt.search(bad) }
                assertTrue("webview" in ex.message.orEmpty())
            }
            val cookieEx = assertFails { rt.search("cookies") }
            assertTrue("webview" in cookieEx.message.orEmpty())
            assertEquals(0, fake.headlessCalls.size)
        }
    }

    @Test fun webViewPolicySupportsRegexAndSubstringsAndSanitizesStorageNames() {
        val policy = WebViewPolicy("ext/id/../evil", listOf("example.org"), exactHosts = listOf("nas"))
        assertTrue(policy.isUrlAllowed("https://sub.example.org/v"))
        assertTrue(policy.isUrlAllowed("http://nas:8096/"))
        assertFalse(policy.isUrlAllowed("http://sub.nas:8096/"))
        assertTrue(policy.isBlankUrl("ABOUT:BLANK"))
        assertTrue(policy.matchesIntercept("https://example.org/master.M3U8", listOf(".m3u8")))
        assertTrue(policy.matchesIntercept("https://example.org/video.mpd?x=1", listOf("/\\.mpd(\\?|$)/i")))
        assertFalse(policy.matchesIntercept("https://evil.org/master.m3u8", listOf(".m3u8")))
        // A catastrophically backtracking pattern gives up within its time budget instead of hanging
        assertFalse(policy.matchesIntercept("https://example.org/" + "a".repeat(64) + "!", listOf("/(a+)+$/")))
        assertFalse(policy.isCookieAllowed(WebViewCookie("", "v", "example.org")))
        assertFalse(policy.isCookieAllowed(WebViewCookie("k", "v", "evil.org")))

        val sanitized = sanitizedExtensionStorageName("ext/id/../evil")
        assertFalse('/' in sanitized || ".." in sanitized)
    }

    @Test fun interactiveSessionSyncsClearedCookiesIsolatesExtensionsAndCleansOnUninstall() = runTest {
        val cacheDir = tempDirectory("tyba-apiv39-cache")
        try {
            val keys = Keys()
            val m1 = webViewManifest(webViewUrl = "https://example.org/login")
            val m2 = webViewManifest().copy(id = "other.ext", name = "Other", domains = listOf("other.org"))
            val code = """
                globalThis.extension = {
                  async search() {
                    const r = await http.get("https://example.org/feed");
                    return { items: [{ id: r.body, type: "video", title: "ok", url: "https://example.org/v" }] };
                  },
                };
            """.trimIndent()
            val otherCode = """
                globalThis.extension = {
                  async search() {
                    const r = await http.get("https://other.org/feed");
                    return { items: [{ id: r.body, type: "video", title: "ok", url: "https://other.org/v" }] };
                  },
                };
            """.trimIndent()

            var nextCookies = listOf(
                WebViewCookie("session", "abc", "example.org", secure = true),
                WebViewCookie("evil", "leak", "evil.org"),
            )
            var nextUa = "InteractiveUA/1.0"
            var cancelNext = false
            val fake = FakeWebViewBackend(
                onOpenInteractive = { _, _, _, _, _, _ ->
                    WebViewSessionSnapshot(cookies = nextCookies, userAgent = nextUa, cancelled = cancelNext)
                },
            )
            val seenByExt = mutableMapOf<String, Map<String, String>>()
            val db = testDatabase()
            val lib = testGraph(
                db = db,
                extensionHttp = HttpFetcher { req ->
                    seenByExt[req.url] = req.headers
                    HttpResponse(req.url, 200, emptyMap(), "ok")
                },
                webView = fake,
            ).let {
                TestGraph(
                    db = db,
                    extensionHttp = it.extensionHttp,
                    scope = it.scope,
                    cacheDir = cacheDir,
                    webView = fake,
                )
            }
            val m1Bytes = lenientJson.encodeToString(m1).encodeToByteArray()
            val c1Bytes = code.encodeToByteArray()
            val m2Bytes = lenientJson.encodeToString(m2).encodeToByteArray()
            val c2Bytes = otherCode.encodeToByteArray()
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", kotlin.io.encoding.Base64.encode(keys.public))))
            db.extensions().upsertInstalled(InstalledExtension(m1.id, "https://r/index.json", m1.name, m1.version, m1Bytes.decodeToString(), code, keys.sign(m1Bytes, c1Bytes), 0))
            db.extensions().upsertInstalled(InstalledExtension(m2.id, "https://r/index.json", m2.name, m2.version, m2Bytes.decodeToString(), otherCode, keys.sign(m2Bytes, c2Bytes), 0))

            // Open interactive session for m1
            val snap1 = lib.extensions.openInteractiveWebView(m1.id)
            assertFalse(snap1.cancelled)
            assertEquals("https://example.org/login", fake.interactiveCalls.single().url)
            assertEquals(listOf(WebViewCookie("session", "abc", "example.org", secure = true)), lib.prefs.prefValue(webViewCookiesPref(m1.id)))
            assertEquals("InteractiveUA/1.0", lib.prefs.prefValue(webViewUserAgentPref(m1.id)))

            // Verify backupSectionOf excludes WebView cookies/UA from backups and sync
            assertNull(backupSectionOf(webViewCookiesPref(m1.id).key))
            assertNull(backupSectionOf(webViewUserAgentPref(m1.id).key))

            // http.fetch on m1 receives synced cookie & UA; m2 stays isolated
            lib.sourceCalls.callSource(m1.id) { it.search("q") }
            lib.sourceCalls.callSource(m2.id) { it.search("q") }
            assertEquals("session=abc", seenByExt["https://example.org/feed"]?.get("Cookie"))
            assertEquals("InteractiveUA/1.0", seenByExt["https://example.org/feed"]?.get("User-Agent"))
            assertNull(seenByExt["https://other.org/feed"]?.get("Cookie"))
            assertNull(seenByExt["https://other.org/feed"]?.get("User-Agent"))

            // Cancelled session keeps previous cookies/UA intact
            cancelNext = true
            nextCookies = emptyList()
            lib.extensions.openInteractiveWebView(m1.id)
            assertEquals(1, lib.prefs.prefValue(webViewCookiesPref(m1.id)).size)

            // Clearing cookies inside interactive WebView removes them from the jar
            cancelNext = false
            nextCookies = emptyList()
            nextUa = "InteractiveUA/2.0"
            lib.extensions.openInteractiveWebView(m1.id)
            assertTrue(lib.prefs.prefValue(webViewCookiesPref(m1.id)).isEmpty())
            assertEquals("InteractiveUA/2.0", lib.prefs.prefValue(webViewUserAgentPref(m1.id)))

            // clearWebViewSession & uninstall wipe everything
            lib.extensions.clearWebViewSession(m1.id)
            assertNull(lib.prefs.prefValue(webViewUserAgentPref(m1.id)))
            assertTrue(m1.id in fake.clearedIds)

            lib.extensions.uninstall(m2.id)
            assertTrue(m2.id in fake.clearedIds)
            assertTrue(lib.prefs.prefValue(webViewCookiesPref(m2.id)).isEmpty())

            // Null opts on webview.load does not throw TypeError, and default FakeWebViewBackend handles headless/interactive calls
            val defaultFake = FakeWebViewBackend()
            val nullOptsCode = """
                globalThis.extension = {
                  async search() {
                    const r = await webview.load("https://example.org/p", null);
                    return { items: [{ id: r.url, type: "video", title: r.html, url: r.url }] };
                  },
                };
            """.trimIndent()
            ExtensionRuntime.load(VerifiedExtension(m1, nullOptsCode), { error("unused") }, MemoryStore(), webView = defaultFake, webViewProxies = proxies).use { rt ->
                val page = rt.search("q")
                assertEquals("https://example.org/p", page.items.single().id)
            }
            proxies.open(WebViewPolicy(m1.id, listOf("example.org"))).use { proxy ->
                val snap = defaultFake.openInteractive(WebViewPolicy(m1.id, listOf("example.org")), proxy, "https://example.org", "T", emptyList(), cacheDir)
                assertFalse(snap.cancelled)
            }

            // Explicit URL & error branches on openInteractiveWebView
            val explicitSnap = lib.extensions.openInteractiveWebView(m1.id, "https://example.org/explicit")
            assertFalse(explicitSnap.cancelled)
            assertFails { lib.extensions.openInteractiveWebView("missing.ext") }
            fake.available = false
            assertFails { lib.extensions.openInteractiveWebView(m1.id) }
            fake.available = true
            lib.extensions.removeRepo("https://r/index.json")
        } finally {
            cacheDir.deleteTree()
        }
    }
}
