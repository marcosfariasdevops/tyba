package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.unit.IntSize
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.size.Scale
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import kotlin.math.roundToInt

/** Screens or column items ahead of the one on show whose pages are fetched before they are needed. */
internal const val PRELOAD_AHEAD = 3

/** The size every pager page is drawn at, as the pager measured it, which is what the drawn request resolves to (the page fills it). */
internal fun PagerState.pageViewport(): IntSize = layoutInfo.let { IntSize(it.pageSize, it.viewportSize.height) }

/** The screens to preload when the pager rests on [settled]: the one after it is composed beside it already (beyondViewportPageCount = 1), at its real size. */
internal fun preloadScreens(layout: ReaderLayout, settled: Int): IntRange = (settled + 2)..minOf(settled + PRELOAD_AHEAD, layout.screens.size - 1)

/**
 * The requests that preload [screens] of [layout], each the one the pager draws (a single page, a half or trimmed page, or one page of a spread)
 * at the size it draws it in a [viewport], so the preloaded entry is the memory cache entry the screen then hits.
 */
internal fun pagedPreloads(context: PlatformContext, pages: Pages, layout: ReaderLayout, screens: IntRange, shown: List<PageSize?>, drawing: PageDrawing, rtl: Boolean, scale: Scale, viewport: IntSize): List<ImageRequest> = screens.flatMap { s ->
    val screen = layout.screens.getOrNull(s) ?: return@flatMap emptyList()
    if (screen.size == 1) {
        val page = screen[0]
        val region = PageRegion(drawing.crop, layout.halfOf(s), rtl)
        listOf(pagedRequest(context, pages.images[page], pages.headers, region) { drawing.scanned(page, it) }.preloadedAt(region.whole, viewport.width, viewport.height, scale))
    } else {
        val ratios = screen.map { p -> shown.getOrNull(p)?.let { it.width.toFloat() / it.height } ?: PORTRAIT_RATIO }
        // why: the same slot Spread lays its pages out in: the row is as wide as the viewport lets the pair be tall, each page its share of it
        val width = minOf(viewport.width.toFloat(), viewport.height * ratios.sum())
        screen.mapIndexed { i, page ->
            val region = PageRegion(drawing.crop, 0, false)
            pagedRequest(context, pages.images[page], pages.headers, region) { drawing.scanned(page, it) }
                .preloadedAt(region.whole, (width * ratios[i] / ratios.sum()).toInt(), (width / ratios.sum()).toInt(), Scale.FIT)
        }
    }
}

/** The requests that preload the [PRELOAD_AHEAD] items of [column] after [last], the last one on screen, as [ColumnPiece] draws them [columnPx] wide. */
internal fun columnPreloads(context: PlatformContext, pages: Pages, column: ColumnLayout, last: Int, shown: List<PageSize?>, drawing: PageDrawing, columnPx: Int): List<ImageRequest> = column.items.drop(last + 1).take(PRELOAD_AHEAD).map { item ->
    val image = pages.images[item.page]
    val request = columnRequest(context, image, pages.headers, item, columnPx, drawing.crop) { drawing.scanned(item.page, it) }
    // why: the piece is as wide as the column and as tall as the page's shape makes it, as in ColumnPiece
    val ratio = shown.getOrNull(item.page)?.let { it.width.toFloat() / (it.height.toFloat() / item.count) } ?: PORTRAIT_RATIO
    request.preloadedAt(item.count == 1 && drawing.crop == null, columnPx, (columnPx / ratio).roundToInt(), Scale.FILL)
}
