package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.test.ExperimentalTestApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.decode.DataSource
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.sliceRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private const val PAGE = "https://example.org/c1/1.gif"
private const val WAIT_MILLIS = 10_000L

/** Several requests for one image at once, through the loader the app sets: they share a download, and none pays for another's end (docs/network.md). */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class SharedImageDownloadsTest : UiTest() {
    private val context = PlatformContext.INSTANCE
    private val picture = fixture("still.gif")

    // why: the loader is process-wide and would serve every later test in this JVM
    @AfterTest fun resetLoader() = SingletonImageLoader.reset()

    /** An image host that holds each GET until the test answers it. */
    private class Host {
        val gets = CopyOnWriteArrayList<CompletableDeferred<suspend MockRequestHandleScope.() -> HttpResponseData>>()

        /** Waits for GET number [n], from 1, and answers it with [reply]. */
        suspend fun answer(n: Int, reply: suspend MockRequestHandleScope.() -> HttpResponseData) {
            arrived(n)
            gets[n - 1].complete(reply)
        }

        suspend fun arrived(n: Int) = withTimeout(WAIT_MILLIS) { while (gets.size < n) delay(1) }
    }

    private fun withLoader(saver: Boolean = false, requests: CoroutineDispatcher = Dispatchers.Default, inline: CoroutineDispatcher = Dispatchers.Unconfined, test: suspend CoroutineScope.(ImageLoader, Host) -> Unit) {
        val host = Host()
        val engine = FakeNetworkEngine().apply {
            answer = { asked ->
                // why: as OkHttp does; it is how Coil asks for a picture it may not download
                if ("only-if-cached" in asked.headers[HttpHeaders.CacheControl].orEmpty()) {
                    respond("", HttpStatusCode.GatewayTimeout)
                } else {
                    CompletableDeferred<suspend MockRequestHandleScope.() -> HttpResponseData>().also { host.gets += it }.await()()
                }
            }
        }
        val fixture = AppFixture(newGraph = { db, clock -> testGraph(db = db, clock = clock, defaultDispatcher = inline, networkEngine = { engine }) })
        val graph = fixture.graph
        if (saver) {
            graph.device.metered.value = true
            runBlocking { graph.prefs.set(MeteredImagesOffPref, true) }
        }
        runComposeUiTest {
            setContent { DataSaverImageLoader(graph.networkPolicy, graph.cacheDir, graph.scope, fixture.downloads, graph.network, graph.extensions, graph.koin.get<Telegram>()) }
            waitForIdle()
            val loader = SingletonImageLoader.get(context)
            runBlocking(requests) { withTimeout(3 * WAIT_MILLIS) { test(loader, host) } }
        }
    }

    private fun MockRequestHandleScope.whole() = respond(picture, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/gif"))

    private fun request(source: String? = null, content: Boolean = false, started: CountDownLatch? = null) = ImageRequest.Builder(context)
        .data(PAGE)
        .extensionSource(source, PAGE)
        .apply { extras[ContentImage] = content }
        .listener(onStart = { started?.countDown() })
        .build()

    /** [n] requests for the page, all started when this returns. */
    private fun CoroutineScope.requests(loader: ImageLoader, n: Int): List<Deferred<ImageResult>> {
        val started = CountDownLatch(n)
        return List(n) { async { loader.execute(request(started = started)) } }.also { check(started.await(WAIT_MILLIS, TimeUnit.MILLISECONDS)) }
    }

    @Test fun requestsForOneImageMakeOneDownload() = withLoader { loader, host ->
        val all = requests(loader, 5)
        host.answer(1) { whole() }
        all.awaitAll().forEach { assertIs<SuccessResult>(it) }
        assertEquals(1, host.gets.size)
    }

    @Test fun anotherRequestTakesOverFromOneThatIsCancelled() = withLoader { loader, host ->
        val first = async { loader.execute(request()) }
        host.arrived(1)
        val others = requests(loader, 3)
        first.cancel()
        host.answer(2) { whole() }
        others.awaitAll().forEach { assertIs<SuccessResult>(it) }
        assertEquals(2, host.gets.size)
    }

    @Test fun aFailedDownloadFailsOnlyTheRequestThatMadeIt() = withLoader { loader, host ->
        val first = async { loader.execute(request()) }
        host.arrived(1)
        val others = requests(loader, 3)
        host.answer(1) { respond("", HttpStatusCode.ServiceUnavailable) }
        assertIs<ErrorResult>(first.await())
        host.answer(2) { whole() }
        others.awaitAll().forEach { assertIs<SuccessResult>(it) }
        assertEquals(2, host.gets.size)
    }

    @Test fun aConnectionLostHalfwayIsNotKeptAndTheOthersStillLoad() = withLoader { loader, host ->
        val first = async { loader.execute(request()) }
        host.arrived(1)
        val others = requests(loader, 3)
        val half = ByteChannel()
        host.answer(1) { respond(half, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/gif")) }
        half.writeFully(picture, 0, picture.size / 2)
        half.flush()
        half.cancel(IOException("gone"))
        assertIs<ErrorResult>(first.await())
        host.answer(2) { whole() }
        others.awaitAll().forEach { assertIs<SuccessResult>(it) }
        assertEquals(2, host.gets.size)
    }

    @Test fun aHostThatNeverAnswersWellFailsEveryRequestAndARetryLoads() = withLoader { loader, host ->
        val all = requests(loader, 5)
        val dead = launch { generateSequence(1) { it + 1 }.forEach { n -> host.answer(n) { throw IOException("refused") } } }
        all.awaitAll().forEach { assertIs<ErrorResult>(it) }
        dead.cancelAndJoin()
        val asked = host.gets.size
        val retry = async { loader.execute(request()) }
        host.answer(asked + 1) { whole() }
        assertIs<SuccessResult>(retry.await())
    }

    @Test fun twoSourcesWithTheSameAddressEachDownloadTheirOwn() = withLoader { loader, host ->
        val both = listOf("a.ext", "b.ext").map { async { loader.execute(request(it)) } }
        // why: both downloads are open at once, so neither waited for the other's
        host.arrived(2)
        host.answer(1) { whole() }
        host.answer(2) { whole() }
        both.awaitAll().forEach { assertIs<SuccessResult>(it) }
    }

    @Test fun theDataSaverStillKeepsAPictureOffTheNetworkBesideAPageOfTheSameAddress() = withLoader(saver = true) { loader, host ->
        assertIs<ErrorResult>(loader.execute(request()))
        assertEquals(0, host.gets.size)
        val page = async { loader.execute(request(content = true)) }
        host.arrived(1)
        val cover = requests(loader, 1).single()
        host.answer(1) { whole() }
        assertIs<SuccessResult>(page.await())
        cover.await()
        assertEquals(1, host.gets.size)
    }

    private fun page(n: Int) = ImageRequest.Builder(context).data("https://example.org/c1/$n.gif").apply { extras[ContentImage] = true }.build()

    @Test fun onePreloadRunsWhileAPageIsDrawnAndTheRestOnceItIsHere() = withLoader { loader, host ->
        val drawn = async { loader.execute(page(1)) }
        host.arrived(1)
        (2..4).forEach { loader.preload(page(it)) }
        host.arrived(2)
        // why: nothing says that a preload is held back, so a wrong one gets a moment to show itself
        delay(100)
        assertEquals(2, host.gets.size)
        host.answer(1) { whole() }
        assertIs<SuccessResult>(drawn.await())
        host.arrived(4)
    }

    @Test fun aPageThatNeverComesHoldsNoPreloadBackForGood() = withLoader { loader, host ->
        val stuck = async { loader.execute(page(1)) }
        host.arrived(1)
        (2..4).forEach { loader.preload(page(it)) }
        (2..4).forEach { host.answer(it) { whole() } }
        stuck.cancelAndJoin()
    }

    @Test fun neitherAPreloadNorAnotherImageHoldsAPageBack() = withLoader { loader, host ->
        val cover = async { loader.execute(request()) }
        host.arrived(1)
        (2..4).forEach { loader.preload(page(it)) }
        host.arrived(4)
        val drawn = async { loader.execute(page(5)) }
        host.answer(5) { whole() }
        assertIs<SuccessResult>(drawn.await())
        cover.cancelAndJoin()
    }

    @Test fun theNextSliceOfAStripIsCutByTheDecodeOfTheFirst() = withLoader { loader, host ->
        val slices = (0..1).map { sliceRequest(context, PageImage(PAGE), emptyMap(), it, count = 2, columnPx = 16, attempt = 0, cropSides = false) }
        val first = async { loader.execute(slices[0]) }
        host.answer(1) { whole() }
        assertIs<SuccessResult>(first.await())
        assertEquals(DataSource.MEMORY_CACHE, assertIs<SuccessResult>(loader.execute(slices[1])).dataSource)
    }
}
