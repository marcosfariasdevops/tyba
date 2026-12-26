package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.BitmapImage
import coil3.Image
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.unsupportedFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The desktop's own decoders (docs/reader.md), run through a Coil loader the way the reader loads a page. */
class ImageDecodersTest {
    private val context = PlatformContext.INSTANCE

    private fun loader(scope: CoroutineScope, refused: Set<ImageFormat> = emptySet()) = ImageLoader.Builder(context)
        .components {
            add(RefuseFormats(refused))
            addPlatformDecoders(scope)
        }
        .memoryCache(null)
        .diskCache(null)
        .build()

    private suspend fun load(name: String, scope: CoroutineScope): Image {
        val result = loader(scope).execute(ImageRequest.Builder(context).data(fixture(name)).size(Size.ORIGINAL).build())
        return assertIs<SuccessResult>(result, (result as? ErrorResult)?.throwable?.stackTraceToString()).image
    }

    /** The ARGB colour at the centre of [image] as drawn now, unpremultiplied. */
    private fun centre(image: Image): Int = image.toBitmap().getColor(image.width / 2, image.height / 2)

    private fun assertColour(expected: Int, actual: Int, tolerance: Int = 0) {
        val off = (0 until 32 step 8).maxOf { abs((expected ushr it and 0xff) - (actual ushr it and 0xff)) }
        assertTrue(off <= tolerance, "expected ${expected.toUInt().toString(16)}, was ${actual.toUInt().toString(16)}")
    }

    // why: the frame steps run in backgroundScope, which advanceUntilIdle does not wait for; a frame is 100 ms
    private fun TestScope.nextFrame() = advanceTimeBy(101)

    @Test fun anAnimatedGifStepsThroughItsFramesAndLoops() = runTest {
        val image = assertIs<AnimatedSkiaImage>(load("animated.gif", backgroundScope))
        assertEquals(3, image.frameCount)
        assertEquals(8, image.width)
        assertColour(RED, centre(image))
        // why: a frame of 100 ms (the GIF's 10 cs) has not passed yet, so the draw still shows the first
        advanceTimeBy(50)
        assertColour(RED, centre(image))
        nextFrame()
        assertColour(GREEN, centre(image))
        nextFrame()
        assertColour(BLUE, centre(image))
        nextFrame()
        assertColour(RED, centre(image))
    }

    @Test fun anAnimatedWebpIsAnimatedToo() = runTest {
        val image = assertIs<AnimatedSkiaImage>(load("animated.webp", backgroundScope))
        assertEquals(3, image.frameCount)
        assertColour(RED, centre(image))
        nextFrame()
        assertColour(GREEN, centre(image))
    }

    @Test fun anImageThatIsNotDrawnStepsNoFurther() = runTest {
        val image = assertIs<AnimatedSkiaImage>(load("animated.gif", backgroundScope))
        centre(image)
        nextFrame()
        nextFrame()
        // why: one step per draw, so two frame times after one draw still show the second frame
        assertColour(GREEN, centre(image))
    }

    @Test fun aStillGifIsLeftToSkia() = runTest {
        val image = assertIs<BitmapImage>(load("still.gif", backgroundScope))
        assertColour(RED, centre(image))
    }

    @Test fun avifDecodes() = runTest {
        val image = assertIs<BitmapImage>(load("still.avif", backgroundScope))
        assertEquals(16, image.width)
        assertColour(BRICK, centre(image), tolerance = 6)
    }

    @Test fun aTenBitAvifDecodesAtEightBits() = runTest {
        assertColour(BRICK, centre(load("still-10bit.avif", backgroundScope)), tolerance = 6)
    }

    @Test fun jpegXlDecodesWithItsAlpha() = runTest {
        val image = assertIs<BitmapImage>(load("alpha.jxl", backgroundScope))
        assertEquals(8, image.width)
        assertColour(0x80C86432.toInt(), centre(image), tolerance = 2)
    }

    @Test fun aLossyJpegXlDecodes() = runTest {
        assertColour(BRICK, centre(load("still-lossy.jxl", backgroundScope)), tolerance = 6)
    }

    @Test fun avifDescrambleSpecValidatesItsCanvas() {
        val decoded = decodeAvif(fixture("still.avif"), PageDescramble(16, 16))
        try {
            assertEquals(16, decoded.width)
        } finally {
            decoded.close()
        }
        assertFailsWith<IllegalArgumentException> { decodeAvif(fixture("still.avif"), PageDescramble(16, 17)) }
    }

    @Test fun jpegXlDescrambleSpecValidatesItsCanvasBeforeDecode() {
        val decoded = decodeJxl(fixture("alpha.jxl"), PageDescramble(8, 8))
        try {
            assertEquals(8, decoded.width)
        } finally {
            decoded.close()
        }
        assertFailsWith<IllegalArgumentException> { decodeJxl(fixture("alpha.jxl"), PageDescramble(8, 9)) }
        assertFailsWith<IllegalArgumentException> { decodeJxl(fixture("still-lossy.jxl"), PageDescramble(8, 8)) }
    }

    @Test fun aRefusedFormatFailsAsUnsupported() = runTest {
        val result = loader(backgroundScope, refused = setOf(ImageFormat.JXL)).execute(ImageRequest.Builder(context).data(fixture("alpha.jxl")).build())
        assertTrue(unsupportedFormat(assertIs<ErrorResult>(result).throwable))
        assertIs<SuccessResult>(loader(backgroundScope, refused = setOf(ImageFormat.JXL)).execute(ImageRequest.Builder(context).data(fixture("still.avif")).build()))
    }

    @Test fun shortGifFramesShowForATenthOfASecond() {
        assertEquals(100, frameMillis(0))
        assertEquals(100, frameMillis(10))
        assertEquals(40, frameMillis(40))
    }

    @Test fun sixteenBitPixelsKeepTheirTopByte() {
        assertEquals(0xFF804001.toInt(), narrow(0xFFFF_8000_4000_0100uL.toLong()))
    }

    private companion object {
        const val RED = 0xFFFF0000.toInt()
        const val GREEN = 0xFF00FF00.toInt()
        const val BLUE = 0xFF0000FF.toInt()
        const val BRICK = 0xFFC82828.toInt()
    }
}
