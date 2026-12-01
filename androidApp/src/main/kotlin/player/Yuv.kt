package io.gitlab.marcosfariasdev.tyba.player

import java.nio.ByteBuffer

private const val OPAQUE = 0xFF shl 24
private const val Y_BLACK = 16
private const val CHROMA_ZERO = 128
private const val ONE = 1024

/** One plane of a YUV 4:2:0 picture, as `android.media.Image.Plane` describes it. */
internal class YuvPlane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int) {
    operator fun get(x: Int, y: Int): Int = buffer.get(y * rowStride + x * pixelStride).toInt() and 0xFF
}

/** The visible part of a picture, in its pixels. */
internal data class PixelBox(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * ARGB pixels of the [box] of a limited-range YUV 4:2:0 picture, scaled to [outWidth] by [outHeight] by taking the nearest pixel, with
 * BT.601 colours when [bt601] and BT.709 otherwise.
 */
internal fun yuvToArgb(y: YuvPlane, u: YuvPlane, v: YuvPlane, box: PixelBox, outWidth: Int, outHeight: Int, bt601: Boolean): IntArray {
    // why: the matrices times 1024, so a pixel takes integer arithmetic only
    val luma = 1192
    val rv = if (bt601) 1634 else 1836
    val gu = if (bt601) 401 else 218
    val gv = if (bt601) 832 else 546
    val bu = if (bt601) 2066 else 2163
    val out = IntArray(outWidth * outHeight)
    for (row in 0 until outHeight) {
        val sy = box.top + row * box.height / outHeight
        for (col in 0 until outWidth) {
            val sx = box.left + col * box.width / outWidth
            val l = luma * (y[sx, sy] - Y_BLACK)
            val cu = u[sx / 2, sy / 2] - CHROMA_ZERO
            val cv = v[sx / 2, sy / 2] - CHROMA_ZERO
            val r = channel(l + rv * cv)
            val g = channel(l - gu * cu - gv * cv)
            val b = channel(l + bu * cu)
            out[row * outWidth + col] = OPAQUE or (r shl 16) or (g shl 8) or b
        }
    }
    return out
}

private fun channel(scaled: Int): Int = ((scaled + ONE / 2) / ONE).coerceIn(0, 255)
