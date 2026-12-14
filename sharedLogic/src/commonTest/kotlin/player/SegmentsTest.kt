package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SegmentsTest {
    private val sp = Segment(10.0, 20.0, SegmentCategory.SPONSOR)
    private val intro = Segment(5.0, 15.0, SegmentCategory.INTRO)
    private val all = SegmentCategory.entries.associateWith { SegmentAction.SKIP }

    @Test fun decide() {
        assertEquals(SkipDecision.Skip(sp, 20_000), decideSkip(12_000, listOf(sp), all, emptySet()))
        assertEquals(SkipDecision.Ask(sp), decideSkip(12_000, listOf(sp), all + (SegmentCategory.SPONSOR to SegmentAction.ASK), emptySet()))
        assertEquals(SkipDecision.None, decideSkip(12_000, listOf(sp), all + (SegmentCategory.SPONSOR to SegmentAction.IGNORE), emptySet()))
        assertEquals(SkipDecision.None, decideSkip(12_000, listOf(sp), all, setOf(sp)))
        assertEquals(SkipDecision.None, decideSkip(19_500, listOf(sp), all, emptySet()))
        assertEquals(SkipDecision.Skip(sp, 20_000), decideSkip(10_000, listOf(sp), all, emptySet()))
        assertEquals(SkipDecision.Skip(intro, 15_000), decideSkip(12_000, listOf(sp, intro), all, emptySet()))
    }

    @Test fun actionsDefaultAndRoundTrip() = runBlocking<Unit> {
        val l = testLibrary()
        assertEquals(all, l.streams.segmentActions().first())
        l.set(segmentActionPref(SegmentCategory.INTRO), SegmentAction.ASK)
        assertEquals(SegmentAction.ASK, l.streams.segmentActions().first().getValue(SegmentCategory.INTRO))
        assertEquals(SegmentAction.SKIP, l.streams.segmentActions().first().getValue(SegmentCategory.SPONSOR))
    }

    @Test fun fetch() = runBlocking<Unit> {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        suspend fun install(id: String, sources: List<String>, bundle: String) {
            val mb = lenientJson.encodeToString(manifest().copy(id = id, capabilities = setOf(Capability.SEGMENTS), segmentSources = sources))
            l.db.extensions().upsertInstalled(
                InstalledExtension(id, "https://repo.test/index.json", id, "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        install(
            "seg.a",
            listOf("youtube"),
            """globalThis.extension = { segments() { return [
            { startSeconds: 30, endSeconds: 40, category: "outro" }, { startSeconds: 1, endSeconds: 2, category: "intro" },
            { startSeconds: 1, endSeconds: 2, category: "intro" }, { startSeconds: 5, endSeconds: 5, category: "filler" }]; } };""",
        )
        install("seg.b", listOf("vimeo"), """globalThis.extension = { segments() { return [{ startSeconds: 0, endSeconds: 9, category: "sponsor" }]; } };""")
        install("seg.c", listOf("youtube"), """globalThis.extension = { segments() { throw new Error("boom"); } };""")
        val item = PlayItem("youtube", "abc", ContentType.VIDEO, "t", "https://youtube.com/watch?v=abc")
        assertEquals(
            listOf(Segment(1.0, 2.0, SegmentCategory.INTRO), Segment(30.0, 40.0, SegmentCategory.OUTRO)),
            l.streams.fetchSegments(item),
        )
    }

    @Test fun extensionsAreAskedAtTheSameTime() = runBlocking<Unit> {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        // why: each bundle sleeps in a busy loop for 600 ms, so serial calls take at least 1200 ms and concurrent ones about 600 ms
        val bundle = """globalThis.extension = { segments() { const t = Date.now(); while (Date.now() - t < 600) {} return [{ startSeconds: 1, endSeconds: 2, category: "intro" }]; } };"""
        for (id in listOf("seg.a", "seg.b")) {
            val mb = lenientJson.encodeToString(manifest().copy(id = id, capabilities = setOf(Capability.SEGMENTS), segmentSources = listOf("youtube")))
            l.db.extensions().upsertInstalled(
                InstalledExtension(id, "https://repo.test/index.json", id, "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        val item = PlayItem("youtube", "abc", ContentType.VIDEO, "t", "https://youtube.com/watch?v=abc")
        val started = System.nanoTime()
        assertEquals(listOf(Segment(1.0, 2.0, SegmentCategory.INTRO)), l.streams.fetchSegments(item))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 1100)
    }
}
