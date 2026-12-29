package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionReads
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val REPO = "https://repo.test/index.json"
private const val A = "se.a"
private const val B = "se.b"

// why: one bundle serves both sources; an id is a kind, "v" or "c", and the source's letter, and an entry of it is "season.number"
private const val BUNDLE = """
const DATA = { a: { s1: [1, 2], s2: [1] }, b: { t1: [1, 2], t2: [1, 2] } };
const typeOf = id => id[0] == "v" ? "video" : "comic";
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/" + id, type: typeOf(id), sections: Object.keys(DATA[id[1]]).map(s => ({ id: s, title: s, number: Number(s[1]) })) }; },
  async section(id, sectionId) {
    return { items: DATA[id[1]][sectionId].map(n => ({ id: id + sectionId[1] + "." + n, type: typeOf(id), title: "E" + n, url: "https://example.org/" + id + sectionId + n,
      entry: { seriesId: id, seriesTitle: "Show", sectionId, number: n } })) };
  } };"""

/** What the page of one source of a work says is read and goes on with, whichever source it was read on and with none of them followed (ADR 0030). */
class WorkReadingTest {
    private var now = 1_000L

    private suspend fun graph(kind: String): TestGraph {
        val keys = Keys()
        val l = testGraph(clock = { now })
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        for (id in listOf(A, B)) {
            val manifest = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, REPO, id, "1.0.0", manifest, BUNDLE, keys.sign(manifest.encodeToByteArray(), BUNDLE.encodeToByteArray())))
        }
        val type = typeOf(kind)
        l.get<WorkSourceRepository>().join(WorkSourceInfo(WorkKey(A, "${kind}a"), "Show", "", null, type), WorkSourceInfo(WorkKey(B, "${kind}b"), "Show", "", null, type))
        return l
    }

    private fun typeOf(kind: String) = if (kind == "v") ContentType.VIDEO else ContentType.COMIC

    /** An entry of the source B, as its own page gives it. */
    private fun onB(kind: String, season: Int, number: Int) = PlayItem(B, "${kind}b$season.$number", typeOf(kind), "E$number", "", entry = EntryRef("${kind}b", "Show", "t$season", season, number.toDouble()))

    private suspend fun TestGraph.read(item: PlayItem) {
        now += 1_000
        history.markWatched(item)
    }

    /** Lists every entry of the source A, as its page does. */
    private suspend fun TestGraph.list(seriesId: String): List<String> = seriesRepository.allChapters(A, seriesRepository.info(A, seriesId).series).map { it.id }

    private suspend fun TestGraph.continued(seriesId: String) = seriesRepository.seriesContinue(A, seriesId).first()?.item?.let { it.source to it.itemId }

    @Test fun theListedEntriesOfASourceNobodyFollowsAreReadWithTheOthers() = runBlocking<Unit> {
        val l = graph("c")
        val ids = l.list("ca")
        assertEquals(listOf("ca1.1", "ca1.2", "ca2.1"), ids)
        assertEquals(emptyMap(), l.seriesRepository.progress(A, ids).first())
        l.read(onB("c", 1, 1))
        val progress = l.seriesRepository.progress(A, ids).first()
        assertEquals(mapOf("ca1.1" to true), progress.mapValues { it.value.finished }, "chapter 1 of the second volume is another")
        assertEquals(A, progress.getValue("ca1.1").source)
        assertEquals(mapOf("s1" to SectionReads(1, false)), l.seriesRepository.sectionReads(A, "ca").first())
        withTimeout(10_000) { l.history.statuses().first { it["$A/ca1.1"]?.watched == true } }
        assertNull(l.db.history().get(A, "ca1.1"), "the history stays with the source")

        l.history.markUnwatched(A, "ca1.1")
        assertFalse(assertNotNull(l.db.history().get(B, "cb1.1")).finished)
        assertEquals(emptyMap(), l.seriesRepository.progress(A, ids).first())
    }

    /** The progress given of the entries [ids] of A while [block] runs, by whether each is finished; [block] takes every one. */
    private suspend fun TestGraph.watching(ids: List<String>, block: suspend (next: suspend () -> Map<String, Boolean>) -> Unit) = coroutineScope {
        val given = Channel<Map<String, Boolean>>(Channel.UNLIMITED)
        val page = launch { seriesRepository.progress(A, ids).collect { rows -> given.send(rows.mapValues { it.value.finished }) } }
        block { withTimeout(10_000) { given.receive() } }
        page.cancelAndJoin()
        assertNull(given.tryReceive().getOrNull(), "an answer nobody asked for")
    }

    /** History writes of what the page of the work has nothing of: a video, a chapter of another series of the source A, and a page that device sync brought. */
    private suspend fun TestGraph.writeElsewhere() {
        now += 1_000
        history.recordProgress(PlayItem("yt", "film", ContentType.VIDEO, "Film", ""), now, 6_000_000, live = false)
        history.markWatched(PlayItem(A, "other1", ContentType.COMIC, "E1", "", entry = EntryRef("other", "Other", "s1", 1, 1.0)))
        db.history().insertAll((1..20).map { HistoryEntry("yt", "synced$it", ContentType.VIDEO, "Synced", "", lastWatchedAtMillis = now) })
    }

    @Test fun onlyAWriteOfTheWorkGivesItsProgressAgain() = runBlocking<Unit> {
        val l = graph("c")
        l.watching(l.list("ca")) { next ->
            assertEquals(emptyMap(), next())
            l.writeElsewhere()
            l.read(PlayItem(A, "ca1.1", ContentType.COMIC, "E1", "", entry = EntryRef("ca", "Show", "s1", 1, 1.0)))
            assertEquals(mapOf("ca1.1" to true), next(), "read here")
            l.writeElsewhere()
            l.read(onB("c", 1, 2))
            assertEquals(mapOf("ca1.1" to true, "ca1.2" to true), next(), "read on another source")
            l.writeElsewhere()
            val synced = onB("c", 2, 1)
            l.db.history().insertAll(listOf(HistoryEntry("yt", "film2", ContentType.VIDEO, "Film", "", lastWatchedAtMillis = now), HistoryEntry(B, synced.itemId, synced.type, "E1", "", lastWatchedAtMillis = now, finished = true, entry = synced.entry)))
            assertEquals(mapOf("ca1.1" to true, "ca1.2" to true, "ca2.1" to true), next(), "a page that device sync brought")
            l.writeElsewhere()
            l.history.markUnwatched(A, "ca1.1")
            assertEquals(mapOf("ca1.2" to true, "ca2.1" to true), next(), "marked unread")
            l.writeElsewhere()
        }
    }

    @Test fun onlyAWriteOfEntriesNobodyListedGivesTheirProgressAgain() = runBlocking<Unit> {
        val l = graph("c")
        val entry = PlayItem(A, "ca1.1", ContentType.COMIC, "E1", "", entry = EntryRef("ca", "Show", "s1", 1, 1.0))
        l.watching(listOf(entry.itemId)) { next ->
            assertEquals(emptyMap(), next())
            l.writeElsewhere()
            l.history.recordPageProgress(entry, 3, 20)
            assertEquals(mapOf("ca1.1" to false), next())
            l.writeElsewhere()
            l.read(entry)
            assertEquals(mapOf("ca1.1" to true), next())
        }
    }

    @Test fun theShelfOfThePageCountsWhatWasReadElsewhere() = runBlocking<Unit> {
        val l = graph("c")
        l.read(onB("c", 1, 1))
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            val shelf = l.seriesRepository.shelf(scope, A, l.seriesRepository.info(A, "ca").series, null, false)
            val state = withTimeout(10_000) { shelf.state.first { s -> s.volumes.first().finished == 1 && s.progress["ca1.1"]?.finished == true && s.continuing != null } }
            assertEquals("ca1.2", state.continuing)
        } finally {
            scope.cancel()
        }
    }

    @Test fun continueGoesOnFromWhatWasReadLastOnAnySource() = runBlocking<Unit> {
        val l = graph("c")
        assertNull(l.continued("ca"))
        l.read(onB("c", 1, 1))
        assertEquals(A to "ca1.2", l.continued("ca"))
        assertEquals("ca1.2", l.seriesRepository.entryToContinue(A, "ca")?.itemId)
        l.read(onB("c", 1, 2))
        assertEquals(A to "ca2.1", l.continued("ca"))
        l.read(onB("c", 2, 1))
        assertEquals(B to "cb2.2", l.continued("ca"), "only the other source has it")
        l.read(onB("c", 2, 2))
        assertNull(l.continued("ca"))
    }

    @Test fun aPlaceSetByHandDecidesWhereContinueGoesOn() = runBlocking<Unit> {
        val l = graph("c")
        l.get<WorkSourceRepository>().placeEntry(EntryKey(B, "cb2.2"), "cb", EntryPlace(1, 1.0))
        l.read(onB("c", 2, 2))
        assertEquals(A to "ca1.2", l.continued("ca"))
    }

    @Test fun aChapterBegunOnAnotherSourceGoesOnThere() = runBlocking<Unit> {
        val l = graph("c")
        val ids = l.list("ca")
        l.history.recordPageProgress(onB("c", 1, 2), 3, 20)
        assertEquals(B to "cb1.2", l.continued("ca"), "its page is of that source")
        assertEquals(emptyMap(), l.seriesRepository.progress(A, ids).first())
    }

    @Test fun anEpisodeBegunOnAnotherSourceGoesOnHere() = runBlocking<Unit> {
        val l = graph("v")
        val ids = l.list("va")
        l.history.recordProgress(onB("v", 1, 2), 600_000, 3_600_000, live = false)
        val next = assertNotNull(l.seriesRepository.seriesContinue(A, "va").first()).item
        assertEquals(A to "va1.2", next.source to next.itemId)
        assertEquals(600_000, l.history.resumePosition(next))
        assertEquals(mapOf("va1.2" to 600_000L), l.seriesRepository.progress(A, ids).first().mapValues { it.value.positionMillis })
        assertTrue(assertNotNull(l.seriesRepository.sectionReads(A, "va").first()["s1"]).started)
        val there = l.seriesRepository.progress(B, listOf("vb1.2")).first().getValue("vb1.2")
        assertTrue(l.seriesRepository.progress(A, ids).first().getValue("va1.2").lastWatchedAtMillis < there.lastWatchedAtMillis, "it was watched there, not here")
    }

    /** The merged page of the work while only the source A has answered. */
    private suspend fun TestGraph.pageOfA(id: String): WorkListing {
        val series = seriesRepository.info(A, id).series
        val listed = Listed(seriesRepository.allChapters(A, series), null, series.sections)
        return WorkListing(workEntries(listOf(WorkKey(A, id), WorkKey(B, "${id.take(1)}b")), mapOf(WorkKey(A, id) to listed), emptyMap()), series)
    }

    private suspend fun TestGraph.continuedOn(page: WorkListing, id: String): Pair<String, String>? {
        val merged = page.over(seriesRepository)
        val next = merged.seriesContinue(A, id).first()?.item?.let { page.play(it.itemId) ?: it }
        assertEquals(next?.itemId, merged.entryToContinue(A, id)?.let { page.play(it.itemId) ?: it }?.itemId)
        return next?.let { it.source to it.itemId }
    }

    @Test fun theMergedPageGoesOnFromASourceThatIsStillLoading() = runBlocking<Unit> {
        val l = graph("c")
        val page = l.pageOfA("ca")
        assertNull(l.continuedOn(page, "ca"))
        l.read(onB("c", 1, 1))
        l.read(onB("c", 1, 2))
        assertEquals(A to "ca2.1", l.continuedOn(page, "ca"))
        l.read(onB("c", 2, 1))
        assertEquals(B to "cb2.2", l.continuedOn(page, "ca"), "only the source still loading has it")
    }

    @Test fun theMergedPageDoesNotGoBackToWhatWasReadHereBefore() = runBlocking<Unit> {
        val l = graph("c")
        val page = l.pageOfA("ca")
        l.read(PlayItem(A, "ca1.1", ContentType.COMIC, "E1", "", entry = EntryRef("ca", "Show", "s1", 1, 1.0)))
        assertEquals(A to "ca1.2", l.continuedOn(page, "ca"))
        l.read(onB("c", 1, 2))
        assertEquals(A to "ca2.1", l.continuedOn(page, "ca"))
        now += 1_000
        l.history.recordPageProgress(onB("c", 2, 2), 3, 20)
        assertEquals(B to "cb2.2", l.continuedOn(page, "ca"), "only the source still loading has the chapter begun last")
    }
}
