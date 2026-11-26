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
internal fun pageRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, attempt: Int = 0): ImageRequest =
    ImageRequest.Builder(context)
        .data(page.url)
        .httpHeaders(NetworkHeaders.Builder().apply { headers.forEach { (k, v) -> set(k, v) } }.build())
        .apply { extras[ContentImage] = true }
        .memoryCacheKeyExtra("attempt", attempt.toString())
        .build()

/**
 * Slice [index] of [count] of a strip, decoded [columnPx] wide: the bitmap cap is lifted so the whole strip decodes at that width, then
 * only this slice's rows are kept, so no bitmap is taller than [MAX_SLICE_PX] and Coil does not squash the strip (see the spike).
 */
internal fun sliceRequest(context: PlatformContext, page: PageImage, headers: Map<String, String>, index: Int, count: Int, columnPx: Int, attempt: Int = 0): ImageRequest =
    pageRequest(context, page, headers, attempt).newBuilder()
        .size(Size(Dimension(columnPx), Dimension.Undefined))
        .precision(Precision.INEXACT)
        .maxBitmapSize(Size(Dimension(columnPx.coerceAtLeast(page.width ?: columnPx)), Dimension(Int.MAX_VALUE)))
        .transformations(SliceRows(index, count))
        .build()

/** Keeps rows [index]/[count] to ([index]+1)/[count] of the bitmap. */
private class SliceRows(private val index: Int, private val count: Int) : Transformation() {
    override val cacheKey: String = "slice-$index-$count"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val h = bitmapHeight(input)
        val top = h * index / count
        val bottom = h * (index + 1) / count
        return cropRows(input, top, bottom)
    }
}

/** A copy of rows [top] (inclusive) to [bottom] (exclusive) of [bitmap], so the full strip can be freed. */
internal expect fun cropRows(bitmap: Bitmap, top: Int, bottom: Int): Bitmap

internal expect fun bitmapHeight(bitmap: Bitmap): Int

/** Whether [error] is the platform refusing the format (AVIF and JPEG XL on desktop's Skia) rather than a failed load. */
internal fun unsupportedFormat(error: Throwable?): Boolean =
    generateSequence(error) { it.cause }.any { "makeFromEncoded" in it.message.orEmpty() || "Unsupported image format" in it.message.orEmpty() }
