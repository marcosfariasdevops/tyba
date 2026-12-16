package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap
import coil3.size.Size
import coil3.transform.Transformation
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapHeight
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapOf
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapPixels
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.bitmapWidth

/** Box blur passes per axis; three approach a Gaussian. */
private const val PASSES = 3

/**
 * Blurs the decoded art once, on Coil's thread, so the memory cache keeps the blurred copy. A blur modifier did it again on every frame for
 * every square-art card on screen, which cost more than drawing the rest of a scrolling grid (#486).
 */
internal class BackdropBlur(private val radius: Int) : Transformation() {
    override val cacheKey: String = "backdrop-blur-$radius"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = bitmapWidth(input)
        val h = bitmapHeight(input)
        val pixel = bitmapPixels(input)
        val argb = IntArray(w * h) { pixel(it % w, it / w) }
        return bitmapOf(w, h, boxBlur(argb, w, h, radius))
    }
}

/**
 * [argb] ([width] x [height], row by row) blurred by [PASSES] box blurs of [radius] pixels along each axis, each channel on its own; the
 * edge pixels repeat beyond the border, as a blur clipped to its bounds draws them.
 */
internal fun boxBlur(argb: IntArray, width: Int, height: Int, radius: Int): IntArray {
    if (radius <= 0 || width == 0 || height == 0) return argb.copyOf()
    var src = argb.copyOf()
    var dst = IntArray(src.size)
    repeat(PASSES) {
        for (y in 0 until height) blurLine(src, dst, y * width, 1, width, radius)
        src = dst.also { dst = src }
        for (x in 0 until width) blurLine(src, dst, x, width, height, radius)
        src = dst.also { dst = src }
    }
    return src
}

/** One line of [length] pixels from [start], [step] apart: each output pixel is the mean of the 2 * [radius] + 1 around it. */
private fun blurLine(src: IntArray, dst: IntArray, start: Int, step: Int, length: Int, radius: Int) {
    val window = 2 * radius + 1
    val sums = IntArray(CHANNELS)
    fun at(i: Int) = src[start + i.coerceIn(0, length - 1) * step]
    for (i in -radius..radius) addChannels(sums, at(i), 1)
    for (i in 0 until length) {
        var out = 0
        for (c in 0 until CHANNELS) out = out or ((sums[c] + window / 2) / window shl (c * BITS))
        dst[start + i * step] = out
        addChannels(sums, at(i + radius + 1), 1)
        addChannels(sums, at(i - radius), -1)
    }
}

private const val CHANNELS = 4
private const val BITS = 8
private const val MASK = 0xFF

private fun addChannels(sums: IntArray, argb: Int, sign: Int) {
    for (c in 0 until CHANNELS) sums[c] += sign * (argb ushr (c * BITS) and MASK)
}
