package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntriesAhead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import okio.Path
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "series.ext"

// why: two sections, the first spanning two cursor pages, the last chapter of the second unavailable, so a walk must reach every end and skip it
private const val SERIES_BUNDLE = """
const ch = (n, extra = {}) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "u",
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: n < 4 ? "v1" : "v2", section: n < 4 ? 1 : 2, number: n }, ...extra });
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 }, { id: "v2", title: "Volume 2", number: 2 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "v1") return cursor ? { items: [ch(3)] } : { items: [ch(1), ch(2)], nextCursor: "p2" };
    return { items: [ch(4), ch(5), ch(6, { unavailable: "Removed" })] };
  },
  async pages(itemId) { return { images: [{ url: "https://example.org/" + itemId + "/1.png" }] }; } };"""

private fun chapter(n: Int) = PlayItem(SRC, "c$n", ContentType.COMIC, "Chapter $n", "u", entry = EntryRef("cm", "Comic", if (n < 4) "v1" else "v2", if (n < 4) 1 else 2, n.toDouble()))

// why: v1 cycles (p2 -> p1 -> p2), v2 is plain; every walk must end and list each chapter once
private const val CYCLE_BUNDLE = """
const ch = (n) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "u",
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: n < 4 ? "v1" : "v2", section: n < 4 ? 1 : 2, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 }, { id: "v2", title: "Volume 2", number: 2 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "v1") return cursor === "p2" ? { items: [ch(3)], nextCursor: "p1" } : cursor === "p1" ? { items: [ch(2)], nextCursor: "p2" } : { items: [ch(1), ch(2)], nextCursor: "p2" };
    return { items: [ch(4)] };
  },
  async pages(itemId) { return { images: [{ url: "https://example.org/" + itemId + "/1.png" }] }; } };"""

// why: one volume of twelve pages, a chapter on each, more than a lookup that nobody asked for reads
private const val ONE_A_PAGE_BUNDLE = """
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    const n = Number(cursor || 1);
    return { items: [{ id: "c" + n, type: "comic", title: "Chapter " + n, url: "u", entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v1", section: 1, number: n } }], nextCursor: n < 12 ? String(n + 1) : undefined };
  },
  async pages(itemId) { return { images: [{ url: "https://example.org/" + itemId + "/1.png" }] }; } };"""

// why: one volume of three pages, a chapter on each, and one between the first two once the source has it
private const val GROWING_BUNDLE = """
const ch = (n) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "u", entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    const n = Number(cursor || 1);
    const grown = n === 2 && (await http.get("https://example.org/2")).body === "grown";
    return { items: grown ? [ch(1.5), ch(2)] : [ch(n)], nextCursor: n < 3 ? String(n + 1) : undefined };
  },
  async pages(itemId) { return { images: [{ url: "https://example.org/" + itemId + "/1.png" }] }; } };"""

private fun paged(n: Int) = PlayItem(SRC, "c$n", ContentType.COMIC, "Chapter $n", "u", entry = EntryRef("cm", "Comic", "v1", 1, n.toDouble()))

// why: an Error (out of memory, a broken JVM) is not an Exception, so a test throws one of its own
private class SourceFatal : Error("fatal")

/** [real], except that a chapter of the section "down" throws what [failure] makes, once the call is [called]. */
private class FailingSource(private val real: SeriesRepository, private val failure: () -> Throwable) : SeriesRepository by real {
    val called = CompletableDeferred<Unit>()

    private fun check(ref: EntryRef) {
        if (ref.sectionId == "down") {
            called.complete(Unit)
            throw failure()
        }
    }

    override suspend fun entriesAhead(source: String, ref: EntryRef, currentId: String, count: Int, skipRead: Boolean): EntriesAhead {
        check(ref)
        return real.entriesAhead(source, ref, currentId, count, skipRead)
    }
}

