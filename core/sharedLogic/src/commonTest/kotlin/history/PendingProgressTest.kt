package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.matchPending
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "test.ext"

// why: one section of three chapters, all with a url and a number
private const val CHAPTERS_BUNDLE = """
const ch = (id, n) => ({ id, type: "comic", title: "Ch " + n, url: "https://site.test/chapter/" + id + "/",
  entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://site.test/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) { return { items: [ch("a1", 1), ch("a2", 2), ch("a3", 3)] }; } };"""

private const val EPISODES_BUNDLE = """
const ep = (id, n) => ({ id, type: "video", title: "Ep " + n, url: "https://site.test/ep/" + id, durationSeconds: 1400,
  entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://site.test/sr", sections: [ { id: "s1", title: "Season 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) { return { items: [ep("e1", 1), ep("e2", 2)] }; } };"""

class PendingProgressTest {
    private val keys = Keys()

    private fun graph(code: String = CHAPTERS_BUNDLE): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "{}") },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            clock = { 1_000_000L },
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SRC, "https://repo.test/index.json", "Test", "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())),
            )
        }
        return l
    }

    private fun item(id: String, number: Double?, url: String = "https://site.test/chapter/$id/") = Item(id, ContentType.COMIC, "Ch $id", url, entry = number?.let { EntryRef("sr", "Show", "s1", 1, it) })
    private fun pending(link: String, number: Double? = null, finished: Boolean = true, page: Int = 0, seriesId: String = "sr", section: Int? = null) = PendingProgress(SRC, seriesId, link, number, "t", finished, page, 5, section)
    private fun work(progress: Int = 0, status: TrackStatus = TrackStatus.PAUSED, seriesId: String = "sr") = TrackedWork(SRC, seriesId, ContentType.COMIC, "Show", status = status, progress = progress, addedAtMillis = 1, updatedAtMillis = 1)
    private fun record(seriesId: String, updated: Long = 10, status: Int = 1) = TrackerRecord(SRC, seriesId, "mal", "99", 7, "Show", "https://mal/99", status, 8.5, 12.0, 30, "2020-01-02", "2021-03-04", updated)

    @Test fun matchPendingByLinkThenByNumber() {
        val items = listOf(item("a1", 1.0), item("a2", 2.0))
        assertEquals(items[0], matchPending(listOf(pending("/chapter/a1")), items).single().second)
        assertEquals(items[1], matchPending(listOf(pending("/gone", number = 2.0)), items).single().second)
        val twins = listOf(item("a2", 2.0), item("b2", 2.0))
        assertTrue(matchPending(listOf(pending("/gone", number = 2.0)), twins).isEmpty())
        val byLink = matchPending(listOf(pending("/chapter/a2"), pending("/gone", number = 2.0)), items)
        assertEquals(listOf(items[1]), byLink.map { it.second })
        assertEquals("/chapter/a2", byLink.single().first.chapterUrl)
    }

    @Test fun aMarkOfASectionFindsItsEntryThereOnly() {
        val season = listOf(Item("e3", ContentType.VIDEO, "Ep 3", "u", entry = EntryRef("sr", "Show", "s1", 1, 3.0)))
        assertTrue(matchPending(listOf(pending("work|a|x", number = 3.0, section = 2)), season, seasons = true).isEmpty())
        assertEquals("e3", matchPending(listOf(pending("work|a|x", number = 3.0, section = 1)), season, seasons = true).single().second.id)
        assertEquals("e3", matchPending(listOf(pending("/gone", number = 3.0)), season, seasons = true).single().second.id, "an imported mark with no season is of the first")
        val volume = listOf(item("c3", 3.0))
        assertEquals("c3", matchPending(listOf(pending("work|a|x", number = 3.0)), volume).single().second.id)
        assertTrue(matchPending(listOf(pending("work|a|x", number = 3.0, section = 2)), volume).isEmpty())
    }

    @Test fun openingASectionAppliesWhatItNames() = runBlocking<Unit> {
        val l = graph()
        l.db.tracked().upsert(work(progress = 2))
        l.db.pendingProgress().insertAll(listOf(pending("/chapter/a1"), pending("/chapter/a3", finished = false, page = 4), pending("/chapter/zz")))
        l.seriesRepository.sectionEntries(SRC, "sr", "s1")
        val a1 = l.db.history().get(SRC, "a1")!!
        val a3 = l.db.history().get(SRC, "a3")!!
        assertTrue(a1.finished)
        assertEquals(4, a3.progress.resumePage)
        assertEquals("sr", a1.entry!!.seriesId)
        assertEquals("sr", a3.entry!!.seriesId)
        assertEquals(listOf("/chapter/zz"), l.db.pendingProgress().list().map { it.chapterUrl })
        val row = l.db.tracked().get(SRC, "sr")!!
        assertEquals(TrackStatus.PAUSED, row.status)
        assertEquals(2, row.progress)
        l.scope.cancel()
    }

    @Test fun aPlaceInAnEpisodeIsATimeInIt() = runBlocking<Unit> {
        val l = graph(EPISODES_BUNDLE)
        l.db.pendingProgress().insertAll(listOf(pending("/ep/e1"), pending("/gone", number = 2.0, finished = false, page = 83_000)))
        l.seriesRepository.sectionEntries(SRC, "sr", "s1")
        assertTrue(l.db.history().get(SRC, "e1")!!.finished)
        val e2 = l.db.history().get(SRC, "e2")!!
        assertEquals(listOf<Any?>(83_000L, 1_400_000L, false), listOf(e2.positionMillis, e2.durationMillis, e2.finished))
        l.scope.cancel()
    }

    @Test fun aRefreshAppliesToo() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().upsert(Subscription(SRC, "sr", "Show", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        l.db.pendingProgress().insertAll(listOf(pending("/chapter/a2")))
        l.feed.refresh()
        assertTrue(l.db.history().get(SRC, "a2")!!.finished)
        assertTrue(l.db.pendingProgress().list().isEmpty())
        l.scope.cancel()
    }

    @Test fun localProgressWins() = runBlocking<Unit> {
        val l = graph()
        val ref = EntryRef("sr", "Show", "s1", 1, 1.0)
        l.db.history().upsert(HistoryEntry(SRC, "a1", ContentType.COMIC, "x", "u", positionMillis = 9, durationMillis = 20, lastWatchedAtMillis = 3, finished = true, entry = ref))
        l.db.history().upsert(HistoryEntry(SRC, "a3", ContentType.COMIC, "x", "u", positionMillis = 7, durationMillis = 20, lastWatchedAtMillis = 3, entry = ref))
        l.db.pendingProgress().insertAll(listOf(pending("/chapter/a1"), pending("/chapter/a3", finished = false, page = 2)))
        l.seriesRepository.sectionEntries(SRC, "sr", "s1")
        assertEquals(9, l.db.history().get(SRC, "a1")!!.positionMillis)
        assertEquals(3, l.db.history().get(SRC, "a1")!!.lastWatchedAtMillis)
        assertEquals(7, l.db.history().get(SRC, "a3")!!.pageIndex)
        assertTrue(l.db.pendingProgress().list().isEmpty())
        l.scope.cancel()
    }

    @Test fun progressCountsPendingReads() = runTest {
        val l = testGraph()
        l.db.history().upsert(HistoryEntry(SRC, "a1", ContentType.COMIC, "x", "u", lastWatchedAtMillis = 3, finished = true, entry = EntryRef("sr", "Show", "s1", 1, 1.0)))
        l.db.pendingProgress().insertAll(listOf(pending("/a"), pending("/b"), pending("/c", finished = false, page = 3), pending("/d", seriesId = "other")))
        assertEquals(3, l.db.tracked().finishedEntries(SRC, "sr"))
    }

    @Test fun untrackDropsPendingAndRecords() = runTest {
        val l = testGraph()
        l.db.tracked().insertAll(listOf(work(), work(seriesId = "other")))
        l.db.pendingProgress().insertAll(listOf(pending("/a"), pending("/a", seriesId = "other")))
        l.db.trackerRecords().upsertAll(listOf(record("sr"), record("other")))
        l.tracking.untrack(SRC, "sr")
        assertEquals(listOf("other"), l.db.pendingProgress().list().map { it.seriesId })
        assertEquals(listOf("other"), l.db.trackerRecords().list().map { it.seriesId })
        assertNull(l.db.tracked().get(SRC, "sr"))
    }

    @Test fun noPendingNoWork() = runBlocking<Unit> {
        val l = graph()
        l.seriesRepository.sectionEntries(SRC, "sr", "s1")
        assertTrue(l.db.history().list().isEmpty())
        l.scope.cancel()
    }

    @Test fun backupCarriesThemInTitles() = runTest {
        val src = testGraph()
        src.db.pendingProgress().insertAll(listOf(pending("/a", number = 1.5), pending("/b", finished = false, page = 3, section = 2)))
        src.db.trackerRecords().upsertAll(listOf(record("sr")))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        assertEquals(src.db.pendingProgress().list().toSet(), dst.db.pendingProgress().list().toSet())
        assertEquals(src.db.trackerRecords().list(), dst.db.trackerRecords().list())

        val merge = testGraph()
        merge.db.pendingProgress().insertAll(listOf(pending("/a", number = 9.0)))
        merge.db.trackerRecords().upsertAll(listOf(record("sr", updated = 5, status = 3)))
        merge.backup.restore(src.backup.export())
        assertEquals(9.0, merge.db.pendingProgress().list().single { it.chapterUrl == "/a" }.number)
        assertEquals(2, merge.db.pendingProgress().list().size)
        assertEquals(1, merge.db.trackerRecords().list().single().status)

        val replace = testGraph()
        replace.db.pendingProgress().insertAll(listOf(pending("/old")))
        replace.db.trackerRecords().upsertAll(listOf(record("old")))
        replace.backup.restore(replace.backup.previewRestore(src.backup.export()), mode = RestoreMode.REPLACE)
        assertEquals(setOf("/a", "/b"), replace.db.pendingProgress().list().map { it.chapterUrl }.toSet())
        assertEquals(listOf("sr"), replace.db.trackerRecords().list().map { it.seriesId })
    }

    @Test fun anExportWithoutTitlesLeavesBothTablesAlone() = runTest {
        val src = testGraph()
        src.db.pendingProgress().insertAll(listOf(pending("/a")))
        src.db.trackerRecords().upsertAll(listOf(record("sr")))
        val bytes = src.backup.export(setOf(BackupSection.PLAYLISTS))
        val dst = testGraph()
        dst.db.pendingProgress().insertAll(listOf(pending("/keep")))
        dst.backup.restore(dst.backup.previewRestore(bytes), mode = RestoreMode.REPLACE)
        assertEquals(listOf("/keep"), dst.db.pendingProgress().list().map { it.chapterUrl })
        assertTrue(dst.db.trackerRecords().list().isEmpty())
    }
}
