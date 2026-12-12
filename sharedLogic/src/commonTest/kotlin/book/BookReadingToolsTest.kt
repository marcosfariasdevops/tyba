package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookReadingToolsTest {
    @Test fun htmlNotePreviewIncludesTheWholeAnchoredListItem() {
        val html = """
            <p><a href="#n" role="doc-noteref">1</a><a href="#n">See also</a></p>
            <ul><li id="n"><p>First paragraph</p><p>Second paragraph</p></li><li>Unrelated</li></ul>
        """.trimIndent()
        val book = htmlBook(html, null, emptyMap(), null, "body").document
        val links = (book.chapters.single().blocks.first() as Block.Paragraph).runs
        assertEquals(listOf(true, false), links.map { it.noteReference })
        assertEquals(BookNote(BookPosition(0, 1), "First paragraph\n\nSecond paragraph"), book.notePreview(0, "#n", links.first().noteReference))
        assertNull(book.notePreview(0, "#n", links.last().noteReference))
    }

    @Test fun aNoteReferenceToALargeContainerPreviewsOnlyItsFirstBlocks() {
        val html = """<p><a href="#s" role="doc-noteref">1</a></p><section id="s">${(1..20).joinToString("") { "<p>Part $it</p>" }}</section>"""
        val book = htmlBook(html, null, emptyMap(), null, "body").document
        val text = book.notePreview(0, "#s", true)!!.text
        assertEquals((1..6).joinToString("\n\n") { "Part $it" }, text)
    }

    @Test fun semanticsAllowAnUnmarkedLinkToPreviewANote() {
        val html = """<p>Before</p><aside id="n" epub:type="footnote"><p>One</p><p>Two</p></aside>"""
        val book = htmlBook(html, null, emptyMap(), null, "body").document
        assertEquals(BookNote(BookPosition(0, 1), "One\n\nTwo"), book.notePreview(0, "#n", false))
        assertNull(book.notePreview(0, "https://example.com/#n", true))
        assertNull(book.notePreview(0, "#missing", true))
    }

    @Test fun htmlFragmentsAreInternalOnlyForAnchors() {
        val html = """
            <p><a href="#n">Note</a> <a href="https://example.com/#n">Web</a> <a href="javascript:alert(1)">Invalid</a></p>
            <img src="#n"><p id="n">Target</p>
        """.trimIndent()
        val blocks = htmlBook(html, null, emptyMap(), null, "body").document.chapters.single().blocks
        assertEquals(listOf("#n", "https://example.com/#n"), (blocks.first() as Block.Paragraph).runs.mapNotNull { it.link }.distinct())
        assertEquals(0, blocks.filterIsInstance<Block.Image>().size)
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

    @Test fun readingTimeCountsUnspacedCjkFromTheCurrentOffset() {
        val block = Block.Paragraph(listOf(Run("読む本".repeat(100))))
        val index = BookReadingTimeIndex(BookDocument("Book", chapters = listOf(BookChapter("a", null, listOf(block)))))
        assertEquals(BookReadingTime(2, 2), index.remaining(0))
        assertEquals(BookReadingTime(1, 1), index.remaining(150))
    }

    @Test fun readingPaceAggregatesScrollAdvancesAndDiscardsJumpsAndIdleGaps() {
        val index = BookReadingTimeIndex(
            BookDocument("Book", chapters = listOf(BookChapter("a", null, listOf(Block.Preformatted("word ".repeat(500)))))),
        )
        val pace = BookReadingPace()
        pace.advance(index, 0, 0)
        pace.advance(index, 25, 1_000)
        assertEquals(200, pace.wordsPerMinute)
        pace.advance(index, 50, 2_000)
        assertEquals(220, pace.wordsPerMinute)
        pace.reset()
        pace.advance(index, 1_000, 3_000)
        pace.advance(index, 1_200, 200_000)
        assertEquals(220, pace.wordsPerMinute)
    }
}
