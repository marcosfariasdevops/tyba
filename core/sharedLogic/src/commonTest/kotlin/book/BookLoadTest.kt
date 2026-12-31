package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.BOOK_HTML
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.BookIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBookIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val LOAD_SOURCE = "test.ext"

// why: book() asks the fake http first so a test can count the real calls to the source
private const val HTML_BUNDLE = """
globalThis.extension = {
  async book(id) {
    await http.get("https://example.org/book/" + id);
    return { html: '<h1>Hello</h1><p>Hi <a href="next.html">n</a></p><img src="pic.png"/><img src="https://cdn.example.org/x.png"/>', baseUrl: "https://example.org/b/", headers: { Referer: "https://example.org/" } };
  } };"""

private const val EPUB_BUNDLE = """
globalThis.extension = {
  async book(id) {
    await http.get("https://example.org/book/" + id);
    return { epub: "https://example.org/" + id + ".epub", headers: { Referer: "https://example.org/" } };
  } };"""

private const val NO_BOOK_BUNDLE = """globalThis.extension = { async search() { return { items: [] }; } };"""

private class LoadEnv(bundle: String? = null, private val epub: ByteArray = testEpub()) {
    val keys = Keys()
    val sourceCalls = AtomicInt(0)
    val epubCalls = AtomicInt(0)
    val epubHeaders = mutableListOf<String?>()
    val cache: Path = tempDirectory("book-cache")
    val books: Path = tempDirectory("book-books")
    val dir: Path = tempDirectory("book-downloads")
    val lib = TestGraph(
        testDatabase(),
        http = HttpClient(
            MockEngine { req ->
                val _ = epubCalls.incrementAndFetch()
                epubHeaders += req.headers["Referer"]
                respond(epub, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, epub.size.toString()))
            },
        ) { expectSuccess = true },
        extensionHttp = HttpFetcher {
            val _ = sourceCalls.incrementAndFetch()
            HttpResponse(it.url, 200, emptyMap(), "{}")
        },
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        cacheDir = cache,
        booksDir = books,
    )

    init {
        if (bundle != null) {
            val mb = lenientJson.encodeToString(manifest())
            runBlocking {
                lib.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
                lib.db.extensions().upsertInstalled(
                    InstalledExtension(LOAD_SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
                )
            }
        }
    }

    suspend fun download(itemId: String, path: Path, status: DownloadStatus = DownloadStatus.DONE) = lib.db.downloads().upsert(
        DownloadEntry(LOAD_SOURCE, itemId, ContentType.BOOK, "Row title", "u", kind = DownloadKind.MANUAL, status = status, path = path.toString(), createdAtMillis = 1),
    )
}

class BookLoadTest {
    @Test fun anHtmlBookHasBlocksAndImagesResolvedAgainstTheBaseUrlWithHeaders() = runBlocking<Unit> {
        val t = LoadEnv(HTML_BUNDLE)
        t.lib.localBooks.open(LOAD_SOURCE, "b1").use { b ->
            assertEquals("Hello", b.document.title)
            val chapter = b.document.chapters.single()
            val srcs = chapter.blocks.filterIsInstance<Block.Image>().map { it.src }
            assertEquals(listOf("https://example.org/b/pic.png", "https://cdn.example.org/x.png"), srcs)
            assertEquals(BookImage.Url("https://example.org/b/pic.png", mapOf("Referer" to "https://example.org/")), b.image(srcs[0]))
            val link = chapter.blocks.filterIsInstance<Block.Paragraph>().first().runs.first { it.text == "n" }.link
            assertEquals("https://example.org/b/next.html", link)
        }
        t.lib.scope.cancel()
    }

    @Test fun anHtmlBookTakesTheCallersTitleOverItsHeading() = runBlocking<Unit> {
        val t = LoadEnv(HTML_BUNDLE)
        t.lib.localBooks.open(LOAD_SOURCE, "b1", "Given").use { assertEquals("Given", it.document.title) }
        t.lib.scope.cancel()
    }

    @Test fun aSecondOpenOfAnHtmlBookReadsTheCache() = runBlocking<Unit> {
        val t = LoadEnv(HTML_BUNDLE)
        t.lib.localBooks.open(LOAD_SOURCE, "b1").close()
        assertEquals(1, t.sourceCalls.load())
        t.lib.localBooks.open(LOAD_SOURCE, "b1").use { b ->
            assertEquals(1, t.sourceCalls.load(), "no second call to the source")
            assertEquals("https://example.org/b/pic.png", b.document.chapters.single().blocks.filterIsInstance<Block.Image>().first().src)
            assertEquals(mapOf("Referer" to "https://example.org/"), (b.image("https://example.org/b/pic.png") as BookImage.Url).headers)
        }
        t.lib.localBooks.open(LOAD_SOURCE, "b2").close()
        assertEquals(2, t.sourceCalls.load(), "another book is a miss")
        t.lib.scope.cancel()
    }

