package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.cacheKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fetchTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

private val MIXED_HOST_STREAMS = """
globalThis.extension = {
  async streams(id) {
    return {
      streams: [{ url: "https://example.org/" + id + ".mp4", kind: "progressive" }],
      subtitles: [{ url: "https://other.org/" + id + ".vtt", language: "en" }],
      playerHeaders: { "User-Agent": "Explicit/1" },
    };
  },
  async detail(id) {
    return { item: { id, type: "video", title: "t", url: "https://example.org/" + id } };
  },
};
""".trimIndent()

private val BOOK_SESSION = """
globalThis.extension = {
  async book(id) {
    return { epub: "https://example.org/" + id + ".epub", headers: { Referer: "https://example.org/" } };
  },
};
""".trimIndent()

private val BOOK_EXPLICIT_HEADERS = """
globalThis.extension = {
  async book(id) {
    return { epub: "https://example.org/" + id + ".epub", headers: { Referer: "https://example.org/", cookie: "ext=1", "user-agent": "ExtUA" } };
  },
};
""".trimIndent()

private val HTML_BOOK_SESSION = """
globalThis.extension = {
  async book(id) {
    return { html: '<h1>Hello</h1><img src="pic.png"/>', baseUrl: "https://example.org/b/", headers: { Referer: "https://example.org/" } };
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
            assertEquals(
                mapOf("User-Agent" to "AgentA/1"),
                lib.extensions.webViewSessionHeaders("test.ext", listOf("https://example.org/x"), listOf("Cookie")),
            )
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

    @Test fun mixedStreamAndSubtitleHostsKeepExplicitHeadersAndResolveCookiesPerUrl() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(
                keys,
                webViewManifest(domains = listOf("example.org", "other.org")) to MIXED_HOST_STREAMS,
            )
            lib.prefs.set(webViewCookiesPref("test.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("test.ext"), "SessionAgent/1")
            val item = PlayItem("test.ext", "c1", ContentType.VIDEO, "t", "https://example.org/c1")
            val headers = lib.streams.resolveMedia(item, forDownload = true).streams.playerHeaders
            assertTrue(headers is ExtensionRequestHeaders)
            assertEquals(mapOf("User-Agent" to "Explicit/1"), headers)
            assertEquals(
                mapOf("User-Agent" to "Explicit/1", "Cookie" to "sid=a"),
                requestHeadersFor("https://example.org/c1.mp4", headers),
            )
            assertEquals(mapOf("User-Agent" to "Explicit/1"), requestHeadersFor("https://other.org/c1.vtt", headers))
            assertEquals(mapOf("User-Agent" to "Explicit/1"), requestHeadersFor("https://evil.org/c1.mp4", headers))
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
                webViewManifest(id = "explicit.ext", domains = listOf("example.org")) to EXPLICIT_HEADERS,
                webViewManifest(id = "plain.ext", domains = listOf("example.org"), capabilities = setOf(Capability.SEARCH)) to PAGES_AND_STREAMS,
            )
            fun item(source: String, id: String) = PlayItem(source, id, ContentType.VIDEO, "t", "https://example.org/$id")

            lib.prefs.set(webViewCookiesPref("test.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("test.ext"), "AgentA/1")
            val merged = lib.streams.resolveMedia(item("test.ext", "c1"), forDownload = true)
            assertEquals(mapOf("Referer" to "https://example.org/", "Cookie" to "sid=a", "User-Agent" to "AgentA/1"), merged.streams.playerHeaders)
            lib.extensions.clearWebViewSession("test.ext")
            val afterClear = lib.streams.resolveMedia(item("test.ext", "c1"), forDownload = true)
            assertEquals(mapOf("Referer" to "https://example.org/"), afterClear.streams.playerHeaders)

            lib.prefs.set(webViewCookiesPref("explicit.ext"), listOf(WebViewCookie("sid", "a", "example.org", "/")))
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

    @Test fun redirectsReResolveSessionHeadersPerHopAndPreserveExplicitOnes() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(keys, webViewManifest(domains = listOf("example.org", "cdn.example.org")) to "globalThis.extension = {};")
            lib.prefs.set(
                webViewCookiesPref("test.ext"),
                listOf(
                    WebViewCookie("a", "1", "example.org", "/a"),
                    WebViewCookie("cdn", "2", "cdn.example.org", "/"),
                ),
            )
            lib.prefs.set(webViewUserAgentPref("test.ext"), "AgentA/1")
            val headers = lib.extensions.mergeWebViewSessionHeaders(
                "test.ext",
                mapOf("Referer" to "https://example.org/"),
                listOf("https://example.org/a/1"),
            )
            assertTrue(headers is ExtensionRequestHeaders)
            val seen = mutableMapOf<String, Map<String, String?>>()
            val http = HttpClient(
                MockEngine { req ->
                    val url = req.url.toString()
                    seen[url] = mapOf(
                        "Cookie" to req.headers[HttpHeaders.Cookie],
                        "User-Agent" to req.headers[HttpHeaders.UserAgent],
                        "Referer" to req.headers[HttpHeaders.Referrer],
                    )
                    when (url) {
                        "https://example.org/a/1" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://cdn.example.org/b"))
                        "https://cdn.example.org/b" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.org/c"))
                        else -> respond("ok", HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, "2"))
                    }
                },
            )
            val part = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "webview-fetch-${Random.nextLong()}.part"
            try {
                assertEquals(2L, fetchTo(http, "https://example.org/a/1", headers, part))
                assertEquals("a=1", seen.getValue("https://example.org/a/1")["Cookie"])
                assertEquals("AgentA/1", seen.getValue("https://example.org/a/1")["User-Agent"])
                assertEquals("https://example.org/", seen.getValue("https://example.org/a/1")["Referer"])
                assertEquals("cdn=2", seen.getValue("https://cdn.example.org/b")["Cookie"])
                assertEquals("AgentA/1", seen.getValue("https://cdn.example.org/b")["User-Agent"])
                assertEquals("https://example.org/", seen.getValue("https://cdn.example.org/b")["Referer"])
                assertNull(seen.getValue("https://evil.org/c")["Cookie"])
                assertNull(seen.getValue("https://evil.org/c")["User-Agent"])
                assertEquals("https://example.org/", seen.getValue("https://evil.org/c")["Referer"])
                assertFalse(seen.keys.any { it.contains("evil.org") && seen.getValue(it)["Cookie"] != null })
            } finally {
                FileSystem.SYSTEM.delete(part, mustExist = false)
                FileSystem.SYSTEM.delete((part.toString() + ".total").toPath(), mustExist = false)
            }
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun bookContentMergesSessionHeadersAtReadTimeAndExplicitWins() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(
                keys,
                webViewManifest(id = "book.ext") to BOOK_SESSION,
                webViewManifest(id = "bookx.ext") to BOOK_EXPLICIT_HEADERS,
            )
            lib.prefs.set(webViewCookiesPref("book.ext"), listOf(WebViewCookie("sid", "b", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("book.ext"), "AgentBook/1")
            assertEquals(
                mapOf("Referer" to "https://example.org/", "Cookie" to "sid=b", "User-Agent" to "AgentBook/1"),
                lib.streams.bookContent("book.ext", "e1").headers,
            )
            lib.extensions.clearWebViewSession("book.ext")
            assertEquals(mapOf("Referer" to "https://example.org/"), lib.streams.bookContent("book.ext", "e1").headers)
            lib.prefs.set(webViewCookiesPref("bookx.ext"), listOf(WebViewCookie("sid", "b", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("bookx.ext"), "AgentBook/1")
            assertEquals(
                mapOf("Referer" to "https://example.org/", "cookie" to "ext=1", "user-agent" to "ExtUA"),
                lib.streams.bookContent("bookx.ext", "e1").headers,
            )
        } finally {
            lib.scope.cancel()
        }
    }

    @Test fun openingAnHtmlBookDoesNotPersistSessionHeadersAndEpubFetchesUseThem() = runTest {
        val keys = Keys()
        val lib = graph()
        try {
            lib.install(keys, webViewManifest(id = "html.ext") to HTML_BOOK_SESSION)
            lib.prefs.set(webViewCookiesPref("html.ext"), listOf(WebViewCookie("sid", "h", "example.org", "/")))
            lib.prefs.set(webViewUserAgentPref("html.ext"), "AgentHtml/1")
            lib.localBooks.open("html.ext", "h1").use { book ->
                val image = book.image("https://example.org/b/pic.png") as BookImage.Url
                assertEquals(mapOf("Referer" to "https://example.org/"), image.headers)
            }
            val cacheMeta = lib.cacheDir / "books" / "${cacheKey("html.ext", "h1")}.json"
            val stored = FileSystem.SYSTEM.read(cacheMeta) { readUtf8() }
            assertFalse(stored.contains("Cookie", ignoreCase = true))
            assertFalse(stored.contains("User-Agent", ignoreCase = true))
            assertFalse(stored.contains("sid=h"))
            assertFalse(stored.contains("AgentHtml"))
            lib.extensions.clearWebViewSession("html.ext")
            lib.localBooks.open("html.ext", "h1").use { book ->
                val image = book.image("https://example.org/b/pic.png") as BookImage.Url
                assertEquals(mapOf("Referer" to "https://example.org/"), image.headers)
            }
        } finally {
            lib.scope.cancel()
        }

        val epubKeys = Keys()
        val seen = mutableListOf<Map<String, String?>>()
        val http = HttpClient(
            MockEngine { req ->
                seen += mapOf(
                    "Cookie" to req.headers[HttpHeaders.Cookie],
                    "User-Agent" to req.headers[HttpHeaders.UserAgent],
                    "Referer" to req.headers[HttpHeaders.Referrer],
                )
                val bytes = testEpub()
                respond(bytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, bytes.size.toString()))
            },
        )
        val epubLib = testGraph(
            db = testDatabase(),
            http = http,
            extensionHttp = HttpFetcher { req -> HttpResponse(req.url, 200, emptyMap(), "{}") },
            clock = { NOW },
        )
        try {
            epubLib.install(
                epubKeys,
                webViewManifest(id = "epub.ext") to BOOK_SESSION,
            )
            epubLib.prefs.set(webViewCookiesPref("epub.ext"), listOf(WebViewCookie("sid", "e", "example.org", "/")))
            epubLib.prefs.set(webViewUserAgentPref("epub.ext"), "AgentEpub/1")
            epubLib.localBooks.open("epub.ext", "e1").close()
            assertEquals(1, seen.size)
            assertEquals("sid=e", seen.single()["Cookie"])
            assertEquals("AgentEpub/1", seen.single()["User-Agent"])
            assertEquals("https://example.org/", seen.single()["Referer"])
        } finally {
            epubLib.scope.cancel()
        }
    }
}
