package io.gitlab.marcosfariasdev.tyba.desktop.player

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** docs/torrents.md: the frame kept as a cover is small, whatever the video's size. */
class SmallPictureTest {
    private fun jpeg(width: Int, height: Int) = checkNotNull(Surface.makeRasterN32Premul(width, height).makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG)).bytes

    private fun sizeOf(image: ByteArray) = Image.makeFromEncoded(image).let { it.width to it.height }

    @Test fun aLargeFrameIsScaledInItsShape() = assertEquals(640 to 360, sizeOf(assertNotNull(smallPicture(jpeg(3840, 2160)))))

    @Test fun aSmallFrameKeepsItsSize() = assertEquals(320 to 240, sizeOf(assertNotNull(smallPicture(jpeg(320, 240)))))

    @Test fun whatIsNoImageGivesNone() = assertNull(smallPicture(byteArrayOf(1, 2, 3)))
}
