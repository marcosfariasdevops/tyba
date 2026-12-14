package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.core.ImageFormat
import io.gitlab.marcosfariasdev.tyba.sharedui.core.imageFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A test image from `src/jvmTest/resources/images`, made for these tests with ImageMagick and FFmpeg. */
internal fun fixture(name: String): ByteArray = checkNotNull(ImageFormatsTest::class.java.getResourceAsStream("/images/$name")) { "no fixture $name" }.use { it.readBytes() }

class ImageFormatsTest {
    @Test fun eachFormatIsToldByItsFirstBytes() {
        assertEquals(ImageFormat.GIF, imageFormat(fixture("animated.gif")))
        assertEquals(ImageFormat.GIF, imageFormat(fixture("still.gif")))
        assertEquals(ImageFormat.ANIMATED_WEBP, imageFormat(fixture("animated.webp")))
        assertEquals(ImageFormat.AVIF, imageFormat(fixture("still.avif")))
        assertEquals(ImageFormat.JXL, imageFormat(fixture("alpha.jxl")))
        assertEquals(ImageFormat.JXL, imageFormat(fixture("still-lossy.jxl")))
    }

    @Test fun aSimpleWebpIsNotAnimated() {
        assertEquals(ImageFormat.WEBP, imageFormat("RIFF\u0000\u0000\u0000\u0000WEBPVP8 \u0000\u0000\u0000\u0000".encodeToByteArray()))
    }

    @Test fun anExtendedWebpWithoutTheAnimationFlagIsStill() {
        val header = "RIFF\u0000\u0000\u0000\u0000WEBPVP8X\u000a\u0000\u0000\u0000".encodeToByteArray() + byteArrayOf(0x10, 0, 0, 0)
        assertEquals(ImageFormat.WEBP, imageFormat(header))
    }

    @Test fun aWebpCutBeforeItsFlagsIsStill() {
        assertEquals(ImageFormat.WEBP, imageFormat("RIFF\u0000\u0000\u0000\u0000WEBPVP8X".encodeToByteArray()))
    }

    @Test fun aHeifImageIsNotAvif() {
        assertNull(imageFormat(ftyp("heic", "mif1", "heic")))
        assertEquals(ImageFormat.AVIF, imageFormat(ftyp("mif1", "mif1", "avif")))
    }

    @Test fun otherFormatsAndCutHeadersAreNone() {
        assertNull(imageFormat(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe0.toByte())))
        assertNull(imageFormat(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())))
        assertNull(imageFormat(byteArrayOf()))
        assertNull(imageFormat("GIF8".encodeToByteArray()))
    }

    @Test fun anFtypBoxThatClaimsMoreThanTheHeaderReadsOnlyWhatIsThere() {
        val header = ftyp("mif1", "avif").also { it[3] = 0x7f }
        assertEquals(ImageFormat.AVIF, imageFormat(header))
        assertNull(imageFormat(ftyp("avif").copyOf(10)))
    }

    /** An ISO base media "ftyp" box with [major] and the [compatible] brands. */
    private fun ftyp(major: String, vararg compatible: String): ByteArray {
        val size = 16 + 4 * compatible.size
        return byteArrayOf(0, 0, 0, size.toByte()) + "ftyp$major".encodeToByteArray() + ByteArray(4) + compatible.joinToString("").encodeToByteArray()
    }
}
