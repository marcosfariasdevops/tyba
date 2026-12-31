package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.Bitmap
import coil3.Image
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.allowConversionToBitmap
import coil3.request.transformations
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation

/** Box blur passes per axis; three approach a Gaussian. */
private const val PASSES = 3

/**
 * Blurs the decoded art once, on Coil's thread, so the memory cache keeps the blurred copy. A blur modifier did it again on every frame for
 * every square-art card on screen, which cost more than drawing the rest of a scrolling grid (#486).
 */
class BackdropBlur(private val radius: Int) : Transformation() {
    override val cacheKey: String = "backdrop-blur-$radius"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = bitmapWidth(input)
        val h = bitmapHeight(input)
        val pixel = bitmapPixels(input)
        val argb = IntArray(w * h) { pixel(it % w, it / w) }
        return bitmapOf(w, h, boxBlur(argb, w, h, radius))
    }
}

/** The short side in pixels that a masked picture is asked for in. */
private const val MASK_PX = 64

/** What [masked] adds to a memory cache key of the request's own. */
private const val MASK_KEY = "#sfw-mask"

/**
 * SFW mode's blur of a picture (docs/ui.md), made once on Coil's thread: so wide that nothing of the picture is left but its colours, in any frame.
 * The spread is half the picture's short side at least, and a picture that fills a frame is no smaller than it. So the mask is wider than a blur of 24 dp, whose spread
 * is 14.4 dp, in every frame of 29 dp or more; the smallest the app draws is 31.5 dp.
 */
object SfwMask : Transformation() {
    override val cacheKey: String = "sfw-mask"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = bitmapWidth(input)
        val height = bitmapHeight(input)
        // why: a decoder may answer with more pixels than it was asked for, and the mask must not get finer with them
        val step = (minOf(width, height) / MASK_PX).coerceAtLeast(1)
        val w = width / step
        val h = height / step
        val pixel = bitmapPixels(input)
        // why: a radius is a whole number, so half of an odd side is rounded up
        return bitmapOf(w, h, boxBlur(IntArray(w * h) { pixel(it % w * step, it / w * step) }, w, h, (minOf(w, h) + 1) / 2, mirrored = true))
    }
}

/** [SfwMask] in as many pixels as the picture came in, for a frame that takes its size from the picture. */
object SizedSfwMask : Transformation() {
    override val cacheKey: String = "sfw-mask-sized"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = bitmapWidth(input)
        val height = bitmapHeight(input)
        val mask = SfwMask.transform(input, size)
        val w = bitmapWidth(mask)
        val h = bitmapHeight(mask)
        val pixel = bitmapPixels(mask)
        return bitmapOf(width, height, IntArray(width * height) { pixel(it % width * w / width, it / width * h / height) })
    }
}

/**
 * This request for [SfwMask]'s copy of the picture alone: it fails rather than give the picture itself, and the memory cache keeps the two apart.
 * [sized], the copy has the pixels the picture would have had ([SizedSfwMask]).
 */
fun ImageRequest.masked(sized: Boolean = false): ImageRequest = newBuilder()
    .apply { if (sized) transformations(SizedSfwMask) else size(MASK_PX, MASK_PX).scale(Scale.FILL).transformations(SfwMask) }
    // why: either could be the picture itself, drawn while the copy is made
    .placeholder(null as Image?)
    .placeholderMemoryCacheKey(null as MemoryCache.Key?)
    // why: Coil's default, set because a request that turned it off could give a picture that is no bitmap as it came, without the mask
    .allowConversionToBitmap(true)
    .memoryCacheKey(memoryCacheKey?.plus(MASK_KEY))
    // why: an animation is no bitmap outside Android, so it is masked as its first frame
    .apply { extras[StillFrame] = true }
    .build()

/**
 * [argb] ([width] x [height], row by row) blurred by [PASSES] box blurs of [radius] pixels along each axis, each channel on its own; the
 * edge pixels repeat beyond the border, as a blur clipped to its bounds draws them. [mirrored], the picture goes on there as its own mirror image, so a
 * blur wider than the picture tends to its mean colour and not to the colours of its edges.
 */
fun boxBlur(argb: IntArray, width: Int, height: Int, radius: Int, mirrored: Boolean = false): IntArray {
    if (radius <= 0 || width == 0 || height == 0) return argb.copyOf()
    var src = argb.copyOf()
    var dst = IntArray(src.size)
    repeat(PASSES) {
        for (y in 0 until height) blurLine(src, dst, y * width, 1, width, radius, mirrored)
        src = dst.also { dst = src }
        for (x in 0 until width) blurLine(src, dst, x, width, height, radius, mirrored)
        src = dst.also { dst = src }
    }
    return src
}

/** One line of [length] pixels from [start], [step] apart: each output pixel is the mean of the 2 * [radius] + 1 around it. */
private fun blurLine(src: IntArray, dst: IntArray, start: Int, step: Int, length: Int, radius: Int, mirrored: Boolean) {
    val window = 2 * radius + 1
    val sums = IntArray(CHANNELS)
    fun inside(i: Int) = if (mirrored) i.mod(2 * length).let { minOf(it, 2 * length - 1 - it) } else i.coerceIn(0, length - 1)
    fun at(i: Int) = src[start + inside(i) * step]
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
