package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_700_000_000_000L

private val PAGES_AND_STREAMS = """
globalThis.extension = {
  async pages(id) {
    return { images: [{ url: "https://example.org/" + id + "/1.png" }], headers: { Referer: "https://example.org/" } };
  },
  async streams(id) {
    return {
      streams: [{ url: "https://example.org/" + id + ".mp4", kind: "progressive" }],
      subtitles: [{ url: "https://example.org/" + id + ".vtt", language: "en" }],
      playerHeaders: { Referer: "https://example.org/" },
    };
  },
  async detail(id) {
    return { item: { id, type: "video", title: "t", url: "https://example.org/" + id } };
  },
};
""".trimIndent()

private val EXPLICIT_HEADERS = """
globalThis.extension = {
  async pages(id) {
    return { images: [{ url: "https://example.org/" + id + "/1.png" }], headers: { Referer: "https://example.org/", cookie: "ext=1", "user-agent": "ExtUA" } };
  },
  async streams(id) {
    return { streams: [{ url: "https://example.org/" + id + ".mp4", kind: "progressive" }], playerHeaders: { Referer: "https://example.org/", cookie: "ext=1", "user-agent": "ExtUA" } };
  },
  async detail(id) {
    return { item: { id, type: "video", title: "t", url: "https://example.org/" + id } };
  },
};
""".trimIndent()

private fun webViewManifest(
    id: String = "test.ext",
    domains: List<String> = listOf("example.org"),
    capabilities: Set<Capability> = setOf(Capability.SEARCH, Capability.WEBVIEW),
    userDomains: Boolean = false,
    settings: List<SettingSpec> = emptyList(),
): Manifest = manifest(domains = domains, userDomains = userDomains).copy(
    id = id,
    name = id,
    capabilities = capabilities,
    settings = settings,
)

private suspend fun TestGraph.install(keys: Keys, vararg extensions: Pair<Manifest, String>) {
    val repo = "https://repo.test/index.json"
    db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
    for ((m, code) in extensions) {
        val mb = lenientJson.encodeToString(m).encodeToByteArray()
        val cb = code.encodeToByteArray()
        db.extensions().upsertInstalled(InstalledExtension(m.id, repo, m.name, m.version, mb.decodeToString(), code, keys.sign(mb, cb)))
    }
}

private fun graph(): TestGraph = testGraph(
    db = testDatabase(),
    extensionHttp = HttpFetcher { req -> HttpResponse(req.url, 200, emptyMap(), "{}") },
    clock = { NOW },
)

class WebViewSessionHeadersTest {
    @Test fun sourceExtensionIdIgnoresBuiltInSourcesAndKeepsTheOwningExtension() {
        assertEquals("test.ext", extensionIdOfSource("test.ext"))
        assertEquals("test.ext", extensionIdOfSource("test.ext#main"))
        assertNull(extensionIdOfSource(null))
        assertNull(extensionIdOfSource(""))
        assertNull(extensionIdOfSource(RSS_SOURCE))
        assertNull(extensionIdOfSource(LOCAL_SOURCE))
    }

    @Test fun lookupIsAllowlistedAndIsolatedAcrossExtensionsAndHosts() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            val a = webViewManifest(id = "a.ext", domains = listOf("example.org"))
            val b = webViewManifest(id = "b.ext", domains = listOf("other.org"))
            val noWeb = webViewManifest(id = "plain.ext", domains = listOf("plain.org"), capabilities = setOf(Capability.SEARCH))
            lib.install(keys, a to "globalThis.extension = {};", b to "globalThis.extension = {};", noWeb to "globalThis.extension = {};")
            lib.prefs.set(
                webViewCookiesPref("a.ext"),
                listOf(
                    WebViewCookie("sid", "a", "example.org", "/"),
                    WebViewCookie("path", "only-a", "example.org", "/a"),
                    WebViewCookie("other", "leak", "other.org", "/"),
                    WebViewCookie("old", "expired", "example.org", "/", expiresAtMillis = NOW - 1),
                ),
            )
            lib.prefs.set(webViewUserAgentPref("a.ext"), "AgentA/1")
            lib.prefs.set(webViewCookiesPref("b.ext"), listOf(WebViewCookie("sid", "b", "other.org", "/")))
            lib.prefs.set(webViewUserAgentPref("b.ext"), "AgentB/1")
            lib.prefs.set(webViewCookiesPref("plain.ext"), listOf(WebViewCookie("sid", "p", "plain.org", "/")))
            lib.prefs.set(webViewUserAgentPref("plain.ext"), "AgentPlain/1")

