package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RawPictureTest {
    // why: 2 by 2 pixels of blue, green, red and an unused byte, in rows of 12 bytes, as mpv pads them
    private val rows = byteArrayOf(1, 2, 3, 0, 4, 5, 6, 0, 99, 99, 99, 99, 7, 8, 9, 0, 10, 11, 12, 0)
    private val answer = mapOf("w" to 2L, "h" to 2L, "stride" to 12L)

    @Test fun `the padding of the rows is left out and every pixel is opaque`() {
        val picture = assertNotNull(rawPicture(answer, rows))

        assertEquals(2 to 2, picture.width to picture.height)
        assertEquals(listOf<Byte>(1, 2, 3, -1, 4, 5, 6, -1, 7, 8, 9, -1, 10, 11, 12, -1), picture.bgra.toList())
    }

    @Test fun `an answer that does not hold the picture it names is no picture`() {
        assertNull(rawPicture(answer, rows.copyOf(19)))
        assertNull(rawPicture(answer + ("stride" to 7L), rows))
        assertNull(rawPicture(answer - "h", rows))
        assertNull(rawPicture(answer + ("w" to 0L), rows))
        assertNull(rawPicture(answer + ("h" to Long.MAX_VALUE / 2), rows))
        assertNull(rawPicture(answer, null))
    }
}
