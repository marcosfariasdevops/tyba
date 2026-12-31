package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import kotlinx.coroutines.test.runTest
import okio.Path
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Recording an extension whose pages a web engine loads: what the engine brings back stays out of the file, and the replay needs no engine. */
class WebViewRecordTest {
    private val noHttp = HttpFetcher { error("unused") }

    private fun extension(code: String) = VerifiedExtension(
        Manifest("test.wv", "WebView", "1.0.0", "2.7.0", listOf("example.org"), setOf(Capability.STREAMS, Capability.CHAT, Capability.WEBVIEW), audience = Audience.GENERAL),
        code,
    )

    private class Engine(
        override val available: Boolean = true,
        private val load: suspend (WebViewRequest, List<WebViewCookie>) -> WebViewLoadOutcome,
    ) : WebViewBackend {
        val dirs = mutableListOf<File>()
        val ids = mutableListOf<String>()
        val cleared = mutableListOf<String>()

        override suspend fun loadHeadless(policy: WebViewPolicy, proxy: WebViewProxy, request: WebViewRequest, cookies: List<WebViewCookie>, storageDir: Path): WebViewLoadOutcome {
            dirs += storageDir.toFile()
            ids += policy.extensionId
            storageDir.toFile().resolve("cookies.sqlite").writeText("session")
            return load(request, cookies)
        }

        override suspend fun openInteractive(policy: WebViewPolicy, proxy: WebViewProxy, url: String, title: String, cookies: List<WebViewCookie>, storageDir: Path): WebViewSessionSnapshot = error("unused")

        override suspend fun clearStorage(extensionId: String, storageDir: Path) {
            cleared += extensionId
        }
    }

    private fun page(request: WebViewRequest, html: String = "", cookies: List<WebViewCookie> = emptyList(), intercepted: List<InterceptedRequest> = emptyList()) = WebViewLoadOutcome(WebViewResult(url = request.url, html = html, intercepted = intercepted, userAgent = "Engine/1"), cookies, "Engine/1")

    private val oneLoad = extension("""globalThis.extension = { async streams(id) { const p = await webview.load("https://example.org/" + id); return { streams: [{ url: p.url, kind: "hls" }] }; } };""")

    @Test fun cookiesOfTheEngineAreHiddenWhateverTheirName() = runTest {
        val ext = extension(
            """globalThis.extension = { async streams(id) {
                 const page = await webview.load("https://example.org/watch");
                 const token = /token=([^"]+)/.exec(page.html)[1];
                 const api = await http.get("https://example.org/api?t=" + encodeURIComponent(token));
                 return { streams: [{ url: "https://example.org/" + api.body, kind: "hls" }] };
               } };""",
        )
        val engine = Engine { request, _ ->
            page(request, """<a href="?token=clear/ance+1">""", listOf(WebViewCookie("cf_clearance", "clear/ance+1", "example.org", httpOnly = true), WebViewCookie("lang", "pt", "example.org")))
        }
        val http = HttpFetcher { req ->
            assertEquals("cf_clearance=clear/ance+1; lang=pt", req.headers["Cookie"])
            HttpResponse(req.url, 200, emptyMap(), "a.m3u8", listOf("cf_clearance=rotated-value-2; Path=/"))
        }
        val saved = json.encodeToString(record(ext, "streams", listOf("v1"), http, webView = engine))
        for (secret in listOf("clear/ance", "clear%2Fance", "rotated-value-2")) assertFalse(secret in saved, saved)
        assertTrue("\"pt\"" in saved, "a short value is no token")
        replay(ext, json.decodeFromString<Recording>(saved))
    }

    @Test fun credentialsInAnInterceptedRequestAreHidden() = runTest {
        val ext = extension(
            """globalThis.extension = { async streams(id) {
                 const page = await webview.load("https://example.org/watch", { intercept: ["/api"] });
                 const seen = page.intercepted[0].headers;
                 const api = await http.get("https://example.org/list", { headers: { Authorization: seen.authorization } });
                 return { streams: [{ url: "https://example.org/" + api.body, kind: "hls" }] };
               } };""",
        )
        val engine = Engine { request, _ ->
            page(request, intercepted = listOf(InterceptedRequest("https://example.org/api", headers = mapOf("authorization" to "Bearer page-token-1", "Cookie" to "sid=browser-session; a=1", "accept" to "text/plain"))))
        }
        val http = HttpFetcher { req -> HttpResponse(req.url, 200, emptyMap(), "a.m3u8") }
        val saved = json.encodeToString(record(ext, "streams", listOf("v1"), http, webView = engine))
        for (secret in listOf("page-token-1", "browser-session")) assertFalse(secret in saved, saved)
        assertTrue("text/plain" in saved && "Bearer " in saved, saved)
        replay(ext, json.decodeFromString<Recording>(saved))
    }

