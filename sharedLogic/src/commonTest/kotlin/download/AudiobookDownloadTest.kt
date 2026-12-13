package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.recordPartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.restoreBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.resolveMedia
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val REPO = "https://repo.test/index.json"

// why: the chapter list comes from the fake server, so a test can change the book's edition between two runs
private const val BUNDLE = """
globalThis.extension = {
  async detail(id) {
    const parts = JSON.parse((await http.get("https://example.org/parts")).body).map((p, i) => ({ id: p, title: "Chapter " + (i + 1), durationSeconds: 60 * (i + 1) }));
    return { item: { id, type: "audiobook", title: "Book", url: "https://example.org/" + id }, narrators: ["Reader"], parts };
  },
  async streams(id) { return { streams: [{ url: "https://example.org/audio/" + id + ".mp3", kind: "audio-only", mimeType: "audio/mpeg" }] }; },
  async progress(id) { const r = await http.get("https://example.org/progress/" + id); return r.body === "" ? null : JSON.parse(r.body); },
  async setProgress(id, partId, s, f) { }
};
"""

private class BookEnv {
    var now = 1_000_000L
    var offline = false
    var progress = ""
    var parts = """["c1","c2","c3"]"""
    val lib = testLibrary(
        extensionHttp = HttpFetcher {
            if (offline) throw IOException("offline")
            HttpResponse(it.url, 200, emptyMap(), if (it.url.endsWith("/parts")) parts else progress)
        },
        clock = { now },
    )
    val dir: File = Files.createTempDirectory("audiobook").toFile().also { it.deleteOnExit() }
    val host = FakeDownloadHost(dir)
    val requests = mutableListOf<String>()
    val failing = mutableSetOf<String>()
    val http = HttpClient(
        MockEngine { req ->
            val u = req.url.toString()
            requests += u
            if (u in failing) {
                respond("", HttpStatusCode.InternalServerError)
            } else {
                val b = u.encodeToByteArray()
                respond(b, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, b.size.toString()))
            }
        },
    )
    val m = DownloadManager(lib, host, http, lib.scope, { "en" })
    val m0 = manifest()
    val book = PlayItem(m0.id, "b", ContentType.AUDIOBOOK, "Book", "https://example.org/b")
    val a = File(dir, "a")

    init {
        val keys = Keys()
        val mb = lenientJson.encodeToString(m0.copy(capabilities = setOf(Capability.SEARCH, Capability.DETAIL, Capability.STREAMS, Capability.PROGRESS)))
        runBlocking {
            lib.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
            lib.db.extensions().upsertInstalled(InstalledExtension(m0.id, REPO, "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())))
        }
    }

    val dao get() = lib.db.downloads()
    suspend fun row() = dao.get(book.source, book.itemId)!!
    fun audio(id: String) = "https://example.org/audio/$id.mp3"

    suspend fun downloaded(): DownloadEntry {
        m.download(book)
        assertTrue(m.runNext())
        return row().also { assertEquals(DownloadStatus.DONE, it.status) }
    }

    // why: a failed attempt waits for its retry, so the clock moves past it before the next run
    suspend fun runAgain(): Boolean {
        now += 10 * 60_000
        return m.runNext()
    }
}

class AudiobookDownloadTest {
    @Test fun downloadsEveryChapterInOrderIntoOneFolderWithItsIndex() = runBlocking<Unit> {
        val t = BookEnv()
        t.m.download(t.book, audioOnly = true)
        assertTrue(t.m.runNext())
        val r = t.row()
        assertEquals(DownloadStatus.DONE, r.status)
        assertEquals(DownloadKind.MANUAL, r.kind)
        assertFalse(r.audioOnly)
        assertEquals(3 to 3, r.pagesDone to r.pageCount)
        assertEquals(listOf("c1", "c2", "c3").map(t::audio), t.requests)
        val folder = File(r.path!!)
        assertEquals(t.a.path, folder.parent)
        assertEquals(setOf("001.mp3", "002.mp3", "003.mp3", "parts.json"), folder.list()!!.toSet())
        val index = readAudiobookIndex(folder.toOkioPath())!!
        assertEquals(listOf("c1", "c2", "c3"), index.parts.map { it.id })
        assertEquals(listOf("001.mp3", "002.mp3", "003.mp3"), index.parts.map { it.file })
        assertEquals(listOf(60L, 120L, 180L), index.parts.map { it.durationSeconds })
        assertEquals(listOf("c1", "c2", "c3").sumOf { t.audio(it).length.toLong() } + File(folder, "parts.json").length(), r.sizeBytes)
        assertEquals(listOf("Reader"), decodeDetail(r.detailJson)!!.narrators)
        assertTrue(t.a.list()!!.none { it.endsWith(".part") })
    }

    @Test fun aFailingChapterLeavesTheRowFailedAndResumeFetchesOnlyTheRest() = runBlocking<Unit> {
        val t = BookEnv()
        t.failing += t.audio("c2")
        t.m.download(t.book)
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.QUEUED, t.row().status)
        assertEquals(1 to 3, t.row().pagesDone to t.row().pageCount)
        while (t.row().status == DownloadStatus.QUEUED) assertTrue(t.runAgain())
        val failed = t.row()
        assertEquals(DownloadStatus.FAILED, failed.status)
        assertEquals(DownloadAction.RETRY, rowActions(failed).primary)
        t.failing.clear()
        t.requests.clear()
        t.m.resume(t.book.source, t.book.itemId)
        assertTrue(t.m.runNext())
        assertEquals(listOf("c2", "c3").map(t::audio), t.requests)
        val r = t.row()
        assertEquals(DownloadStatus.DONE, r.status)
        assertEquals(3 to 3, r.pagesDone to r.pageCount)
        assertEquals(4, File(r.path!!).list()!!.size)
    }

    @Test fun anotherChapterListRestartsFromTheFirstChapter() = runBlocking<Unit> {
        val t = BookEnv()
        t.failing += t.audio("c2")
        t.m.download(t.book)
        t.m.runNext()
        t.failing.clear()
        t.requests.clear()
        t.parts = """["x1","c2"]"""
        assertTrue(t.runAgain())
        assertEquals(listOf("x1", "c2").map(t::audio), t.requests)
        assertEquals(listOf("x1", "c2"), readAudiobookIndex(File(t.row().path!!).toOkioPath())!!.parts.map { it.id })
    }

    @Test fun deleteRemovesTheBookAsOne() = runBlocking<Unit> {
        val t = BookEnv()
        val folder = File(t.downloaded().path!!)
        t.m.delete(t.book.source, t.book.itemId)
        assertNull(t.dao.get(t.book.source, t.book.itemId))
        assertFalse(folder.exists())
    }

    @Test fun deleteLeavesAFolderWithoutTheIndexOrOutsideTheLocations() = runBlocking<Unit> {
        val t = BookEnv()
        val noIndex = File(t.a, "plain").apply { mkdirs() }.also { File(it, "001.mp3").writeText("x") }
        val outside = Files.createTempDirectory("abouter").toFile().also { it.deleteOnExit() }.also { File(it, "parts.json").writeText("{}") }
        for (path in listOf(noIndex, outside, t.a)) {
            if (path == t.a) File(t.a, "parts.json").writeText("{}")
            t.dao.upsert(t.book.toRow(path.path))
            t.m.delete(t.book.source, t.book.itemId)
            assertTrue(path.isDirectory, path.path)
        }
        assertTrue(File(noIndex, "001.mp3").isFile)
    }

    @Test fun moveCopiesTheFolderAndRemovesTheOldOne() = runBlocking<Unit> {
        val t = BookEnv()
        val old = File(t.downloaded().path!!)
        t.m.moveTo(t.m.locations()[1])
        val moved = File(t.row().path!!)
        assertEquals(File(t.dir, "b").path, moved.parent)
        assertTrue(moved.toOkioPath().isAudiobookDir())
        assertEquals(4, moved.list()!!.size)
        assertFalse(old.exists())
    }

    @Test fun aBackupRestoresTheBookDoneWhileItsFolderExistsElseMissing() = runBlocking<Unit> {
        val t = BookEnv()
        val r = t.downloaded()
        val bytes = t.lib.exportBackup()
        val here = testLibrary().apply { restoreBackup(bytes) }.db.downloads().get(r.source, r.itemId)!!
        assertEquals(DownloadStatus.DONE, here.status)
        assertEquals(3 to 3, here.pagesDone to here.pageCount)
        File(r.path!!).deleteRecursively()
        val gone = testLibrary().apply { restoreBackup(bytes) }.db.downloads().get(r.source, r.itemId)!!
        assertEquals(DownloadStatus.MISSING, gone.status)
    }

    @Test fun aDownloadedBookPlaysEachChapterFromItsFileOffline() = runBlocking<Unit> {
        val t = BookEnv()
        val folder = File(t.downloaded().path!!)
        t.offline = true
        val first = t.lib.resolveMedia(t.book)
        assertNotNull(first.local)
        assertEquals(0, first.partIndex)
        assertEquals(File(folder, "001.mp3").path, first.streams.streams.single().url)
        assertEquals(listOf("c1", "c2", "c3"), first.detail!!.parts.map { it.id })
        assertEquals(listOf("Reader"), first.detail.narrators)
        val third = t.lib.resolveMedia(t.book, part = 2, reuse = first.detail)
        assertEquals(File(folder, "003.mp3").path, third.streams.streams.single().url)
        t.lib.recordPartProgress(t.book, PartRef("c2", 2, 3, "parts"), 30_000, 120_000)
        assertEquals(1, t.lib.resolveMedia(t.book).partIndex)
        assertNull(t.lib.localMedia(t.book.source, t.book.itemId), "a folder is not one media file")
    }

    @Test fun aDownloadedBookStillTakesTheSourcesPlaceWhenItIsReachable() = runBlocking<Unit> {
        val t = BookEnv()
        t.downloaded()
        t.progress = """{"partId":"c3","positionSeconds":12,"updatedAtMillis":9000000000000,"finishedPartIds":["c1","c2"]}"""
        val r = t.lib.resolveMedia(t.book)
        assertEquals(2, r.partIndex)
        assertNotNull(r.local)
    }

    @Test fun aBookWithAMissingChapterFilePlaysFromTheSource() = runBlocking<Unit> {
        val t = BookEnv()
        File(t.downloaded().path!!, "002.mp3").delete()
        val r = t.lib.resolveMedia(t.book)
        assertNull(r.local)
        assertEquals(t.audio("c1"), r.streams.streams.single().url)
    }

    @Test fun anAudiobookIsNeverArchived() = runBlocking<Unit> {
        val t = BookEnv()
        t.lib.set(ArchivePref, true)
        t.lib.set(ArchiveRulesPref, listOf(ArchiveRule(type = ContentType.AUDIOBOOK, action = ArchiveAction.ARCHIVE)))
        t.m.archive(t.book, null, false)
        t.m.archiveWatched(t.book, null, false)
        t.lib.db.subscriptions().upsert(Subscription(t.book.source, "c", "C", alwaysArchiveSinceMillis = 1000))
        t.lib.db.feed().upsertAll(listOf(FeedItem(t.book.source, "b2", "c", "C", ContentType.AUDIOBOOK, "Book 2", "u", publishedAtMillis = 2000)))
        t.m.queueAlwaysArchive(t.lib.db.feed().observe().first())
        assertEquals(emptyList(), t.dao.list())
        assertNull(t.lib.archivePlan(t.book, null, false))
    }

    private fun PlayItem.toRow(path: String) = DownloadEntry(
        source, itemId, type, title, url, kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path, pagesDone = 1, pageCount = 1, createdAtMillis = 1,
    )
}
