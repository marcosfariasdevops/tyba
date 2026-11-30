package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals

class PaginateTest {
    /** A block of lines with the given heights; each line starts 10 characters after the last. */
    private fun block(vararg heights: Float, space: Float = 0f, keep: Boolean = false): MeasuredBlock {
        var sum = 0f
        return MeasuredBlock(
            heights.map {
                sum += it
                sum
            },
            heights.indices.map { it * 10 },
            space,
            keep,
        )
    }

    private fun slice(b: Int, l: Int, tb: Int, tl: Int) = BookPageSlice(PageMark(b, l), PageMark(tb, tl))

    @Test fun everythingOnOnePage() {
        val blocks = listOf(block(10f, 10f), block(10f))
        assertEquals(listOf(slice(0, 0, 2, 0)), paginate(blocks, 100f))
    }

    @Test fun anExactFitStaysOnThePage() {
        assertEquals(listOf(slice(0, 0, 1, 0)), paginate(listOf(block(50f, 50f)), 100f))
        assertEquals(2, paginate(listOf(block(50f, 51f)), 100f).size)
    }

    @Test fun aParagraphSplitsBetweenLines() {
        val pages = paginate(listOf(block(40f, 40f, 40f)), 100f)
        assertEquals(listOf(slice(0, 0, 0, 2), slice(0, 2, 1, 0)), pages)
    }

    @Test fun spaceBeforeIsDroppedAtAPageTop() {
        val blocks = listOf(block(60f), block(60f, space = 30f), block(60f, space = 30f))
        assertEquals(listOf(slice(0, 0, 1, 0), slice(1, 0, 2, 0), slice(2, 0, 3, 0)), paginate(blocks, 100f))
        assertEquals(1, paginate(listOf(block(30f), block(30f, space = 30f)), 100f).size)
    }

    @Test fun aTallImageTakesAPageAlone() {
        val blocks = listOf(block(10f), block(500f), block(10f))
        assertEquals(listOf(slice(0, 0, 1, 0), slice(1, 0, 2, 0), slice(2, 0, 3, 0)), paginate(blocks, 100f))
    }

    @Test fun aHeadingMovesWhenItsNextLineDoesNotFit() {
        val blocks = listOf(block(60f), block(20f, keep = true), block(30f))
        assertEquals(listOf(slice(0, 0, 1, 0), slice(1, 0, 3, 0)), paginate(blocks, 100f))
    }

    @Test fun twoHeadingsMoveTogether() {
        val blocks = listOf(block(50f), block(20f, keep = true), block(10f, keep = true), block(30f))
        assertEquals(listOf(slice(0, 0, 1, 0), slice(1, 0, 4, 0)), paginate(blocks, 90f))
    }

    @Test fun aHeadingAtThePageTopThatCannotFitStays() {
        val blocks = listOf(block(60f, keep = true), block(60f))
        assertEquals(listOf(slice(0, 0, 1, 0), slice(1, 0, 2, 0)), paginate(blocks, 100f))
    }

    @Test fun anEmptyChapterHasOneEmptyPage() {
        assertEquals(listOf(slice(0, 0, 0, 0)), paginate(emptyList(), 100f))
    }

    @Test fun aNonPositiveHeightGivesOneLinePerPage() {
        assertEquals(listOf(slice(0, 0, 0, 1), slice(0, 1, 1, 0)), paginate(listOf(block(5f, 5f)), 0f))
    }

    private val blocks = listOf(block(40f, 40f, 40f), block(40f))
    private val pages = paginate(blocks, 100f) // [0,0 -> 0,2], [0,2 -> 2,0]

    @Test fun pageOfFindsTheLineAndItsPage() {
        assertEquals(0, pages.pageOf(blocks, 0, 0))
        assertEquals(0, pages.pageOf(blocks, 0, 15))
        assertEquals(1, pages.pageOf(blocks, 0, 20))
        assertEquals(1, pages.pageOf(blocks, 0, 999))
        assertEquals(1, pages.pageOf(blocks, 1, 0))
    }

    @Test fun pageOfClampsOutsideTheChapter() {
        assertEquals(1, pages.pageOf(blocks, 7, 0))
        assertEquals(0, pages.pageOf(blocks, -1, 0))
        assertEquals(0, emptyList<BookPageSlice>().pageOf(blocks, 0, 0))
    }

    @Test fun startGivesBlockAndCharacterOfEachPage() {
        assertEquals(0 to 0, pages[0].start(blocks))
        assertEquals(0 to 20, pages[1].start(blocks))
        assertEquals(0 to 0, paginate(emptyList(), 10f)[0].start(emptyList()))
    }
}
