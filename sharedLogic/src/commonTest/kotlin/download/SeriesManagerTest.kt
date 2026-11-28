package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.chapterPages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.unconfinedTestDispatcher
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.file.Files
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

private class SeriesEnv(bundle: String = SERIES_BUNDLE) {
    val keys = Keys()
    val lib = Library(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "{}") },
        scope = CoroutineScope(unconfinedTestDispatcher()),
        clock = { 1_000_000L },
    )
    val dir: File = Files.createTempDirectory("series").toFile().also { it.deleteOnExit() }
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
        m = DownloadManager(lib, FakeDownloadHost(dir), http, lib.scope, { "de" }, { error("a chapter never asks for streams") }, pages = { lib.chapterPages(it.source, it.itemId, forDownload = true) })
    }

    val dao get() = lib.db.downloads()
    suspend fun put(id: String, status: DownloadStatus) = dao.upsert(DownloadEntry(SRC, id, ContentType.COMIC, "Chapter $id", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1))

    suspend fun finish(id: String, finished: Boolean = true) = lib.db.history().upsert(HistoryEntry(SRC, id, ContentType.COMIC, "Chapter $id", "u", positionMillis = 0, durationMillis = null, lastWatchedAtMillis = 1, finished = finished))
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
}
