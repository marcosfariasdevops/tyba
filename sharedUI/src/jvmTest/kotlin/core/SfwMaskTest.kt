package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.Uri
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.HttpException
import coil3.network.NetworkResponse
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Size
import coil3.toBitmap
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.Buffer
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** The least [SfwMaskTest] sees of a black and white picture that shows as it is. */
private const val PLAIN = 200

/** The most it may see of one under the mask; the scrim alone, with no blur, leaves 51. */
private const val HIDDEN = 10

/** docs/ui.md, "SFW toggle": artwork that the gate blurs is blurred once, no frame has the picture itself, and the mask hides no less than a blur of 24 dp on the screen. */
@OptIn(ExperimentalTestApi::class, coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.DelicateCoilApi::class)
class SfwMaskTest : UiTest() {
    private val context = PlatformContext.INSTANCE
    private val threads = TestThreads()

    /** What the loader was asked for, as the keys of the changes it was to make to the picture. */
    private val asked = CopyOnWriteArrayList<List<String>>()

    /** How a fetch ends: with the picture, with an error, or not yet. */
    private enum class Line { UP, DOWN, SLOW }

    private val line = MutableStateFlow(Line.UP)

    /** A 640 x 360 picture, white where [white] says and black elsewhere. */
    private fun picture(white: (x: Int, y: Int) -> Boolean): ByteArray = encodePng(bitmapOf(640, 360, IntArray(640 * 360) { if (white(it % 640, it / 640)) WHITE else BLACK }))

    private val pictures = mapOf(
        "bars" to picture { x, _ -> x / 40 % 2 == 0 },
        "halves" to picture { x, _ -> x < 320 },
        "squares" to picture { x, y -> (x / 90 + y / 90) % 2 == 0 },
        "figure" to picture { x, y -> (x - 320) * (x - 320) + (y - 180) * (y - 180) < 100 * 100 },
    )

    private val loader = ImageLoader.Builder(context).components {
        add(
            Interceptor { chain ->
                asked += chain.request.transformations.map { it.cacheKey }
                chain.proceed()
            },
        )
        add(
            Fetcher.Factory<Uri> { data, options, _ ->
                Fetcher {
                    if (line.first { it != Line.SLOW } == Line.DOWN) throw HttpException(NetworkResponse(code = 404))
                    SourceFetchResult(ImageSource(Buffer().write(pictures.getValue(data.toString().substringAfterLast('/'))), options.fileSystem), null, DataSource.NETWORK)
                }
            },
        )
        addPlatformDecoders(threads.scope())
    }.memoryCache { MemoryCache.Builder().maxSizeBytes(1L shl 26).build() }.build()

    @BeforeTest fun setLoader() = SingletonImageLoader.setUnsafe(loader)

    // why: the loader is process-wide and would make every later test in this JVM fail setSingletonImageLoaderFactory
    @AfterTest fun resetLoader() {
        SingletonImageLoader.reset()
        threads.close()
    }

    /** How far apart the lightest and the darkest pixel of [tag] are: above the 18+ badge and inside the round corners, or in all of it when [whole]. */
    private fun ComposeUiTest.contrast(tag: String, whole: Boolean = false): Int {
        val image = onNodeWithTag(tag, useUnmergedTree = true).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        if (whole) return pixels.maxOf { it shr 16 and 0xFF } - pixels.minOf { it shr 16 and 0xFF }
        val reds = (image.height / 8 until image.height / 3).flatMap { y -> (image.width / 8 until image.width * 7 / 8).map { x -> pixels[y * image.width + x] shr 16 and 0xFF } }
        return reds.max() - reds.min()
    }

    private fun url(name: String) = "https://x.example.com/$name"

    @Composable
    private fun Art(blurred: Boolean, type: ContentType = ContentType.VIDEO, pinned: KeptImage? = null, loadedOne: (String) -> Unit = {}) = Thumbnail(listOf(url("bars")), type, Modifier.size(320.dp, 180.dp).testTag("art"), pinned = pinned, blurred = blurred, typeBadge = false, onLoaded = loadedOne)

    /** Whether a masked picture is there by now: the thumbnail is no longer the plain ground it is while it loads. */
    private fun ComposeUiTest.waitForMask() = waitFor { asked.lastOrNull()?.isNotEmpty() == true && loader.memoryCache?.keys.orEmpty().any { it.extras.toString().contains("sfw-mask") } }

    @Test fun aMaskTurnedOnWhileThePictureShowsLeavesNoFrameOfIt() = runComposeUiTest {
        var blurred by mutableStateOf(false)
        setContent { Art(blurred) }
        waitFor { contrast("art") > PLAIN }
        line.value = Line.SLOW
        mainClock.autoAdvance = false
        blurred = true
        repeat(5) {
            mainClock.advanceTimeByFrame()
            assertTrue(contrast("art") <= HIDDEN, "frame $it while the masked copy is made")
        }
        line.value = Line.UP
        mainClock.autoAdvance = true
        waitForMask()
        assertTrue(contrast("art") <= HIDDEN, "the masked copy")
        blurred = false
        waitFor { contrast("art") > PLAIN }
    }

    @Test fun aMaskedCopyInMemoryDoesNotStandForThePictureNorThePictureForIt() = runComposeUiTest {
        var blurred by mutableStateOf(true)
        setContent { Art(blurred) }
        waitForMask()
        repeat(2) {
            blurred = false
            waitFor { contrast("art") > PLAIN }
            blurred = true
            waitForIdle()
            assertTrue(contrast("art") <= HIDDEN)
        }
        assertTrue(asked.any { it.isEmpty() } && asked.any { it.isNotEmpty() })
    }