            assertEquals(
                mapOf("Cookie" to "sid=a; path=only-a", "User-Agent" to "AgentA/1"),
                lib.extensions.webViewSessionHeaders("a.ext", listOf("https://example.org/a/1.png")),
            )
            assertEquals(
                mapOf("Cookie" to "sid=a", "User-Agent" to "AgentA/1"),
                lib.extensions.webViewSessionHeaders("a.ext", listOf("https://cdn.example.org/b.png")),
            )
            assertEquals(
                mapOf("Cookie" to "sid=b", "User-Agent" to "AgentB/1"),
                lib.extensions.webViewSessionHeaders("b.ext", listOf("https://other.org/x")),
            )
            assertTrue(lib.extensions.webViewSessionHeaders("a.ext", listOf("https://other.org/x")).isEmpty())
            assertTrue(lib.extensions.webViewSessionHeaders("b.ext", listOf("https://example.org/x")).isEmpty())
            assertTrue(lib.extensions.webViewSessionHeaders("a.ext", listOf("https://evil.org/x")).isEmpty())
            assertTrue(lib.extensions.webViewSessionHeaders("a.ext", listOf("file:///tmp/a.png")).isEmpty())
            assertTrue(lib.extensions.webViewSessionHeaders("plain.ext", listOf("https://plain.org/x")).isEmpty())
            assertTrue(lib.extensions.webViewSessionHeaders("missing.ext", listOf("https://example.org/x")).isEmpty())
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun multiUrlMergeOnlyUsesCookiesMatchingEveryAllowedUrl() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(keys, webViewManifest() to "globalThis.extension = {};")
            lib.prefs.set(
                webViewCookiesPref("test.ext"),
                listOf(
                    WebViewCookie("global", "1", "example.org", "/"),
                    WebViewCookie("onlyA", "2", "example.org", "/a"),
                ),
            )
            lib.prefs.set(webViewUserAgentPref("test.ext"), "AgentA/1")
            assertEquals(
                mapOf("Cookie" to "global=1", "User-Agent" to "AgentA/1"),
                lib.extensions.webViewSessionHeaders(
                    "test.ext",
                    listOf("https://example.org/a/1.png", "https://cdn.example.org/b.png"),
                ),
            )
            assertTrue(
                lib.extensions.webViewSessionHeaders(
                    "test.ext",
                    listOf("https://example.org/a/1.png", "https://evil.org/b.png"),
                ).isEmpty(),
            )
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun explicitRequestHeadersWinCaseInsensitively() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(keys, webViewManifest() to "globalThis.extension = {};")
            lib.prefs.set(webViewCookiesPref("test.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("test.ext"), "AgentA/1")
            assertTrue(lib.extensions.webViewSessionHeaders("test.ext", listOf("https://example.org/x"), listOf("Cookie")).none { it.key.equals("Cookie", true) })
            assertEquals(
                mapOf("User-Agent" to "AgentA/1"),
                lib.extensions.webViewSessionHeaders("test.ext", listOf("https://example.org/x"), listOf("cookie")),
            )
            assertEquals(
                mapOf("Cookie" to "sid=a"),
                lib.extensions.webViewSessionHeaders("test.ext", listOf("https://example.org/x"), listOf("user-agent")),
            )
            assertTrue(lib.extensions.webViewSessionHeaders("test.ext", listOf("https://example.org/x"), listOf("COOKIE", "USER-AGENT")).isEmpty())
            // The Pages/Streams merge keeps the extension's explicit values and casing.
            val merged = lib.extensions.mergeWebViewSessionHeaders(
                "test.ext",
                mapOf("cookie" to "ext=1", "User-Agent" to "ExtUA"),
                listOf("https://example.org/x"),
            )
            assertEquals(mapOf("cookie" to "ext=1", "User-Agent" to "ExtUA"), merged)
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun policyIncludesUserGrantsAndServerHostsExactAndDomain() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            val m = webViewManifest(
                id = "local.ext",
                domains = emptyList(),
                userDomains = true,
                settings = listOf(SettingSpec("srv", "server")),
            )
            lib.install(keys, m to "globalThis.extension = {};")
            lib.db.extensions().addGrants(listOf(Grant("local.ext", "granted.test")))
            lib.db.settings().put(Setting(extensionSettingKey("local.ext", "srv"), "http://nas:8096"))
            lib.prefs.set(
                webViewCookiesPref("local.ext"),
                listOf(
                    WebViewCookie("grant", "1", "granted.test", "/"),
                    WebViewCookie("exact", "2", "nas", "/"),
                    WebViewCookie("evil", "3", "evil.test", "/"),
                ),
            )
            lib.prefs.set(webViewUserAgentPref("local.ext"), "AgentLocal/1")
            assertEquals(
                mapOf("Cookie" to "grant=1", "User-Agent" to "AgentLocal/1"),
                lib.extensions.webViewSessionHeaders("local.ext", listOf("https://sub.granted.test/x")),
            )
            assertEquals(
                mapOf("Cookie" to "exact=2", "User-Agent" to "AgentLocal/1"),
                lib.extensions.webViewSessionHeaders("local.ext", listOf("http://nas:8096/x")),
            )
            assertTrue(lib.extensions.webViewSessionHeaders("local.ext", listOf("http://sub.nas:8096/x")).isEmpty())
            assertTrue(lib.extensions.webViewSessionHeaders("local.ext", listOf("https://evil.test/x")).isEmpty())
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun pagesMergeAtReadTimeAndExplicitHeadersWin() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(
                keys,
                webViewManifest(id = "test.ext") to PAGES_AND_STREAMS,
                webViewManifest(id = "explicit.ext") to EXPLICIT_HEADERS,
            )
            lib.prefs.set(webViewCookiesPref("test.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("test.ext"), "AgentA/1")
            val merged = lib.seriesRepository.chapterPages("test.ext", "c1")
            assertEquals("https://example.org/c1/1.png", merged.images.single().url)
            assertEquals(mapOf("Referer" to "https://example.org/", "Cookie" to "sid=a", "User-Agent" to "AgentA/1"), merged.headers)

            // Merged headers are read-time only: clearing the session does not resurrect them from the page cache.
            lib.extensions.clearWebViewSession("test.ext")
            val afterClear = lib.seriesRepository.chapterPages("test.ext", "c1")
            assertEquals(mapOf("Referer" to "https://example.org/"), afterClear.headers)

            lib.prefs.set(webViewCookiesPref("explicit.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("explicit.ext"), "AgentA/1")
            val explicit = lib.seriesRepository.chapterPages("explicit.ext", "c1")
            assertEquals(mapOf("Referer" to "https://example.org/", "cookie" to "ext=1", "user-agent" to "ExtUA"), explicit.headers)
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun streamHeadersMergeAtReadTimeWithExplicitOverrideAndNoMergeForNonWebView() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(
                keys,
                webViewManifest(id = "test.ext") to PAGES_AND_STREAMS,
                webViewManifest(id = "explicit.ext", domains = listOf("explicit.org")) to EXPLICIT_HEADERS,
                webViewManifest(id = "plain.ext", domains = listOf("plain.org"), capabilities = setOf(Capability.SEARCH)) to PAGES_AND_STREAMS,
            )
            fun item(source: String, id: String) = PlayItem(source, id, ContentType.VIDEO, "t", "https://example.org/$id")

            lib.prefs.set(webViewCookiesPref("test.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("test.ext"), "AgentA/1")
            val merged = lib.streams.resolveMedia(item("test.ext", "c1"), forDownload = true)
            assertEquals(mapOf("Referer" to "https://example.org/", "Cookie" to "sid=a", "User-Agent" to "AgentA/1"), merged.streams.playerHeaders)
            lib.extensions.clearWebViewSession("test.ext")
            val afterClear = lib.streams.resolveMedia(item("test.ext", "c1"), forDownload = true)
            assertEquals(mapOf("Referer" to "https://example.org/"), afterClear.streams.playerHeaders)

            lib.prefs.set(webViewCookiesPref("explicit.ext"), listOf(WebViewCookie("sid", "a", "explicit.org", "/")))
            lib.prefs.set(webViewUserAgentPref("explicit.ext"), "AgentA/1")
            val explicit = lib.streams.resolveMedia(item("explicit.ext", "c1"), forDownload = true)
            assertEquals(mapOf("Referer" to "https://example.org/", "cookie" to "ext=1", "user-agent" to "ExtUA"), explicit.streams.playerHeaders)

            // A source without Capability.WEBVIEW never merges its saved session headers, even for its own domain.
            lib.prefs.set(webViewCookiesPref("plain.ext"), listOf(WebViewCookie("sid", "p", "plain.org", "/")))
            lib.prefs.set(webViewUserAgentPref("plain.ext"), "AgentPlain/1")
            val plainPages = lib.seriesRepository.chapterPages("plain.ext", "c1")
            assertEquals(mapOf("Referer" to "https://example.org/"), plainPages.headers)
            val plainStreams = lib.streams.resolveMedia(item("plain.ext", "c1"), forDownload = true)
            assertEquals(mapOf("Referer" to "https://example.org/"), plainStreams.streams.playerHeaders)
        } finally {
            lib.scope.cancel()
        }
    }
}
