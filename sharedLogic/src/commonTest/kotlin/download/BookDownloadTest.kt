package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.EpubDrm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import okio.Path
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val BOOK_SOURCE = "test.ext"

private const val BOOK_DL_BUNDLE = """
globalThis.extension = {
  async book(id) {
    await http.get("https://example.org/book/" + id);
    if (id === "e1") return { epub: "https://example.org/e1.epub", headers: { Referer: "https://example.org/" } };
    if (id === "drm") return { epub: "https://example.org/drm.epub" };
    return { html: '<h1>Hello</h1><p>Hi</p><img src="pic.png"/>', baseUrl: "https://example.org/b/", headers: { Referer: "https://example.org/" } };
  } };"""

private const val BOOK_DL_NO_BOOK = """globalThis.extension = { async search() { return { items: [] }; } };"""

private val bookPng = byteArrayOf(1, 2, 3, 4, 5)

private fun bookItem(id: String) = PlayItem(BOOK_SOURCE, id, ContentType.BOOK, "Book $id", "u", entry = EntryRef("sr", "Series", "v1", 1, 1.0))

private class BookDlEnv(bundle: String = BOOK_DL_BUNDLE) {
    val keys = Keys()
    val sourceCalls = AtomicInt(0)
    val requests = mutableListOf<String>()
    val dir: Path = tempDirectory("bookdl")
    val a = testFile(dir, "a")
    val lib = TestGraph(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        http = HttpClient(MockEngine { req -> serve(req.url.toString()) }) { expectSuccess = true },
        extensionHttp = HttpFetcher {
            sourceCalls.incrementAndFetch()
            HttpResponse(it.url, 200, emptyMap(), "{}")
        },
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        cacheDir = tempDirectory("bookdl-cache").toOkioPath(),
    )
    val m = downloadManager(
        lib,
        fakeHost(dir),
        HttpClient(MockEngine { req -> serve(req.url.toString()) }),
        lib.scope,
        { "de" },
        { error("a book never asks for streams") },
    )

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.serve(url: String): io.ktor.client.request.HttpResponseData {
        requests += url
        val body = when {
            url.endsWith("drm.epub") -> testEpub(drm = EpubDrm.RIGHTS)
            url.endsWith(".epub") -> testEpub()
            else -> bookPng
        }
        return respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, body.size.toString()))
    }

    init {
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            lib.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            lib.db.extensions().upsertInstalled(
                InstalledExtension(BOOK_SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
    }

    suspend fun row(id: String) = lib.db.downloads().get(BOOK_SOURCE, id)!!
}

class BookDownloadTest {
    @Test fun anEpubEntryDownloadsToItsFileAndOpensWithoutTheSource() = runBlocking<Unit> {
        val t = BookDlEnv()
        t.m.download(bookItem("e1"))
        assertTrue(t.m.runNext())
        val r = t.row("e1")
        assertEquals(DownloadStatus.DONE, r.status)
        assertEquals(DownloadKind.MANUAL, r.kind)
        val file = testFile(r.path!!)
        assertTrue(file.isFile())
        assertTrue(file.name.endsWith(".epub"))
        assertEquals(file.length(), r.sizeBytes)
        assertTrue(t.a.list().none { it.contains(".part") })
        val calls = t.sourceCalls.load()
        val requests = t.requests.size
        t.lib.localBooks.open(BOOK_SOURCE, "e1").use { assertEquals("A Test Book", it.document.title) }
        assertEquals(calls, t.sourceCalls.load())
        assertEquals(requests, t.requests.size)
    }

    @Test fun anHtmlEntryDownloadsItsChapterImagesAndIndex() = runBlocking<Unit> {
        val t = BookDlEnv()
        t.m.download(bookItem("h1"))
        assertTrue(t.m.runNext())
        val r = t.row("h1")
        assertEquals(DownloadStatus.DONE, r.status)
        val folder = testFile(r.path!!)
        assertTrue(folder.toOkioPath().isBookDir())
        assertEquals(setOf("chapter.html", "book.json", "img-001.png"), folder.list().toSet())
        assertEquals(1 to 1, r.pagesDone to r.pageCount)
        assertEquals(folder.listFiles().sumOf { it.length() }, r.sizeBytes)
        assertEquals(listOf("https://example.org/b/pic.png"), t.requests.filter { it.endsWith(".png") })
        val calls = t.sourceCalls.load()
        t.lib.localBooks.open(BOOK_SOURCE, "h1").use { b ->
            val src = b.document.chapters.single().blocks.filterIsInstance<Block.Image>().single().src
            assertEquals(BookImage.Bytes(bookPng), b.image(src))
        }
        assertEquals(calls, t.sourceCalls.load())
    }

    @Test fun aDrmEpubFailsTheRowWithoutRetries() = runBlocking<Unit> {
        val t = BookDlEnv()
        t.m.download(bookItem("drm"))
        assertTrue(t.m.runNext())
        val r = t.row("drm")
        assertEquals(DownloadStatus.FAILED, r.status)
        assertNotNull(r.error)
        assertTrue(t.a.list().none { it.endsWith(".epub") || it.contains(".part") })
    }

    @Test fun aSourceWithoutBookIsUnavailable() = runBlocking<Unit> {
        val t = BookDlEnv(BOOK_DL_NO_BOOK)
        t.m.download(bookItem("e1"))
        assertTrue(t.m.runNext())
        val r = t.row("e1")
        assertEquals(DownloadStatus.FAILED, r.status)
        assertEquals(UNAVAILABLE_ERROR, r.error)
    }

    @Test fun audioOnlyIsIgnoredForABook() = runBlocking<Unit> {
        val t = BookDlEnv()
        t.m.download(bookItem("e1"), audioOnly = true)
        assertFalse(t.row("e1").audioOnly)
    }

    @Test fun deleteRemovesTheFileOrFolder() = runBlocking<Unit> {
        val t = BookDlEnv()
        t.m.download(bookItem("e1"))
        t.m.download(bookItem("h1"))
        t.m.runNext()
        t.m.runNext()
        val paths = listOf(t.row("e1").path!!, t.row("h1").path!!)
        assertTrue(paths.all { testFile(it).exists() })
        t.m.delete(BOOK_SOURCE, "e1")
        t.m.delete(BOOK_SOURCE, "h1")
        assertTrue(paths.none { testFile(it).exists() })
    }

    @Test fun deleteRefusesAPathOutsideTheManagedLocation() {
        val t = BookDlEnv()
        val outside = testFile(t.dir, "elsewhere").apply { mkdirs() }
        val epub = testFile(outside, "x.epub").apply { writeText("x") }
        val folder = testFile(outside, "folder").apply { mkdirs() }
        testFile(folder, BOOK_INDEX).writeText("{}")
        val store = DownloadStore(t.lib.prefs, fakeHost(t.dir))
        fun row(path: String) = DownloadEntry(BOOK_SOURCE, "x", ContentType.BOOK, "T", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path, createdAtMillis = 1)
        store.deleteFiles(row(epub.path), "T", t.a.toOkioPath())
        store.deleteFiles(row(folder.path), "T", t.a.toOkioPath())
        assertTrue(epub.exists())
        assertTrue(folder.exists())
    }

    @Test fun aManagedBookFolderIsCopiedAndAnUnmarkedFolderIsNot() {
        val t = BookDlEnv()
        val folder = testFile(t.a, "b").apply { mkdirs() }
        testFile(folder, BOOK_INDEX).writeText("{}")
        testFile(folder, BOOK_HTML).writeText("<p>x</p>")
        val bare = testFile(t.a, "bare").apply { mkdirs() }
        val target = testFile(t.dir, "target").apply { mkdirs() }
        val store = DownloadStore(t.lib.prefs, fakeHost(t.dir))
        fun row(path: String) = DownloadEntry(BOOK_SOURCE, "x", ContentType.BOOK, "T", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path, createdAtMillis = 1)
        val copy = store.copyTo(row(folder.path), target.toOkioPath())!!
        assertEquals("<p>x</p>", testFile(copy.path!!, BOOK_HTML).readText())
        assertEquals(null, store.copyTo(row(bare.path), target.toOkioPath()))
    }

    @Test fun bookRowsGroupBySeries() {
        fun row(id: String, type: ContentType) = DownloadEntry(BOOK_SOURCE, id, type, "T $id", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, entry = EntryRef("sr", "Series", "v1", 1, 1.0), createdAtMillis = 1)
        val groups = seriesDownloads(listOf(row("b1", ContentType.BOOK), row("b2", ContentType.BOOK), row("v", ContentType.VIDEO)))
        assertEquals(listOf("b1", "b2"), groups.single().rows.map { it.itemId }.sorted())
        assertEquals("Series", groups.single().title)
        assertContentEquals(listOf("sr"), groups.map { it.seriesId })
    }
}
