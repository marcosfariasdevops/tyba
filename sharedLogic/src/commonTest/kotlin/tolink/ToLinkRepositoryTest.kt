package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WAITING_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.survivableErrors
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.placeLink
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A series as the extension [shelf] has it. */
private class Shelved(val id: String, val title: String, val type: String = "comic", val mal: String? = null, val entries: Int? = null)

/** An extension that has [works] at [domain]. */
private fun shelf(domain: String, vararg works: Shelved): String {
    val rows = works.joinToString(",") { w ->
        val ids = if (w.mal == null) "{}" else "{mal: '${w.mal}'}"
        "{id: '${w.id}', title: '${w.title}', type: '${w.type}', url: 'https://$domain/title/${w.id}', externalIds: $ids, sections: [{id: '1', title: '1', entryCount: ${w.entries}}]}"
    }
    return """const works = [$rows];
globalThis.extension = {
  async search(q) { return { items: works.map((w) => ({ id: w.id, title: w.title, type: w.type, url: w.url, kind: "series" })) }; },
  async series(id) { return works.find((w) => w.id === id); },
  async resolveUrl(url) { const w = works.find((w) => w.url === url); return w ? { kind: "series", id: w.id } : null; } };"""
}

private const val BROKEN = """globalThis.extension = { async search(q) { throw new Error("down"); }, async series(id) { return { externalIds: {} }; } };"""

/** Like [shelf], but it has no page for the series [dead] and throws on a search for one of [failing]. */
private fun brokenShelf(domain: String, failing: List<String>, dead: List<String>, vararg works: Shelved) = shelf(domain, *works) + """
const whole = globalThis.extension;
globalThis.extension = { ...whole,
  async search(q) { if (${failing.map { "'$it'" }}.includes(q)) throw new Error("no"); return whole.search(q); },
  async series(id) { if (${dead.map { "'$it'" }}.includes(id)) throw new Error("gone"); return whole.series(id); } };"""

/** Starts a round at the work [at] of the list. */
private class StartAt(private val at: Int) : Random() {
    override fun nextBits(bitCount: Int): Int = at
    override fun nextInt(until: Int): Int = at
}

class ToLinkRepositoryTest {
    private val TestGraph.toLink: ToLinkRepository get() = get<ToLinkRepository>()

    // why: an extension installed again must come from the key its repo has
    private val keys = Keys()
    private var version = 0

    private suspend fun TestGraph.install(id: String, domain: String, code: String, at: Long = 1, audience: Audience = Audience.GENERAL) {
        val v = "1.0.${++version}"
        val repo = "https://$id.repo.test/index.json"
        db.extensions().insertRepos(listOf(Repo(repo, Base64.encode(keys.public))))
        val manifest = lenientJson.encodeToString(Manifest(id, id, v, "2.0.0", listOf(domain), setOf(Capability.SEARCH, Capability.DETAIL), audience = audience))
        db.extensions().upsertInstalled(InstalledExtension(id, repo, id, v, manifest, code, keys.sign(manifest.encodeToByteArray(), code.encodeToByteArray()), installedAtMillis = at))
    }

    private suspend fun TestGraph.look(random: Random = StartAt(0)) = WorkFinder(db, sourceCalls, prefs, random).look()

    private suspend fun TestGraph.list(): List<WaitingWork> = toLink.works().first()

    private suspend fun TestGraph.found(): List<LinkTarget> = list().single().finds.map { it.target }

    private fun waiting(id: String = "w", title: String = "Harbor", ids: String = "mal:7", type: ContentType = ContentType.COMIC) = PendingWork(
        id, "MyAnimeList", type, title, externalIds = ids, status = TrackStatus.CURRENT, score = 80, progress = 3, total = 12, startedOn = "2026-05-03", tags = "Sea", addedAtMillis = 5, updatedAtMillis = 5,
    )

    private suspend fun TestGraph.wait(vararg works: PendingWork) = db.pendingWorks().upsertAll(works.toList())

    private val harbor = LinkTarget("a.ext", "h", ContentType.COMIC, "Harbor (2024)", "https://a.test/title/h", entries = 14)

    private val harborKey = LocalKeys.member(MemberKey("a.ext", SubscriptionKind.SERIES, "h"))

