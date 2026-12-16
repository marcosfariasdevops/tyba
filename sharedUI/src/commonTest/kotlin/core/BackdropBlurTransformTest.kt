package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.size.Size
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapOf
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapPixels
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals

// why: the Android bitmapOf is android.graphics.Bitmap, which Robolectric's native graphics supply through UiTest
class BackdropBlurTransformTest : UiTest() {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun theTransformationReturnsTheBlurredBitmap() = runTest {
        val w = 9
        val dot = IntArray(w * w) { if (it == 4 * w + 4) white else black }
        val out = BackdropBlur(radius = 1).transform(bitmapOf(w, w, dot), Size(w, w))
        val read = bitmapPixels(out)
        val expected = boxBlur(dot, w, w, radius = 1)
        assertContentEquals(expected, IntArray(w * w) { read(it % w, it / w) })
    }
}
