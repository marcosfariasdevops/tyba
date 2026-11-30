package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PageRegionTest {
    private val wide = PageSize(2000, 1000)
    private val tall = PageSize(800, 1200)
    private val whole = CropRect(0, 0, 2000, 1000)

    @Test fun theFirstHalfIsTheLeftOneWhenReadingLeftToRight() {
        assertEquals(CropRect(0, 0, 1000, 1000), halfOf(whole, 1, rtl = false))
        assertEquals(CropRect(1000, 0, 2000, 1000), halfOf(whole, 2, rtl = false))
    }

    @Test fun theFirstHalfIsTheRightOneWhenReadingRightToLeft() {
        assertEquals(CropRect(1000, 0, 2000, 1000), halfOf(whole, 1, rtl = true))
        assertEquals(CropRect(0, 0, 1000, 1000), halfOf(whole, 2, rtl = true))
    }

    @Test fun theHalvesCutTheCroppedPageNotTheFile() {
        val region = PageRegion(CropAxes.ALL, 2, rtl = false)
        assertEquals(CropRect(600, 100, 1100, 900), regionOf(2000, 1000, region, CropRect(100, 100, 1100, 900)))
    }

    @Test fun withoutCroppingTheDetectedBordersAreIgnored() {
        assertEquals(CropRect(0, 0, 1000, 1000), regionOf(2000, 1000, PageRegion(null, 1, rtl = false), CropRect(100, 100, 1100, 900)))
    }

    @Test fun aWholePageRegionIsTheWholePage() {
        assertTrue(PageRegion(null, 0, rtl = false).whole)
        assertEquals(whole, regionOf(2000, 1000, PageRegion(null, 0, rtl = false), null))
    }

    @Test fun aWidePageOnANarrowWindowSplitsInTwoScreens() {
        val layout = readerLayout(listOf(tall, wide, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        assertEquals(listOf(listOf(0), listOf(1), listOf(1), listOf(2)), layout.screens)
        assertEquals(listOf(0, 1, 2, 0), layout.screens.indices.map { layout.halfOf(it) })
        assertEquals(3, layout.pageCount)
        assertEquals(1, layout.screenOf(1), "a split page is found at its first half")
        assertEquals(3, layout.screenOf(2))
    }

    @Test fun theFirstHalfDoesNotCountThePageAsSeen() {
        val layout = readerLayout(listOf(tall, wide, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        assertEquals(0, layout.lastPageOf(1))
        assertEquals(1, layout.lastPageOf(2))
        assertEquals(1, layout.pageOf(1))
        assertEquals(1, layout.pageOf(2))
    }

    @Test fun theTwoHalvesHaveDistinctKeys() {
        val layout = readerLayout(listOf(wide), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        assertEquals(listOf("0/1", "0/2"), listOf(layout.keyOf(0), layout.keyOf(1)))
        assertNull(layout.keyOf(2))
    }

    @Test fun splittingIsOffByDefaultAndInASpread() {
        assertEquals(3, readerLayout(listOf(tall, wide, tall), spread = false, rtl = false, firstPageAlone = true).screens.size)
        val spread = readerLayout(listOf(tall, wide, tall), spread = true, rtl = false, firstPageAlone = false, splitWide = true)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), spread.screens, "a spread window shows the wide page whole")
    }

    @Test fun anUnknownSizeIsNotSplit() {
        assertEquals(2, readerLayout(listOf(null, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true).screens.size)
    }

    @Test fun layoutsThatSplitDifferentlyAreNotTheSame() {
        val split = readerLayout(listOf(wide), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        val unsplit = readerLayout(listOf(wide), spread = false, rtl = false, firstPageAlone = true, splitWide = false)
        assertEquals(false, split.sameAs(unsplit))
    }

    @Test fun learningAPageIsWideKeepsTheReaderOnItsPage() {
        val before = readerLayout(listOf(tall, null, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        val after = readerLayout(listOf(tall, wide, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        assertEquals(null, followScreen(before, after, 0))
        assertEquals(3, followScreen(before, after, 2), "the page after the split page moved one screen on")
        assertEquals(2, followScreen(after, before, 3), "and back when it is not split")
    }

    @Test fun aDirectionChangeLeavesASplitAlone() {
        val old = readerLayout(listOf(wide, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        val new = readerLayout(listOf(wide, tall), spread = false, rtl = true, firstPageAlone = true, splitWide = true)
        assertEquals(null, followScreen(old, new, 1))
    }

    @Test fun rotatingToAWideWindowDropsTheSplit() {
        val old = readerLayout(listOf(tall, wide, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = true)
        val new = readerLayout(listOf(tall, wide, tall), spread = false, rtl = false, firstPageAlone = true, splitWide = false)
        assertEquals(1, followScreen(old, new, 2), "the second half maps to the whole page")
    }
}

class PageColorsTest {
    private fun apply(m: FloatArray, r: Int, g: Int, b: Int): Triple<Float, Float, Float> {
        fun row(i: Int) = m[i * 5] * r + m[i * 5 + 1] * g + m[i * 5 + 2] * b + m[i * 5 + 4]
        return Triple(row(0), row(1), row(2))
    }

    @Test fun noFilterWhenNothingIsOn() {
        assertNull(pageColorMatrix(grayscale = false, invert = false))
    }

    @Test fun invertingFlipsEachChannel() {
        val m = checkNotNull(pageColorMatrix(grayscale = false, invert = true))
        assertEquals(Triple(205f, 155f, 55f), apply(m, 50, 100, 200))
    }

    @Test fun grayscaleMakesEveryChannelTheLuminance() {
        val m = checkNotNull(pageColorMatrix(grayscale = true, invert = false))
        val (r, g, b) = apply(m, 255, 0, 0)
        assertEquals(r, g)
        assertEquals(g, b)
        assertEquals(76.245f, r, 0.01f)
    }

    @Test fun grayAndInvertedGivesTheInvertedLuminance() {
        val m = checkNotNull(pageColorMatrix(grayscale = true, invert = true))
        val (r, g, b) = apply(m, 255, 255, 255)
        assertEquals(0f, r, 0.01f)
        assertEquals(r, g, 0.01f)
        assertEquals(g, b, 0.01f)
    }

    @Test fun alphaIsKept() {
        assertEquals(listOf(0f, 0f, 0f, 1f, 0f), checkNotNull(pageColorMatrix(grayscale = true, invert = true)).toList().drop(15))
    }
}
