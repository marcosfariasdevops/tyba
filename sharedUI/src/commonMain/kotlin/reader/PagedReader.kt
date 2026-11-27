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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_pages_n
import org.jetbrains.compose.resources.stringResource

internal val PageFit.scale: ContentScale get() = when (this) {
    PageFit.SCREEN -> ContentScale.Fit
    PageFit.WIDTH -> ContentScale.FillWidth
    PageFit.HEIGHT -> ContentScale.FillHeight
    PageFit.ORIGINAL -> ContentScale.None
}

/**
 * The paged modes (ADR 0069): one screen per pager page, a single page or a spread, each zoomable with zoomimage; right to left lays the
 * pager out reversed. Pager page 0 holds [start] and the one after the last screen [end], so screen s is pager page s + 1 ([LEAD]).
 * [onTap] gets the tap's x as a fraction of the width.
 */
@Composable
internal fun PagedReader(
    pages: Pages,
    layout: ReaderLayout,
    sizes: List<PageSize?>,
    rtl: Boolean,
    fit: PageFit,
    zoomStart: ZoomStart,
    pager: PagerState,
    loader: ImageLoader,
    onTap: (Float) -> Unit,
    onSize: (Int, PageSize) -> Unit,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
) {
    HorizontalPager(
        state = pager,
        reverseLayout = rtl,
        beyondViewportPageCount = 1,
        key = {
            layout.screens.getOrNull(it - LEAD)?.joinToString("+") ?: if (it < LEAD) {
                "start"
            } else if (it > endPagerPage(layout)) {
                "beyond"
            } else {
                "end"
            }
        },
        modifier = Modifier.fillMaxSize().testTag("reader-pager"),
    ) { index ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val tap = { x: Float -> onTap(x / width) }
            val screen = layout.screens.getOrNull(index - LEAD)
            when {
                index < LEAD -> start()
                screen == null && index > endPagerPage(layout) -> LoadingIndicator()
                screen == null -> end()
                screen.size == 1 -> SinglePage(pages, screen[0], sizes[screen[0]], fit, pageAlignment(fit, zoomStart, rtl, sizes[screen[0]], constraints.maxWidth, constraints.maxHeight), loader, tap, onSize)
                else -> Spread(pages, screen, sizes, fit, loader, tap, onSize)
            }
        }
    }
}

@Composable
private fun SinglePage(pages: Pages, page: Int, size: PageSize?, fit: PageFit, alignment: Alignment, loader: ImageLoader, onTap: (Float) -> Unit, onSize: (Int, PageSize) -> Unit) {
    val context = LocalPlatformContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var loading by remember(attempt) { mutableStateOf(true) }
    val image = pages.images[page]
    val zoom = rememberCoilZoomState()
    Box(Modifier.fillMaxSize().testTag("reader-screen-$page")) {
        CoilZoomAsyncImage(
            model = remember(image, attempt) { pageRequest(context, image, pages.headers, attempt) },
            contentDescription = stringResource(Res.string.reader_page_n, page + 1),
            imageLoader = loader,
            modifier = Modifier.fillMaxSize(),
            onLoading = { loading = true },
            onSuccess = { s ->
                loading = false
                error = null
                s.result.image.let { onSize(page, PageSize(it.width, it.height)) }
            },
            onError = { e ->
                loading = false
                error = e.result.throwable
            },
            alignment = alignment,
            contentScale = fit.scale,
            zoomState = zoom,
            scrollBar = null,
            onTap = { onTap(it.x) },
        )
        if (loading && error == null) PagePlaceholder(size?.let { it.width.toFloat() / it.height } ?: PORTRAIT_RATIO, Modifier.align(Alignment.Center))
        error?.let {
            PageError(it, image.url) {
                error = null
                attempt++
            }
        }
    }
}

/** Two pages as one zoomable content, so the spread zooms and pans together; [screen] is already in drawing order. */
@Composable
private fun Spread(pages: Pages, screen: List<Int>, sizes: List<PageSize?>, fit: PageFit, loader: ImageLoader, onTap: (Float) -> Unit, onSize: (Int, PageSize) -> Unit) {
    val context = LocalPlatformContext.current
    val ratios = screen.map { p -> sizes[p]?.let { it.width.toFloat() / it.height } ?: PORTRAIT_RATIO }
    val ratio = ratios.sum()
    val zoomable = rememberZoomableState()
    val description = stringResource(Res.string.reader_pages_n, screen.min() + 1, screen.max() + 1)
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
                    Box(Modifier.weight(ratios[i]).fillMaxHeight()) {
                        AsyncImage(
                            model = remember(page, attempt) { pageRequest(context, pages.images[page], pages.headers, attempt) },
                            contentDescription = if (i == 0) description else null,
                            imageLoader = loader,
                            contentScale = ContentScale.Fit,
                            onLoading = { loading = true },
                            onSuccess = { s ->
                                loading = false
                                error = null
                                s.result.image.let { onSize(page, PageSize(it.width, it.height)) }
                            },
                            onError = { e ->
                                loading = false
                                error = e.result.throwable
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (loading && error == null) PagePlaceholder(ratios[i], Modifier.fillMaxSize())
                        error?.let {
                            PageError(it, pages.images[page].url) {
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

/** Drawn over a page slot while its image loads (#253): a portrait box of [ratio] on surfaceContainer with a LoadingIndicator, so a pending single page or spread shows its shape. */
@Composable
internal fun PagePlaceholder(ratio: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.aspectRatio(ratio, matchHeightConstraintsFirst = true).background(MaterialTheme.colorScheme.surfaceContainer).testTag("reader-page-loading"),
        contentAlignment = Alignment.Center,
    ) { LoadingIndicator() }
}

/** The pager pages before the first screen: the transition page to the previous chapter. */
internal const val LEAD = 1

/** The width over the height a page is drawn at until its size is known. */
internal const val PORTRAIT_RATIO = 2f / 3f
