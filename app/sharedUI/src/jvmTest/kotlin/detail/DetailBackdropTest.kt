package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlinx.coroutines.CompletableDeferred
import java.awt.image.BufferedImage
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/ui.md, "Detail pages": the top of a page takes its cover's colour, and a masked page's does not tell it. */
@OptIn(ExperimentalTestApi::class, coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.DelicateCoilApi::class)
class DetailBackdropTest : UiTest() {
    private fun greenCover() = cover(0x11998E)

    private fun cover(rgb: Int): String {
        val image = BufferedImage(40, 60, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 40) for (y in 0 until 60) image.setRGB(x, y, rgb)
        val file = Files.createTempFile("cover", ".png").toFile().apply { deleteOnExit() }
        ImageIO.write(image, "png", file)
        return "file://" + file.absolutePath
    }

    private val asked = AtomicInteger()
    private var bars = 0

    // why: the fake loader is process-wide and would make every later test in this JVM fail setSingletonImageLoaderFactory
    @AfterTest fun resetLoader() = SingletonImageLoader.reset()

    /** Serves the cover once [answer] lets a request through, and fails the request where it says false. */
    private fun serveCover(answer: suspend () -> Boolean) {
        val file = greenCover()
        serve { if (answer()) file else null }
    }

    /** Serves each request the file [answer] gives for its address, and fails it where there is none. */
    private fun serve(answer: suspend (url: String) -> String?) {
        SingletonImageLoader.setUnsafe { context ->
            ImageLoader.Builder(context).components {
                add(
                    Interceptor { chain ->
                        asked.incrementAndGet()
                        val file = answer(chain.request.data.toString())
                        if (file != null) chain.withRequest(chain.request.newBuilder().data(file).build()).proceed() else ErrorResult(null, chain.request, IOException("offline"))
                    },
                )
            }.build()
        }
    }

    private fun ComposeUiTest.show(rating: ContentRating, gate: ContentGate = ContentGate(), cover: String = greenCover(), art: DetailArt? = null) {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), rating = rating, cover = cover, art = art) }
                TybaTheme(colors = TybaDark) {
                    CompositionLocalProvider(LocalContentGate provides gate) { Surface { DetailPage(model, "t", {}, { SideEffect { bars++ } }, contents = rows()) } }
                }
            }
        }
    }

    // why: the corner has nothing over the backdrop, on a page whose bar draws nothing
    private fun ComposeUiTest.corner(): Color = onRoot().captureToImage().toPixelMap()[2, 2]

    // why: images load on threads of their own, which the test's clock does not move
    private fun ComposeUiTest.letLoad() {
        Thread.sleep(50)
        waitForIdle()
    }

    @Test fun thePagesTopTakesTheCoversColour() = runComposeUiTest(420, 1000) {
        show(ContentRating.SAFE)
        waitUntil(timeoutMillis = 10_000) { corner().let { it.green > it.red + 0.2f } }
    }

    @Test fun theFadeOfTheColourDoesNotComposeThePageAgain() = runComposeUiTest(420, 1000) {
        show(ContentRating.SAFE)
        waitForIdle()
        val before = bars
        waitUntil(timeoutMillis = 10_000) { corner().let { it.green > it.red + 0.2f } }
        waitForIdle()
        // why: once for the cover that loaded and once for its colour, where a page composed on each frame of the fade would count many
        assertTrue(bars - before <= 3, "composed ${bars - before} times")
    }

    @Test fun aCoverThatLoadsAtItsSecondTryStillColoursThePage() = runComposeUiTest(420, 1000) {
        val online = AtomicBoolean()
        serveCover { online.get() }
        show(ContentRating.SAFE, cover = COVER)
        waitUntil(timeoutMillis = 10_000) { asked.get() > 0 }
        repeat(5) { letLoad() }
        online.set(true)
        waitUntil(timeoutMillis = 60_000) { corner().let { it.green > it.red + 0.2f } }
    }

    @Test fun theColourWaitsForTheCoverInsteadOfFetchingItToo() = runComposeUiTest(420, 1000) {
        val arrived = CompletableDeferred<Unit>()
        serveCover {
            arrived.await()
            true
        }
        show(ContentRating.SAFE, cover = COVER)
        waitUntil(timeoutMillis = 10_000) { asked.get() > 0 }
        repeat(5) { letLoad() }
        assertEquals(1, asked.get())
        arrived.complete(Unit)
        waitUntil(timeoutMillis = 10_000) { corner().let { it.green > it.red + 0.2f } }
    }

    @Test fun aCollageColoursThePageWithItsFirstCoverWhicheverLoadsLast() = runComposeUiTest(420, 1000) {
        val covers = listOf(0x11998E, 0x99111A, 0x1A1199).mapIndexed { i, rgb -> "https://example.org/$i.png" to cover(rgb) }.toMap()
        val turns = covers.keys.associateWith { CompletableDeferred<Unit>() }
        serve { url ->
            turns.getValue(url).await()
            covers.getValue(url)
        }
        show(ContentRating.SAFE, art = DetailArt.Collage(covers.keys.toList()))
        for (turn in turns.values) {
            turn.complete(Unit)
            repeat(5) { letLoad() }
        }
        waitUntil(timeoutMillis = 10_000) { corner().let { it.green > it.red + 0.2f } }
    }

    @Test fun aMaskedPageKeepsTheSurface() = runComposeUiTest(420, 1000) {
        show(ContentRating.EROTICA, ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR))
        repeat(10) {
            letLoad()
            assertEquals(TybaDark.surface, corner())
        }
    }

    private companion object {
        const val COVER = "https://example.org/cover.png"
    }
}
