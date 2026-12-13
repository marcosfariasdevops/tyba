package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.BiasAlignment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderLayoutTest {
    private val portrait = PageSize(1000, 1500)
    private val wide = PageSize(2000, 1500)

    // why: the fake-channel's first chapter: four portrait pages, the double-page scan, one more portrait page
    private val chapter = listOf(portrait, portrait, portrait, portrait, wide, portrait)

    private fun screens(sizes: List<PageSize?>, rtl: Boolean = false, firstAlone: Boolean = true, spread: Boolean = true) = readerLayout(sizes, spread, rtl, firstAlone).screens

    @Test fun onePagePerScreenWithoutSpreads() = assertEquals(chapter.indices.map { listOf(it) }, screens(chapter, spread = false))

    @Test fun spreadsPairPortraitPagesAndTheCoverStandsAlone() = assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4), listOf(5)), screens(chapter))

    @Test fun withoutFirstPageAloneThePairingShifts() = assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4), listOf(5)), screens(chapter, firstAlone = false))

    @Test fun aWidePageStandsAloneAndThePairingStartsAgainAfterIt() {
        val sizes = listOf(portrait, wide, portrait, portrait, portrait)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2, 3), listOf(4)), screens(sizes, firstAlone = false))
    }

    @Test fun rightToLeftPutsTheEarlierPageOnTheRight() = assertEquals(listOf(listOf(0), listOf(2, 1), listOf(3), listOf(4), listOf(5)), screens(chapter, rtl = true))

    @Test fun unknownSizesPairLikePortraitPages() {
        val sizes = listOf(null, null, null, null, null)
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3, 4)), screens(sizes))
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4)), screens(listOf(null, null, null, wide, null)), "a size that comes in re-pairs")
    }

    @Test fun aSizeThatLeavesTheScreensAsTheyWereKeepsThePager() {
        val before = readerLayout(listOf(null, null, null), spread = false, rtl = false, firstPageAlone = true)
        val after = readerLayout(listOf(portrait, portrait, null), spread = false, rtl = false, firstPageAlone = true)
        assertEquals(null, followScreen(before, after, shown = 2), "a page turn in flight is not pulled back")
    }

    @Test fun aRePairingFollowsThePageThePagerIsTurningTo() {
        val before = readerLayout(listOf(null, null, null, null, null), spread = true, rtl = false, firstPageAlone = true)
        val after = readerLayout(listOf(null, null, wide, null, null), spread = true, rtl = false, firstPageAlone = true)
        assertEquals(null, followScreen(before, after, shown = 1), "page 1 opens screen 1 in both")
        assertEquals(3, followScreen(before, after, shown = 2), "pages 3 and 4 move from screen 2 to screen 3 once page 2 stands alone")
    }

    @Test fun theEndPageFollowsTheScreenCount() {
        val before = readerLayout(listOf(null, null), spread = false, rtl = false, firstPageAlone = true)
        val after = readerLayout(listOf(null, null, null), spread = false, rtl = false, firstPageAlone = true)
        assertEquals(3, followScreen(before, after, shown = 2), "the end page stays the end page when the screens re-pair")
    }

    @Test fun openingAtTheLastPageLandsOnTheLastScreen() {
        val whole = readerLayout(chapter, spread = false, rtl = false, firstPageAlone = true)
        assertEquals(5, whole.screenAtStart(LAST_PAGE))
        assertEquals(2, whole.screenAtStart(2), "an ordinary start is where its page is")
        val spreads = readerLayout(listOf(portrait, portrait, portrait, portrait, portrait), spread = true, rtl = false, firstPageAlone = true)
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3, 4)), spreads.screens)
        assertEquals(2, spreads.screenAtStart(LAST_PAGE), "the screen with the last page, not the first one")
        val rtl = readerLayout(chapter, spread = true, rtl = true, firstPageAlone = true)
        assertEquals(rtl.screens.lastIndex, rtl.screenAtStart(LAST_PAGE), "screens are in reading order, so right to left ends on the last one too")
    }

    @Test fun aSplitWideLastPageOpensOnItsSecondHalf() {
        val sizes = listOf(portrait, portrait, wide)
        val split = readerLayout(sizes, spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        assertEquals(4, split.screens.size)
        assertEquals(3, split.screenAtStart(LAST_PAGE))
        assertEquals(2, split.halfOf(split.screenAtStart(LAST_PAGE)))
        assertEquals(2, split.lastPageOf(split.screenAtStart(LAST_PAGE)), "the chapter counts as finished there")
    }

    @Test fun onlyTurningOffTheLastScreenEndsTheOpenedAtEnd() {
        assertTrue(stillOpenedAtEnd(true, moved = false, screen = 2, screens = 3), "a re-pair alone, with the pager still, keeps it")
        assertTrue(stillOpenedAtEnd(true, moved = true, screen = 2, screens = 3), "a turn that stays on the last screen keeps it")
        assertTrue(stillOpenedAtEnd(true, moved = true, screen = 3, screens = 3), "the end page is past the last screen")
        assertFalse(stillOpenedAtEnd(true, moved = true, screen = 1, screens = 3), "a turn back ends it")
        assertFalse(stillOpenedAtEnd(false, moved = true, screen = 2, screens = 3), "it never comes back")
    }

    @Test fun anEmptyChapterOpensOnItsOnePlace() = assertEquals(0, readerLayout(emptyList(), spread = false, rtl = false, firstPageAlone = true).screenAtStart(LAST_PAGE))

    @Test fun aRePairKeepsAReaderWhoOpenedAtTheEndOnTheLastScreen() {
        val before = readerLayout(listOf(null, null, null), spread = false, rtl = false, firstPageAlone = true)
        val after = readerLayout(listOf(portrait, portrait, wide), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        assertEquals(3, followScreen(before, after, shown = 2, atEnd = true), "the wide last page splits in two; stay on the last half")
        assertEquals(null, followScreen(before, after, shown = 2), "a reader who was not sent to the end follows the page, to its first half, as before")
        assertEquals(null, followScreen(before, after, shown = 1, atEnd = true), "a reader who left the last screen follows the page")
    }

    @Test fun pageAndScreenMapBothWays() {
        val l = readerLayout(chapter, spread = true, rtl = true, firstPageAlone = true)
        assertEquals(listOf(0, 1, 1, 2, 3, 4), chapter.indices.map(l::screenOf))
        assertEquals(1, l.pageOf(1), "the earlier page, though it is drawn on the right")
        assertEquals(2, l.lastPageOf(1))
        assertEquals(4, l.screenOf(99), "a page past the end clamps to the last screen")
        assertEquals(6, l.pageCount)
    }

    @Test fun anEmptyChapterHasOneEmptyPlace() {
        val l = readerLayout(emptyList(), spread = true, rtl = false, firstPageAlone = true)
        assertEquals(0, l.screenOf(3))
        assertEquals(0, l.pageOf(0))
    }

    @Test fun spreadsFollowTheWindowOnAutoAndTheSettingOtherwise() {
        assertFalse(spreads(ReadingMode.PAGED_LTR, PagesPerScreen.AUTO, expanded = false, landscape = false), "a phone in portrait")
        assertTrue(spreads(ReadingMode.PAGED_LTR, PagesPerScreen.AUTO, expanded = true, landscape = false))
        assertTrue(spreads(ReadingMode.PAGED_RTL, PagesPerScreen.AUTO, expanded = false, landscape = true), "a phone turned sideways")
        assertFalse(spreads(ReadingMode.PAGED_LTR, PagesPerScreen.ONE, expanded = true, landscape = true))
        assertTrue(spreads(ReadingMode.PAGED_LTR, PagesPerScreen.TWO, expanded = false, landscape = false))
        assertFalse(spreads(ReadingMode.VERTICAL, PagesPerScreen.TWO, expanded = true, landscape = true), "the vertical mode never pairs")
    }

    @Test fun onlyStripsAreSlicedAndNoSliceIsTallerThanTheCap() {
        assertEquals(1, sliceCount(portrait, 720))
        assertEquals(1, sliceCount(null, 720), "an unknown size is drawn whole until it is known")
        assertEquals(3, sliceCount(PageSize(800, 12000), 1440), "a narrower strip keeps its own width: 12000 px tall")
        assertEquals(8, sliceCount(PageSize(800, 30000), 900), "30000 px at 900 wide would be upscaled, so 30000 / 4096")
        assertEquals(2, sliceCount(PageSize(800, 12000), 400), "6000 px at a 400 px column")
        assertEquals(1, sliceCount(PageSize(800, 2400), 800), "under the strip ratio")
    }
}

class PageAlignmentTest {
    private val portrait = PageSize(1000, 1500)
    private val wide = PageSize(2000, 1500)

    @Test fun aPageThatFitsIsCentredWhateverTheZoomStart() = assertEquals(BiasAlignment(0f, 0f), pageAlignment(PageFit.SCREEN, ZoomStart.LEFT, rtl = false, portrait, 1000, 2000))

    @Test fun aPageWiderThanTheScreenOpensAtTheReadingSide() {
        assertEquals(BiasAlignment(-1f, 0f), pageAlignment(PageFit.HEIGHT, ZoomStart.AUTO, rtl = false, wide, 800, 1500))
        assertEquals(BiasAlignment(1f, 0f), pageAlignment(PageFit.HEIGHT, ZoomStart.AUTO, rtl = true, wide, 800, 1500), "right to left starts on the right")
        assertEquals(BiasAlignment(0f, 0f), pageAlignment(PageFit.HEIGHT, ZoomStart.CENTER, rtl = false, wide, 800, 1500))
    }

    @Test fun fitWidthOnATallPageStartsAtTheTop() = assertEquals(BiasAlignment(0f, -1f), pageAlignment(PageFit.WIDTH, ZoomStart.AUTO, rtl = false, portrait, 1200, 800))

    @Test fun originalSizeLargerThanTheScreenOpensAtTheTopOfTheChosenSide() = assertEquals(BiasAlignment(1f, -1f), pageAlignment(PageFit.ORIGINAL, ZoomStart.RIGHT, rtl = false, portrait, 500, 500))

    @Test fun aPageOfUnknownSizeIsCentred() = assertEquals(BiasAlignment(0f, 0f), pageAlignment(PageFit.ORIGINAL, ZoomStart.LEFT, rtl = false, null, 500, 500))
}

class ColumnLayoutTest {
    @Test fun aStripIsSeveralItemsAndPagesMapToTheirFirst() {
        val c = columnLayout(listOf(PageSize(800, 1200), PageSize(800, 12000), null), columnPx = 800)
        assertEquals(listOf(ColumnItem(0, 0, 1), ColumnItem(1, 0, 3), ColumnItem(1, 1, 3), ColumnItem(1, 2, 3), ColumnItem(2, 0, 1)), c.items)
        assertEquals(listOf(0, 1, 4), (0..2).map(c::itemOf))
        assertEquals(1, c.pageAt(3))
        assertEquals(2, c.pageAt(99), "the footer past the last item reads as the last page")
        assertEquals(4, c.itemOf(7))
    }
}
