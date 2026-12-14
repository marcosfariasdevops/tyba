package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sha256
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.followSeries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nextEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sectionEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import okio.Buffer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalBooksTest {
    private fun hex(bytes: ByteArray) = sha256(bytes).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test fun importCopiesByHashAndTracksTheWork() = runBlocking {
        val lib = testLibrary()
        val bytes = testEpub()
        val r = lib.localBooks.importBook(Buffer().write(bytes))
        assertEquals(hex(bytes), r.hash)
        assertEquals("A Test Book", r.title)
        assertFalse(r.alreadyThere)
        assertTrue(lib.localBooks.file(r.hash).toFile().isFile)
        val row = lib.db.tracked().get(LOCAL_SOURCE, r.hash)!!
        assertEquals(ContentType.BOOK, row.type)
        assertEquals("A Test Book", row.title)
        assertEquals(TrackStatus.PLANNED, row.status)
        assertEquals(listOf(r.hash + ".epub"), lib.booksDir.toFile().list()!!.toList())
    }

    @Test fun importingTwiceKeepsOneRowAndItsStatus() = runBlocking {
        val lib = testLibrary()
        val bytes = testEpub()
        val first = lib.localBooks.importBook(Buffer().write(bytes))
        lib.db.tracked().upsert(lib.db.tracked().get(LOCAL_SOURCE, first.hash)!!.copy(status = TrackStatus.COMPLETED))
        val second = lib.localBooks.importBook(Buffer().write(bytes))
        assertTrue(second.alreadyThere)
        assertEquals(1, lib.db.tracked().list().size)
        assertEquals(TrackStatus.COMPLETED, lib.db.tracked().get(LOCAL_SOURCE, first.hash)!!.status)
    }

    @Test fun drmAndFixedLayoutAreRefusedLeavingNothing() = runBlocking {
        val lib = testLibrary()
        val e = assertFailsWith<BookRejected> { lib.localBooks.importBook(Buffer().write(testEpub(drm = EpubDrm.ENCRYPTED))) }
        assertEquals(BookRejection.DRM, e.reason)
        val f = assertFailsWith<BookRejected> { lib.localBooks.importBook(Buffer().write(testEpub(fixedLayout = true))) }
        assertEquals(BookRejection.FIXED_LAYOUT, f.reason)
        assertEquals(0, lib.booksDir.toFile().list()!!.size)
        assertTrue(lib.db.tracked().list().isEmpty())
    }

    @Test fun seriesAndEntriesComeFromTheFile() = runBlocking {
        val lib = testLibrary()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        val info = lib.seriesInfo(LOCAL_SOURCE, hash)
        assertFalse(info.followed)
        assertEquals(1, info.series.sections.size)
        assertEquals("Ann Author", info.series.creator?.name)
        val items = lib.sectionEntries(LOCAL_SOURCE, hash, "book").items
        assertEquals(1, items.size)
        assertEquals(ContentType.BOOK, items.single().type)
        assertEquals(hash, items.single().id)
    }

    @Test fun withoutTheCopyTheRowStillNamesTheWork() = runBlocking {
        val lib = testLibrary()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        lib.localBooks.removeCopy(hash)
        assertFalse(lib.localBooks.hasCopy(hash))
        val info = lib.seriesInfo(LOCAL_SOURCE, hash)
        assertEquals("A Test Book", info.series.title)
        assertTrue(info.series.sections.isEmpty())
        assertTrue(lib.sectionEntries(LOCAL_SOURCE, hash, "book").items.isEmpty())
        assertEquals("A Test Book", lib.db.tracked().get(LOCAL_SOURCE, hash)?.title)
    }

    @Test fun openBookReadsTheCopy() = runBlocking {
        val lib = testLibrary()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        lib.localBooks.open(LOCAL_SOURCE, hash).use { assertEquals("A Test Book", it.document.title) }
    }

    @Test fun followIsRefused() = runBlocking {
        val lib = testLibrary()
        assertFailsWith<IllegalArgumentException> { lib.followSeries(LOCAL_SOURCE, Series("h", "T", ""), emptySet()) }
        Unit
    }

    @Test fun nothingFollowsTheOnlyEntry() = runBlocking {
        val lib = testLibrary()
        val hash = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        assertNull(lib.nextEntry(LOCAL_SOURCE, EntryRef(hash, "A Test Book", "book", 1, 1.0), hash))
    }

    @Test fun pruneDeletesOrphansOnly() = runBlocking {
        val lib = testLibrary()
        val kept = lib.localBooks.importBook(Buffer().write(testEpub())).hash
        val orphan = lib.localBooks.importBook(Buffer().write(testEpub(title = "Other"))).hash
        lib.db.tracked().delete(LOCAL_SOURCE, orphan)
        val unrelated = File(lib.booksDir.toFile(), "notes.txt").apply { writeText("x") }
        lib.localBooks.prune()
        assertTrue(lib.localBooks.hasCopy(kept))
        assertFalse(lib.localBooks.hasCopy(orphan))
        assertTrue(unrelated.isFile)
    }

    @Test fun localSourceHasItsOwnName() {
        assertEquals("X", sourceName(LOCAL_SOURCE, emptyList(), "RSS", localLabel = "X"))
    }
}
