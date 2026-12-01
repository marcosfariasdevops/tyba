package io.gitlab.marcosfariasdev.tyba.player

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertEquals

/** A 4x2 picture: luma [luma] row by row, and one chroma pair per 2x2 block, U and V interleaved as most decoders hand them out. */
private fun picture(luma: IntArray, chroma: IntArray): Triple<YuvPlane, YuvPlane, YuvPlane> {
    val y = ByteBuffer.wrap(ByteArray(luma.size) { luma[it].toByte() })
    val uv = ByteArray(chroma.size) { chroma[it].toByte() }
    return Triple(YuvPlane(y, 4, 1), YuvPlane(ByteBuffer.wrap(uv), 4, 2), YuvPlane(ByteBuffer.wrap(uv, 1, uv.size - 1).slice(), 4, 2))
}

class YuvTest {
    @Test fun limitedRangeBlackWhiteAndRedBecomeFullRangeArgb() {
        val (y, u, v) = picture(intArrayOf(16, 16, 235, 235, 16, 16, 235, 235), intArrayOf(128, 128, 128, 128))
        assertEquals(listOf(0xFF000000, 0xFFFFFFFF).map { it.toInt() }, yuvToArgb(y, u, v, PixelBox(0, 0, 4, 2), 2, 1, bt601 = true).toList())
        val (ry, ru, rv) = picture(IntArray(8) { 81 }, intArrayOf(90, 240, 90, 240))
        val red = yuvToArgb(ry, ru, rv, PixelBox(0, 0, 4, 2), 1, 1, bt601 = true).single()
        assertEquals(listOf(254, 0, 0), listOf(red shr 16 and 0xFF, red shr 8 and 0xFF, red and 0xFF))
    }

    @Test fun theVisibleBoxIsWhatIsScaled() {
        val (y, u, v) = picture(intArrayOf(16, 16, 16, 235, 16, 16, 16, 235), intArrayOf(128, 128, 128, 128))
        assertEquals(listOf(0xFFFFFFFF.toInt()), yuvToArgb(y, u, v, PixelBox(3, 1, 1, 1), 1, 1, bt601 = false).toList())
    }
}
