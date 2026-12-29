package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.compose.zoom.rememberZoomableState
import com.github.panpf.zoomimage.compose.zoom.zoom
import com.github.panpf.zoomimage.rememberCoilZoomState
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_pages_n
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStart
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_page_n
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

val PageFit.scale: ContentScale get() = when (this) {
    PageFit.SCREEN -> ContentScale.Fit
    PageFit.WIDTH -> ContentScale.FillWidth
    PageFit.HEIGHT -> ContentScale.FillHeight
    PageFit.ORIGINAL -> ContentScale.None
}

/**
 * The paged modes (docs/reader.md): one screen per pager page, a single page or a spread, each zoomable with zoomimage; right to left lays the
 * pager out reversed. Pager page 0 holds [start] and the one after the last screen [end], so screen s is pager page s + 1 ([LEAD]).
 * [onTap] gets the tap's x as a fraction of the width.
 */
@Composable
fun PagedReader(
    pages: Pages,
    layout: ReaderLayout,
    sizes: List<PageSize?>,
    shown: List<PageSize?>,
    drawing: PageDrawing,
    rtl: Boolean,
    fit: PageFit,
    zoomStart: ZoomStart,
    pager: PagerState,
    loader: ImageLoader,
    onTap: (Float) -> Unit,
    onSize: (Int, PageSize) -> Unit,
    onMenu: (PageMenuTarget) -> Unit,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
    source: String? = null,
) {
    HorizontalPager(
        state = pager,
        reverseLayout = rtl,
        beyondViewportPageCount = 1,
        key = {
            layout.keyOf(it - LEAD) ?: if (it < LEAD) {
                "start"
            } else if (it > endPagerPage(layout)) {
                "beyond"
            } else {
                "end"
            }
        },
        modifier = Modifier.fillMaxSize().testTag("reader-pager"),
    ) { index ->
        val screen = layout.screens.getOrNull(index - LEAD)
        BoxWithConstraints(
            Modifier.fillMaxSize().then(if (screen != null) Modifier.pageMenuGesture(screen) { at, size -> onMenu(PageMenuTarget(pageAtFraction(screen, at.x / size.width.coerceAtLeast(1)), at)) } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val tap = { x: Float -> onTap(x / width) }
            val half = layout.halfOf(index - LEAD)
            when {
                index < LEAD -> start()

                screen == null && index > endPagerPage(layout) -> LoadingIndicator()

                screen == null -> end()

                screen.size == 1 -> {
                    val page = screen[0]
                    val region = PageRegion(drawing.crop, half, rtl)
                    // why: a half is half as wide as the page it is cut from
                    val drawn = shown[page]?.let { if (half == 0) it else PageSize(it.width / 2, it.height) }
                    SinglePage(pages, page, region, drawn, fit, pageAlignment(fit, zoomStart, rtl, drawn, constraints.maxWidth, constraints.maxHeight), loader, drawing, tap, onSize, source)
                }

                else -> Spread(pages, screen, shown, fit, loader, drawing, tap, onSize, source)
            }
        }
    }
}

@Composable
private fun SinglePage(pages: Pages, page: Int, region: PageRegion, size: PageSize?, fit: PageFit, alignment: Alignment, loader: ImageLoader, drawing: PageDrawing, onTap: (Float) -> Unit, onSize: (Int, PageSize) -> Unit, source: String? = null) {
    val context = LocalPlatformContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var loading by remember(attempt) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val image = pages.images[page]
    val zoom = rememberCoilZoomState(persistentListOf(OnlyStillPagesSubsample))
    Box(Modifier.fillMaxSize().testTag("reader-screen-$page")) {
        CoilZoomAsyncImage(
            model = remember(image, pages.headers, attempt, region, source) { pagedRequest(context, image, pages.headers, region, attempt, source) { drawing.scanned(page, it) } },
            contentDescription = stringResource(CoreRes.string.reader_page_n, page + 1),
            imageLoader = loader,
            modifier = Modifier.fillMaxSize(),
            onLoading = { loading = true },
            onSuccess = { s ->
                loading = false
                error = null
                // why: a trimmed or halved page tells its own size only through the request's scan
                if (region.whole) s.result.image.let { onSize(page, PageSize(it.width, it.height)) }
            },
            onError = { e ->
                loading = false
                error = e.result.throwable
            },
            alignment = alignment,
            contentScale = fit.scale,
            colorFilter = drawing.colorFilter,
            zoomState = zoom,
            scrollBar = null,
            onTap = { onTap(it.x) },
        )
        drawing.watch.ReportImage(WatchImage(page, region.half), loading, error)
        if (loading && error == null) PagePlaceholder(size?.let { it.width.toFloat() / it.height } ?: PORTRAIT_RATIO, Modifier.align(Alignment.Center))
        error?.let {
            PageError(it, image.url) {
                scope.launch {
                    drawing.renew()
                    error = null
                    attempt++
                }
            }
        }
    }
}

/** Two pages as one zoomable content, so the spread zooms and pans together; [screen] is already in drawing order. */
@Composable
private fun Spread(pages: Pages, screen: List<Int>, sizes: List<PageSize?>, fit: PageFit, loader: ImageLoader, drawing: PageDrawing, onTap: (Float) -> Unit, onSize: (Int, PageSize) -> Unit, source: String? = null) {
    val context = LocalPlatformContext.current
    val ratios = screen.map { p -> sizes[p]?.let { it.width.toFloat() / it.height } ?: PORTRAIT_RATIO }
    val ratio = ratios.sum()
    val zoomable = rememberZoomableState()
    val description = stringResource(ReaderRes.string.reader_pages_n, screen.min() + 1, screen.max() + 1)
    BoxWithConstraints(Modifier.fillMaxSize().testTag("reader-screen-${screen.min()}"), contentAlignment = Alignment.Center) {
        val w = minOf(constraints.maxWidth.toFloat(), constraints.maxHeight * ratio)
        val content = IntSize(w.toInt(), (w / ratio).toInt())
        zoomable.setContentSize(content)
        zoomable.setContentScale(fit.scale)
        // why: zoomable places the content itself (centred, scaled to the fit), so the row is laid out at the top left at its own size
        Box(Modifier.fillMaxSize().zoom(zoomable, userSetupContentSize = true, onTap = { onTap(it.x) }), contentAlignment = Alignment.TopStart) {
            Row(Modifier.size(with(LocalDensity.current) { DpSize(content.width.toDp(), content.height.toDp()) })) {
                screen.forEachIndexed { i, page ->
                    var attempt by remember { mutableIntStateOf(0) }
                    var error by remember { mutableStateOf<Throwable?>(null) }
                    var loading by remember(attempt) { mutableStateOf(true) }
                    val scope = rememberCoroutineScope()
                    Box(Modifier.weight(ratios[i]).fillMaxHeight()) {
                        AsyncImage(
                            model = remember(pages.images[page], pages.headers, attempt, drawing.crop, source) {
                                pagedRequest(context, pages.images[page], pages.headers, PageRegion(drawing.crop, 0, false), attempt, source) { drawing.scanned(page, it) }
                            },
                            contentDescription = if (i == 0) description else null,
                            imageLoader = loader,
                            contentScale = ContentScale.Fit,
                            colorFilter = drawing.colorFilter,
                            onLoading = { loading = true },
                            onSuccess = { s ->
                                loading = false
                                error = null
                                if (drawing.crop == null) s.result.image.let { onSize(page, PageSize(it.width, it.height)) }
                            },
                            onError = { e ->
                                loading = false
                                error = e.result.throwable
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        drawing.watch.ReportImage(WatchImage(page, 0), loading, error)
                        if (loading && error == null) PagePlaceholder(ratios[i], Modifier.fillMaxSize())
                        error?.let {
                            PageError(it, pages.images[page].url) {
                                scope.launch {
                                    drawing.renew()
                                    error = null
                                    attempt++
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** How pages are drawn, apart from where they sit (docs/reader.md): the borders to trim, the colour filter, and where a request reports what it scanned. */
class PageDrawing(
    val crop: CropAxes?,
    val colorFilter: ColorFilter?,
    val watch: WatchReader? = null,
    /** Retry on a failed page: the chapter's addresses are asked again before the page is. */
    val renew: suspend () -> Unit = {},
    val scanned: (Int, PageScan) -> Unit,
)

// why: a portrait box with a LoadingIndicator keeps the shape of a pending single page or spread (#253).
@Composable
fun PagePlaceholder(ratio: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.aspectRatio(ratio, matchHeightConstraintsFirst = true).background(MaterialTheme.colorScheme.surfaceContainer).testTag("reader-page-loading"),
        contentAlignment = Alignment.Center,
    ) { LoadingIndicator() }
}

/** The pager pages before the first screen: the transition page to the previous chapter. */
const val LEAD = 1

/** The width over the height a page is drawn at until its size is known. */
const val PORTRAIT_RATIO = 2f / 3f
