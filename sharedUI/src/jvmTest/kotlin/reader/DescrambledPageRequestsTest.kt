package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.memory.MemoryCache
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.DescrambleRect
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DescrambledPageRequestsTest {
    private val context = PlatformContext.INSTANCE
    private val red = Color.RED.rgb
    private val green = Color.GREEN.rgb
    private val blue = Color.BLUE.rgb
    private val yellow = Color.YELLOW.rgb
    private val xorKey = "a5"
    private val swappedColumns = listOf(
        DescrambleRect(sx = 0, sy = 0, sw = 1, sh = 2, dx = 1, dy = 0),
        DescrambleRect(sx = 1, sy = 0, sw = 1, sh = 2, dx = 0, dy = 0),
    )

    @Test fun pageRequestDecodesXoredPngAndRearrangesPixels() = runTest {
        withPage(backgroundScope) { loader, page ->
            val result = assertIs<SuccessResult>(loader.execute(pageRequest(context, page, emptyMap())))
            assertPixels(result, 2, 2, green, red, yellow, blue)
        }
    }

    @Test fun halfCropUsesRearrangedPixels() = runTest {
        withPage(backgroundScope) { loader, page ->
            val request = regionRequest(context, page, emptyMap(), PageRegion(crop = null, half = 1, rtl = false))
            val result = assertIs<SuccessResult>(loader.execute(request))
            assertPixels(result, 1, 2, green, yellow)
        }
    }

    @Test fun outOfBoundsMappingFailsTheLoad() = runTest {
        withPage(backgroundScope) { loader, page ->
            val outside = DescrambleRect(sx = 0, sy = 0, sw = 1, sh = 2, dx = 2, dy = 0)
            val invalid = page.copy(
                descramble = PageDescramble(2, 2, listOf(outside, swappedColumns[1]), xorKey = xorKey),
            )
            assertIs<ErrorResult>(loader.execute(pageRequest(context, invalid, emptyMap())))
        }
    }

    @Test fun differentMappingsForTheSameFileHaveDistinctMemoryCacheKeys() = runTest {
        withPage(backgroundScope) { loader, page ->
            val wholeImage = DescrambleRect(sx = 0, sy = 0, sw = 2, sh = 2, dx = 0, dy = 0)
            val identity = page.copy(
                descramble = PageDescramble(2, 2, listOf(wholeImage), xorKey = xorKey),
            )
            val swappedResult = assertIs<SuccessResult>(loader.execute(pageRequest(context, page, emptyMap())))
            val identityResult = assertIs<SuccessResult>(loader.execute(pageRequest(context, identity, emptyMap())))
            assertNotEquals(assertNotNull(swappedResult.memoryCacheKey), assertNotNull(identityResult.memoryCacheKey))
            assertPixels(identityResult, 2, 2, red, green, blue, yellow)
        }
    }

    @Test fun pngExportUsesRearrangedPixels() = runTest {
        withPage(backgroundScope) { loader, page ->
            val png = assertNotNull(pagePng(loader, context, page, emptyMap()))
            val exported = assertNotNull(ImageIO.read(png.inputStream()))
            assertEquals(2, exported.width)
            assertEquals(2, exported.height)
            assertContentEquals(intArrayOf(green, red, yellow, blue), exported.getRGB(0, 0, 2, 2, null, 0, 2))
        }
    }

    private fun assertPixels(result: SuccessResult, width: Int, height: Int, vararg expected: Int) {
        val image = assertIs<BitmapImage>(result.image)
        assertEquals(width, image.width)
        assertEquals(height, image.height)
        val actual = IntArray(width * height) { index -> image.bitmap.getColor(index % width, index / width) }
        assertContentEquals(expected, actual)
    }

    private suspend fun withPage(scope: CoroutineScope, test: suspend (ImageLoader, PageImage) -> Unit) {
        val image = BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, 2, 2, intArrayOf(red, green, blue, yellow), 0, 2)
        val png = ByteArrayOutputStream()
        assertTrue(ImageIO.write(image, "png", png))
        val scrambled = png.toByteArray().map { (it.toInt() xor 0xa5).toByte() }.toByteArray()
        val file = createTempFile(suffix = ".png")
        val loader = ImageLoader.Builder(context)
            .components { addPlatformDecoders(scope) }
            .memoryCache(MemoryCache.Builder().maxSizeBytes(1_000_000).build())
            .diskCache(null)
            .build()
        try {
            file.writeBytes(scrambled)
            val page = PageImage(file.toUri().toASCIIString(), descramble = PageDescramble(2, 2, swappedColumns, xorKey = xorKey))
            test(loader, page)
        } finally {
            loader.shutdown()
            file.deleteIfExists()
        }
    }
}
