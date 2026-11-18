package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.core.extension.ChatConnection
import io.gitlab.marcosfariasdev.tyba.core.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.core.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.core.extension.decodeKey
import io.gitlab.marcosfariasdev.tyba.core.extension.parseIndex
import io.gitlab.marcosfariasdev.tyba.core.extension.verifyExtension
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val MANIFEST = Manifest("test.ext", "Test", "1.0.0", "1.0.0", listOf("example.org"), setOf(Capability.SEARCH))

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

    @Test fun segmentsFixtureRecordsAndReplays() = runTest {
        val seg = VerifiedExtension(
            Manifest("test.segments", "Segments", "1.0.0", "1.1.0", listOf("example.org"), setOf(Capability.SEGMENTS), segmentSources = listOf("youtube")),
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
        val inbox = Channel<String>(10).also { it.trySend("PING"); it.trySend("MSG m1 1 a - hi"); it.close() }
        val connector = ChatConnector {
            object : ChatConnection {
                override val frames: ReceiveChannel<String> = inbox
                override suspend fun send(frame: String) { sent += frame }
                override suspend fun close() {}
            }
        }
        val rec = recordChatLive(fakeChannel(), "lv0", 5, connector, live)
        assertEquals(listOf("JOIN lv0", "PONG"), sent)
        assertEquals(1, rec.chatOutputs.sumOf { (it as JsonObject)["messages"]!!.toString().split("\"id\"").size - 1 })
    }

    @Test fun chatUnavailableRecordsNoFramesAndReplays() = runTest {
        val off = VerifiedExtension(
            Manifest("test.off", "Off", "1.0.0", "1.9.0", listOf("example.org"), setOf(Capability.CHAT)),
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
        assertTrue(cases.size >= 14, "only ${cases.size} recordings")
        cases.forEach { replay(ext, json.decodeFromString(it.readText())) }
    }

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
}