    @Test fun anEpubBookIsFetchedOnceAndThenReadFromTheCache() = runBlocking<Unit> {
        val t = LoadEnv(EPUB_BUNDLE)
        t.lib.localBooks.open(LOAD_SOURCE, "b1").use { assertEquals("A Test Book", it.document.title) }
        assertEquals(1, t.epubCalls.load())
        assertEquals(listOf<String?>("https://example.org/"), t.epubHeaders)
        t.lib.localBooks.open(LOAD_SOURCE, "b1").use { assertEquals(2, it.document.chapters.size) }
        assertEquals(1, t.epubCalls.load())
        assertEquals(1, t.sourceCalls.load())
        assertTrue((t.cache / "books").children().none { it.name.endsWith(".part") || it.name.endsWith(".total") })
        t.lib.scope.cancel()
    }

    @Test fun aBundleWithoutBookIsUnsupported() = runBlocking<Unit> {
        val t = LoadEnv(NO_BOOK_BUNDLE)
        assertFailsWith<BookUnsupported> { t.lib.localBooks.open(LOAD_SOURCE, "b1") }
        t.lib.scope.cancel()
    }

    @Test fun theDeviceSourceOpensItsCopyOrSaysItIsMissing() = runBlocking<Unit> {
        val t = LoadEnv()
        assertFailsWith<BookNotOnDevice> { t.lib.localBooks.open(LOCAL_SOURCE, "abc") }
        t.books.mkdirs()
        t.lib.localBooks.file("abc").writeBytes(testEpub(title = "On device"))
        t.lib.localBooks.open(LOCAL_SOURCE, "abc").use { assertEquals("On device", it.document.title) }
        t.lib.scope.cancel()
    }

    @Test fun aDoneDownloadIsReadFirstWithoutCallingTheSource() = runBlocking<Unit> {
        val t = LoadEnv()
        val file = (t.dir / "b1.epub").also { it.writeBytes(testEpub(title = "Downloaded")) }
        t.download("b1", file)
        t.lib.localBooks.open(LOAD_SOURCE, "b1").use { assertEquals("Downloaded", it.document.title) }
        assertEquals(0, t.sourceCalls.load())
        t.lib.scope.cancel()
    }

    @Test fun anUnfinishedOrMissingDownloadIsNotUsed() = runBlocking<Unit> {
        val t = LoadEnv(HTML_BUNDLE)
        t.download("b1", (t.dir / "b1.epub").also { it.writeBytes(testEpub(title = "Half")) }, DownloadStatus.RUNNING)
        t.download("b2", t.dir / "gone.epub")
        assertEquals("Hello", t.lib.localBooks.open(LOAD_SOURCE, "b1").use { it.document.title })
        assertEquals("Hello", t.lib.localBooks.open(LOAD_SOURCE, "b2").use { it.document.title })
        t.lib.scope.cancel()
    }

    @Test fun aDoneFolderReadsItsLocalImagesAsBytes() = runBlocking<Unit> {
        val t = LoadEnv()
        val folder = (t.dir / "b1").also { it.mkdirs() }
        (folder / BOOK_HTML).writeText("<h1>Folder</h1><img src=\"pic.png\"/><img src=\"far.png\"/>")
        (folder / "001.png").writeBytes(TINY_PNG)
        writeBookIndex(folder, BookIndex(baseUrl = "https://example.org/b/", images = mapOf("https://example.org/b/pic.png" to "001.png")))
        t.download("b1", folder)
        t.lib.localBooks.open(LOAD_SOURCE, "b1").use { b ->
            assertEquals("Row title", b.document.title)
            assertContentEquals(TINY_PNG, (b.image("https://example.org/b/pic.png") as BookImage.Bytes).bytes)
            assertEquals(BookImage.Url("https://example.org/b/far.png", emptyMap()), b.image("https://example.org/b/far.png"))
        }
        assertEquals(0, t.sourceCalls.load())
        t.lib.scope.cancel()
    }

    @Test fun anEpubOverTheCapIsRefusedAndLeavesNothingBehind() = runBlocking<Unit> {
        val t = LoadEnv()
        val target = t.dir / "big.epub"
        val e = assertFailsWith<BookRejected> { (t.lib.localBooks as RoomLocalBookRepository).fetchBookEpub(LOAD_SOURCE, "https://example.org/big.epub", emptyMap(), target, maxBytes = 10) }
        assertEquals(BookRejection.TOO_LARGE, e.reason)
        assertFalse(target.exists())
        assertEquals(emptyList(), t.dir.children())
        t.lib.scope.cancel()
    }
}
