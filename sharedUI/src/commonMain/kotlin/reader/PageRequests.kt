package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.graphics.painter.Painter
import coil3.Bitmap
import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowConversionToBitmap
import coil3.request.maxBitmapSize
import coil3.request.transformations
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation
import com.github.panpf.zoomimage.compose.coil.CoilComposeSubsamplingImageGenerator
import com.github.panpf.zoomimage.subsampling.SubsamplingImageGenerateResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StillFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.UnsupportedImageFormat

/** The request for one page: the chapter's [headers] go with it (docs/reader.md), and the data saver lets it through like a video. [attempt] makes a retry a new request. */
internal fun pageRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, attempt: Int = 0): ImageRequest = ImageRequest.Builder(context)
    .data(page.url)
    .httpHeaders(NetworkHeaders.Builder().apply { headers.forEach { (k, v) -> set(k, v) } }.build())
    .apply { extras[ContentImage] = true }
    .memoryCacheKeyExtra("attempt", attempt.toString())
    .build()

/** The request the pager draws [region] of [image] with: the page as it is, or the part of it the region names. */
internal fun pagedRequest(context: PlatformContext, image: PageImage, headers: Map<String, String>, region: PageRegion, attempt: Int = 0, onScan: (PageScan) -> Unit = {}): ImageRequest = if (region.whole) pageRequest(context, image, headers, attempt) else regionRequest(context, image, headers, region, attempt, onScan)

/** The request the vertical column draws [item] of [image] with, [columnPx] wide, its borders trimmed on [crop]. */
internal fun columnRequest(context: PlatformContext, image: PageImage, headers: Map<String, String>, item: ColumnItem, columnPx: Int, crop: CropAxes?, attempt: Int = 0, onScan: (PageScan) -> Unit = {}): ImageRequest = when {
    item.count > 1 -> sliceRequest(context, image, headers, item.slice, item.count, columnPx, attempt, crop != null, onScan)
    crop != null -> regionRequest(context, image, headers, PageRegion(crop, 0, false), attempt, onScan)
    else -> pageRequest(context, image, headers, attempt)
}

/**
 * [request] for a preload: a whole page has no size of its own (the layout gives it one when it is drawn), so it is given the [width] x [height]
 * the reader draws it at, with the same [scale]; Coil then decodes it as small as the drawn request would, and the memory cache entry is the one that hits.
 * A slice or a region carries its size, and its key, in the request already.
 */
internal fun ImageRequest.preloadedAt(whole: Boolean, width: Int, height: Int, scale: Scale): ImageRequest = if (whole) newBuilder().size(width.coerceAtLeast(1), height.coerceAtLeast(1)).scale(scale).build() else this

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
    .apply { extras[StillFrame] = true }
    .build()

/**
 * The request for the part of a page [region] names (docs/reader.md): its borders trimmed and/or one half of it. Decoded at its own size, so a half is
 * as sharp as the page; the bitmap cap still applies. [onScan] gets the page's size and what was kept after the borders, from a Coil thread.
 * An animated page only trimmed plays whole and untrimmed (docs/reader.md); a half of one shows the half of its first frame.
 */
internal fun regionRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, region: PageRegion, attempt: Int = 0, onScan: (PageScan) -> Unit = {}): ImageRequest = pageRequest(context, page, headers, attempt).newBuilder()
    .size(Size.ORIGINAL)
    .precision(Precision.INEXACT)
    .transformations(RegionOf(region, onScan))
    .apply {
        if (region.half == 0) {
            // why: Coil skips the transformations of an image that is not a bitmap instead of drawing its first frame, so the scan is reported here
            allowConversionToBitmap(false)
            listener(onSuccess = { _, result -> if (result.image !is BitmapImage) result.image.let { onScan(PageScan(PageSize(it.width, it.height), PageSize(it.width, it.height))) } })
        } else {
            extras[StillFrame] = true
        }
    }
    .build()

/** Subsampling only for a still page: zoomimage would draw tiles of an animation's first frame over it, as it already declines to on Android (docs/reader.md). */
internal data object OnlyStillPagesSubsample : CoilComposeSubsamplingImageGenerator {
    override suspend fun generateImage(context: PlatformContext, imageLoader: ImageLoader, result: SuccessResult, painter: Painter): SubsamplingImageGenerateResult? = if (result.image is BitmapImage) null else SubsamplingImageGenerateResult.Error("an animated page is not subsampled")
}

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

/** Whether [error] is the platform refusing the format (JPEG XL on Android, HEIF on the desktop's Skia) rather than a failed load. */
internal fun unsupportedFormat(error: Throwable?): Boolean = generateSequence(error) { it.cause }.any { it is UnsupportedImageFormat || "makeFromEncoded" in it.message.orEmpty() }
