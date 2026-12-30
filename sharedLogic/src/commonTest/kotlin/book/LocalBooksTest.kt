package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.lastModifiedMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sha256
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.setLastModified
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalBooksTest {
    private fun hex(bytes: ByteArray) = sha256(bytes).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test fun importCopiesByHashAndTracksTheWork() = runBlocking {
        val lib = testGraph()
        val bytes = testEpub()
        val r = lib.localBooks.importBook(Buffer().write(bytes))
        assertEquals(hex(bytes), r.hash)
        assertEquals("A Test Book", r.title)
        assertFalse(r.alreadyThere)
        assertTrue(lib.localBooks.file(r.hash).isFile())
        val row = lib.db.tracked().get(LOCAL_SOURCE, r.hash)!!
        assertEquals(ContentType.BOOK, row.type)
        assertEquals("A Test Book", row.title)
        assertEquals(TrackStatus.PLANNED, row.status)
        assertEquals(listOf(r.hash + ".epub"), lib.booksDir.children().map { it.name })
    }

    @Test fun aBooksContentsSayWhereEachLineStarts() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        val document = lib.localBooks.open(LOCAL_SOURCE, hash).use { it.document }
        val contents = lib.localBooks.work(hash).contents
        assertEquals(listOf("One", "Two"), contents.map { it.title })
        assertEquals(document.toc.map { document.offsetOf(BookPosition(it.chapter, it.block)) }, contents.map { it.offset })
        assertTrue(contents[0].offset < contents[1].offset)
        assertEquals(contents, lib.seriesRepository.info(LOCAL_SOURCE, hash).contents)
    }

    @Test fun aBookWithoutItsCopyHasItsTitleAndNoContents() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        lib.localBooks.removeCopy(hash)
        val work = lib.localBooks.work(hash)
        assertEquals("A Test Book", work.series.title)
        assertTrue(work.series.sections.isEmpty() && work.contents.isEmpty())
    }

    @Test fun importingTwiceKeepsOneRowAndItsStatus() = runBlocking {
        val lib = testGraph()
        val bytes = testEpub()
        val first = lib.localBooks.importBook(Buffer().write(bytes))
        lib.db.tracked().upsert(lib.db.tracked().get(LOCAL_SOURCE, first.hash)!!.copy(status = TrackStatus.COMPLETED))
        val second = lib.localBooks.importBook(Buffer().write(bytes))
        assertTrue(second.alreadyThere)
        assertEquals(1, lib.db.tracked().list().size)
        assertEquals(TrackStatus.COMPLETED, lib.db.tracked().get(LOCAL_SOURCE, first.hash)!!.status)
    }

    @Test fun drmAndFixedLayoutAreRefusedLeavingNothing() = runBlocking {
        val lib = testGraph()
        val e = assertFailsWith<BookRejected> { lib.localBooks.importBook(Buffer().write(testEpub(drm = EpubDrm.ENCRYPTED))) }
        assertEquals(BookRejection.DRM, e.reason)
        val f = assertFailsWith<BookRejected> { lib.localBooks.importBook(Buffer().write(testEpub(fixedLayout = true))) }
        assertEquals(BookRejection.FIXED_LAYOUT, f.reason)
        assertEquals(0, lib.booksDir.children().size)
        assertTrue(lib.db.tracked().list().isEmpty())
    }

    @Test fun seriesAndEntriesComeFromTheFile() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        val info = lib.seriesRepository.info(LOCAL_SOURCE, hash)
        assertFalse(info.followed)
        assertEquals(1, info.series.sections.size)
        assertEquals("Ann Author", info.series.creator?.name)
        val items = lib.seriesRepository.sectionEntries(LOCAL_SOURCE, hash, "book").items
        assertEquals(1, items.size)
        assertEquals(ContentType.BOOK, items.single().type)
        assertEquals(hash, items.single().id)
    }

    @Test fun withoutTheCopyTheRowStillNamesTheWork() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        lib.localBooks.removeCopy(hash)
        assertFalse(lib.localBooks.hasCopy(hash))
        val info = lib.seriesRepository.info(LOCAL_SOURCE, hash)
        assertEquals("A Test Book", info.series.title)
        assertTrue(info.series.sections.isEmpty())
        assertTrue(lib.seriesRepository.sectionEntries(LOCAL_SOURCE, hash, "book").items.isEmpty())
        assertEquals("A Test Book", lib.db.tracked().get(LOCAL_SOURCE, hash)?.title)
    }

    @Test fun openBookReadsTheCopy() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        lib.localBooks.open(LOCAL_SOURCE, hash).use { assertEquals("A Test Book", it.document.title) }
    }

    @Test fun followIsRefused() = runBlocking {
        val lib = testGraph()
        assertFailsWith<IllegalArgumentException> { lib.seriesRepository.followSeries(LOCAL_SOURCE, Series("h", "T", ""), emptySet()) }
        Unit
    }

    @Test fun nothingFollowsTheOnlyEntry() = runBlocking {
        val lib = testGraph()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        assertNull(lib.seriesRepository.nextEntry(LOCAL_SOURCE, EntryRef(hash, "A Test Book", "book", 1, 1.0), hash))
    }

    @Test fun pruneDeletesOrphansOnly() = runBlocking {
        val lib = testGraph()
        val kept = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        val orphan = lib.localBooks.importBook(Buffer().write(testEpub(title = "Other"))).hash
        lib.db.tracked().delete(LOCAL_SOURCE, orphan)
        val unrelated = (lib.booksDir / "notes.txt").also { it.writeText("x") }
        lib.localBooks.prune()
        assertTrue(lib.localBooks.hasCopy(kept))
        assertFalse(lib.localBooks.hasCopy(orphan))
        assertTrue(unrelated.isFile())
    }

    @Test fun pruneDeletesTheReadingCopiesOfAnEarlierRun() = runBlocking {
        for ((startedAt, stays) in listOf(Long.MAX_VALUE to false, 0L to true)) {
            val lib = testGraph(clock = { startedAt })
            lib.booksDir.mkdirs()
            val copy = (lib.booksDir / "reading-1.part").also { it.writeText("x") }
            lib.localBooks.prune()
            assertEquals(stays, copy.isFile())
        }
    }

    @Test fun pruneDeletesTheCachedBooksNotOpenedForTheKeepTime() = runBlocking {
        var now = 0L
        val lib = testGraph(clock = { now })
        val dir = (lib.cacheDir / "books").also { it.mkdirs() }
        fun cached(name: String, old: Boolean = true) = (dir / name).also {
            it.writeText("x")
            if (old) setLastModified(it, 1_000)
        }
        val gone = listOf("a.epub", "b.epub.part", "b.epub.part.total", "c.html", "c.json").map { cached(it) }
        val stays = listOf(cached("d.html", old = false), cached("d.json"))
        val saved = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        setLastModified(lib.localBooks.file(saved), 1_000)
        now = stays.first().lastModifiedMillis()
        lib.localBooks.prune()
        assertEquals(emptyList(), gone.filter { it.isFile() })
        assertEquals(stays, stays.filter { it.isFile() })
        assertTrue(lib.localBooks.hasCopy(saved))
    }

    @Test fun aCachedBookReadLatelyStaysHoweverLongAgoItWasFetched() = runBlocking {
        var now = 0L
        val lib = testGraph(clock = { now })
        val dir = (lib.cacheDir / "books").also { it.mkdirs() }
        val key = cacheKey("test.ext", "b1")
        writeHtmlBook(dir, key, "<p>Hi</p>", null, emptyMap())
        val files = listOf(dir / "$key.html", dir / "$key.json")
        files.forEach { setLastModified(it, 1_000) }
        lib.localBooks.open("test.ext", "b1").close()
        now = (dir / "probe").also { it.writeText("x") }.lastModifiedMillis()
        lib.localBooks.prune()
        assertEquals(files, files.filter { it.isFile() })
    }

    @Test fun localSourceHasItsOwnName() {
        assertEquals("X", sourceName(LOCAL_SOURCE, emptyList(), "RSS", localLabel = "X"))
    }
}
