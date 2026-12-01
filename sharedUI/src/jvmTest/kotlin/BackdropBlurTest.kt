package io.gitlab.marcosfariasdev.tyba.sharedui

import coil3.size.Size
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapOf
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapPixels
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackdropBlurTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private fun red(argb: Int) = argb shr 16 and 0xFF

    @Test fun aFlatImageStaysTheSame() {
        val flat = IntArray(8 * 6) { 0xFF336699.toInt() }
        assertContentEquals(flat, boxBlur(flat, 8, 6, radius = 2))
    }

    @Test fun aBrightDotSpreadsEvenlyAndFadesWithDistance() {
        val w = 15
        val dot = IntArray(w * w) { if (it == 7 * w + 7) white else black }
        val out = boxBlur(dot, w, w, radius = 1)
        val centre = red(out[7 * w + 7])
        // why: the blur is the same in both directions, and along both axes up to the rounding of each pass
        assertEquals(red(out[7 * w + 6]), red(out[7 * w + 8]))
        assertTrue(abs(red(out[6 * w + 7]) - red(out[7 * w + 6])) <= 1)
        assertTrue(centre in 1..254)
        assertTrue(red(out[7 * w + 9]) < red(out[7 * w + 8]))
        assertEquals(0, red(out[0]))
        // why: every pixel stays opaque
        assertTrue(out.all { it ushr 24 == 0xFF })
    }

    @Test fun theEdgesRepeatInsteadOfDarkening() {
        val w = 10
        val half = IntArray(w * 4) { if (it % w < w / 2) white else black }
        val out = boxBlur(half, w, 4, radius = 2)
        // why: past the border the edge pixel repeats, so the white edge stays nearly white (black beyond it would take it to about 150)
        assertTrue(red(out[0]) >= 240)
        assertTrue(red(out[w - 1]) <= 15)
    }

    @Test fun noRadiusIsACopy() {
        val img = IntArray(4) { it * 0x111111 or (0xFF shl 24) }
        assertContentEquals(img, boxBlur(img, 2, 2, radius = 0))
    }

    @Test fun theTransformationReturnsTheBlurredBitmap() = runTest {
        val w = 9
        val dot = IntArray(w * w) { if (it == 4 * w + 4) white else black }
        val out = BackdropBlur(radius = 1).transform(bitmapOf(w, w, dot), Size(w, w))
        val read = bitmapPixels(out)
        val expected = boxBlur(dot, w, w, radius = 1)
        assertContentEquals(expected, IntArray(w * w) { read(it % w, it / w) })
    }
}
