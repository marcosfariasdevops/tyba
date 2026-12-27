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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.explicitRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StillFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StripSlice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.UnsupportedImageFormat
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bitmapHeight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bitmapPixels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bitmapWidth
import io.gitlab.marcosfariasdev.tyba.sharedui.core.descramblePage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.extensionSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hasBoundedCanvas
import io.gitlab.marcosfariasdev.tyba.sharedui.core.isDescrambledPage

/** The request for one page: the chapter's [headers] go with it (docs/reader.md), and the data saver lets it through like a video. [attempt] makes a retry a new request. */
fun pageRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, attempt: Int = 0, source: String? = null): ImageRequest = ImageRequest.Builder(context)
    .data(page.url)
    .extensionSource(source, page.url)
    .httpHeaders(NetworkHeaders.Builder().apply { explicitRequestHeaders(headers).forEach { (k, v) -> set(k, v) } }.build())
    .apply {
        extras[ContentImage] = true
        page.descramble?.let { descramblePage(it) }
    }
    .memoryCacheKeyExtra("attempt", attempt.toString())
    .build()

/** The dimensions of the reconstructed page take precedence over the optional layout hints. */
internal fun PageImage.layoutSize(): PageSize? {
    val spec = descramble
    if (spec != null) return if (spec.hasBoundedCanvas()) PageSize(spec.width, spec.height) else null
    return PageSize(width ?: return null, height ?: return null)
}

/** The request the pager draws [region] of [image] with: the page as it is, or the part of it the region names. */
fun pagedRequest(context: PlatformContext, image: PageImage, headers: Map<String, String>, region: PageRegion, attempt: Int = 0, source: String? = null, onScan: (PageScan) -> Unit = {}): ImageRequest = if (region.whole) pageRequest(context, image, headers, attempt, source) else regionRequest(context, image, headers, region, attempt, source, onScan)

/** The request the vertical column draws [item] of [image] with, [columnPx] wide, its borders trimmed on [crop]. */
fun columnRequest(context: PlatformContext, image: PageImage, headers: Map<String, String>, item: ColumnItem, columnPx: Int, crop: CropAxes?, attempt: Int = 0, source: String? = null, onScan: (PageScan) -> Unit = {}): ImageRequest = when {
    item.count > 1 -> sliceRequest(context, image, headers, item.slice, item.count, columnPx, attempt, crop != null, source, onScan)
    crop != null -> regionRequest(context, image, headers, PageRegion(crop, 0, false), attempt, source, onScan)
    else -> pageRequest(context, image, headers, attempt, source)
}

/**
 * [request] for a preload: a whole page has no size of its own (the layout gives it one when it is drawn), so it is given the [width] x [height]
 * the reader draws it at, with the same [scale]; Coil then decodes it as small as the drawn request would, and the memory cache entry is the one that hits.
 * A slice or a region carries its size, and its key, in the request already.
 */
fun ImageRequest.preloadedAt(whole: Boolean, width: Int, height: Int, scale: Scale): ImageRequest = if (whole) newBuilder().size(width.coerceAtLeast(1), height.coerceAtLeast(1)).scale(scale).build() else this

/**
 * Slice [index] of [count] of a strip, decoded [columnPx] wide: the bitmap cap is lifted so the whole strip decodes at that width, then
 * only this slice's rows are kept, so no bitmap is taller than [MAX_SLICE_PX] and Coil does not squash the strip (see the spike).
 * With [cropSides] the strip's blank side margins are trimmed first, the same for every slice, and [onScan] hears what was kept.
 */
fun sliceRequest(
    context: PlatformContext,
    page: PageImage,
    headers: Map<String, String>,
    index: Int,
    count: Int,
    columnPx: Int,
    attempt: Int = 0,
    cropSides: Boolean = false,
    source: String? = null,
    onScan: (PageScan) -> Unit = {},
): ImageRequest = pageRequest(context, page, headers, attempt, source).newBuilder()
    .size(Size(Dimension(columnPx), Dimension.Undefined))
    .precision(Precision.INEXACT)
    .maxBitmapSize(Size(Dimension(columnPx.coerceAtLeast(page.descramble?.width ?: page.width ?: columnPx)), Dimension(Int.MAX_VALUE)))
    .transformations(SliceRows(index, count, columnPx, cropSides, onScan))
    .apply { extras[StillFrame] = true }
    .build()

/**
 * The request for the part of a page [region] names (docs/reader.md): its borders trimmed and/or one half of it. Decoded at its own size, so a half is
 * as sharp as the page; the bitmap cap still applies. [onScan] gets the page's size and what was kept after the borders, from a Coil thread.
 * An animated page only trimmed plays whole and untrimmed (docs/reader.md); a half of one shows the half of its first frame.
 */
fun regionRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, region: PageRegion, attempt: Int = 0, source: String? = null, onScan: (PageScan) -> Unit = {}): ImageRequest = pageRequest(context, page, headers, attempt, source).newBuilder()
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

/** Source-based subsampling can draw pixels from before animation or reconstruction over the displayed page (docs/reader.md). */
data object OnlyStillPagesSubsample : CoilComposeSubsamplingImageGenerator {
    override suspend fun generateImage(context: PlatformContext, imageLoader: ImageLoader, result: SuccessResult, painter: Painter): SubsamplingImageGenerateResult? = when {
        result.request.isDescrambledPage -> SubsamplingImageGenerateResult.Error("a descrambled page is not subsampled")
        result.image !is BitmapImage -> SubsamplingImageGenerateResult.Error("an animated page is not subsampled")
        else -> null
    }
}

/** Keeps rows [index]/[count] to ([index]+1)/[count] of a strip decoded [columnPx] wide, after trimming its side margins when [cropSides]. */
private class SliceRows(override val index: Int, override val count: Int, private val columnPx: Int, private val cropSides: Boolean, private val onScan: (PageScan) -> Unit) : StripSlice() {
    override val cacheKey: String = "slice-$index-$count-$cropSides"
    override val maxBytes: Long get() = columnPx.coerceAtLeast(1).toLong() * MAX_SLICE_PX * BYTES_PER_PIXEL

    override fun sibling(index: Int): StripSlice = SliceRows(index, count, columnPx, cropSides, onScan)

    override fun cutter(strip: Bitmap): (Int) -> Bitmap {
        val w = bitmapWidth(strip)
        val h = bitmapHeight(strip)
        val kept = if (cropSides) detectBorders(w, h, CropAxes.SIDES, bitmapPixels(strip)) else CropRect(0, 0, w, h)
        onScan(PageScan(PageSize(w, h), PageSize(kept.width, h)))
        return { cropRect(strip, kept.left, h * it / count, kept.right, h * (it + 1) / count) }
    }
}

private const val BYTES_PER_PIXEL = 4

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
expect fun cropRect(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap

/** Whether [error] is the platform refusing the format (JPEG XL on Android, HEIF on the desktop's Skia) rather than a failed load. */
fun unsupportedFormat(error: Throwable?): Boolean = generateSequence(error) { it.cause }.any {
    it is UnsupportedImageFormat || "makeFromEncoded" in it.message.orEmpty() || it.message == "Unsupported format"
}
