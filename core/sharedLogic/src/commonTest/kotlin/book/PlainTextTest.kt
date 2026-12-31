package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val SAMPLE = """
The Title

Chapter 1

First line of para
continues here.

Second para.

CHAPTER II. The Next

Third.
""".trimIndent()

class PlainTextTest {
    private val doc = readPlainText(SAMPLE)

    @Test fun theFirstLineNamesTheBook() {
        assertEquals("The Title", doc.title)
    }

    @Test fun chapterLinesStartChapters() {
        assertEquals(3, doc.chapters.size)
        assertNull(doc.chapters[0].title)
        assertEquals(listOf("Chapter 1", "CHAPTER II. The Next"), doc.chapters.drop(1).map { it.title })
        assertEquals(listOf("Chapter 1", "CHAPTER II. The Next"), doc.toc.map { it.title })
        assertTrue(doc.chapters[1].blocks.first() is Block.Heading)
    }

    @Test fun blankLinesSplitParagraphsAndWrappedLinesJoin() {
        assertEquals(
            listOf("Chapter 1", "First line of para continues here.", "Second para."),
            doc.chapters[1].blocks.map { it.text },
        )
    }

    @Test fun proseThatMentionsAChapterIsNotAHeading() {
        val d = readPlainText("Start.\n\nChapter two is where it gets good.\n\nEnd.")
        assertEquals(1, d.chapters.size)
        assertEquals(3, d.chapters[0].blocks.size)
        assertTrue(d.chapters[0].blocks.none { it is Block.Heading })
    }

    @Test fun chineseChapterLinesCount() {
        val d = readPlainText("序\n\n第一章 开始\n\n正文。\n\n第二章\n\n更多。")
        assertEquals(listOf("第一章 开始", "第二章"), d.toc.map { it.title })
    }

    @Test fun lineEndingsAndEmptyInput() {
        val crlf = readPlainText(SAMPLE.replace("\n", "\r\n"))
        assertEquals(doc.chapters.map { c -> c.blocks.map { it.text } }, crlf.chapters.map { c -> c.blocks.map { it.text } })
        val empty = readPlainText("")
        assertEquals("Untitled", empty.title)
        assertEquals(1, empty.chapters.size)
        assertTrue(empty.chapters[0].blocks.isEmpty())
    }
}
