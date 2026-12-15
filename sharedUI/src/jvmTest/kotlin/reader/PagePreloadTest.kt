package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.unit.IntSize
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Scale
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.fixture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A preloaded page is the memory cache entry the reader then draws, at the size it draws it. */
class PagePreloadTest {
    private val context = PlatformContext.INSTANCE
    private val pages = Pages(List(6) { PageImage("$it.gif") })
    private val whole = PageDrawing(null, null) { _, _ -> }
    private val trimmed = PageDrawing(CropAxes.ALL, null) { _, _ -> }
    private val viewport = IntSize(4, 4)
    private val singles = ReaderLayout(List(6) { listOf(it) })

    // why: bytes have no cache key of their own, so the entry is named; the transformations and the size are compared on the requests
    private fun ImageRequest.onFixture() = newBuilder().data(fixture("still.gif")).memoryCacheKey("page").build()

    private suspend fun load(loader: ImageLoader, request: ImageRequest) = assertIs<SuccessResult>(loader.execute(request.onFixture()))

    private fun loader(scope: CoroutineScope) = ImageLoader.Builder(context).components { addPlatformDecoders(scope) }.memoryCache(MemoryCache.Builder().maxSizeBytes(1_000_000).build()).diskCache(null).build()

    private fun assertSameEntry(drawn: ImageRequest, preload: ImageRequest) {
        assertEquals(drawn.data, preload.data)
        assertEquals(drawn.memoryCacheKeyExtras, preload.memoryCacheKeyExtras)
        assertEquals(drawn.transformations.map { it.cacheKey }, preload.transformations.map { it.cacheKey })
    }

    @Test fun aWholePageIsPreloadedAtTheSizeItIsDrawnAndTheDrawnRequestHitsIt() = runTest {
        val drawn = pageRequest(context, pages.images[2], pages.headers).newBuilder().size(viewport.width, viewport.height).scale(Scale.FIT).build()
        val preload = pagedPreloads(context, pages, singles, 2..2, emptyList(), whole, false, PageFit.SCREEN, viewport).single()
        assertSameEntry(drawn, preload)
        val loader = loader(backgroundScope)
        val preloaded = load(loader, preload)
        assertTrue(preloaded.image.width <= viewport.width && preloaded.image.height <= viewport.height)
        assertEquals(DataSource.MEMORY_CACHE, load(loader, drawn).dataSource)
    }

    @Test fun aPageWithoutASizeIsDecodedAtItsOwn() = runTest {
        assertTrue(load(loader(backgroundScope), pageRequest(context, pages.images[2], pages.headers)).image.width > viewport.width)
    }

    @Test fun aTrimmedPageIsPreloadedAsTheReaderDrawsIt() {
        val drawn = pagedRequest(context, pages.images[2], pages.headers, PageRegion(CropAxes.ALL, 0, false))
        val preload = pagedPreloads(context, pages, singles, 2..2, emptyList(), trimmed, false, PageFit.SCREEN, viewport).single()
        assertSameEntry(drawn, preload)
    }

    @Test fun aHalfPageIsPreloadedAsTheReaderDrawsIt() {
        val layout = ReaderLayout(listOf(listOf(0), listOf(1), listOf(1), listOf(2)), listOf(0, 1, 2, 0))
        val drawn = pagedRequest(context, pages.images[1], pages.headers, PageRegion(null, 2, true))
        assertSameEntry(drawn, pagedPreloads(context, pages, layout, 2..2, emptyList(), whole, true, PageFit.SCREEN, viewport).single())
    }

    @Test fun aSliceIsPreloadedAsTheColumnDrawsIt() {
        val column = ColumnLayout(listOf(ColumnItem(0, 0, 1), ColumnItem(1, 0, 2), ColumnItem(1, 1, 2)))
        val (slice, second) = columnPreloads(context, pages, column, 0, emptyList(), whole, 4)
        assertSameEntry(columnRequest(context, pages.images[1], pages.headers, ColumnItem(1, 0, 2), 4, null), slice)
        assertSameEntry(columnRequest(context, pages.images[1], pages.headers, ColumnItem(1, 1, 2), 4, null), second)
    }

    @Test fun aWholeColumnPageIsPreloadedAtTheColumnWidth() {
        val column = ColumnLayout(List(3) { ColumnItem(it, 0, 1) })
        val preload = columnPreloads(context, pages, column, 0, listOf(null, PageSize(1000, 2000), null), whole, 600).first()
        assertSameEntry(columnRequest(context, pages.images[1], pages.headers, ColumnItem(1, 0, 1), 600, null), preload)
        assertEquals(coil3.size.Size(600, 1200), runBlocking { preload.sizeResolver.size() })
    }

    @Test fun thePagerPreloadsPastTheScreenItComposesNext() {
        val layout = ReaderLayout(List(10) { listOf(it) })
        assertEquals(2..3, preloadScreens(layout, 0))
        assertEquals(1..2, preloadScreens(layout, -1))
        assertTrue(preloadScreens(layout, 8).isEmpty())
    }

    @Test fun theColumnPreloadsTheItemsAfterTheLastOneOnScreen() {
        val column = ColumnLayout(List(6) { ColumnItem(it, 0, 1) })
        assertEquals(3, columnPreloads(context, pages, column, 1, emptyList(), whole, 4).size)
        assertTrue(columnPreloads(context, pages, column, 5, emptyList(), whole, 4).isEmpty())
    }
}
