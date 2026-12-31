package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import okio.Path
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = "test.ext"

// why: v1 spans two cursor pages with an unavailable chapter on the first, so a volume download must walk to the end and skip it
private const val BUNDLE = """
const ch = (n, extra = {}) => ({ id: "c" + n, type: "comic", title: "Chapter " + n, url: "u",
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v1", section: 1, number: n }, ...extra });
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    return cursor ? { items: [ch(4), ch(5)] } : { items: [ch(1), ch(2, { unavailable: "Removed" }), ch(3)], nextCursor: "p2" };
  },
  async pages(itemId) {
    await http.get("https://example.org/pages/" + itemId);
    return { images: [{ url: "https://example.org/" + itemId + "/1.png", width: 800, height: 1200 }, { url: "https://example.org/" + itemId + "/2.png" }], headers: { Referer: "https://example.org/" } };
  } };"""

private const val NO_PAGES_BUNDLE = """globalThis.extension = { async series(id) { return { id, title: "S", url: "u", sections: [] }; } };"""

private fun chapter(id: String) = PlayItem(SOURCE, id, ContentType.COMIC, "Chapter $id", "u", entry = EntryRef("cm", "Comic", "v1", 1, id.drop(1).toDouble()))

private fun pagesOf(id: String, n: Int) = Pages(List(n) { PageImage("http://img/$id/${it + 1}.png", 100 + it, 200) }, mapOf("Referer" to "http://ref/"))

private class ChapterEnv(bundle: String = BUNDLE, scope: CoroutineScope? = null) {
    var now = 1_000_000L
    val keys = Keys()
    val sourceCalls = AtomicInt(0)
    val lib = TestGraph(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        extensionHttp = HttpFetcher {
            val _ = sourceCalls.incrementAndFetch()
            HttpResponse(it.url, 200, emptyMap(), "{}")
        },
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        clock = { now },
    )
    val dir: Path = tempDirectory("chapter")
    val host = fakeHost(dir)
    val requests = mutableListOf<Pair<String, String?>>()
    val failing = mutableSetOf<String>()
    val bodies = mutableMapOf<String, ByteArray>()
    var pagesFn: ((PlayItem) -> Pages)? = null

    // why: answered on the thread that asks, so the requests are listed in the order the pages were started in
    val http = HttpClient(
        MockEngine.create {
            dispatcher = UnconfinedTestDispatcher()
            addHandler { req ->
                val u = req.url.toString()
                requests += u to req.headers["Referer"]
                if (u in failing) {
                    respond("", HttpStatusCode.InternalServerError)
                } else {
                    val b = bodies[u] ?: u.encodeToByteArray()
                    respond(b, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, b.size.toString()))
                }
            }
        },
    )
    val m: DownloadManager

    init {
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            lib.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            lib.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        m = downloadManager(lib, host, http, scope ?: lib.scope, { "de" }, { error("a chapter never asks for streams") }, pages = { pagesFn?.invoke(it) ?: lib.seriesRepository.chapterPages(it.source, it.itemId, forDownload = true) })
    }

    val dao get() = lib.db.downloads()
    suspend fun row(id: String) = dao.get(SOURCE, id)!!
    val a = testFile(dir, "a")
    fun tmp(e: DownloadEntry) = testFile(a, "${fileBase(e)}.chapter.part")
    fun pageUrls(id: String, n: Int) = pagesOf(id, n).images.map { it.url }
}

class ChapterTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    // why: Room flows run on real time, outside the test scheduler; the timeout only guards a hang
    private suspend fun <T> Flow<T>.await(p: (T) -> Boolean): T = threads.run { withTimeout(10_000) { first(p) } }

    @Test fun downloadsEveryPageInOrderIntoOneFolder() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 3) }
        val urls = t.pageUrls("c1", 3)
        urls.forEachIndexed { i, u -> t.bodies[u] = ByteArray(10 * (i + 1)) { i.toByte() } }
        t.m.download(chapter("c1"), audioOnly = true)
        assertTrue(t.m.runNext())
        val r = t.row("c1")
        assertEquals(DownloadStatus.DONE, r.status)
        assertEquals(DownloadKind.MANUAL, r.kind)
        assertFalse(r.audioOnly)
        assertEquals(60, r.sizeBytes)
        assertEquals(3 to 3, r.pagesDone to r.pageCount)
        val folder = testFile(r.path!!)
        assertTrue(folder.isDirectory())
        assertEquals(t.a.path, folder.parent.toString())
        assertEquals(4, folder.list().size, "three pages and pages.json")
        assertTrue(testFile(folder, "pages.json").isFile())
        assertTrue(t.a.list().none { it.endsWith(".part") })
        assertEquals(urls, t.requests.map { it.first })
        assertTrue(t.requests.all { it.second == "http://ref/" })
    }

    @Test fun aSourceWithAFixedRateLimitGetsOnePageAtATime() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.lib.prefs.set(rateLimitPref(SOURCE), RateLimit.Fixed(60))
        t.pagesFn = { pagesOf("c1", 4) }
        t.failing += t.pageUrls("c1", 4)[1]
        t.m.download(chapter("c1"))
        assertTrue(t.m.runNext())
        assertEquals(t.pageUrls("c1", 4).take(2), t.requests.map { it.first })
    }

    // why: refusals that come together would count as three in a row and change the tunnel's server (BlockSwitch)
    @Test fun withTheTunnelOnOnePageIsAskedAtATime() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.lib.network.apply(NetworkSettings(tunnel = TunnelRoute(1080)))
        t.pagesFn = { pagesOf("c1", 4) }
        t.failing += t.pageUrls("c1", 4)[1]
        t.m.download(chapter("c1"))
        assertTrue(t.m.runNext())
        assertEquals(t.pageUrls("c1", 4).take(2), t.requests.map { it.first })
    }

    @Test fun aFailingPageLeavesTheRowQueuedWithThePagesBefore() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 4) }
        t.failing += t.pageUrls("c1", 4).drop(2)
        t.m.download(chapter("c1"))
        assertTrue(t.m.runNext())
        val r = t.row("c1")
        assertEquals(DownloadStatus.QUEUED, r.status)
        assertEquals(2, r.pagesDone)
    }

    @Test fun resumeFetchesOnlyTheMissingPages() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 4) }
        val urls = t.pageUrls("c1", 4)
        t.failing += urls.drop(2)
        t.m.download(chapter("c1"))
        t.m.runNext()
        t.failing.clear()
        t.requests.clear()
        t.now += 30_000
        assertTrue(t.m.runNext())
        assertEquals(urls.drop(2), t.requests.map { it.first })
        val r = t.row("c1")
        assertEquals(DownloadStatus.DONE, r.status)
        assertEquals(4 to 4, r.pagesDone to r.pageCount)
        assertEquals(5, testFile(r.path!!).list().size)
    }

    @Test fun aChangedPageCountRestartsFromPageOne() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 3) }
        t.failing += t.pageUrls("c1", 3)[2]
        t.m.download(chapter("c1"))
        t.m.runNext()
        assertEquals(2, t.row("c1").pagesDone)
        t.failing.clear()
        t.requests.clear()
        t.pagesFn = { pagesOf("c1", 4) }
        t.now += 30_000
        assertTrue(t.m.runNext())
        assertEquals(t.pageUrls("c1", 4), t.requests.map { it.first })
        val r = t.row("c1")
        assertEquals(4 to 4, r.pagesDone to r.pageCount)
        assertEquals(5, testFile(r.path!!).list().size)
    }

    @Test fun cancelRemovesTheTempFolderAndTheRow() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 3) }
        t.failing += t.pageUrls("c1", 3)[2]
        t.m.download(chapter("c1"))
        t.m.runNext()
        val part = t.tmp(t.row("c1"))
        assertTrue(part.isDirectory())
        t.m.cancel(SOURCE, "c1")
        assertNull(t.dao.get(SOURCE, "c1"))
        assertFalse(part.exists())
    }

    @Test fun pauseThenResumeRefetchesNothingFinished() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 4) }
        val urls = t.pageUrls("c1", 4)
        t.failing += urls.drop(2)
        t.m.download(chapter("c1"))
        t.m.runNext()
        t.m.pause(SOURCE, "c1")
        assertEquals(DownloadStatus.PAUSED, t.row("c1").status)
        assertFalse(t.m.runNext())
        t.failing.clear()
        t.requests.clear()
        t.m.resume(SOURCE, "c1")
        assertTrue(t.m.runNext())
        assertEquals(urls.drop(2), t.requests.map { it.first })
        assertEquals(DownloadStatus.DONE, t.row("c1").status)
    }

    @Test fun aSourceWithoutPagesFailsAsUnavailableAndCannotResume() = runBlocking<Unit> {
        val t = ChapterEnv(NO_PAGES_BUNDLE)
        t.m.download(chapter("c1"))
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.FAILED, t.row("c1").status)
        assertEquals(UNAVAILABLE_ERROR, t.row("c1").error)
        t.m.resume(SOURCE, "c1")
        assertEquals(DownloadStatus.FAILED, t.row("c1").status)
        assertFalse(t.m.runNext())
    }

    @Test fun anEmptyPageListFailsAsUnavailable() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { Pages(emptyList()) }
        t.m.download(chapter("c1"))
        assertTrue(t.m.runNext())
        assertEquals(DownloadStatus.FAILED, t.row("c1").status)
        assertEquals(UNAVAILABLE_ERROR, t.row("c1").error)
    }

    @Test fun deleteRemovesTheFolderAndRemembersTheChapter() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 2) }
        t.m.download(chapter("c1"))
        t.m.runNext()
        val folder = testFile(t.row("c1").path!!)
        assertTrue(folder.isDirectory())
        t.m.delete(SOURCE, "c1")
        assertNull(t.dao.get(SOURCE, "c1"))
        assertFalse(folder.exists())
        assertEquals("$SOURCE/c1", t.lib.prefs.prefValue(RemovedDownloadsPref).single().key)
    }

    @Test fun moveCopiesTheFolderAndRemovesTheOldOne() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.pagesFn = { pagesOf("c1", 2) }
        t.m.download(chapter("c1"))
        t.m.runNext()
        val old = testFile(t.row("c1").path!!)
        t.m.moveTo(t.m.locations()[1])
        val moved = testFile(t.row("c1").path!!)
        assertEquals(testFile(t.dir, "b").path, moved.parent.toString())
        assertEquals(3, moved.list().size)
        assertTrue(testFile(moved, "pages.json").isFile())
        assertFalse(old.exists())
    }

    @Test fun startMarksADoneChapterWithoutItsFolderMissing() = runBlocking<Unit> {
        val scope = CoroutineScope(threads.dispatcher + SupervisorJob())
        val t = ChapterEnv(scope = scope)
        t.dao.upsert(DownloadEntry(SOURCE, "c1", ContentType.COMIC, "T", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = testFile(t.a, "nope").path, pagesDone = 2, pageCount = 2, createdAtMillis = 1))
        t.m.start()
        t.dao.observe().await { rows -> rows.any { it.itemId == "c1" && it.status == DownloadStatus.MISSING } }
        scope.cancel()
    }

    @Test fun aVolumeQueuesEveryOpenableChapterAcrossAllPagesOfTheSection() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.dao.upsert(DownloadEntry(SOURCE, "c5", ContentType.COMIC, "Chapter 5", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.FAILED, error = "x", createdAtMillis = 1))
        val queued = t.m.downloadSection(SOURCE, EntryRef("cm", "Comic", "v1", 1))
        assertEquals(3, queued)
        assertEquals(setOf("c1", "c3", "c4", "c5"), t.dao.list().map { it.itemId }.toSet())
        for (id in listOf("c1", "c3", "c4")) {
            val r = t.row(id)
            assertEquals(DownloadStatus.QUEUED, r.status, id)
            assertEquals(DownloadKind.MANUAL, r.kind, id)
            assertEquals(ContentType.COMIC, r.type, id)
        }
        assertEquals(DownloadStatus.FAILED, t.row("c5").status)
        assertEquals("x", t.row("c5").error)
    }

    @Test fun aDownloadedChapterReadsOfflineAndTheDownloadStillAsksTheSource() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.m.download(chapter("c1"))
        t.m.runNext()
        assertEquals(DownloadStatus.DONE, t.row("c1").status)
        assertEquals(1, t.sourceCalls.load())
        val local = t.lib.streams.localPages(SOURCE, "c1")!!
        assertEquals(2, local.images.size)
        assertTrue(local.images.all { it.url.startsWith("file:") })
        local.images.forEachIndexed { i, img ->
            assertContentEquals("https://example.org/c1/${i + 1}.png".encodeToByteArray(), testFile(fileUriPath(img.url)).readBytes())
        }
        assertEquals(listOf<Int?>(800, null), local.images.map { it.width })
        assertEquals(listOf<Int?>(1200, null), local.images.map { it.height })
        assertEquals(emptyMap(), local.headers)
        assertEquals(local, t.lib.seriesRepository.chapterPages(SOURCE, "c1"))
        assertEquals(1, t.sourceCalls.load(), "read from disk, no call to the source")
        assertNull(t.lib.streams.localMedia(SOURCE, "c1"))
        t.lib.prefs.set(ReusePagesPref, ReusePages.OFF)
        val remote = t.lib.seriesRepository.chapterPages(SOURCE, "c1", forDownload = true)
        assertEquals("https://example.org/c1/1.png", remote.images.first().url)
        assertEquals(2, t.sourceCalls.load())
    }

    @Test fun localPagesAreNullUnlessDoneWithEveryFilePresent() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.m.download(chapter("c1"))
        t.m.download(chapter("c2"))
        t.m.runNext()
        assertEquals(DownloadStatus.DONE, t.row("c1").status)
        assertEquals(DownloadStatus.QUEUED, t.row("c2").status)
        assertNull(t.lib.streams.localPages(SOURCE, "c2"))
        assertNull(t.lib.streams.localPages(SOURCE, "unknown"))
        val first = testFile(fileUriPath(t.lib.streams.localPages(SOURCE, "c1")!!.images.first().url))
        assertTrue(first.delete())
        assertNull(t.lib.streams.localPages(SOURCE, "c1"))
    }

    private val outside = tempDirectory("chouter")

    private fun store(t: ChapterEnv) = DownloadStore(t.lib.prefs, t.host)
    private fun folderRow(path: String) = DownloadEntry(SOURCE, "c1", ContentType.COMIC, "T", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path, pagesDone = 1, pageCount = 1, createdAtMillis = 1)
    private fun folder(parent: Path, name: String, withIndex: Boolean) = testFile(parent, name).apply {
        mkdirs()
        testFile(this, "1.png").writeText("x")
        if (withIndex) testFile(this, "pages.json").writeText("{}")
    }

    @Test fun deleteTouchesOnlyAManagedNonRootFolderWithPagesJson() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.a.mkdirs()
        val elsewhere = folder(outside, "ch", true)
        val noIndex = folder(t.a, "noindex", false)
        testFile(t.a, "pages.json").writeText("{}")
        store(t).deleteFiles(folderRow(elsewhere.path), "T")
        store(t).deleteFiles(folderRow(noIndex.path), "T")
        store(t).deleteFiles(folderRow(t.a.path), "T")
        assertTrue(elsewhere.isDirectory(), "outside every location")
        assertTrue(noIndex.isDirectory(), "no pages.json")
        assertTrue(testFile(t.a, "pages.json").exists(), "a location root")
        val ok = folder(t.a, "ok", true)
        store(t).deleteFiles(folderRow(ok.path), "T")
        assertFalse(ok.exists())
    }

    @Test fun aChapterFoundAgainStaysOverAMoveUntilItsReplacementIsThere() = runBlocking<Unit> {
        val t = ChapterEnv()
        t.m.download(chapter("c1"))
        t.m.runNext()
        val old = testFile(t.row("c1").path!!)
        t.lib.db.downloads().upsert(t.row("c1").copy(status = DownloadStatus.MISSING))
        t.m.moveTo(t.m.locations()[1])
        assertTrue(old.isDirectory())
        t.m.download(chapter("c1"))
        t.m.runNext()
        assertEquals(DownloadStatus.DONE, t.row("c1").status)
        assertTrue(testFile(t.row("c1").path!!).isDirectory())
        assertFalse(old.exists())
    }

    @Test fun moveCopiesAGuardedFolderAndRefusesOthers() = runBlocking<Unit> {
        val t = ChapterEnv()
        val b = testFile(t.dir, "b").apply { mkdirs() }
        t.a.mkdirs()
        val ok = folder(t.a, "ok", true)
        val row = folderRow(ok.path)
        val saved = store(t).copyTo(row, b.toOkioPath())!!
        store(t).deleteOriginals(row, saved)
        assertEquals(testFile(b, "ok").path, saved.path)
        assertTrue(testFile(b, "ok/pages.json").isFile() && testFile(b, "ok/1.png").isFile())
        assertFalse(ok.exists())
        val noIndex = folder(t.a, "noindex", false)
        assertNull(store(t).copyTo(folderRow(noIndex.path), b.toOkioPath()))
        assertTrue(noIndex.isDirectory())
        val elsewhere = folder(outside, "ch", true)
        assertNull(store(t).copyTo(folderRow(elsewhere.path), b.toOkioPath()))
        assertTrue(elsewhere.isDirectory())
    }
}
