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
import coil3.map.Mapper
import coil3.size.Scale
import coil3.size.Size
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.fixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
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

    // why: zoomimage reaches for Dispatchers.Main, which :app:sharedUI tests do not have (see build.gradle.kts)
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val whole = PageDrawing(null, null) { _, _ -> }

    /** The size and scale Coil resolved for each page url, as the mapper sees them in the options; the loader is the real one, over the fixture. */
    private class Resolved {
        @Volatile var into = ConcurrentHashMap<String, Pair<Size, Scale>>()

        fun mapper() = Mapper<String, ByteArray> { data, options ->
            if (data.endsWith(".gif")) {
                into[data] = Pair(options.size, options.scale)
                fixture("still.gif")
            } else {
                null
            }
        }
    }

    private fun drawnAndPreloaded(layout: ReaderLayout, screen: Int, fit: PageFit = PageFit.SCREEN, shown: List<PageSize?> = List(6) { null }): Pair<Map<String, Pair<Size, Scale>>, Map<String, Pair<Size, Scale>>> {
        val resolved = Resolved()
        val drawn = resolved.into
        var pager: PagerState? = null
        var loaderUsed: ImageLoader? = null
        var result: Pair<Map<String, Pair<Size, Scale>>, Map<String, Pair<Size, Scale>>>? = null
        runComposeUiTest {
            setContent {
                val scope = rememberCoroutineScope()
                val loader = remember {
                    ImageLoader.Builder(context).components {
                        add(resolved.mapper())
                        addPlatformDecoders(scope)
                    }.memoryCache(null).diskCache(null).build()
                }
                loaderUsed = loader
                TestHost(testGraph()) {
                    // why: the box is not the window, so a preload sized from anything but the pager's own page would miss
                    Box(Modifier.size(301.dp, 203.dp)) {
                        val state = rememberPagerState(initialPage = screen + LEAD) { layout.screens.size + 2 * LEAD }
                        pager = state
                        PagedReader(pages, layout, shown, shown, whole, false, fit, ZoomStart.entries.first(), state, loader, {}, { _, _ -> }, {}, {}, {})
                    }
                }
            }
            val onShow = layout.screens[screen].map { "$it.gif" }
            waitUntil(timeoutMillis = 10_000) { onShow.all { drawn.containsKey(it) } }
            val viewport = pager!!.pageViewport()
            // why: a preload is built for a later screen of the same shape, so it is built here for the one on show, to compare like with like
            val preloads = pagedPreloads(context, pages, layout, screen..screen, shown, whole, false, fit, viewport)
            val preloaded = ConcurrentHashMap<String, Pair<Size, Scale>>()
            resolved.into = preloaded
            runBlocking { preloads.forEach { loaderUsed!!.execute(it) } }
            result = drawn.filterKeys { it in onShow } to preloaded.toMap()
        }
        return checkNotNull(result)
    }

    private val singles = ReaderLayout(List(6) { listOf(it) })

    @Test fun aSinglePageIsPreloadedAtTheSizeThePagerDrawsItInEveryFit() {
        PageFit.entries.forEach { fit ->
            val (drawn, preloaded) = drawnAndPreloaded(singles, 2, fit)
            assertEquals(drawn, preloaded, "fit $fit")
        }
    }

    @Test fun aSpreadIsPreloadedAtTheSizeThePagerDrawsItsPages() {
        val (drawn, preloaded) = drawnAndPreloaded(ReaderLayout(listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5))), 1)
        assertEquals(drawn, preloaded)
    }

    @Test fun aSpreadOfPagesOfDifferentShapesIsPreloadedAtTheSizeEachIsDrawn() {
        val shown = listOf(null, PageSize(100, 200), PageSize(300, 200), null, null, null)
        val (drawn, preloaded) = drawnAndPreloaded(ReaderLayout(listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5))), 1, shown = shown)
        assertEquals(2, drawn.size)
        assertTrue(drawn.getValue("1.gif").first != drawn.getValue("2.gif").first)
        assertEquals(drawn, preloaded)
    }
}