    @Test fun aSeriesWithTheSameCatalogueIdIsOffered() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("x", "Harbor", mal = "8"), Shelved("h", "Harbor (2024)", mal = "7", entries = 14)))
        l.look()
        val find = l.list().single().finds.single()
        assertEquals(harbor, find.target)
        assertEquals(FindEvidence.SameId("mal"), find.evidence)
        assertNull(l.db.tracked().get("a.ext", "h"), "found is not linked")
    }

    @Test fun anIdOfAnotherKindOfWorkIsNoMatch() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", type = "video", mal = "7")))
        l.look()
        assertEquals(emptyList(), l.found())
    }

    @Test fun aWorkWithNoIdIsNotGuessedByItsTitle() = runTest {
        val l = testGraph()
        l.wait(waiting(ids = ""))
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")))
        l.look()
        assertEquals(emptyList(), l.found())
        assertEquals(emptyList(), l.db.pendingFinds().asked(), "the extension was not asked")
    }

    @Test fun theFirstOfTheUsersSourcesIsOfferedFirst() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")), at = 1)
        l.install("b.ext", "b.test", shelf("b.test", Shelved("h", "Harbor", mal = "7")), at = 2)
        l.look()
        assertEquals(listOf("a.ext", "b.ext"), l.found().map { it.source })
        l.prefs.set(SourceOrderPref, listOf("b.ext"))
        assertEquals(listOf("b.ext", "a.ext"), l.found().map { it.source })
    }

    @Test fun thePageOfTheOtherAppFindsTheWork() = runTest {
        val l = testGraph()
        l.wait(waiting(ids = "").copy(link = "https://a.test/title/h"), waiting("other", ids = "").copy(link = "https://else.test/title/h"))
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor")))
        l.look()
        val finds = l.list().associate { it.work.id to it.finds.map { f -> f.target.seriesId to f.evidence } }
        assertEquals(mapOf("w" to listOf("h" to FindEvidence.SamePage), "other" to emptyList()), finds)
    }

    @Test fun aSourceIsAskedOnceUntilItIsInstalledAgain() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("x", "Else", mal = "1")))
        l.look()
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")))
        l.look()
        assertEquals(emptyList(), l.found())
        val installed = assertNotNull(l.db.extensions().installed("a.ext"))
        l.db.extensions().deleteInstalled("a.ext")
        l.look()
        l.db.extensions().upsertInstalled(installed)
        l.look()
        assertEquals(listOf("h"), l.found().map { it.seriesId })
    }

    @Test fun aSourceThatFailsIsAskedAgain() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", BROKEN)
        l.look()
        assertNull(l.toLink.looking.value)
        assertEquals(emptyList(), l.db.pendingFinds().asked())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")))
        l.look()
        assertEquals(1, l.found().size)
    }

    @Test fun aFewWorksThatASourceFailsOnDoNotHoldTheRestBack() = runTest {
        val l = testGraph()
        val bad = listOf("!1", "!2", "!3")
        l.wait(waiting(), *bad.map { waiting(it, it) }.toTypedArray())
        l.install("a.ext", "a.test", brokenShelf("a.test", bad, emptyList(), Shelved("h", "Harbor", mal = "7")))
        l.look()
        assertEquals(emptyList(), l.db.pendingFinds().asked(), "the round stopped at the third")
        l.look(StartAt(bad.size))
        assertEquals(listOf("w"), l.list().filter { it.finds.isNotEmpty() }.map { it.work.id })
    }

    @Test fun aResultThatIsGoneDoesNotHideTheOthers() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", brokenShelf("a.test", emptyList(), listOf("x"), Shelved("x", "Harbor", mal = "7"), Shelved("h", "Harbor (2024)", mal = "7")))
        l.look()
        assertEquals(listOf("h"), l.found().map { it.seriesId })
    }

    @Test fun aSourceIsAskedAgainWhenTheResultThatFailedMayBeTheWork() = runTest {
        val l = testGraph()
        l.wait(waiting())
        val works = arrayOf(Shelved("h", "Harbor", mal = "7"), Shelved("x", "Harbor (2024)", mal = "8"))
        l.install("a.ext", "a.test", brokenShelf("a.test", emptyList(), listOf("h"), *works))
        l.look()
        assertEquals(emptyList(), l.db.pendingFinds().asked())
        l.install("a.ext", "a.test", shelf("a.test", *works))
        l.look()
        assertEquals(listOf("h"), l.found().map { it.seriesId })
    }

    @Test fun anErrorOfOneSourceLeavesTheOthersGoing() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")), at = 1)
        l.install("b.ext", "b.test", shelf("b.test", Shelved("h", "Harbor", mal = "7")), at = 2)
        var asked = 0
        val overflows = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextInt(until: Int): Int = if (asked++ == 0) throw survivableErrors().first() else 0
        }
        l.look(overflows)
        assertEquals(1, l.found().size)
    }

    @Test fun whatAHiddenSourceHasStaysAndSaysHowTheWorkIsRated() = runTest {
        val l = testGraph()
        l.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        l.wait(waiting())
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")), audience = Audience.ADULT)
        l.look()
        assertEquals(1, l.found().size)
        l.prefs.set(SfwModePref, true)
        l.look()
        assertEquals(1, l.found().size, "the content gate hides the work by it")
        l.toLink.refuse(setOf("w"))
        assertEquals(listOf(0, 1), l.list().single().run { listOf(finds.size, refused.size) })
    }

    @Test fun anInstalledExtensionStartsTheSearch() = runTest {
        val l = testGraph()
        l.wait(waiting())
        val run = launch { l.toLink.run() }
        l.install("a.ext", "a.test", shelf("a.test", Shelved("h", "Harbor", mal = "7")))
        assertEquals("h", l.toLink.works().first { it.single().finds.isNotEmpty() }.single().finds.single().target.seriesId)
        run.cancel()
    }

    @Test fun aRefusedSeriesIsNotOfferedAgain() = runTest {
        val l = testGraph()
        l.wait(waiting())
        val code = shelf("a.test", Shelved("h", "Harbor", mal = "7"))
        l.install("a.ext", "a.test", code)
        l.look()
        val refused = l.toLink.refuse(setOf("w"))
        assertEquals(emptyList(), l.found())
        l.db.extensions().deleteInstalled("a.ext")
        l.look()
        l.install("a.ext", "a.test", code)
        l.look()
        assertEquals(emptyList(), l.found())
        l.toLink.offerAgain(refused)
        assertEquals(listOf("h"), l.found().map { it.seriesId })
    }

    @Test fun aLinkSavesTheWorkWithWhatTheOtherAppKnew() = runTest {
        val l = testGraph()
        l.wait(waiting().copy(notes = "n", repeats = 1))
        assertFalse(l.toLink.isSaved("a.ext", "h"))
        assertEquals(1, l.toLink.link(mapOf("w" to harbor)).count)
        val row = assertNotNull(l.db.tracked().get("a.ext", "h"))
        assertEquals(listOf<Any?>("Harbor (2024)", TrackStatus.CURRENT, 80, 3, 14, "2026-05-03", "n", 1), listOf(row.title, row.status, row.score, row.progress, row.total, row.startedOn, row.notes, row.repeats))
        assertEquals(listOf("Sea"), row.tagList)
        assertEquals(listOf(1.0, 2.0, 3.0), l.db.pendingProgress().forWork("a.ext", "h").mapNotNull { it.number }.sorted())
        assertNull(l.db.externalIds().get(LocalKeys.tracked("a.ext", "h"), "mal"), "a linked work is pushed, and nothing says what the service has")
        assertEquals(ExternalId(harborKey, "mal", "7", ExternalIdOrigin.USER, false, 0), l.db.externalIds().get(harborKey, "mal")?.copy(updatedAtMillis = 0))
        assertEquals(emptyList(), l.list())
        assertTrue(l.toLink.isSaved("a.ext", "h"))
    }

    @Test fun aListReadAgainFindsTheWorkThatWasLinked() = runTest {
        val l = testGraph()
        l.wait(waiting(ids = "anilist:3\nmal:7"))
        l.toLink.link(mapOf("w" to harbor))
        val placed = placeWorks(l.db, listOf(new("w", mapOf("mal" to "7"), listOf(mark("/c/4", 4.0)))), 2)
        assertEquals(listOf(setOf("w"), 1, 0), listOf(placed.filled, placed.marks, placed.added))
        assertEquals(emptyList(), l.list())
        assertEquals(4, l.db.tracked().get("a.ext", "h")?.progress)
    }

    @Test fun aListReadAgainFindsTheWorkThatALinkedSeriesWasJoinedTo() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.toLink.link(mapOf("w" to harbor))
        l.db.tracked().upsert(TrackedWork("b.ext", "x", ContentType.COMIC, "Mine", addedAtMillis = 1, updatedAtMillis = 1))
        l.db.workSources().upsertAll(listOf("b.ext" to "x", "a.ext" to "h").mapIndexed { i, (source, id) -> WorkSource(source, id, "b.ext", "x", i, id, "", null, ContentType.COMIC, 1) })
        assertEquals(setOf("w"), placeWorks(l.db, listOf(new("w", mapOf("mal" to "7"))), 2).filled)
        assertEquals(emptyList(), l.list())
    }

    @Test fun theMarksAndTheRecordsOfTheFileMoveToTheSeries() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.db.pendingProgress().insertAll(listOf(PendingProgress(WAITING_SOURCE, "w", "/c/9", 9.0, "Nine", true, 0, 5)))
        l.db.trackerRecords().upsertAll(listOf(TrackerRecord(WAITING_SOURCE, "w", "mal", "7", null, "Harbor", "", 1, 8.0, 9.0, 12, null, null, 5)))
        l.toLink.link(mapOf("w" to harbor))
        assertEquals(listOf("a.ext" to "/c/9"), l.db.pendingProgress().list().map { it.source to it.chapterUrl })
        assertEquals(listOf("a.ext" to "h"), l.db.trackerRecords().list().map { it.source to it.seriesId })
        assertEquals(true, l.db.externalIds().get(LocalKeys.tracked("a.ext", "h"), "mal")?.confirmed, "the record says what the service has")
        assertEquals(1, l.db.tracked().get("a.ext", "h")?.progress)
    }

    @Test fun aRecordOfAnotherEntryLinksNothing() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.db.trackerRecords().upsertAll(listOf(TrackerRecord(WAITING_SOURCE, "w", "mal", "99", null, "Harbor", "", 1, 8.0, 9.0, 12, null, null, 5)))
        l.toLink.link(mapOf("w" to harbor))
        assertNull(l.db.externalIds().get(LocalKeys.tracked("a.ext", "h"), "mal"))
    }

    private suspend fun TestGraph.saveHarbor(): TrackedWork {
        val row = TrackedWork("a.ext", "h", ContentType.COMIC, "Mine", status = TrackStatus.PAUSED, score = 30, progress = 1, addedAtMillis = 1, updatedAtMillis = 1)
        db.tracked().upsert(row)
        db.pendingProgress().insertAll(listOf(PendingProgress("a.ext", "h", "/c/1", 1.0, "One", true, 0, 1)))
        return row
    }

    @Test fun aLinkToASavedWorkKeepsWhatItHas() = runTest {
        val l = testGraph()
        l.saveHarbor()
        l.wait(waiting())
        l.toLink.link(mapOf("w" to harbor))
        val row = assertNotNull(l.db.tracked().get("a.ext", "h"))
        assertEquals(listOf<Any?>("Mine", TrackStatus.PAUSED, 30, "2026-05-03", listOf("Sea")), listOf(row.title, row.status, row.score, row.startedOn, row.tagList))
        assertEquals(3, row.progress)
        assertEquals(listOf(1.0, 2.0, 3.0), l.db.pendingProgress().forWork("a.ext", "h").mapNotNull { it.number }.sorted())
    }

    @Test fun undoingALinkPutsAllBack() = runTest {
        val l = testGraph()
        val saved = l.saveHarbor()
        l.wait(waiting(), waiting("new", "New", ids = "mal:9"))
        val said = ExternalId(harborKey, "mal", "7", ExternalIdOrigin.EXTENSION, false, 1)
        l.db.externalIds().put(said)
        val before = l.list()
        val linked = l.toLink.link(mapOf("w" to harbor, "new" to harbor.copy(seriesId = "n")))
        assertEquals(emptyList(), l.list())
        l.toLink.undo(linked)
        assertEquals(before, l.list())
        assertEquals(listOf(saved), l.db.tracked().list())
        assertEquals(listOf("/c/1"), l.db.pendingProgress().list().map { it.chapterUrl })
        assertEquals(listOf(said), l.db.externalIds().list())
    }

    @Test fun aLinkedWorkThatChangedSinceIsNotUndone() = runTest {
        val l = testGraph()
        l.wait(waiting())
        val linked = l.toLink.link(mapOf("w" to harbor))
        l.db.tracked().upsert(assertNotNull(l.db.tracked().get("a.ext", "h")).copy(notes = "changed"))
        l.toLink.undo(linked)
        assertEquals("changed", l.db.tracked().get("a.ext", "h")?.notes)
        assertEquals(emptyList(), l.list())
    }

    @Test fun aRemovedWorkComesBackWhole() = runTest {
        val l = testGraph()
        l.wait(waiting())
        l.db.pendingProgress().insertAll(listOf(PendingProgress(WAITING_SOURCE, "w", "/c/1", 1.0, "One", true, 0, 5)))
        val removed = assertNotNull(l.toLink.remove("w"))
        assertEquals(emptyList(), l.list())
        assertEquals(emptyList(), l.db.pendingProgress().list())
        l.toLink.restore(removed)
        assertEquals(waiting(), l.list().single().work)
        assertEquals(1, l.db.pendingProgress().list().size)
        assertNull(l.toLink.remove("gone"))
    }

    private fun mark(link: String, number: Double?, finished: Boolean = true) = PendingProgress("", "", link, number, "", finished, 0, 5)

    private fun new(id: String, ids: Map<String, String>, marks: List<PendingProgress> = emptyList(), score: Int? = null, title: String = "Harbor", app: String = "Mihon", link: String? = null, progress: Int = 0) = NewWaiting(id, app, ContentType.COMIC, ids, link) {
        ImportedWork(ContentType.COMIC, title, "", null, TrackStatus.PLANNED, score, emptyList(), null, null, 1, progress = progress, marks = marks, ids = ids)
    }

    private suspend fun TestGraph.marked(source: String, seriesId: String) = db.pendingProgress().forWork(source, seriesId).map { it.chapterUrl to it.finished }.toSet()

    @Test fun anEntryTwoFilesHaveIsMarkedOnce() = runTest {
        val l = testGraph()
        val ids = mapOf("mal" to "7")
        addWaiting(l.db, listOf(new("one", ids, listOf(mark("/a/1", 1.0), mark("/a/2", 2.0, finished = false))), new("two", ids, listOf(mark("/b/1", 1.0), mark("/b/3", 3.0)))), 1)
        assertEquals(setOf("/a/1" to true, "/a/2" to false, "/b/3" to true), l.marked(WAITING_SOURCE, "one"))
        assertEquals(2, l.list().single().work.progress)
        addWaiting(l.db, listOf(new("one", ids, listOf(mark("/a/2", 2.0), mark("/a/10", 10.1f.toDouble())))), 2)
        assertEquals(setOf("/a/1" to true, "/a/2" to true, "/b/3" to true, "/a/10" to true), l.marked(WAITING_SOURCE, "one"), "a newer file finished what was begun")
        assertEquals(4, l.list().single().work.progress)
        addWaiting(l.db, listOf(new("two", ids, listOf(mark("/b/10", 10.1)))), 3)
        assertEquals(4, l.list().single().work.progress, "Mihon's 10.1 is a Float")
    }

    @Test fun aCountThatGoesFurtherThanTheMarksIsLinkedToo() = runTest {
        val l = testGraph()
        l.wait(waiting().copy(progress = 3))
        val marks = listOf(mark("/a/2", 2.0), mark("/a/3", 3.0, finished = false))
        addWaiting(l.db, listOf(new("one", mapOf("mal" to "7"), marks)), 1)
        assertEquals(3, l.list().single().work.progress)
        l.toLink.link(mapOf("w" to harbor))
        assertEquals(setOf(1.0 to true, 2.0 to true, 3.0 to true), l.db.pendingProgress().forWork("a.ext", "h").map { it.number to it.finished }.toSet())
        assertEquals(3, l.db.tracked().get("a.ext", "h")?.progress)
    }

    @Test fun aCountThatComesAfterTheMarksIsMarkedBesideThem() = runTest {
        val l = testGraph()
        val ids = mapOf("mal" to "7")
        addWaiting(l.db, listOf(new("one", ids, listOf(mark("/a/1", 1.0), mark("/b/1", 1.0), mark("/a/2", 2.0), mark("/b/2", 2.0), mark("/a/3", 3.0, finished = false)))), 1)
        repeat(2) { addWaiting(l.db, listOf(new("two", ids, app = "MyAnimeList", progress = 4)), 2) }
        assertEquals(setOf("/a/1" to true, "/b/1" to true, "/a/2" to true, "/b/2" to true, placeLink(3) to true, placeLink(4) to true), l.marked(WAITING_SOURCE, "one"))
    }

    @Test fun twoCountsOfOneWorkKeepTheHigher() = runTest {
        val l = testGraph()
        val ids = mapOf("mal" to "7")
        for ((i, count) in listOf(4, 6, 5).withIndex()) addWaiting(l.db, listOf(new("one", ids, app = "MyAnimeList", progress = count)), i + 1L)
        assertEquals(6, l.list().single().work.progress)
        assertEquals(emptySet(), l.marked(WAITING_SOURCE, "one"))
    }

    @Test fun aMarkBegunGivesWayToTheOneThatFinishedTheEntry() = runTest {
        val l = testGraph()
        val ids = mapOf("mal" to "7")
        addWaiting(l.db, listOf(new("one", ids, listOf(mark("/a/1", 1.0, finished = false), mark("/a/2", 2.0, finished = false))), new("two", ids, listOf(mark("/b/1", 1.0)))), 1)
        assertEquals(setOf("/a/2" to false, "/b/1" to true), l.marked(WAITING_SOURCE, "one"))
    }

    @Test fun twoWorksLinkedToOneSeriesCountAnEntryOnce() = runTest {
        val l = testGraph()
        addWaiting(l.db, listOf(new("one", emptyMap(), listOf(mark("/a/1", 1.0), mark("/a/2", 2.0))), new("two", emptyMap(), listOf(mark("/b/2", 2.0), mark("/b/3", 3.0)))), 1)
        l.toLink.link(mapOf("one" to harbor, "two" to harbor))
        assertEquals(setOf("/a/1" to true, "/a/2" to true, "/b/3" to true), l.marked("a.ext", "h"))
        assertEquals(3, l.db.tracked().get("a.ext", "h")?.progress)
    }

    @Test fun aSavedWorkWithTheSameIdTakesTheWorkIn() = runTest {
        val l = testGraph()
        val ids = mapOf("mal" to "7")
        addWaiting(l.db, listOf(new("one", ids, listOf(mark("/k/9", 9.0), mark("/b/5", 5.0), mark("/b/x", null)))), 1)
        l.saveHarbor()
        l.db.externalIds().put(ExternalId(LocalKeys.tracked("a.ext", "h"), "mal", "7", ExternalIdOrigin.USER, true, 1))
        val placed = placeWorks(l.db, listOf(new("one", ids, listOf(mark("/b/1", 1.0), mark("/b/2", 2.0), mark("/b/5", 5.0, finished = false), mark("/b/x", null, finished = false)), score = 90), new("two", mapOf("mal" to "8"))), 2)
        assertEquals(listOf(setOf("one"), 4, 1), listOf(placed.filled, placed.marks, placed.added))
        assertEquals(listOf("two"), l.list().map { it.work.id }, "it waits no more")
        assertEquals(setOf("/c/1" to true, "/b/2" to true, "/b/5" to true, "/b/x" to true, "/k/9" to true), l.marked("a.ext", "h"), "with what an earlier file had of it")
        assertEquals(listOf(30, 5), assertNotNull(l.db.tracked().get("a.ext", "h")).run { listOf(score, progress) })
    }

    @Test fun aWorkAddedAgainIsFilledInAndNotRepeated() = runTest {
        val l = testGraph()
        assertEquals(1, addWaiting(l.db, listOf(new("one", mapOf("mal" to "7"))), 1))
        val again = listOf(
            new("one", mapOf("mal" to "7")),
            new("two", mapOf("mal" to "7", "anilist" to "3"), score = 90, title = "Kami", app = "MyAnimeList", link = "https://a.test/title/h"),
        )
        assertEquals(0, addWaiting(l.db, again, 2))
        val row = l.list().single().work
        assertEquals(listOf<Any?>("one", "Harbor", 90, "https://a.test/title/h", "anilist:3\nmal:7"), listOf(row.id, row.title, row.score, row.link, row.externalIds))
    }
}
