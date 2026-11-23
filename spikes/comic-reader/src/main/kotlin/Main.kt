import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.ImageRequest
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.compose.zoom.ZoomableState
import com.github.panpf.zoomimage.compose.zoom.rememberZoomableState
import com.github.panpf.zoomimage.compose.zoom.zoom
import com.github.panpf.zoomimage.rememberCoilZoomState
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress

const val REFERER = "https://comics.example/"

data class PageImage(val url: String, val width: Int, val height: Int) {
    val wide: Boolean get() = width > height
}

/** Serves build/fixtures over HTTP and answers 403 without the source's Referer, like hotlink-protected comic CDNs. */
class FixtureServer(private val dir: File) : AutoCloseable {
    var refused = 0
        private set
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            val file = File(dir, ex.requestURI.path.removePrefix("/"))
            val code = when {
                ex.requestHeaders.getFirst("Referer") != REFERER -> 403.also { refused++ }
                !file.isFile -> 404
                else -> 200
            }
            if (code == 200) {
                ex.sendResponseHeaders(200, file.length())
                ex.responseBody.use { file.inputStream().copyTo(it) }
            } else {
                ex.sendResponseHeaders(code, -1)
                ex.close()
            }
        }
        start()
    }
    fun url(name: String) = "http://127.0.0.1:${server.address.port}/$name"
    override fun close() = server.stop(0)
}

fun imageLoader(): ImageLoader =
    ImageLoader.Builder(PlatformContext.INSTANCE).components { add(KtorNetworkFetcherFactory()) }.build()

fun request(url: String) = ImageRequest.Builder(PlatformContext.INSTANCE)
    .data(url)
    .httpHeaders(NetworkHeaders.Builder().set("Referer", REFERER).build())
    .build()

/** One screen of a paged reader: one page, or two side by side in reading order. */
data class Screen(val pages: List<Int>)

/** Pairs pages into screens; wide pages and, with [firstAlone], the cover stand alone. */
fun screens(pages: List<PageImage>, spreads: Boolean, firstAlone: Boolean): List<Screen> {
    if (!spreads) return pages.indices.map { Screen(listOf(it)) }
    val out = mutableListOf<Screen>()
    var i = 0
    while (i < pages.size) {
        val single = pages[i].wide || (firstAlone && i == 0) || i + 1 >= pages.size || pages[i + 1].wide
        if (single) { out += Screen(listOf(i)); i++ } else { out += Screen(listOf(i, i + 1)); i += 2 }
    }
    return out
}

@Composable
fun PagedReader(
    pages: List<PageImage>,
    loader: ImageLoader,
    rtl: Boolean,
    spreads: Boolean,
    state: PagerState,
    zoomStates: MutableMap<Int, Any> = remember { mutableMapOf() },
) {
    val screens = remember(pages, spreads) { screens(pages, spreads, firstAlone = true) }
    HorizontalPager(
        state = state,
        reverseLayout = rtl,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize().background(Color.Black).testTag("pager"),
    ) { index ->
        val screen = screens[index]
        if (screen.pages.size == 1) {
            val zoom = rememberCoilZoomState()
            zoomStates[index] = zoom
            CoilZoomAsyncImage(
                model = request(pages[screen.pages[0]].url),
                contentDescription = "page ${screen.pages[0] + 1}",
                imageLoader = loader,
                zoomState = zoom,
                modifier = Modifier.fillMaxSize().testTag("screen$index"),
            )
        } else {
            val zoomable = rememberZoomableState()
            zoomStates[index] = zoomable
            Spread(screen.pages.map { pages[it] }, rtl, loader, zoomable, Modifier.testTag("screen$index"))
        }
    }
}

/** Two pages as one zoomable content: the whole spread zooms and pans together. */
@Composable
fun Spread(pages: List<PageImage>, rtl: Boolean, loader: ImageLoader, zoomable: ZoomableState, modifier: Modifier = Modifier) {
    val ordered = if (rtl) pages.reversed() else pages
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val ratio = ordered.sumOf { it.width.toDouble() / it.height }.toFloat()
        val w = minOf(constraints.maxWidth.toFloat(), constraints.maxHeight * ratio)
        zoomable.setContentSize(IntSize(w.toInt(), (w / ratio).toInt()))
        Box(Modifier.fillMaxSize().zoom(zoomable, userSetupContentSize = true), contentAlignment = Alignment.Center) {
            Row(Modifier.aspectRatio(ratio)) {
                ordered.forEach { p ->
                    AsyncImage(
                        model = request(p.url),
                        contentDescription = null,
                        imageLoader = loader,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(p.width.toFloat() / p.height).fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** Continuous column; [zoomable] scales the whole column like a webtoon reader, the list keeps scrolling. */
@Composable
fun VerticalReader(
    pages: List<PageImage>,
    loader: ImageLoader,
    gap: Dp,
    maxWidth: Dp,
    state: LazyListState = rememberLazyListState(),
    zoomable: ZoomableState? = null,
    onLoaded: (Int, Int, Int) -> Unit = { _, _, _ -> },
) {
    val zoom = zoomable?.let { z ->
        Modifier.onSizeChanged { z.setContentSize(it) }.zoom(z, userSetupContentSize = true)
    } ?: Modifier
    Box(Modifier.fillMaxSize().background(Color.Black).then(zoom), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = state,
            verticalArrangement = Arrangement.spacedBy(gap),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = maxWidth).fillMaxSize().testTag("column"),
        ) {
            itemsIndexed(pages) { i, p ->
                AsyncImage(
                    model = request(p.url),
                    contentDescription = "page ${i + 1}",
                    imageLoader = loader,
                    contentScale = ContentScale.FillWidth,
                    onSuccess = { onLoaded(i, it.result.image.width, it.result.image.height) },
                    modifier = Modifier.fillMaxWidth().aspectRatio(p.width.toFloat() / p.height),
                )
            }
        }
    }
}

fun fixturePages(server: FixtureServer): Map<String, List<PageImage>> = mapOf(
    "chapter" to listOf(
        PageImage(server.url("p1.png"), 1000, 1500),
        PageImage(server.url("p2.png"), 1000, 1500),
        PageImage(server.url("p3.png"), 1000, 1500),
        PageImage(server.url("spread.png"), 2000, 1500),
        PageImage(server.url("p4.png"), 1000, 1500),
        PageImage(server.url("p5.png"), 1000, 1500),
    ),
    "webtoon" to listOf(
        PageImage(server.url("p1.png"), 1000, 1500),
        PageImage(server.url("strip.png"), 800, 30000),
        PageImage(server.url("p2.png"), 1000, 1500),
    ),
)

/** Interactive check: `../../gradlew run` (args: rtl, spreads, vertical). */
fun main(args: Array<String>) = application {
    val server = remember { FixtureServer(File("build/fixtures")) }
    val loader = remember { imageLoader() }
    val pages = remember { fixturePages(server) }
    Window(onCloseRequest = { server.close(); exitApplication() }, title = "tyba spike: comic reader",
        state = rememberWindowState(width = 1400.dp, height = 900.dp)) {
        MaterialTheme {
            if ("vertical" in args) VerticalReader(pages.getValue("webtoon"), loader, 8.dp, 720.dp)
            else PagedReader(pages.getValue("chapter"), loader, rtl = "rtl" in args, spreads = "spreads" in args,
                state = rememberPagerState { screens(pages.getValue("chapter"), "spreads" in args, true).size })
        }
    }
}