    @Test fun aPinnedPictureIsMaskedAndKeptApartToo() = runComposeUiTest {
        var blurred by mutableStateOf(false)
        val pinned = KeptImage("kept") { pictures.getValue("bars") }
        setContent { Art(blurred, pinned = pinned) }
        waitFor { contrast("art") > PLAIN }
        blurred = true
        waitForMask()
        assertTrue(contrast("art") <= HIDDEN)
        blurred = false
        waitFor { contrast("art") > PLAIN }
    }

    @Test fun thePodcastCoverOfAWideFrameIsMasked() = runComposeUiTest {
        setContent { Art(blurred = true, type = ContentType.PODCAST) }
        waitForMask()
        assertTrue(contrast("art") <= HIDDEN)
        assertFalse(asked.any { it.isEmpty() }, "a masked cover asks for the cover itself")
    }

    @Test fun aPictureThatFailsAndIsTriedAgainIsMasked() = runComposeUiTest {
        line.value = Line.DOWN
        setContent { Art(blurred = true) }
        val again = onNodeWithContentDescription("Retry loading the thumbnail")
        waitFor { runCatching { again.assertExists() }.isSuccess }
        assertTrue(contrast("art") <= HIDDEN)
        line.value = Line.UP
        again.performClick()
        waitForMask()
        assertTrue(contrast("art") <= HIDDEN)
        assertFalse(asked.any { it.isEmpty() })
    }

    @Test fun theLoadedAddressIsToldUnderTheMaskToo() = runComposeUiTest {
        val loaded = CopyOnWriteArrayList<String>()
        setContent { Art(blurred = true) { loaded += it } }
        waitFor { loaded.isNotEmpty() }
        assertEquals(listOf(url("bars")), loaded.toList())
    }

    @Test fun theMarksOnAMaskedPictureAreNotDrawnAndAreStillRead() = runComposeUiTest {
        var marks by mutableStateOf(false)
        setContent { Thumbnail(emptyList(), ContentType.VIDEO, Modifier.size(320.dp, 180.dp).testTag("art"), durationSeconds = 754L.takeIf { marks }, watched = marks, downloaded = marks, badge = "Mark".takeIf { marks }, blurred = true) }
        fun drawn(on: Boolean): IntArray {
            marks = on
            waitForIdle()
            val image = onNodeWithTag("art").captureToImage()
            return IntArray(image.width * image.height).also { image.readPixels(it) }
        }
        assertContentEquals(drawn(false), drawn(true))
        listOf("12:34", "Mark", SFW_BADGE).forEach { onNodeWithText(it, useUnmergedTree = true).assertExists() }
        onNodeWithContentDescription("Watched", useUnmergedTree = true).assertExists()
    }

    @Test fun anAnimationIsMaskedAsItsFirstFrame() = runTest {
        for (name in listOf("animated.gif", "animated.webp")) {
            val result = loader.execute(keptImageModel(context, KeptImage(name) { fixture(name) }).masked())
            assertIs<SuccessResult>(result, name)
        }
    }

    // why: the frames the app draws a masked picture in, from the smallest (a row of the translation history) to a card as wide as a phone
    private val frames = listOf(DpSize(56.dp, 31.5.dp), DpSize(40.dp, 60.dp), DpSize(48.dp, 48.dp), DpSize(54.dp, 81.dp), DpSize(114.dp, 64.dp), DpSize(180.dp, 180.dp), DpSize(320.dp, 180.dp), DpSize(411.dp, 231.dp))

    @Test fun theMaskHidesNoLessThanABlurOnTheScreenInAnyFrame() = runComposeUiTest(1000, 600) {
        var shown by mutableStateOf<Pair<String, DpSize>?>(null)
        val done = CopyOnWriteArrayList<String>()
        setContent {
            val (name, frame) = shown ?: return@setContent
            key(name, frame) {
                Row {
                    Box(Modifier.size(frame).testTag("screen")) { AsyncImage(url(name), null, Modifier.fillMaxSize().blur(24.dp), contentScale = ContentScale.Crop, onSuccess = { done += "screen" }) }
                    Box(Modifier.size(frame).testTag("mask")) { AsyncImage(ImageRequest.Builder(context).data(url(name)).build().masked(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { done += "mask" }) }
                }
            }
        }
        for (name in pictures.keys) {
            for (frame in frames) {
                done.clear()
                shown = name to frame
                waitFor { done.toSet().size == 2 }
                val screen = contrast("screen", whole = true)
                val mask = contrast("mask", whole = true)
                // why: one step of 255 is rounding
                assertTrue(mask <= screen + 1, "$name in $frame: the mask leaves $mask of 255, a blur on the screen $screen")
            }
        }
    }

    @Test fun theMaskIsAsWideWhenADecoderGivesMorePixelsThanItWasAskedFor() = runTest {
        val spread = listOf(64, 640, 2000).map { side ->
            val half = IntArray(side * side) { if (it % side < side / 2) WHITE else BLACK }
            val out = SfwMask.transform(bitmapOf(side, side, half), Size(64, 64))
            val pixel = bitmapPixels(out)
            (pixel(0, 0) and 0xFF) - (pixel(bitmapWidth(out) - 1, 0) and 0xFF)
        }
        assertTrue(spread.all { it <= spread.first() + 2 }, "$spread")
        assertTrue(assertIs<SuccessResult>(loader.execute(ImageRequest.Builder(context).data(url("halves")).build().masked())).image.toBitmap().height <= 64)
    }
}
