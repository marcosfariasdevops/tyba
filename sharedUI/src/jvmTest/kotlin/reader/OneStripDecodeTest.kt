package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.BitmapImage
import coil3.EventListener
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.transformations
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OneStripDecode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StripSlice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okio.Buffer
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

private const val SLICES = 8
private const val WIDTH = 4
private const val SLICE_HEIGHT = 5

/** The slices of a long strip share its decode (docs/reader.md). Slice n of the fixture is drawn in the colour n. */
class OneStripDecodeTest {
    private val context = PlatformContext.INSTANCE
    private val decodes = AtomicInteger()
    private val fetches = AtomicInteger()

    /** Holds back the download with this number until it is completed. */
    private val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    private var download: suspend (Int) -> ByteArray = { strip }

    private val strip: ByteArray by lazy {
        val bitmap = Bitmap().apply { allocN32Pixels(WIDTH, SLICES * SLICE_HEIGHT) }
        repeat(SLICES) { bitmap.erase(colour(it), IRect.makeXYWH(0, it * SLICE_HEIGHT, WIDTH, SLICE_HEIGHT)) }
        checkNotNull(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)).bytes
    }

    private fun colour(slice: Int) = 0xFF000000.toInt() or (slice + 1) * 0x101010

    private fun loader(scope: CoroutineScope, cacheBytes: Long = 1_000_000): ImageLoader {
        val memory = MemoryCache.Builder().maxSizeBytes(cacheBytes).build()
        return ImageLoader.Builder(context).components {
            add(OneStripDecode(scope) { memory })
            add(Keyer<Uri> { data, _ -> data.toString() })
            add(Fetcher.Factory<Uri> { _, options, _ -> Fetcher { fetch(options) } })
            addPlatformDecoders(scope)
        }.memoryCache(memory).diskCache(null).eventListener(object : EventListener() {
            override fun decodeStart(request: ImageRequest, decoder: Decoder, options: Options) {
                decodes.incrementAndGet()
            }
        }).build()
    }

    private suspend fun fetch(options: Options): FetchResult {
        val number = fetches.incrementAndGet()
        gates[number]?.await()
        return SourceFetchResult(ImageSource(Buffer().write(download(number)), options.fileSystem), "image/png", DataSource.NETWORK)
    }

    private fun request(slice: Int, attempt: Int = 0, cropSides: Boolean = false, url: String = "https://example.com/strip.png", onScan: (PageScan) -> Unit = {}) = sliceRequest(context, PageImage(url), emptyMap(), slice, SLICES, WIDTH, attempt, cropSides, onScan = onScan)

    private fun assertSlice(slice: Int, result: ImageResult) {
        val bitmap = assertIs<BitmapImage>(assertIs<SuccessResult>(result).image).bitmap
        assertEquals(WIDTH to SLICE_HEIGHT, bitmap.width to bitmap.height)
        assertEquals(setOf(colour(slice)), (0 until SLICE_HEIGHT).map { bitmap.getColor(0, it) }.toSet(), "slice $slice")
    }

    private fun TestScope.load(loader: ImageLoader, slice: Int) = async { loader.execute(request(slice)) }

    @Test fun slicesAskedForAtOnceShareOneDecodeAndEachGetsItsRows() = runTest {
        gates[1] = CompletableDeferred()
        val loader = loader(backgroundScope)
        val all = (0 until SLICES).map { load(loader, it) }
        runCurrent()
        gates.getValue(1).complete(Unit)
        all.awaitAll().forEachIndexed(::assertSlice)
        assertEquals(1, decodes.get())
    }

    @Test fun oneDecodeAlsoCutsTheNextThreeSlices() = runTest {
        val loader = loader(backgroundScope)
        (0..3).forEach { assertSlice(it, loader.execute(request(it))) }
        assertEquals(1, decodes.get())
        assertSlice(4, loader.execute(request(4)))
        assertEquals(2, decodes.get())
    }

    @Test fun readingBackCutsTheSlicesBefore() = runTest {
        val loader = loader(backgroundScope)
        (7 downTo 4).forEach { assertSlice(it, loader.execute(request(it))) }
        assertEquals(1, decodes.get())
        (3 downTo 0).forEach { assertSlice(it, loader.execute(request(it))) }
        assertEquals(2, decodes.get())
    }

    @Test fun aSliceInMemoryDoesNotWaitForADecodeOfItsStrip() = runTest {
        val loader = loader(backgroundScope)
        loader.execute(request(0))
        gates[2] = CompletableDeferred()
        val far = load(loader, 7)
        while (fetches.get() < 2) runCurrent()
        assertSlice(1, loader.execute(request(1)))
        gates.getValue(2).complete(Unit)
        assertSlice(7, far.await())
    }

    @Test fun aSliceThatLeavesHandsItsDecodeToTheRest() = runTest {
        gates[1] = CompletableDeferred()
        val loader = loader(backgroundScope)
        val first = load(loader, 0)
        while (fetches.get() < 1) runCurrent()
        val others = listOf(1, 2, 6).map { load(loader, it) }
        runCurrent()
        first.cancelAndJoin()
        gates.getValue(1).complete(Unit)
        val _ = others.awaitAll().zip(listOf(1, 2, 6)) { result, slice -> assertSlice(slice, result) }
        assertEquals(1, decodes.get())
        assertEquals(1, fetches.get())
    }

    @Test fun aDecodeNobodyWaitsForStopsAndTheNextSliceStartsItsOwn() = runTest {
        gates[1] = CompletableDeferred()
        val loader = loader(backgroundScope)
        val leaving = listOf(0, 1).map { load(loader, it) }
        while (fetches.get() < 1) runCurrent()
        runCurrent()
        leaving.forEach { it.cancelAndJoin() }
        assertSlice(3, loader.execute(request(3)))
        assertEquals(2, fetches.get())
        assertEquals(1, decodes.get())
    }

    @Test fun aSliceThatLeftTakesNoRoomFromOneThatWaits() = runTest {
        gates[1] = CompletableDeferred()
        val loader = loader(backgroundScope, cacheBytes = 2 * WIDTH * MAX_SLICE_PX * 4L)
        val first = load(loader, 0)
        while (fetches.get() < 1) runCurrent()
        // why: a preload and a drawn slice may want the same rows; the one that stays still gets them
        val left = listOf(5, 6).map { load(loader, it) }
        val stays = load(loader, 6)
        runCurrent()
        left.forEach { it.cancelAndJoin() }
        gates.getValue(1).complete(Unit)
        assertSlice(0, first.await())
        assertSlice(6, stays.await())
        assertEquals(1, decodes.get())
        loader.execute(request(5))
        assertEquals(2, decodes.get(), "the slice that left was not cut")
    }

    @Test fun afterAFailureTheOthersTryAtOnceAndEachReportsItsOwn() = theOthersTryAtOnce({ error("no answer") }) {
        assertEquals("no answer", assertIs<ErrorResult>(it.getOrThrow()).throwable.message)
    }

    // why: a timeout is a cancellation by its type, but the request that hit it is still there
    @Test fun afterATimeoutTheOthersTryAtOnceToo() = theOthersTryAtOnce({ withTimeout(1) { awaitCancellation() } }) {
        assertIs<TimeoutCancellationException>(it.exceptionOrNull())
    }

    private fun theOthersTryAtOnce(fail: suspend () -> Nothing, check: (Result<ImageResult>) -> Unit) = runTest(timeout = 20.seconds) {
        val allTrying = CompletableDeferred<Unit>()
        gates[1] = CompletableDeferred()
        // why: the last downloads end only once all of them run, so slices trying one after the other would hang here
        download = { number ->
            if (number == SLICES) allTrying.complete(Unit)
            if (number > 1) allTrying.await()
            fail()
        }
        val loader = loader(backgroundScope)
        val all = (0 until SLICES).map { async { runCatchingUnlessCancelled { loader.execute(request(it)) } } }
        while (fetches.get() < 1) runCurrent()
        runCurrent()
        gates.getValue(1).complete(Unit)
        all.awaitAll().forEach(check)
        assertEquals(SLICES, fetches.get())
    }

    @Test fun aSliceThatCannotBeCutForLaterDoesNotFailTheOneAskedFor() = runTest {
        val slice = object : StripSlice() {
            override val index = 0
            override val count = SLICES
            override val maxBytes = 1L
            override val cacheKey = "only-the-first"
            override fun sibling(index: Int) = if (index == this.index) this else OtherSlice(index, this)
            override fun cutter(strip: coil3.Bitmap): (Int) -> coil3.Bitmap = { if (it == index) strip else throw OutOfMemoryError("slice $it") }
        }
        val result = loader(backgroundScope).execute(request(0).newBuilder().transformations(slice).build())
        assertIs<SuccessResult>(result, "${(result as? ErrorResult)?.throwable}")
    }

    private class OtherSlice(override val index: Int, private val first: StripSlice) : StripSlice() {
        override val count = first.count
        override val maxBytes = first.maxBytes
        override val cacheKey = "slice $index"
        override fun sibling(index: Int) = if (index == first.index) first else OtherSlice(index, first)
        override fun cutter(strip: coil3.Bitmap) = first.cutter(strip)
    }

    @Test fun aDamagedStripFailsAndARetryLoadsIt() = runTest {
        download = { if (it == 1) strip.copyOf(20) else strip }
        val loader = loader(backgroundScope)
        assertIs<ErrorResult>(loader.execute(request(0)))
        assertSlice(0, loader.execute(request(0, attempt = 1)))
    }

    @Test fun aCacheWithRoomForOneSliceKeepsNoOther() = runTest {
        val loader = loader(backgroundScope, cacheBytes = WIDTH * MAX_SLICE_PX * 4L)
        (0..2).forEach { assertSlice(it, loader.execute(request(it))) }
        assertEquals(3, decodes.get())
    }

    // why: a phone with little memory may keep one slice; the two on its screen must not wait for two decodes in a row
    @Test fun slicesThatWaitShareTheDecodeEvenIfTheCacheHoldsOne() = runTest {
        gates[1] = CompletableDeferred()
        val loader = loader(backgroundScope, cacheBytes = WIDTH * MAX_SLICE_PX * 4L)
        val both = (0..1).map { load(loader, it) }
        while (fetches.get() < 1) runCurrent()
        runCurrent()
        gates.getValue(1).complete(Unit)
        both.awaitAll().forEachIndexed(::assertSlice)
        assertEquals(1, decodes.get())
    }

    @Test fun aCacheTooSmallForASliceLeavesEachToItsOwnDecode() = runTest {
        gates[1] = CompletableDeferred()
        val loader = loader(backgroundScope, cacheBytes = 1)
        val first = load(loader, 0)
        while (fetches.get() < 1) runCurrent()
        assertSlice(1, loader.execute(request(1)))
        gates.getValue(1).complete(Unit)
        assertSlice(0, first.await())
        assertEquals(2, decodes.get())
    }

    @Test fun otherCutsAndOtherStripsDecodeAgain() = runTest {
        val loader = loader(backgroundScope)
        loader.execute(request(0))
        assertEquals(DataSource.MEMORY_CACHE, assertIs<SuccessResult>(loader.execute(request(0))).dataSource)
        listOf(request(0, attempt = 1), request(0, cropSides = true), request(0, url = "https://example.com/other.png")).forEach {
            assertEquals(DataSource.NETWORK, assertIs<SuccessResult>(loader.execute(it)).dataSource)
        }
    }

    @Test fun theStripIsScannedOncePerDecode() = runTest {
        val scans = mutableListOf<PageScan>()
        val loader = loader(backgroundScope)
        (0..3).forEach { loader.execute(request(it) { scan -> scans += scan }) }
        val size = PageSize(WIDTH, SLICES * SLICE_HEIGHT)
        assertEquals(listOf(PageScan(size, size)), scans)
    }
}