    // A site's cookie may hold a word the extension itself writes: hiding that would leave a recording that never replays
    @Test fun aValueTheExtensionItselfWritesIsNotHidden() = runTest {
        val engine = Engine { request, _ -> page(request, cookies = listOf(WebViewCookie("site", "example.org", "example.org"), WebViewCookie("last", "episode-12", "example.org"))) }
        val saved = json.encodeToString(record(oneLoad, "streams", listOf("episode-12"), noHttp, webView = engine))
        assertTrue("https://example.org/episode-12" in saved, saved)
        replay(oneLoad, json.decodeFromString<Recording>(saved))
    }

    @Test fun aGivenCookieReachesTheEngineAndIsHidden() = runTest {
        var seen = emptyList<WebViewCookie>()
        val engine = Engine { request, cookies ->
            seen = cookies
            page(request, "<p>secret-value-1</p>", cookies)
        }
        val given = listOf(WebViewCookie("sid", "secret-value-1", "example.org"))
        val saved = json.encodeToString(record(oneLoad, "streams", listOf("v1"), noHttp, webView = engine, cookies = given))
        assertEquals(given, seen)
        assertFalse("secret-value-1" in saved, saved)
        replay(oneLoad, json.decodeFromString<Recording>(saved))
    }

    @Test fun aRecordingStillReplaysOnceItsCookiesHaveExpired() = runTest {
        val ext = extension(
            """globalThis.extension = { async streams(id) {
                 await webview.load("https://example.org/watch");
                 return { streams: [{ url: "https://example.org/" + webview.cookies("https://example.org/").length, kind: "hls" }] };
               } };""",
        )
        val engine = Engine { request, _ -> page(request, cookies = listOf(WebViewCookie("sid", "v", "example.org", expiresAtMillis = System.currentTimeMillis() + 60_000))) }
        val rec = record(ext, "streams", listOf("v1"), noHttp, webView = engine)
        val old = 100_000_000L
        val aged = rec.copy(
            recordedAtMillis = checkNotNull(rec.recordedAtMillis) - old,
            webViewExchanges = rec.webViewExchanges.map { e -> e.copy(outcome = e.outcome.copy(cookies = e.outcome.cookies.map { it.copy(expiresAtMillis = checkNotNull(it.expiresAtMillis) - old) })) },
        )
        replay(ext, json.decodeFromString<Recording>(json.encodeToString(aged)))
    }

    @Test fun theEngineWorksInAFolderOfItsOwnThatIsGoneAfterwards() = runTest {
        var permissions = emptySet<PosixFilePermission>()
        lateinit var engine: Engine
        engine = Engine { request, _ ->
            permissions = Files.getPosixFilePermissions(engine.dirs.last().toPath())
            if ("fails" in request.url) throw ExtensionRejected("boom")
            page(request)
        }
        record(oneLoad, "streams", listOf("v1"), noHttp, webView = engine)
        assertFailsWith<Exception> { record(oneLoad, "streams", listOf("fails"), noHttp, webView = engine) }
        assertEquals(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE), permissions)
        assertEquals(2, engine.dirs.distinct().size)
        assertTrue(engine.dirs.none { it.exists() }, "a signed-in session must not stay on the disk")
        // The app keeps things by extension id too (a store on macOS, a cache on Windows)
        assertNotEquals("test.wv", engine.ids.first())
        assertEquals(engine.ids, engine.cleared)
    }

    @Test fun withoutAnEngineTheLoadSaysWhichIsMissing() = runTest {
        val engine = Engine(available = false) { _, _ -> throw ExtensionRejected("No WebView engine: WebKitGTK is not installed") }
        val error = assertFailsWith<Exception> { record(oneLoad, "streams", listOf("v1"), noHttp, webView = engine) }
        assertTrue("WebKitGTK is not installed" in error.message.orEmpty(), error.message)
    }

    @Test fun anAddressOutsideTheAllowlistNeverReachesTheEngine() = runTest {
        val ext = extension("""globalThis.extension = { async streams(id) { await webview.load("https://evil.org/"); return { streams: [] }; } };""")
        val engine = Engine { request, _ -> page(request) }
        assertFailsWith<Exception> { record(ext, "streams", listOf("v1"), noHttp, webView = engine) }
        assertTrue(engine.dirs.isEmpty())
    }

    @Test fun aChatThatOpensAPageRecordsAndReplays() = runTest {
        val ext = extension(
            """globalThis.extension = {
                 async chat(id) { const p = await webview.load("https://example.org/" + id); return { url: "wss://example.org/chat?t=" + p.html }; },
                 chatParse(frames) { return { messages: frames.map((f) => ({ id: f, author: "a", text: f, timeMillis: 0 })) }; },
               };""",
        )
        val engine = Engine { request, _ -> page(request, "chat-token-1", listOf(WebViewCookie("chat", "chat-token-1", "example.org"))) }
        val rec = recordChatFrames(ext, "live", listOf(listOf("hello")), noHttp, webView = engine)
        val saved = json.encodeToString(rec)
        assertFalse("chat-token-1" in saved, saved)
        assertTrue(rec.webViewExchanges.isNotEmpty() && engine.dirs.none { it.exists() })
        replay(ext, json.decodeFromString<Recording>(saved))
    }
}
