package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookTextRangeTest {
    private val document = BookDocument(
        "Selections",
        chapters = listOf(
            BookChapter("one", null, listOf(Block.Paragraph(listOf(Run("alpha"))), Block.Image("image"))),
            BookChapter("two", null, listOf(Block.ListItem(listOf(Run("beta")), "1.", 0))),
        ),
    )

    @Test fun reverseSelectionKeepsReadingOrderAndSkipsImagesAndListMarkers() {
        val end = document.offsetOf(BookPosition(1, 0, 2))
        val selection = BookTextRange.between(end, 2)
        assertEquals("pha\nbe", document.selectedText(selection))
    }

    @Test fun selectionOutsideTheDocumentDoesNotInventText() {
        assertEquals("", document.selectedText(BookTextRange(20, 25)))
        assertNull(BookTextRange(2, 5).intersect(5, 7))
    }

    @Test fun intersectionsReturnOffsetsRelativeToDisplayedText() {
        assertEquals(BookTextRange(0, 3), BookTextRange(7, 13).intersect(10, 15))
        assertEquals(BookTextRange(2, 5), BookTextRange(7, 13).intersect(5, 10))
    }

    @Test fun wordSelectionSnapsToTheWordUnderThePointer() {
        assertEquals(BookTextRange(6, 10), wordRangeAt("Alpha beta!", 8))
        assertEquals(BookTextRange(10, 11), wordRangeAt("Alpha beta!", 10))
        assertNull(wordRangeAt("", 0))
    }
}
