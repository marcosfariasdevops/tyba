import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.PlatformContext
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.CoilZoomState
import com.github.panpf.zoomimage.compose.zoom.ZoomableState
import com.github.panpf.zoomimage.compose.zoom.rememberZoomableState
import com.github.panpf.zoomimage.rememberCoilZoomState
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Each case prints `SPIKE <case>: ...` lines; RESULT.md is written from them. */
@OptIn(ExperimentalTestApi::class)
class SpikeTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val onEdt = org.junit.rules.TestRule { base, _ ->
        object : org.junit.runners.model.Statement() {
            override fun evaluate() {
                var err: Throwable? = null
                javax.swing.SwingUtilities.invokeAndWait { try { base.evaluate() } catch (t: Throwable) { err = t } }
                err?.let { throw it }
            }
        }
    }

    companion object {
        val server = FixtureServer(File("build/fixtures"))
        val pages = fixturePages(server)
        @JvmStatic @AfterClass fun stop() = server.close()
    }

    /** Waits on the EDT while still dispatching its events (Coil delivers results there). */
    private fun pause(ms: Long) {
        val loop = java.awt.Toolkit.getDefaultToolkit().systemEventQueue.createSecondaryLoop()
        javax.swing.Timer(ms.toInt()) { loop.exit() }.apply { isRepeats = false; start() }
        loop.enter()
    }

    private fun log(case: String, msg: String) = println("SPIKE $case: $msg")

    private fun rssMb(): Long =
        File("/proc/self/status").readLines().first { it.startsWith("VmRSS") }.filter(Char::isDigit).toLong() / 1024

    private fun waitFor(what: String, ms: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!cond() && System.currentTimeMillis() < end) { pause(100); rule.waitForIdle() }
        log("wait", "$what: ${cond()}")
    }

    @Test fun pairing() {
        val p = pages.getValue("chapter")
        val s = screens(p, spreads = true, firstAlone = true).map { it.pages }
        log("pairing", "$s")
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4, 5)), s)
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3), listOf(4, 5)), screens(p, true, false).map { it.pages })
    }

    private fun scaleOf(z: Any?): Float = when (z) {
        is CoilZoomState -> z.zoomable.transform.scaleX
        is ZoomableState -> z.transform.scaleX
        else -> -1f
    }

    private fun pagedCase(case: String, rtl: Boolean, spreads: Boolean, w: Int, h: Int) {
        val chapter = pages.getValue("chapter")
        val count = screens(chapter, spreads, true).size
        val pager = PagerState { count }
        val zooms = mutableMapOf<Int, Any>()
        rule.setContent {
            Box(Modifier.size(w.dp, h.dp)) { PagedReader(chapter, imageLoader(), rtl, spreads, pager, zooms) }
        }
        val next = if (rtl) 1f else -1f
        fun swipeNext(fraction: Float) = rule.onNodeWithTag("pager").performTouchInput {
            val y = centerY
            swipe(Offset(centerX - next * width * fraction / 2, y), Offset(centerX + next * width * fraction / 2, y), 300)
        }
        rule.waitForIdle()
        pause(1500); rule.waitForIdle()
        swipeNext(0.8f); rule.waitForIdle()
        log(case, "after a full swipe toward next: page ${pager.currentPage} (expect 1)")
        val target = pager.currentPage
        rule.onNodeWithTag("screen$target").performTouchInput { doubleClick(center) }
        pause(800); rule.waitForIdle()
        val scale = scaleOf(zooms[target])
        log(case, "double tap on screen $target: scale ${"%.2f".format(scale)}")
        swipeNext(0.3f); rule.waitForIdle()
        log(case, "short swipe while zoomed: page ${pager.currentPage} (expect $target, image panned)")
        val stayed = pager.currentPage == target
        var swipes = 0
        while (pager.currentPage == target && swipes < 8) { swipeNext(0.6f); rule.waitForIdle(); swipes++ }
        log(case, "page moved to ${pager.currentPage} after $swipes more swipes (pan reached the edge, pager took over)")
        log(case, "VERDICT next=${target == 1} zoom=${scale > 1.01f} panFirst=$stayed handoff=${pager.currentPage != target}")
    }

    @Test fun pagedLtrPhone() = pagedCase("paged-ltr-phone", rtl = false, spreads = false, w = 400, h = 800)
    @Test fun pagedRtlPhone() = pagedCase("paged-rtl-phone", rtl = true, spreads = false, w = 400, h = 800)
    @Test fun spreadsWide() = pagedCase("spread-ltr-wide", rtl = false, spreads = true, w = 1400, h = 900)
    @Test fun spreadsWideRtl() = pagedCase("spread-rtl-wide", rtl = true, spreads = true, w = 1400, h = 900)

    @Test fun wheelZoom() {
        val zoom = arrayOfNulls<CoilZoomState>(1)
        rule.setContent {
            Box(Modifier.size(800.dp, 800.dp)) {
                val z = rememberCoilZoomState().also { zoom[0] = it }
                CoilZoomAsyncImage(request(pages.getValue("chapter")[0].url), null, imageLoader(), zoomState = z,
                    modifier = Modifier.size(800.dp, 800.dp))
            }
        }
        pause(1500); rule.waitForIdle()
        waitFor("page loaded") { zoom[0]!!.zoomable.contentSize.width > 0 }
        for (d in listOf(-3f, 3f, -10f)) {
            rule.onRoot().performMouseInput { moveTo(center); scroll(d) }
            pause(600); rule.waitForIdle()
            log("wheel", "mouse wheel delta $d on a page: scale ${"%.2f".format(zoom[0]!!.zoomable.transform.scaleX)}")
        }
    }

    @Test fun tallStripSubsampled() {
        val zoom = arrayOfNulls<CoilZoomState>(1)
        val base = rssMb()
        rule.setContent {
            Box(Modifier.size(800.dp, 1200.dp)) {
                val z = rememberCoilZoomState().also { zoom[0] = it; it.zoomable.setReadMode(com.github.panpf.zoomimage.zoom.ReadMode.Default) }
                CoilZoomAsyncImage(request(pages.getValue("webtoon")[1].url), null, imageLoader(), zoomState = z,
                    modifier = Modifier.size(800.dp, 1200.dp))
            }
        }
        val z = zoom[0]!!
        waitFor("strip subsampling ready") { z.subsampling.ready }
        pause(1500); rule.waitForIdle()
        val atTop = "tiles=${z.subsampling.foregroundTiles.size} sampleSize=${z.subsampling.sampleSize} scale=${"%.3f".format(z.zoomable.transform.scaleX)}"
        repeat(10) { rule.onRoot().performTouchInput { swipe(Offset(centerX, bottom - 50), Offset(centerX, top + 50), 200) } }
        pause(1500); rule.waitForIdle()
        log("strip-zoomimage", "read mode, at the top: $atTop; after 10 swipes: visible ${z.zoomable.contentVisibleRect}")
        log("strip-zoomimage", "ready=${z.subsampling.ready} image=${z.subsampling.imageInfo?.size} " +
            "tiles=${z.subsampling.foregroundTiles.size} sampleSize=${z.subsampling.sampleSize} " +
            "scale=${"%.3f".format(z.zoomable.transform.scaleX)} rss ${rssMb()} MB (+${rssMb() - base})")
    }

    @Volatile private var loaded: String? = null

    @Test fun stripPlainImage() {
        val base = rssMb()
        rule.setContent {
            Box(Modifier.size(800.dp, 1200.dp)) {
                VerticalReader(listOf(pages.getValue("webtoon")[1]), imageLoader(), 0.dp, 800.dp,
                    onLoaded = { _, w, h -> loaded = "${w}x$h" })
            }
        }
        waitFor("strip decoded") { loaded != null }
        pause(1000); rule.waitForIdle()
        log("strip-asyncimage", "decoded bitmap $loaded")
        log("strip-asyncimage", "800x30000 strip in a LazyColumn as one AsyncImage: rss ${rssMb()} MB (+${rssMb() - base})")
    }

    @Test fun verticalColumn() {
        val list = LazyListState()
        val zoomable = arrayOfNulls<ZoomableState>(1)
        val base = rssMb()
        rule.setContent {
            Box(Modifier.size(800.dp, 1200.dp)) {
                val z = rememberZoomableState().also { zoomable[0] = it }
                VerticalReader(pages.getValue("webtoon"), imageLoader(), 8.dp, 720.dp, list, z)
            }
        }
        pause(1500); rule.waitForIdle()
        fun up() = rule.onNodeWithTag("column").performTouchInput { swipe(Offset(centerX, bottom - 50), Offset(centerX, top + 50), 300) }
        repeat(3) { up(); rule.waitForIdle() }
        pause(800); rule.waitForIdle()
        log("vertical", "after 3 swipes up at scale 1: item ${list.firstVisibleItemIndex} offset ${list.firstVisibleItemScrollOffset}; rss +${rssMb() - base} MB")
        val before = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        rule.onNodeWithTag("column").performTouchInput { doubleClick(center) }
        pause(800); rule.waitForIdle()
        val scale = zoomable[0]!!.transform.scaleX
        up(); rule.waitForIdle()
        val after = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        log("vertical", "double tap on the column: scale ${"%.2f".format(scale)}; swipe up while zoomed: list $before -> $after")
        repeat(30) { up() }
        rule.waitForIdle(); pause(1500); rule.waitForIdle()
        log("vertical", "through the strip: item ${list.firstVisibleItemIndex}; rss +${rssMb() - base} MB (strip decoded whole by AsyncImage)")
    }
}

/** Off the EDT: Coil's execute would wait for the blocked event thread. */
class FormatsTest {
    private val server = FixtureServer(File("build/fixtures"))
    @org.junit.After fun stop() = server.close()
    private fun log(case: String, msg: String) = println("SPIKE $case: $msg")

    @Test fun formats() = runBlocking {
        val loader = imageLoader()
        for (f in listOf("jpg", "png", "webp", "gif", "avif", "jxl")) {
            val name = if (f == "png") "p1.png" else "fmt.$f"
            val r = loader.execute(request(server.url(name)))
            val detail = when (r) {
                is SuccessResult -> "decoded ${r.image.width}x${r.image.height}"
                is ErrorResult -> "FAILED ${r.throwable::class.simpleName}: ${r.throwable.message?.take(80)}"
            }
            log("format", "$f $detail")
        }
        val anim = loader.execute(request(server.url("anim.gif")))
        log("format", "animated gif -> ${anim::class.simpleName} (${anim.image?.let { it::class.simpleName }})")
        val before = server.refused
        val bare = loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(server.url("p6.png")).build())
        log("headers", "without Referer -> ${bare::class.simpleName}, refused ${server.refused - before}; with Referer every case above")
        assertTrue(bare is ErrorResult)
    }

}
