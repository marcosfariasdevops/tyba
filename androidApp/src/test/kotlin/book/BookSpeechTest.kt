package io.gitlab.marcosfariasdev.tyba.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextRange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookSpeechTest {
    private val document = BookDocument(
        "Example",
        chapters = listOf(
            BookChapter("one", null, listOf(Block.Image("cover"), Block.Paragraph(listOf(Run("  First. "), Run("Second!"))))),
            BookChapter("empty", null, listOf(Block.Rule)),
            BookChapter("three", null, listOf(Block.ListItem(listOf(Run("Third.")), "1.", 0))),
        ),
    )

    @Test fun usesCanonicalRangesWithoutIncludingWhitespaceImagesOrListMarkers() {
        val sentences = document.spokenSentences(0, Locale.ENGLISH, 100).toList()
        assertEquals(listOf("First.", "Second!", "Third."), sentences.map { it.text })
        assertEquals(BookTextRange(4, 10), sentences.first().range)
        assertEquals(document.offsetOf(BookPosition(2, 0)), sentences.last().range.start)
    }

    @Test fun startsWithTheSentenceContainingTheReadingPosition() {
        val sentences = document.spokenSentences(12, Locale.ENGLISH, 100).toList()
        assertEquals(listOf("Second!", "Third."), sentences.map { it.text })
    }

    @Test fun longUtterancesRespectTheEngineLimitWithoutSplittingSurrogatePairs() {
        val long = BookDocument("Long", chapters = listOf(BookChapter("one", null, listOf(Block.Preformatted("ABC😀DEF")))))
        val sentences = long.spokenSentences(0, Locale.ENGLISH, 4).toList()
        assertEquals(listOf("ABC", "😀DE", "F"), sentences.map { it.text })
        assertEquals(listOf(BookTextRange(0, 3), BookTextRange(3, 7), BookTextRange(7, 8)), sentences.map { it.range })
    }

    @Test fun pauseAndResumeReplayTheSentenceWithANewTokenAndRejectLateCallbacks() {
        val cursor = SpeechCursor(document.spokenSentences(0, Locale.ENGLISH, 100).iterator())
        val first = cursor.begin()
        assertTrue(cursor.accepts(first))
        cursor.interrupt()
        assertFalse(cursor.accepts(first))
        val resumed = cursor.begin()
        assertNotEquals(first, resumed)
        assertFalse(cursor.finish(first, stopAtChapterEnd = false))
        assertEquals("First.", cursor.current?.text)
        assertTrue(cursor.finish(resumed, stopAtChapterEnd = false))
        assertEquals("Second!", cursor.current?.text)
        assertFalse(cursor.accepts(resumed))
    }

    @Test fun endOfChapterStopsBeforeTheNextNonemptyChapter() {
        val cursor = SpeechCursor(document.spokenSentences(12, Locale.ENGLISH, 100).iterator())
        assertFalse(cursor.finish(cursor.begin(), stopAtChapterEnd = true))
        assertNull(cursor.current)
    }

    @Test fun withoutAChapterTimerPlaybackAdvancesAndFinishesAtTheEndOfTheBook() {
        val cursor = SpeechCursor(document.spokenSentences(12, Locale.ENGLISH, 100).iterator())
        assertTrue(cursor.finish(cursor.begin(), stopAtChapterEnd = false))
        assertEquals("Third.", cursor.current?.text)
        assertFalse(cursor.finish(cursor.begin(), stopAtChapterEnd = false))
        assertNull(cursor.current)
    }
}
