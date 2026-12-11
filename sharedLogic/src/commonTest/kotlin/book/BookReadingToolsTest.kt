package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookReadingToolsTest {
    @Test fun semanticNotesKeepTheirFullText() {
        val parsed = htmlBlocks(
            """<p id="ordinary">Ordinary paragraph</p><aside id="n" epub:type="footnote"><p>First paragraph</p><p>Second paragraph</p></aside>""",
        ) { it }
        assertEquals(mapOf("n" to "First paragraph Second paragraph"), parsed.notes)
    }

    @Test fun markedReferencesResolveAcrossChaptersWithoutChangingOrdinaryLinks() {
        val parsed = htmlBlocks("""<p><a href="notes#n" role="doc-noteref">1</a><a href="notes#other">See also</a></p>""") { it }
        val notes = BookChapter(
            "notes",
            null,
            listOf(Block.Paragraph(listOf(Run("Note text")))),
            mapOf("n" to 0, "other" to 0),
        )
        val body = BookChapter("body", null, parsed.blocks, noteLinks = parsed.noteLinks)
        val book = BookDocument("Book", chapters = listOf(body, notes))
        assertEquals(BookNote(BookPosition(1, 0), "Note text"), book.notePreview(0, "notes#n"))
        assertNull(book.notePreview(0, "notes#other"))
        assertNull(book.notePreview(0, "notes#missing"))
    }

    @Test fun readingTimeCountsRemainingWordsFromAnOffset() {
        val words = "word ".repeat(200)
        val block = Block.Paragraph(listOf(Run(words)))
        val book = BookDocument("Book", chapters = listOf(BookChapter("a", null, listOf(block)), BookChapter("b", null, listOf(block))))
        val index = BookReadingTimeIndex(book)
        assertEquals(BookReadingTime(1, 2), index.remaining(0))
        assertEquals(BookReadingTime(1, 1), index.remaining(book.chapterStart(1)))
        assertEquals(BookReadingTime(0, 0), index.remaining(book.length))
        assertEquals(BookReadingTime(2, 4), index.remaining(0, wordsPerMinute = 100))
    }

    @Test fun readingPaceIgnoresIdleTimeAndUnrealisticPageTurns() {
        val pace = BookReadingPace()
        assertEquals(200, pace.wordsPerMinute)
        pace.record(150, elapsedSeconds = 30)
        assertEquals(220, pace.wordsPerMinute)
        pace.record(150, elapsedSeconds = 300)
        pace.record(150, elapsedSeconds = 1)
        pace.record(0, elapsedSeconds = 30)
        assertEquals(220, pace.wordsPerMinute)
    }
}