private class SeriesEnv(
    bundle: String = SERIES_BUNDLE,
    scope: CoroutineScope = CoroutineScope(UnconfinedTestDispatcher()),
    clock: () -> Long = { 1_000_000L },
    answer: () -> String = { "{}" },
    series: (SeriesRepository) -> SeriesRepository = { it },
) {
    val keys = Keys()
    val lib = TestGraph(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), answer()) },
        scope = scope,
        clock = clock,
    )
    val dir: Path = tempDirectory("series")
    val http = HttpClient(MockEngine { respond("", HttpStatusCode.OK) })
    val m: DownloadManager

    init {
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            lib.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            lib.db.extensions().upsertInstalled(
                InstalledExtension(SRC, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        m = downloadManager(lib, fakeHost(dir), http, lib.scope, { "de" }, { error("a chapter never asks for streams") }, pages = { lib.seriesRepository.chapterPages(it.source, it.itemId, forDownload = true) }, seriesRepository = series(lib.seriesRepository))
    }

    val dao get() = lib.db.downloads()
    suspend fun put(id: String, status: DownloadStatus) = dao.upsert(DownloadEntry(SRC, id, ContentType.COMIC, "Chapter $id", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1))

    suspend fun finish(id: String, finished: Boolean = true) = lib.db.history().upsert(HistoryEntry(SRC, id, ContentType.COMIC, "Chapter $id", "u", positionMillis = 0, durationMillis = null, lastWatchedAtMillis = 1, finished = finished))

    /** Chapter [n] downloaded, as the reader leaves it. */
    suspend fun done(n: Int, kind: DownloadKind = DownloadKind.MANUAL, pinned: Boolean = false) = dao.upsert(chapter(n).toDownloadEntry(kind, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.DONE, pinned = pinned))

    /** The history row of chapter [n] opened on this device. */
    fun opened(n: Int) = HistoryEntry(SRC, "c$n", ContentType.COMIC, "Chapter $n", "u", lastWatchedAtMillis = 2, entry = chapter(n).entry)
}

class SeriesManagerTest {
    @Test fun seriesChaptersWalksEverySectionInOrderAndFlagsReadAndDownloaded() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.finish("c2")
        t.finish("c3", finished = false)
        t.put("c4", DownloadStatus.QUEUED)
        val all = t.m.seriesChapters(SRC, "cm", "Comic")
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5"), all.map { it.item.itemId }, "both sections walked to their end, the unavailable c6 left out")
        assertEquals(listOf("c2"), all.filter { it.read }.map { it.item.itemId })
        assertEquals(listOf("c4"), all.filter { it.downloaded }.map { it.item.itemId })
    }

    @Test fun aCyclicCursorEndsSeriesChaptersAndDownloadSection() = runBlocking<Unit> {
        val t = SeriesEnv(CYCLE_BUNDLE)
        assertEquals(listOf("c1", "c2", "c3", "c4"), t.m.seriesChapters(SRC, "cm", "Comic").map { it.item.itemId })
        assertEquals(3, t.m.downloadSection(SRC, EntryRef("cm", "Comic", "v1", 1)))
    }

    @Test fun downloadChaptersCountsOnlyNewRows() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.put("c2", DownloadStatus.FAILED)
        val queued = t.m.downloadChapters(listOf(1, 2, 3).map { SeriesChapter(chapter(it), read = false, downloaded = false) })
        assertEquals(2, queued)
        assertEquals(setOf("c1", "c2", "c3"), t.dao.list().map { it.itemId }.toSet())
        assertEquals(DownloadStatus.QUEUED, t.dao.get(SRC, "c1")!!.status)
        assertEquals(DownloadStatus.FAILED, t.dao.get(SRC, "c2")!!.status)
    }

    @Test fun cancelAllRemovesQueuedRowsAndKeepsDoneOnes() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.put("c1", DownloadStatus.DONE)
        t.put("c2", DownloadStatus.QUEUED)
        t.put("c3", DownloadStatus.PAUSED)
        t.m.cancelAll(t.dao.list())
        assertEquals(listOf("c1"), t.dao.list().map { it.itemId })
    }

    @Test fun deleteAllRemovesEveryRow() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.put("c1", DownloadStatus.DONE)
        t.put("c2", DownloadStatus.FAILED)
        t.m.deleteAll(t.dao.list())
        assertTrue(t.dao.list().isEmpty())
        assertNull(t.dao.get(SRC, "c1"))
    }

    @Test fun pauseAllThenResumeAllRoundTripsQueuedRows() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.put("c1", DownloadStatus.QUEUED)
        t.put("c2", DownloadStatus.QUEUED)
        t.m.pauseAll(t.dao.list())
        assertEquals(setOf(DownloadStatus.PAUSED), t.dao.list().map { it.status }.toSet())
        t.m.resumeAll(t.dao.list())
        assertEquals(setOf(DownloadStatus.QUEUED), t.dao.list().map { it.status }.toSet())
    }

    @Test fun readRowsAreTheDoneRowsWhoseChapterIsFinished() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.put("c1", DownloadStatus.DONE)
        t.put("c2", DownloadStatus.DONE)
        t.put("c3", DownloadStatus.QUEUED)
        t.put("c4", DownloadStatus.DONE)
        t.finish("c1")
        t.finish("c3")
        t.finish("c4", finished = false)
        assertEquals(listOf("c1"), t.m.readRows(t.dao.list()).map { it.itemId })
    }

    @Test fun readAlongQueuesTheNextChaptersAsArchiveRows() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.lib.prefs.set(DownloadAheadPref, 2)
        t.m.readAlong(t.opened(2))
        val rows = t.dao.list().associateBy { it.itemId }
        assertEquals(setOf("c3", "c4"), rows.keys, "the next two, across the section's second page and into the next section")
        assertTrue(rows.values.all { it.kind == DownloadKind.ARCHIVE && it.status == DownloadStatus.QUEUED && it.entry?.seriesId == "cm" })
    }

    @Test fun readAlongLeavesExistingAndRemovedChaptersAlone() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.lib.prefs.set(DownloadAheadPref, 3)
        t.lib.prefs.set(RemovedDownloadsPref, listOf(RemovedDownload(SRC, "c3")))
        t.done(4)
        t.m.readAlong(t.opened(2))
        assertEquals(setOf("c4", "c5"), t.dao.list().map { it.itemId }.toSet())
        assertEquals(DownloadKind.MANUAL, t.dao.get(SRC, "c4")!!.kind)
    }

    @Test fun readAlongFollowsTheWorksSkipReadChapters() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.lib.prefs.set(DownloadAheadPref, 1)
        t.lib.prefs.set(workReaderPref(SkipReadPref, SRC, "cm"), true)
        t.finish("c3")
        t.m.readAlong(t.opened(2))
        assertEquals(listOf("c4"), t.dao.list().map { it.itemId })
    }

    @Test fun readAlongDoesNothingWithBothSettingsOff() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.done(1)
        t.finish("c1")
        t.m.readAlong(t.opened(2))
        assertEquals(listOf("c1"), t.dao.list().map { it.itemId })
    }

    @Test fun deleteReadDropsTheWorksReadChaptersButNotTheOpenPinnedOrAheadOnes() = runBlocking<Unit> {
        val t = SeriesEnv()
        t.lib.prefs.set(DeleteReadPref, true)
        t.lib.prefs.set(DownloadAheadPref, 1)
        t.done(1, DownloadKind.ARCHIVE)
        t.done(2)
        t.done(3)
        t.done(4, pinned = true)
        t.done(5)
        listOf("c1", "c2", "c3", "c4").forEach { t.finish(it) }
        t.m.readAlong(t.opened(2))
        assertEquals(setOf("c2", "c3", "c4", "c5"), t.dao.list().map { it.itemId }.toSet(), "c1 read and deleted; c2 open, c3 next, c4 pinned, c5 unread")
        assertTrue(t.lib.prefs.prefValue(RemovedDownloadsPref).isEmpty(), "a chapter read on is not a removal")
    }

    @Test fun chaptersAheadThatAreNotKnownAreNotDeletedAsRead() = runBlocking<Unit> {
        val t = SeriesEnv(ONE_A_PAGE_BUNDLE)
        t.lib.prefs.set(DeleteReadPref, true)
        t.lib.prefs.set(DownloadAheadPref, 3)
        for (n in listOf(1, 8, 9)) {
            t.dao.upsert(paged(n).toDownloadEntry(DownloadKind.ARCHIVE, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.DONE))
            t.finish("c$n")
        }
        t.m.readAlong(HistoryEntry(SRC, "c7", ContentType.COMIC, "Chapter 7", "u", lastWatchedAtMillis = 2, entry = paged(7).entry))
        assertEquals(setOf("c8", "c9"), t.dao.list().map { it.itemId }.toSet(), "the walk stops at page five, so only what comes before the open chapter is known to be read on from")
    }

    @Test fun nothingAfterAChapterThePagesKeptDoNotListIsDeletedAsRead() = runBlocking<Unit> {
        var now = 1_000_000L
        var answer = "{}"
        val t = SeriesEnv(GROWING_BUNDLE, clock = { now }, answer = { answer })
        t.lib.prefs.set(DeleteReadPref, true)
        t.lib.prefs.set(DownloadAheadPref, 1)
        for (n in 1..3) {
            t.dao.upsert(paged(n).toDownloadEntry(DownloadKind.ARCHIVE, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.DONE))
            t.finish("c$n")
        }
        val open = HistoryEntry(SRC, "c1.5", ContentType.COMIC, "Chapter 1.5", "u", lastWatchedAtMillis = 2, entry = paged(1).entry?.copy(number = 1.5))
        t.lib.seriesRepository.readerNext(SRC, checkNotNull(open.entry), "c3")
        answer = "grown"
        now += 61_000
        t.m.readAlong(open)
        assertEquals(setOf("c2", "c3"), t.dao.list().map { it.itemId }.toSet(), "what is ahead of it is not known")
        t.lib.seriesRepository.readerNext(SRC, open.entry, "c1.5")
        t.m.readAlong(open)
        assertEquals(setOf("c2"), t.dao.list().map { it.itemId }.toSet(), "once the reader has read the pages again, it is")
    }

    private fun theWatchGoesOnAfter(failure: () -> Throwable) = runBlocking<Unit> {
        val threads = TestThreads()
        val scope = threads.scope()
        lateinit var source: FailingSource
        val t = SeriesEnv(scope = scope) { real -> FailingSource(real, failure).also { source = it } }
        t.lib.prefs.set(DownloadAheadPref, 1)
        t.m.start()
        t.lib.history.recordPageProgress(PlayItem(SRC, "bad", ContentType.COMIC, "Bad", "u", entry = EntryRef("cm", "Comic", "down", 9, 9.0)), 0, 10)
        threads.use {
            it.run { withTimeout(10_000) { source.called.await() } }
            t.lib.history.recordPageProgress(chapter(1), 0, 10)
            it.run { withTimeout(10_000) { t.dao.observe().first { rows -> rows.any { r -> r.itemId == "c2" } } } }
            scope.cancel()
        }
    }

    @Test fun anExceptionFromTheSourceOnOneChapterDoesNotEndTheWatch() = theWatchGoesOnAfter { IllegalStateException("source down") }

    @Test fun anErrorOnOneChapterDoesNotEndTheWatchNorTheRunner() = theWatchGoesOnAfter { SourceFatal() }

    @Test fun aChapterOpenedOnThisDeviceStartsReadAlongAndOneFromAnotherDoesNot() = runBlocking<Unit> {
        val threads = TestThreads()
        val scope = threads.scope()
        val t = SeriesEnv(scope = scope)
        t.lib.prefs.set(DownloadAheadPref, 1)
        t.m.start()
        t.lib.db.history().upsert(t.opened(3).copy(deviceId = "another", lastWatchedAtMillis = 5))
        t.lib.history.recordPageProgress(chapter(1), 0, 10)
        threads.use {
            it.run { withTimeout(10_000) { t.dao.observe().first { rows -> rows.any { r -> r.itemId == "c2" } } } }
            assertNull(t.dao.get(SRC, "c4"), "the row synced from another device starts nothing")
            scope.cancel()
        }
    }
}
