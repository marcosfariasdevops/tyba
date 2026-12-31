package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.github.panpf.zoomimage.subsampling.SubsamplingImageGenerateResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AnimatedSkiaImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.fixture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** How the reader's cut requests treat an animated page (docs/reader.md). */
class AnimatedPageRequestsTest {
    private val context = PlatformContext.INSTANCE
    private val page = PageImage("animated.gif")

    private fun loader(scope: CoroutineScope) = ImageLoader.Builder(context).components { addPlatformDecoders(scope) }.memoryCache(null).diskCache(null).build()

    private suspend fun load(request: ImageRequest, scope: CoroutineScope): SuccessResult = assertIs(loader(scope).execute(request.newBuilder().data(fixture("animated.gif")).build()))

    @Test fun aTrimmedAnimatedPagePlaysWholeAndReportsItsSize() = runTest {
        val scans = mutableListOf<PageScan>()
        val result = load(regionRequest(context, page, emptyMap(), PageRegion(CropAxes.ALL, 0, false)) { scans += it }, backgroundScope)
        assertIs<AnimatedSkiaImage>(result.image)
        assertEquals(listOf(PageScan(PageSize(8, 8), PageSize(8, 8))), scans)
    }

    @Test fun aHalfOfAnAnimatedPageIsItsFirstFrameCut() = runTest {
        val result = load(regionRequest(context, page, emptyMap(), PageRegion(null, 1, false)), backgroundScope)
        val image = assertIs<BitmapImage>(result.image)
        assertEquals(4, image.width)
        assertEquals(8, image.height)
    }

    @Test fun onlyStillPagesAreSubsampled() = runTest {
        val animated = load(pageRequest(context, page, emptyMap()), backgroundScope)
        assertIs<SubsamplingImageGenerateResult.Error>(OnlyStillPagesSubsample.generateImage(context, loader(backgroundScope), animated, ColorPainter(Color.Red)))
        val half = load(regionRequest(context, page, emptyMap(), PageRegion(null, 1, false)), backgroundScope)
        assertNull(OnlyStillPagesSubsample.generateImage(context, loader(backgroundScope), half, ColorPainter(Color.Red)))
    }

    @Test fun aDescrambledPageIsNotSubsampled() = runTest {
        val loader = loader(backgroundScope)
        val descrambled = PageImage("still.gif", descramble = PageDescramble(8, 8, xorKey = "00"))
        val result = assertIs<SuccessResult>(loader.execute(pageRequest(context, descrambled, emptyMap()).newBuilder().data(fixture("still.gif")).build()))
        assertIs<BitmapImage>(result.image)
        assertIs<SubsamplingImageGenerateResult.Error>(OnlyStillPagesSubsample.generateImage(context, loader, result, ColorPainter(Color.Red)))
    }
}
