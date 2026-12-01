package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.Bitmap
import coil3.PlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.maxBitmapSize
import coil3.request.transformations
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size
import coil3.transform.Transformation
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedui.ContentImage

/** The request for one page: the chapter's [headers] go with it (ADR 0069), and the data saver lets it through like a video. [attempt] makes a retry a new request. */
internal fun pageRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, attempt: Int = 0): ImageRequest = ImageRequest.Builder(context)
    .data(page.url)
    .httpHeaders(NetworkHeaders.Builder().apply { headers.forEach { (k, v) -> set(k, v) } }.build())
    .apply { extras[ContentImage] = true }
    .memoryCacheKeyExtra("attempt", attempt.toString())
    .build()

/**
 * Slice [index] of [count] of a strip, decoded [columnPx] wide: the bitmap cap is lifted so the whole strip decodes at that width, then
 * only this slice's rows are kept, so no bitmap is taller than [MAX_SLICE_PX] and Coil does not squash the strip (see the spike).
 * With [cropSides] the strip's blank side margins are trimmed first, the same for every slice, and [onScan] hears what was kept.
 */
internal fun sliceRequest(
    context: PlatformContext,
    page: PageImage,
    headers: Map<String, String>,
    index: Int,
    count: Int,
    columnPx: Int,
    attempt: Int = 0,
    cropSides: Boolean = false,
    onScan: (PageScan) -> Unit = {},
): ImageRequest = pageRequest(context, page, headers, attempt).newBuilder()
    .size(Size(Dimension(columnPx), Dimension.Undefined))
    .precision(Precision.INEXACT)
    .maxBitmapSize(Size(Dimension(columnPx.coerceAtLeast(page.width ?: columnPx)), Dimension(Int.MAX_VALUE)))
    .transformations(SliceRows(index, count, cropSides, onScan))
    .build()

/**
 * The request for the part of a page [region] names (ADR 0133): its borders trimmed and/or one half of it. Decoded at its own size, so a half is
 * as sharp as the page; the bitmap cap still applies. [onScan] gets the page's size and what was kept after the borders, from a Coil thread.
 */
internal fun regionRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, region: PageRegion, attempt: Int = 0, onScan: (PageScan) -> Unit = {}): ImageRequest = pageRequest(context, page, headers, attempt).newBuilder()
    .size(Size.ORIGINAL)
    .precision(Precision.INEXACT)
    .transformations(RegionOf(region, onScan))
    .build()

/** Keeps rows [index]/[count] to ([index]+1)/[count] of the bitmap, after trimming its side margins when [cropSides]. */
private class SliceRows(private val index: Int, private val count: Int, private val cropSides: Boolean, private val onScan: (PageScan) -> Unit) : Transformation() {
    override val cacheKey: String = "slice-$index-$count-$cropSides"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = bitmapWidth(input)
        val h = bitmapHeight(input)
        val kept = if (cropSides) detectBorders(w, h, CropAxes.SIDES, bitmapPixels(input)) else CropRect(0, 0, w, h)
        onScan(PageScan(PageSize(w, h), PageSize(kept.width, h)))
        return cropRect(input, kept.left, h * index / count, kept.right, h * (index + 1) / count)
    }
}

/** Keeps [region] of the bitmap. */
private class RegionOf(private val region: PageRegion, private val onScan: (PageScan) -> Unit) : Transformation() {
    override val cacheKey: String = "region-${region.crop}-${region.half}-${region.rtl}"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = bitmapWidth(input)
        val h = bitmapHeight(input)
        val detected = region.crop?.let { detectBorders(w, h, it, bitmapPixels(input)) }
        val cropped = detected ?: CropRect(0, 0, w, h)
        onScan(PageScan(PageSize(w, h), PageSize(cropped.width, cropped.height)))
        val kept = regionOf(w, h, region, detected)
        return cropRect(input, kept.left, kept.top, kept.right, kept.bottom)
    }
}

/** A copy of the part of [bitmap] from [left] and [top] (inclusive) to [right] and [bottom] (exclusive), so the full image can be freed. */
internal expect fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap

internal expect fun bitmapWidth(bitmap: Bitmap): Int

internal expect fun bitmapHeight(bitmap: Bitmap): Int

/** A new [width] x [height] bitmap of the ARGB pixels [argb], row by row. */
internal expect fun bitmapOf(width: Int, height: Int, argb: IntArray): Bitmap

/** Reads the ARGB pixel at x, y of [bitmap]; slow per pixel, so the border scan samples. */
internal expect fun bitmapPixels(bitmap: Bitmap): (x: Int, y: Int) -> Int

/** [bitmap] as PNG bytes, for saving, sharing and copying a page. */
internal expect fun encodePng(bitmap: Bitmap): ByteArray

/** Whether [error] is the platform refusing the format (AVIF and JPEG XL on desktop's Skia) rather than a failed load. */
internal fun unsupportedFormat(error: Throwable?): Boolean = generateSequence(error) { it.cause }.any { "makeFromEncoded" in it.message.orEmpty() || "Unsupported image format" in it.message.orEmpty() }
