package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.intercept.Interceptor
import coil3.map.Mapper
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.size.Scale
import coil3.size.Size
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.fixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The preload resolves to the size the real pager lays a page out at, whatever its surroundings (#500). */
@OptIn(ExperimentalTestApi::class)
class PagePreloadLayoutTest {
    private val context = PlatformContext.INSTANCE
    private val pages = Pages(List(6) { PageImage("$it.gif") })

    // why: zoomimage reaches for Dispatchers.Main, which :sharedUI tests do not have (see build.gradle.kts)
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val whole = PageDrawing(null, null) { _, _ -> }

    /** Records the size each page's drawn request resolves to; the loader is the real one, over the fixture. */
    private class Sizes : Interceptor {
        val byUrl = ConcurrentHashMap<String, Size>()

        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            val size = chain.size
            (chain.request.data as? String)?.let { byUrl[it] = size }
            return chain.proceed()
        }
    }

    private fun drawnAndPreloaded(layout: ReaderLayout, screen: Int, width: Int, height: Int): Pair<Map<String, Size>, Map<String, Size>> {
        val sizes = Sizes()
        var pager: PagerState? = null
        var result: Pair<Map<String, Size>, Map<String, Size>>? = null
        runComposeUiTest {
            setContent {
                val scope = rememberCoroutineScope()
                val loader = remember {
                    ImageLoader.Builder(context).components {
                        add(Mapper<String, ByteArray> { data, _ -> if (data.endsWith(".gif")) fixture("still.gif") else null })
                        add(sizes)
                        addPlatformDecoders(scope)
                    }.memoryCache(null).diskCache(null).build()
                }
                TestHost(testLibrary()) {
                    // why: the box is not the window, so a preload sized from anything but the pager's own page would miss
                    Box(Modifier.size(width.dp, height.dp)) {
                        val state = rememberPagerState(initialPage = screen + LEAD) { layout.screens.size + 2 * LEAD }
                        pager = state
                        PagedReader(pages, layout, List(6) { null }, List(6) { null }, whole, false, PageFit.SCREEN, ZoomStart.entries.first(), state, loader, {}, { _, _ -> }, {}, {}, {})
                    }
                }
            }
            waitUntil(timeoutMillis = 10_000) { layout.screens[screen].all { sizes.byUrl.containsKey("$it.gif") } }
            val viewport = pager!!.pageViewport()
            val preloaded = layout.screens[screen].associate { page ->
                // why: a preload is built for a later screen of the same shape, so it is built here for the one on show, to compare like with like
                val request = pagedPreloads(context, pages, layout, screen..screen, List(6) { null }, whole, false, Scale.FIT, viewport).first { it.data == "$page.gif" }
                "$page.gif" to runBlocking { request.sizeResolver.size() }
            }
            result = sizes.byUrl.filterKeys { k -> layout.screens[screen].any { "$it.gif" == k } } to preloaded
        }
        return checkNotNull(result)
    }

    @Test fun aSinglePageIsPreloadedAtTheSizeThePagerDrawsIt() {
        val (drawn, preloaded) = drawnAndPreloaded(ReaderLayout(List(6) { listOf(it) }), 2, 301, 203)
        assertEquals(drawn, preloaded)
        assertTrue(drawn.values.single().let { it != Size.ORIGINAL })
    }

    @Test fun aSpreadIsPreloadedAtTheSizeThePagerDrawsItsPages() {
        val (drawn, preloaded) = drawnAndPreloaded(ReaderLayout(listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5))), 1, 301, 203)
        assertEquals(drawn, preloaded)
    }
}
