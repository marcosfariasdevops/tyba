package io.gitlab.marcosfariasdev.tyba.sharedui.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The buffer a decoded picture is drawn into on iOS, whose size comes from an untrusted file. */
class PictureBytesTest {
    @Test fun fourBytesAPixel() = assertEquals(1_600 * 12_000 * 4, pictureBytes(1_600, 12_000))

    @Test fun theLargestPictureFits() = assertEquals(268_435_456, pictureBytes(8_192, 8_192))

    // why: as an Int the first wraps to one row, and CoreGraphics would write the others past the buffer; the second wraps as a Long too
    @Test fun aPictureOverTheLimitIsRefused() = listOf(32_768L to 32_769L, Long.MAX_VALUE to 4L, 8_193L to 8_192L).forEach { (width, height) ->
        assertFailsWith<IllegalArgumentException>("$width x $height") { pictureBytes(width, height) }
    }

    @Test fun anEmptyPictureIsRefused() = listOf(0L to 1L, 1L to 0L, -1L to 1L).forEach { (width, height) ->
        assertFailsWith<IllegalArgumentException>("$width x $height") { pictureBytes(width, height) }
    }
}
