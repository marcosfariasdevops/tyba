package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.collapseRuns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.markWatched
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.recordBookProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resumeOffset
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookProgressTest {
    private fun book(id: String = "b1", series: String = "bk") = PlayItem("a", id, ContentType.BOOK, "Chapter $id", "u", entry = EntryRef(series, "Book", null, 1, 1.0))

    @Test fun offsetAndLengthAreStored() = runBlocking {
        val l = testLibrary()
        l.recordBookProgress(book(), 400, 1000, atEnd = false)
        val row = l.db.history().get("a", "b1")!!
        assertEquals(400, row.textOffset)
        assertEquals(1000, row.textLength)
        assertFalse(row.finished)
    }

    @Test fun anOffsetPastTheLengthIsClamped() = runBlocking {
        val l = testLibrary()
        l.recordBookProgress(book(), 5000, 1000, atEnd = false)
        assertEquals(999, l.db.history().get("a", "b1")!!.textOffset)
    }

    @Test fun atEndFinishes() = runBlocking {
        val l = testLibrary()
        l.recordBookProgress(book(), 10, 1000, atEnd = true)
        assertTrue(l.db.history().get("a", "b1")!!.finished)
    }

    @Test fun ninetyFivePercentFinishes() = runBlocking {
        val l = testLibrary()
        l.recordBookProgress(book(), 950, 1000, atEnd = false)
        assertTrue(l.db.history().get("a", "b1")!!.progress.finished)
    }

    @Test fun resumeOffsetIsTheOffsetThenZeroOnceFinished() = runBlocking {
        val l = testLibrary()
        assertEquals(0, l.resumeOffset(book()))
        l.recordBookProgress(book(), 400, 1000, atEnd = false)
        assertEquals(400, l.resumeOffset(book()))
        l.recordBookProgress(book(), 999, 1000, atEnd = true)
        assertEquals(0, l.resumeOffset(book()))
    }

    @Test fun pausedHistoryRecordsNothing() = runBlocking {
        val l = testLibrary()
        l.set(HistoryPausedPref, true)
        l.recordBookProgress(book(), 400, 1000, atEnd = false)
        assertNull(l.db.history().get("a", "b1"))
    }

    @Test fun aFinishedEntryOfATrackedWorkBumpsItsProgress() = runBlocking {
        val l = testLibrary()
        l.recordBookProgress(book("b1"), 10, 1000, atEnd = true)
        assertEquals(1, l.db.tracked().get("a", "bk")!!.progress)
        l.recordBookProgress(book("b2"), 10, 1000, atEnd = true)
        assertEquals(2, l.db.tracked().get("a", "bk")!!.progress)
    }

    @Test fun markWatchedGivesAFinishedRowAtTheLastCharacter() = runBlocking {
        val l = testLibrary()
        l.recordBookProgress(book(), 100, 1000, atEnd = false)
        l.markWatched(book())
        val row = l.db.history().get("a", "b1")!!
        assertTrue(row.progress.finished)
        assertEquals(999, row.textOffset)
        assertEquals(1000, row.textLength)
    }

    @Test fun twoChaptersOfOneBookAreOneRun() {
        fun row(id: String, at: Long) = HistoryEntry("a", id, ContentType.BOOK, id, "u", lastWatchedAtMillis = at, entry = EntryRef("bk", "Book", null, 1, at.toDouble()))
        assertIs<HistoryRow.Run>(collapseRuns(listOf(row("b2", 2), row("b1", 1))).single())
    }
}
