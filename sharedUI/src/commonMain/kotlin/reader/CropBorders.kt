package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import kotlin.math.abs

/** The part of a page that is kept, in pixels: [left] and [top] inclusive, [right] and [bottom] exclusive. */
internal data class CropRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** Which borders are looked for: all four edges of a paged page, or only the sides of a strip, whose top and bottom run into the next slice. */
internal enum class CropAxes(val horizontal: Boolean, val vertical: Boolean) { SIDES(true, false), ALL(true, true) }

/** How far a pixel's brightness (0 to 255) may be from the margin's and still count as margin: scans and JPEG noise stay inside it. */
private const val TOLERANCE = 24

/** A line with at most this share of pixels off the margin colour is still margin, so a speck or a scanner's dust does not stop the crop. */
private const val NOISE_SHARE = 0.02

/** Sampled pixels per line at most; a line of a wide page is read with a stride. */
private const val SAMPLES_PER_LINE = 96

/** The most of one axis the crop may take, so a mostly blank page keeps its middle. */
private const val MAX_CROP_SHARE = 0.45

/** The brightness (0 to 255) of an ARGB pixel; a transparent pixel counts as white. */
internal fun brightness(argb: Int): Int {
    val a = argb ushr 24 and 0xFF
    val r = argb shr 16 and 0xFF
    val g = argb shr 8 and 0xFF
    val b = argb and 0xFF
    val gray = (r * 299 + g * 587 + b * 114) / 1000
    return (gray * a + 255 * (255 - a)) / 255
}

/**
 * The part of a [width] x [height] page left once its uniform margins are trimmed (the pixel scan behind Crop borders, docs/reader.md).
 * [pixel] reads the ARGB pixel at x, y. The margin colour is the brightness at least three corners share; a page whose corners disagree, or that
 * is blank all through, is kept whole. A margin is trimmed from each edge while its lines are all margin colour.
 */
internal fun detectBorders(width: Int, height: Int, axes: CropAxes, pixel: (x: Int, y: Int) -> Int): CropRect {
    val whole = CropRect(0, 0, width, height)
    if (width < 2 || height < 2) return whole
    val corners = listOf(pixel(0, 0), pixel(width - 1, 0), pixel(0, height - 1), pixel(width - 1, height - 1)).map(::brightness)
    val margin = corners.sorted()[1]
    if (corners.count { abs(it - margin) <= TOLERANCE } < 3) return whole
    fun isMargin(argb: Int) = abs(brightness(argb) - margin) <= TOLERANCE

    fun rowIsMargin(y: Int, from: Int, to: Int): Boolean = lineIsMargin(to - from) { isMargin(pixel(from + it, y)) }
    fun columnIsMargin(x: Int, from: Int, to: Int): Boolean = lineIsMargin(to - from) { isMargin(pixel(x, from + it)) }

    var top = 0
    var bottom = height
    if (axes.vertical) {
        val limit = (height * MAX_CROP_SHARE).toInt()
        while (top < limit && rowIsMargin(top, 0, width)) top++
        while (height - bottom < limit && rowIsMargin(bottom - 1, 0, width)) bottom--
    }
    var left = 0
    var right = width
    if (axes.horizontal) {
        val limit = (width * MAX_CROP_SHARE).toInt()
        // why: the columns are read over the rows that are kept, so a margin band above the page does not hide its side margins
        while (left < limit && columnIsMargin(left, top, bottom)) left++
        while (width - right < limit && columnIsMargin(right - 1, top, bottom)) right--
    }
    return CropRect(left, top, right, bottom)
}

private inline fun lineIsMargin(length: Int, isMarginAt: (Int) -> Boolean): Boolean {
    if (length <= 0) return true
    val samples = minOf(length, SAMPLES_PER_LINE)
    var off = 0
    for (s in 0 until samples) if (!isMarginAt((s.toLong() * length / samples).toInt())) off++
    return off <= samples * NOISE_SHARE
}
