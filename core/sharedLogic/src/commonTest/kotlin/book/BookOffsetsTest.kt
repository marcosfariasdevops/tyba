package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals

class BookOffsetsTest {
    private fun p(text: String) = Block.Paragraph(listOf(Run(text)))

    // chapter 0: "abc" (4), image (2) = 6; chapter 1: empty = 0; chapter 2: "de" (3) rule (2) = 5
    private val doc = BookDocument(
        title = "T",
        chapters = listOf(
            BookChapter("a", null, listOf(p("abc"), Block.Image("i.png"))),
            BookChapter("b", null, emptyList()),
            BookChapter("c", null, listOf(p("de"), Block.Rule)),
        ),
    )

    @Test fun lengthsCountTextPlusOneBreakPerBlock() {
        assertEquals(6, doc.chapters[0].length)
        assertEquals(0, doc.chapters[1].length)
        assertEquals(5, doc.chapters[2].length)
        assertEquals(11, doc.length)
    }

    @Test fun chapterStartsAreCumulative() {
        assertEquals(listOf(0, 6, 6, 11), (0..3).map { doc.chapterStart(it) })
        assertEquals(11, doc.chapterStart(9))
        assertEquals(0, doc.chapterStart(-1))
    }

    @Test fun offsetsAtChapterStartsAndEnds() {
        assertEquals(0, doc.offsetOf(BookPosition(0, 0)))
        assertEquals(3, doc.offsetOf(BookPosition(0, 0, 3)))
        assertEquals(4, doc.offsetOf(BookPosition(0, 1)))
        assertEquals(6, doc.offsetOf(BookPosition(1, 0)))
        assertEquals(6, doc.offsetOf(BookPosition(2, 0)))
        assertEquals(9, doc.offsetOf(BookPosition(2, 1)))
        assertEquals(BookPosition(0, 0), doc.positionOf(0))
        assertEquals(BookPosition(0, 1), doc.positionOf(4))
        assertEquals(BookPosition(2, 0), doc.positionOf(6))
        assertEquals(BookPosition(2, 1, 0), doc.positionOf(9))
    }

    @Test fun anImageCountsAsOneCharacter() {
        assertEquals(1, Block.Image("x").length)
        assertEquals(1, Block.Rule.length)
        assertEquals(1, doc.offsetOf(BookPosition(0, 1, 5)) - doc.offsetOf(BookPosition(0, 1)))
    }

    @Test fun positionsAndOffsetsClamp() {
        assertEquals(BookPosition(0, 0), doc.positionOf(-5))
        assertEquals(BookPosition(2, 1, 1), doc.positionOf(500))
        assertEquals(0, doc.offsetOf(BookPosition(-3, -3, -3)))
        assertEquals(3, doc.offsetOf(BookPosition(0, 0, 99)))
        assertEquals(10, doc.offsetOf(BookPosition(99, 99, 99)))
    }

    @Test fun anEmptyDocumentHasNoLengthAndPositionsAtTheOrigin() {
        val empty = BookDocument("E", chapters = emptyList())
        assertEquals(0, empty.length)
        assertEquals(0, empty.offsetOf(BookPosition(3, 3, 3)))
        assertEquals(BookPosition(0, 0), empty.positionOf(7))
        val blank = BookDocument("E", chapters = listOf(BookChapter("a", null, emptyList())))
        assertEquals(BookPosition(0, 0), blank.positionOf(3))
    }

    @Test fun blockTextJoinsRuns() {
        assertEquals("ab", Block.Paragraph(listOf(Run("a"), Run("b", setOf(TextMark.BOLD)))).text)
        assertEquals("", Block.Rule.text)
    }
}
