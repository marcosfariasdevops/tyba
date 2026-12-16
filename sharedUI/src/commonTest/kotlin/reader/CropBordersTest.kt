package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class CropBordersTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    /** A [w] x [h] page of [background] with a [ink] rectangle at [box] (left, top, right, bottom exclusive). */
    private fun page(w: Int, h: Int, box: CropRect, background: Int = white, ink: Int = black): (Int, Int) -> Int = { x, y ->
        if (x >= box.left && x < box.right && y >= box.top && y < box.bottom) ink else background
    }

    @Test fun whiteMarginsAreTrimmedOnAllSides() {
        val box = CropRect(20, 30, 180, 270)
        assertEquals(box, detectBorders(200, 300, CropAxes.ALL, page(200, 300, box)))
    }

    @Test fun aStripOnlyLosesItsSides() {
        val box = CropRect(20, 30, 180, 270)
        assertEquals(CropRect(20, 0, 180, 300), detectBorders(200, 300, CropAxes.SIDES, page(200, 300, box)))
    }

    @Test fun blackMarginsAreTrimmedToo() {
        val box = CropRect(10, 10, 90, 140)
        assertEquals(box, detectBorders(100, 150, CropAxes.ALL, page(100, 150, box, background = black, ink = white)))
    }

    @Test fun aPageWithoutMarginsStaysWhole() {
        val whole = CropRect(0, 0, 100, 100)
        val cross: (Int, Int) -> Int = { x, y -> if (x in 40..60 || y in 40..60) black else white }
        assertEquals(whole, detectBorders(100, 100, CropAxes.ALL, cross))
    }

    @Test fun aBlankPageKeepsItsMiddle() {
        val kept = detectBorders(100, 200, CropAxes.ALL) { _, _ -> white }
        assertEquals(CropRect(45, 90, 55, 110), kept)
    }

    @Test fun cornersThatDisagreeMeanThereIsNoMargin() {
        val whole = CropRect(0, 0, 100, 100)
        val split: (Int, Int) -> Int = { x, _ -> if (x < 50) white else black }
        assertEquals(whole, detectBorders(100, 100, CropAxes.ALL, split))
    }

    @Test fun noiseInAMarginDoesNotStopTheTrim() {
        val box = CropRect(20, 20, 80, 80)
        val base = page(100, 100, box)
        // one dark speck on the top margin row 5
        val noisy: (Int, Int) -> Int = { x, y -> if (x == 50 && y == 5) black else base(x, y) }
        assertEquals(box.copy(top = 20), detectBorders(100, 100, CropAxes.ALL, noisy))
    }

    @Test fun nearWhiteScanNoiseCountsAsMargin() {
        val box = CropRect(10, 10, 90, 90)
        val grayish = 0xFFF4F4F4.toInt()
        assertEquals(box, detectBorders(100, 100, CropAxes.ALL, page(100, 100, box, background = grayish)))
    }

    @Test fun brightnessOfATransparentPixelIsWhite() {
        assertEquals(255, brightness(0x00000000))
        assertEquals(0, brightness(black))
        assertEquals(255, brightness(white))
    }

    @Test fun aTinyImageIsLeftAlone() {
        assertEquals(CropRect(0, 0, 1, 1), detectBorders(1, 1, CropAxes.ALL) { _, _ -> white })
    }
}
