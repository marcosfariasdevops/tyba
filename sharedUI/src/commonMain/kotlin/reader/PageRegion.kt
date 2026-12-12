package io.gitlab.marcosfariasdev.tyba.sharedui.reader

/**
 * Which part of a page a request draws (docs/reader.md): the page with its [crop] borders trimmed, and of that one [half] when the page is split
 * in two on a narrow window. [half] is 0 for the whole page, 1 for the half read first, 2 for the half read second.
 */
internal data class PageRegion(val crop: CropAxes?, val half: Int, val rtl: Boolean) {
    val whole: Boolean get() = crop == null && half == 0
}

/** The pixel rectangle of [page] a [region] keeps, given the borders [detected] on it (null when borders are not trimmed). */
internal fun regionOf(width: Int, height: Int, region: PageRegion, detected: CropRect?): CropRect {
    val kept = if (region.crop != null && detected != null) detected else CropRect(0, 0, width, height)
    return halfOf(kept, region.half, region.rtl)
}

/** Half [half] (1 read first, 2 read second) of [rect], cut at its middle; the first half is the right one when reading right to left. [rect] itself for 0. */
internal fun halfOf(rect: CropRect, half: Int, rtl: Boolean): CropRect {
    if (half == 0) return rect
    val middle = rect.left + rect.width / 2
    val left = (half == 1) != rtl
    return if (left) rect.copy(right = middle) else rect.copy(left = middle)
}

/** What a request reports back about a page it decoded: the size of the file's image and of what was kept of it before the page was split. */
internal data class PageScan(val original: PageSize, val cropped: PageSize)
