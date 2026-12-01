package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedui.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_n
import org.jetbrains.compose.resources.stringResource

/** The widest the vertical column grows on a wide window: a readable strip, centred (ADR 0069). */
internal val ReadableColumn = 720.dp

internal val PageGap.dp: Dp get() = when (this) {
    PageGap.NONE -> 0.dp
    PageGap.SMALL -> 8.dp
    PageGap.LARGE -> 24.dp
}

/** The vertical mode's own zoom: the column is scaled from its top centre and panned sideways; the list keeps scrolling (see the spike). */
@Stable
internal class ColumnZoom {
    var scale by mutableFloatStateOf(1f)
        private set
    var panX by mutableFloatStateOf(0f)
        private set

    fun zoomBy(factor: Float, width: Float) = set(scale * factor, width)

    /** Double tap: in to 2x, or back to 1x. */
    fun toggle(width: Float) = set(if (scale > 1.01f) 1f else 2f, width)

    fun panBy(dx: Float, width: Float) {
        panX = (panX + dx).coerceIn(-maxPan(width), maxPan(width))
    }

    private fun set(s: Float, width: Float) {
        scale = s.coerceIn(1f, MAX_ZOOM)
        panX = panX.coerceIn(-maxPan(width), maxPan(width))
    }

    private fun maxPan(width: Float) = (scale - 1f) * width / 2f

    private companion object {
        const val MAX_ZOOM = 4f
    }
}

/**
 * The vertical mode: every page in one column, strips cut into slices ([column]), capped at [ReadableColumn] and centred. Pinch (or a
 * double tap) zooms the whole column; while zoomed a drag pans sideways and scrolls the list at the zoomed speed. [header] starts the list
 * (item 0, so page items are offset by [LEAD]) and [footer] ends it. [onTap] gets the tap as fractions of the width and height.
 */
@Composable
internal fun VerticalReader(
    pages: Pages,
    column: ColumnLayout,
    shown: List<PageSize?>,
    drawing: PageDrawing,
    gap: PageGap,
    list: LazyListState,
    zoom: ColumnZoom,
    columnPx: Int,
    loader: ImageLoader,
    onTap: (Float, Float) -> Unit,
    onSize: (Int, PageSize) -> Unit,
    onMenu: (PageMenuTarget) -> Unit,
    beyond: Boolean,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit,
) {
    val context = LocalPlatformContext.current
    BoxWithConstraints(Modifier.fillMaxSize().testTag("reader-column"), contentAlignment = Alignment.TopCenter) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        Box(
            // why: the pages are read, not pointed at, so the pointer stays an arrow over their tap and zoom gestures
            Modifier.fillMaxSize()
                .pointerHoverIcon(PointerIcon.Default)
                .pageMenuGesture(zoom) { at, _ ->
                    // why: the column is drawn scaled from its top, so the pointer's y is the list's times the scale
                    val y = at.y / zoom.scale
                    val key = list.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.key as? String
                    key?.substringBefore('/')?.toIntOrNull()?.let { onMenu(PageMenuTarget(it, at)) }
                }
                .pointerInput(zoom) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val fingers = event.changes.count { it.pressed }
                            if (fingers >= 2) {
                                zoom.zoomBy(event.calculateZoom(), width)
                                event.changes.forEach { it.consume() }
                            } else if (zoom.scale > 1.01f) {
                                val pan = event.calculatePan()
                                zoom.panBy(pan.x, width)
                                // why: the column is drawn scaled, so a finger's travel is that many layout pixels divided by the scale
                                if (pan.y != 0f) list.dispatchRawDelta(-pan.y / zoom.scale)
                                if (pan.x != 0f || pan.y != 0f) event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(zoom) { detectTapGestures(onDoubleTap = { zoom.toggle(width) }, onTap = { onTap(it.x / width.coerceAtLeast(1f), it.y / height.coerceAtLeast(1f)) }) }
                .graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.panX
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = list,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = ReadableColumn).fillMaxSize(),
            ) {
                item(key = "header") { header() }
                itemsIndexed(column.items, key = { _, it -> "${it.page}/${it.slice}/${it.count}" }) { _, item ->
                    // why: the gap goes between pages only; the slices of a strip join without a seam
                    val pageEnds = item.slice == item.count - 1 && item.page < pages.images.size - 1
                    Box(Modifier.padding(bottom = if (pageEnds) gap.dp else 0.dp)) { ColumnPiece(pages, item, shown[item.page], columnPx, loader, context, drawing, onSize) }
                }
                item(key = "footer") { footer() }
                // why: a screen of loading after the footer, so scrolling past it reads as the next chapter coming (#253)
                if (beyond) item(key = "beyond") { Box(Modifier.fillMaxWidth().fillParentMaxHeight(), contentAlignment = Alignment.Center) { LoadingIndicator() } }
            }
        }
        ListScrollbar(list, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun ColumnPiece(pages: Pages, item: ColumnItem, size: PageSize?, columnPx: Int, loader: ImageLoader, context: coil3.PlatformContext, drawing: PageDrawing, onSize: (Int, PageSize) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var loading by remember { mutableStateOf(true) }
    val image = pages.images[item.page]
    val ratio = size?.let { it.width.toFloat() / (it.height.toFloat() / item.count) } ?: PORTRAIT_RATIO
    val model = remember(image, item, columnPx, attempt, drawing.crop) {
        val scanned = { s: PageScan -> drawing.scanned(item.page, s) }
        when {
            item.count > 1 -> sliceRequest(context, image, pages.headers, item.slice, item.count, columnPx, attempt, drawing.crop != null, scanned)
            drawing.crop != null -> regionRequest(context, image, pages.headers, PageRegion(drawing.crop, 0, false), attempt, scanned)
            else -> pageRequest(context, image, pages.headers, attempt)
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(ratio), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = model,
            contentDescription = if (item.slice == 0) stringResource(Res.string.reader_page_n, item.page + 1) else null,
            imageLoader = loader,
            contentScale = ContentScale.FillWidth,
            colorFilter = drawing.colorFilter,
            onLoading = { loading = true },
            onSuccess = { s ->
                loading = false
                error = null
                // why: only a whole page tells its shape; a slice's height is a fraction of it
                if (item.count == 1 && drawing.crop == null) s.result.image.let { onSize(item.page, PageSize(it.width, it.height)) }
            },
            onError = { e ->
                loading = false
                error = e.result.throwable
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (loading && error == null) LoadingIndicator()
        error?.let {
            PageError(it, image.url) {
                error = null
                attempt++
            }
        }
    }
}

/** How many pixels [dp] is, for the slice decode width. */
@Composable
@ReadOnlyComposable
internal fun columnPx(windowWidth: Dp): Int = with(LocalDensity.current) { minOf(windowWidth, ReadableColumn).roundToPx() }
