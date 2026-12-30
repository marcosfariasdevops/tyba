package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.decodeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.verifyExtension
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import okio.Path
import java.io.File
import kotlin.io.encoding.Base64
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val MANIFEST = Manifest("test.ext", "Test", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEARCH), audience = Audience.GENERAL)

private val BUNDLE = """
globalThis.extension = {
  async search(q) {
    const r = await http.get("https://example.org/s?q=" + q);
    return { items: [{ id: r.body, type: "video", title: q, url: "https://example.org/v/" + r.body }] };
  },
};
"""

class HarnessTest {
    private val ext = VerifiedExtension(MANIFEST, BUNDLE)
    private val live = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "v1") }

    @Test fun recordThenReplayPasses() = runTest {
        val rec = record(ext, "search", listOf("cats"), live)
        assertEquals(1, rec.exchanges.size)
        replay(ext, json.decodeFromString(json.encodeToString(rec)))
    }

    @Test fun replayFailsOnUnrecordedRequestOrChangedOutput() = runTest {
        val rec = record(ext, "search", listOf("cats"), live)
        val e = assertFailsWith<ReplayFailure> { replay(ext, rec.copy(args = listOf("dogs"))) }
        assertTrue("unrecorded request" in e.message.orEmpty())
        val changed = VerifiedExtension(MANIFEST, BUNDLE.replace("title: q", "title: q + '!'"))
        assertFailsWith<ReplayFailure> { replay(changed, rec) }
    }

    private val selfHosted = Manifest(
        "test.self",
        "Self",
        "1.0.0",
        "2.0.0",
        emptyList(),
        setOf(Capability.SEARCH),
        audience = Audience.GENERAL,
        userDomains = true,
        settings = listOf(SettingSpec("server", "server", "Server"), SettingSpec("password", "secret", "Password")),
    )

    @Test fun aSecretSettingStaysOutOfTheRecordingAndReplayTakesIt() = runTest {
        val secretBundle = """globalThis.extension = { async search(q) { const r = await http.get("https://example.org/s?pw=" + settings.get("password")); return { items: [{ id: r.body, type: "video", title: q, url: "https://example.org/v" }] }; } };"""
        val secretExt = VerifiedExtension(selfHosted.copy(domains = listOf("example.org")), secretBundle)
        val rec = record(secretExt, "search", listOf("cats"), live, settings = mapOf("password" to "pw"))
        assertTrue("password" !in rec.settings)
        val saved = json.encodeToString(rec)
        assertTrue("pw=pw" !in saved && "{{secret:password}}" in saved)
        val reread = json.decodeFromString<Recording>(saved)
        assertFailsWith<ReplayFailure> { replay(secretExt, reread) }
        replay(secretExt, reread, mapOf("password" to "pw"))
        assertFailsWith<ReplayFailure> { replay(secretExt, rec) }
        replay(secretExt, rec, mapOf("password" to "pw"))
    }

    @Test fun aServerSettingGrantsItsHostWhileRecording() = runTest {
        val serverBundle = """globalThis.extension = { async search(q) { const r = await http.get(settings.get("server") + "/s?q=" + q); return { items: [{ id: r.body, type: "video", title: q, url: "https://example.org/v" }] }; } };"""
        val serverExt = VerifiedExtension(selfHosted, serverBundle)
        val rec = record(serverExt, "search", listOf("cats"), live, settings = mapOf("server" to "http://nas:8096"))
        assertEquals("http://nas:8096/s?q=cats", rec.exchanges.single().request.url)
        replay(serverExt, rec)
    }

    @Test fun checkedSettingsRefusesUnknownKeysAndBadServers() {
        val ok = mapOf("server" to "http://nas:8096", "password" to "pw")
        assertEquals(ok, checkedSettings(selfHosted, ok))
        assertFailsWith<IllegalArgumentException> { checkedSettings(selfHosted, mapOf("other" to "x")) }
        assertFailsWith<ExtensionRejected> { checkedSettings(selfHosted, mapOf("server" to "nas:8096")) }
    }

    @Test fun segmentsFixtureRecordsAndReplays() = runTest {
        val seg = VerifiedExtension(
            Manifest("test.segments", "Segments", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEGMENTS), audience = Audience.GENERAL, segmentSources = listOf("youtube")),
            """globalThis.extension = { async segments(source, itemId, url) {
                const r = await http.get("https://example.org/segments/" + itemId);
                return JSON.parse(r.body);
            } };""",
        )
        val body = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "[{\"startSeconds\":0,\"endSeconds\":12.5,\"category\":\"intro\"}]") }
        val rec = record(seg, "segments", listOf("youtube", "abc", "https://youtube.com/watch?v=abc"), body)
        assertEquals(1, rec.exchanges.size)
        replay(seg, json.decodeFromString(json.encodeToString(rec)))
    }

    @Test fun bookRecordsAndReplays() = runTest {
        val book = VerifiedExtension(
            Manifest("test.book", "Book", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEARCH), audience = Audience.GENERAL),
            """globalThis.extension = { async book(id) {
                const r = await http.get("https://example.org/book/" + id);
                return { epub: r.body };
            } };""",
        )
        val rec = record(book, "book", listOf("b1"), HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "https://example.org/b1.epub") })
        assertTrue("b1.epub" in rec.output.toString())
        replay(book, json.decodeFromString(json.encodeToString(rec)))
    }

    @Test fun progressRecordsAndReplays() = runTest {
        val ab = VerifiedExtension(
            Manifest("test.audiobook", "Audiobook", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEARCH, Capability.PROGRESS), audience = Audience.GENERAL),
            """globalThis.extension = {
                async progress(id) {
                    const r = await http.get("https://example.org/progress/" + id);
                    return { partId: r.body, positionSeconds: 12.5, updatedAtMillis: 3, finishedPartIds: ["c1"] };
                },
                async setProgress(id, partId, positionSeconds, finished) { await http.get("https://example.org/set/" + id + "/" + partId + "/" + positionSeconds + "/" + finished); },
            };""",
        )
        val body = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "c2") }
        val read = record(ab, "progress", listOf("b1"), body)
        assertTrue("c2" in read.output.toString())
        replay(ab, json.decodeFromString(json.encodeToString(read)))
        val wrote = record(ab, "setProgress", listOf("b1", "c2", "12.5", "false"), body)
        assertEquals("https://example.org/set/b1/c2/12.5/false", wrote.exchanges.single().request.url)
        replay(ab, json.decodeFromString(json.encodeToString(wrote)))
    }

    private fun fakeChannel() = ExtensionDir(File("fixtures/fake-channel")).load()

    @Test fun chatRecordsAndReplays() = runTest {
        val batches = listOf(listOf("PING", "MSG m1 1 a #112233 hi :wave:"), listOf("MSG m2 2 b - yo"))
        val rec = recordChatFrames(fakeChannel(), "lv0", batches, live)
        assertEquals(2, rec.chatOutputs.size)
        val back = json.decodeFromString<Recording>(json.encodeToString(rec))
        replay(fakeChannel(), back)
        assertFailsWith<ReplayFailure> {
            replay(fakeChannel(), back.copy(chatOutputs = listOf(JsonObject(emptyMap())) + back.chatOutputs.drop(1)))
        }
    }

    // why: runBlocking, not runTest: the live timeout must use real time while runtime calls run on another dispatcher
    @Test fun chatLiveRecordSendsReplies() = runBlocking {
        val sent = mutableListOf<String>()
        val inbox = Channel<String>(10).also {
            it.trySend("PING")
            it.trySend("MSG m1 1 a - hi")
            it.close()
        }
        val connector = ChatConnector {
            object : ChatConnection {
                override val frames: ReceiveChannel<String> = inbox
                override suspend fun send(frame: String) {
                    sent += frame
                }
                override suspend fun close() {}
            }
        }
        val rec = recordChatLive(fakeChannel(), "lv0", 5, connector, live)
        assertEquals(listOf("JOIN lv0", "PONG"), sent)
        assertEquals(1, rec.chatOutputs.sumOf { (it as JsonObject)["messages"]!!.toString().split("\"id\"").size - 1 })
    }

    @Test fun chatUnavailableRecordsNoFramesAndReplays() = runTest {
        val off = VerifiedExtension(
            Manifest("test.off", "Off", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CHAT), audience = Audience.GENERAL),
            """globalThis.extension = { chat(id) { return { unavailable: "dead key" }; }, chatParse() { throw new Error("no"); } };""",
        )
        val rec = recordChatFrames(off, "lv0", listOf(listOf("x")), live)
        assertTrue(rec.chatOutputs.isEmpty() && rec.chatBatches.isEmpty())
        replay(off, json.decodeFromString(json.encodeToString(rec)))
    }

    @Test fun fakeChannelFixtureReplays() = runTest {
        val dir = File("fixtures/fake-channel")
        val ext = ExtensionDir(dir).load()
        val cases = dir.resolve("tests").listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue(cases.size >= 30, "only ${cases.size} recordings")
        cases.forEach { replay(ext, json.decodeFromString(it.readText())) }
    }

    @Test fun sourceIdReachesCallsAndReplays() = runTest {
        val m = Manifest("test.src", "Src", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.SEARCH), audience = Audience.GENERAL, sources = listOf(SourceSpec("a", "A"), SourceSpec("b", "B")))
        val src = VerifiedExtension(
            m,
            """
            const page = (...x) => ({ items: [{ id: "i", type: "video", title: x[x.length - 1], url: "https://example.org/v" }] });
            globalThis.extension = { search: (q, c, s) => page(q, c, s), detail: (id, s) => ({ item: { id, type: "video", title: s, url: "https://example.org/v" } }), feeds: (s) => [{ id: s, title: s }] };
        """,
        )
        val rec = record(src, "search", listOf("q"), live, sourceId = "b")
        assertEquals("b", rec.output.toString().substringAfter("\"title\":\"").substringBefore('"'))
        replay(src, json.decodeFromString(json.encodeToString(rec)))
        assertEquals("a", record(src, "detail", listOf("x"), live).output.toString().substringAfter("\"title\":\"").substringBefore('"'))
        assertEquals("b", record(src, "feeds", emptyList(), live, sourceId = "b").output.toString().substringAfter("\"id\":\"").substringBefore('"'))
        assertFailsWith<ReplayFailure> { replay(src, rec.copy(sourceId = "a")) }
    }

    @Test fun timedCommentsRecordAndReplay() = runTest {
        val rec = record(fakeChannel(), "timedComments", listOf("pt1-1", "60"), live)
        assertTrue("Comment 6" in rec.output.toString())
        replay(fakeChannel(), json.decodeFromString(json.encodeToString(rec)))
    }

    @Test fun binaryChatEndpoint() = runBlocking<Unit> {
        val sent = mutableListOf<String>()
        val inbox = Channel<String>(10).also {
            it.trySend(Base64.encode("PING".encodeToByteArray()))
            it.trySend(Base64.encode("MSG m1 1 a - hi".encodeToByteArray()))
            it.close()
        }
        val connector = object : ChatConnector {
            override suspend fun connect(url: String): ChatConnection = error("text connect used")
            override suspend fun connect(url: String, binary: Boolean): ChatConnection {
                assertTrue(binary)
                return object : ChatConnection {
                    override val frames: ReceiveChannel<String> = inbox
                    override suspend fun send(frame: String) = error("text send used")
                    override suspend fun sendBinary(frame: ByteArray) {
                        sent += frame.decodeToString()
                    }
                    override suspend fun close() {}
                }
            }
        }
        val rec = recordChatLive(fakeChannel(), "lvb", 5, connector, live)
        assertEquals(listOf("JOIN lvb", "PONG"), sent)
        assertEquals(1, rec.chatOutputs.sumOf { (it as JsonObject)["messages"]!!.toString().split("\"id\"").size - 1 })
        val back = json.decodeFromString<Recording>(json.encodeToString(rec))
        replay(fakeChannel(), back)
        // a binary recording whose output changes fails
        assertFailsWith<ReplayFailure> { replay(fakeChannel(), back.copy(chatOutputs = back.chatOutputs.map { JsonObject(emptyMap()) })) }
    }

    @Test fun fakeSourcesFixtureReplays() = runTest {
        val dir = File("fixtures/fake-sources")
        val ext = ExtensionDir(dir).load()
        val cases = dir.resolve("tests").listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue(cases.size >= 2, "only ${cases.size} recordings")
        cases.forEach { replay(ext, json.decodeFromString(it.readText())) }
    }

    private fun indexAudience(manifest: String): Audience? {
        val root = createTempDirectory().toFile()
        val dir = File(root, "ext").apply { File(this, "dist").mkdirs() }
        File(dir, "manifest.json").writeText(manifest)
        File(dir, "dist/index.js").writeText(BUNDLE)
        val out = File(root, "public")
        buildIndex(out, keygen().first, listOf(ExtensionDir(dir)))
        val text = File(out, "index.json").readText()
        root.deleteRecursively()
        return parseIndex(text).extensions.single().audience
    }

    private fun manifestJson(fields: String) = """{"id":"test.ext","name":"Test","version":"1.0.0","minApi":"2.0.0","domains":["example.org"],"capabilities":["search"]$fields}"""

    @Test fun indexCarriesADeclaredAudience() = assertEquals(Audience.MIXED, indexAudience(manifestJson(""","audience":"mixed"""")))

    @Test fun indexCarriesTheMostAdultSourceAudience() = assertEquals(
        Audience.ADULT,
        indexAudience(manifestJson(""","audience":"general","sources":[{"id":"a","name":"A","audience":"mixed"},{"id":"b","name":"B","audience":"adult"}]""")),
    )

    @Test fun indexWritesGeneralAudience() = assertEquals(Audience.GENERAL, indexAudience(manifestJson(""","audience":"general"""")))

    @Test fun indexIsSignedAndVerifiable() {
        val root = createTempDirectory().toFile()
        val dir = File(root, "ext").apply { File(this, "dist").mkdirs() }
        File(dir, "manifest.json").writeText(json.encodeToString(MANIFEST))
        File(dir, "dist/index.js").writeText(BUNDLE)
        val out = File(root, "public")
        buildIndex(out, keygen().first, listOf(ExtensionDir(dir)))

        val index = parseIndex(File(out, "index.json").readText())
        val entry = index.extensions.single()
        val verified = verifyExtension(
            decodeKey(index.publicKey),
            File(out, entry.manifest).readBytes(),
            File(out, entry.bundle).readBytes(),
            entry.signature,
        )
        assertEquals("test.ext", verified.manifest.id)
        root.deleteRecursively()
    }

    @Test fun subtitleCommand() = runTest {
        val f = File.createTempFile("bcc", ".json").apply { writeText("""{"body":[{"from":1,"to":2.5,"content":"hi"}]}""") }
        val logs = mutableListOf<String>()
        val vtt = subtitleCommand(f.path, null) { logs += it }
        assertTrue(vtt.contains("00:00:01.000 --> 00:00:02.500"))
        assertEquals(listOf("format: bcc"), logs)
        f.writeText("junk")
        assertFailsWith<IllegalStateException> { subtitleCommand(f.path, null) {} }
        f.delete()
    }

    @Test fun aRecordingKeepsWhatApi27AddsToAWebViewLoad() = runTest {
        val m = Manifest("test.wv", "WebView", "1.0.0", "2.7.0", listOf("example.org"), setOf(Capability.STREAMS, Capability.WEBVIEW), audience = Audience.GENERAL)
        val code = """
            globalThis.extension = {
              async streams(id) {
                const page = await webview.load("https://example.org/watch", { initScript: "window.x = 1", intercept: ["m3u8"], captureResponseBody: true });
                return { streams: [{ url: "https://example.org/" + page.scriptError + "/" + page.intercepted[0].responseHeaders["x-next"], kind: "hls" }] };
              },
            };
        """
        val ext = VerifiedExtension(m, code)
        val backend = object : WebViewBackend {
            override suspend fun loadHeadless(
                policy: WebViewPolicy,
                proxy: WebViewProxy,
                request: io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest,
                cookies: List<WebViewCookie>,
                storageDir: Path,
            ): WebViewLoadOutcome {
                val seen = InterceptedRequest("https://example.org/a.m3u8", responseHeaders = mapOf("x-next" to "2"))
                return WebViewLoadOutcome(WebViewResult(url = request.url, scriptError = "boom", intercepted = listOf(seen)), cookies, "UA/1")
            }

            override suspend fun openInteractive(
                policy: WebViewPolicy,
                proxy: WebViewProxy,
                url: String,
                title: String,
                cookies: List<WebViewCookie>,
                storageDir: Path,
            ): WebViewSessionSnapshot = error("unused")

            override suspend fun clearStorage(extensionId: String, storageDir: Path) {}
        }
        val rec = record(ext, "streams", listOf("v1"), HttpFetcher { error("unused") }, webView = backend)
        replay(ext, json.decodeFromString<Recording>(json.encodeToString(rec)))
    }

    @Test fun webViewRecordsAndReplaysWithSyncedCookiesAndSecretRedaction() = runTest {
        val m = Manifest(
            "test.wv",
            "WebView",
            "1.0.0",
            "2.0.0",
            listOf("example.org"),
            setOf(Capability.STREAMS, Capability.WEBVIEW),
            audience = Audience.GENERAL,
            settings = listOf(SettingSpec("token", "secret", "Token")),
        )
        val code = """
            globalThis.extension = {
              async streams(id) {
                const page = await webview.load("https://example.org/watch/" + id + "?t=" + settings.get("token"), {
                  waitForSelector: "#player",
                  script: "document.title",
                  intercept: [".m3u8"],
                });
                const api = await http.get("https://example.org/api/" + id);
                return {
                  streams: [{ url: page.intercepted[0].url + "?api=" + api.body, kind: "hls" }],
                };
              },
            };
        """
        val ext = VerifiedExtension(m, code)
        val liveBackend = object : WebViewBackend {
            override suspend fun loadHeadless(
                policy: WebViewPolicy,
                proxy: WebViewProxy,
                request: io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest,
                cookies: List<WebViewCookie>,
                storageDir: Path,
            ) = WebViewLoadOutcome(
                result = WebViewResult(
                    url = request.url,
                    html = "<div id='player'>pw=s3cret</div>",
                    scriptResult = "Title",
                    intercepted = listOf(InterceptedRequest("https://cdn.example.org/master.m3u8")),
                    userAgent = "HarnessBrowser/1.0",
                ),
                cookies = listOf(WebViewCookie("cf", "s3cret", "example.org")),
                userAgent = "HarnessBrowser/1.0",
            )

            override suspend fun openInteractive(
                policy: WebViewPolicy,
                proxy: WebViewProxy,
                url: String,
                title: String,
                cookies: List<WebViewCookie>,
                storageDir: Path,
            ): WebViewSessionSnapshot = error("unused")

            override suspend fun clearStorage(extensionId: String, storageDir: Path) {}
        }
        val http = HttpFetcher { req ->
            assertEquals("cf=s3cret", req.headers["Cookie"])
            assertEquals("HarnessBrowser/1.0", req.headers["User-Agent"])
            HttpResponse(req.url, 200, emptyMap(), "ok")
        }
        val rec = record(ext, "streams", listOf("v1"), http, settings = mapOf("token" to "s3cret"), webView = liveBackend)
        assertEquals(1, rec.webViewExchanges.size)
        assertEquals(1, rec.exchanges.size)
        val saved = json.encodeToString(rec)
        assertTrue("s3cret" !in saved && "{{secret:token}}" in saved)
        val decoded = json.decodeFromString<Recording>(saved)
        assertFailsWith<ReplayFailure> { replay(ext, decoded) }
        replay(ext, decoded, settings = mapOf("token" to "s3cret"))

        val badMismatch = assertFailsWith<ReplayFailure> {
            replay(ext, decoded.copy(args = listOf("v2")), settings = mapOf("token" to "s3cret"))
        }
        assertTrue("unrecorded webview load" in badMismatch.message.orEmpty())
    }

    @Test fun webViewRedactsInterceptedResponseBodyAndPreservesCaptureFields() = runTest {
        val m = Manifest(
            "test.wvcapture",
            "WebView Capture",
            "1.0.0",
            "2.0.0",
            listOf("example.org"),
            setOf(Capability.STREAMS, Capability.WEBVIEW),
            audience = Audience.GENERAL,
            settings = listOf(SettingSpec("token", "secret", "Token")),
        )
        val code = """
            globalThis.extension = {
              async streams(id) {
                const page = await webview.load("https://example.org/watch/" + id + "?t=" + settings.get("token"), {
                  captureResponseBody: true,
                  script: "document.title",
                  intercept: [".m3u8"],
                });
                const hit = (page.intercepted || [])[0] || {};
                return {
                  streams: [{
                    url: hit.url + "|" + (hit.responseBody || "") + "|" + (hit.responseStatus === undefined ? "" : hit.responseStatus) + "|" + (!!hit.responseBodyTruncated),
                    kind: "hls",
                  }],
                };
              },
            };
        """
        val ext = VerifiedExtension(m, code)
        var seenCapture = false
        val liveBackend = object : WebViewBackend {
            override suspend fun loadHeadless(
                policy: WebViewPolicy,
                proxy: WebViewProxy,
                request: io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest,
                cookies: List<WebViewCookie>,
                storageDir: Path,
            ): WebViewLoadOutcome {
                seenCapture = request.captureResponseBody
                return WebViewLoadOutcome(
                    result = WebViewResult(
                        url = request.url,
                        html = "<div id='player'>ready</div>",
                        scriptResult = "Title",
                        intercepted = listOf(
                            InterceptedRequest(
                                url = "https://cdn.example.org/master.m3u8",
                                method = "GET",
                                headers = mapOf("X-Test" to "1"),
                                responseStatus = 206,
                                responseBody = "body-s3cret",
                                responseBodyTruncated = true,
                            ),
                        ),
                        userAgent = "HarnessBrowser/1.0",
                    ),
                    cookies = emptyList(),
                    userAgent = "HarnessBrowser/1.0",
                )
            }

            override suspend fun openInteractive(
                policy: WebViewPolicy,
                proxy: WebViewProxy,
                url: String,
                title: String,
                cookies: List<WebViewCookie>,
                storageDir: Path,
            ): WebViewSessionSnapshot = error("unused")

            override suspend fun clearStorage(extensionId: String, storageDir: Path) {}
        }
        val http = HttpFetcher { req -> HttpResponse(req.url, 500, emptyMap(), "unexpected") }
        val rec = record(ext, "streams", listOf("v1"), http, settings = mapOf("token" to "s3cret"), webView = liveBackend)
        assertTrue(seenCapture)
        val saved = json.encodeToString(rec)
        assertFalse("s3cret" in saved)
        assertTrue("{{secret:token}}" in saved)
        val decoded = json.decodeFromString<Recording>(saved)
        val exchange = decoded.webViewExchanges.single()
        assertTrue(exchange.request.captureResponseBody)
        val entry = exchange.outcome.result.intercepted.single()
        assertEquals(206, entry.responseStatus)
        assertEquals("body-{{secret:token}}", entry.responseBody)
        assertTrue(entry.responseBodyTruncated)
        assertFailsWith<ReplayFailure> { replay(ext, decoded) }
        replay(ext, decoded, settings = mapOf("token" to "s3cret"))
    }
}
