package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.memory.MemoryCache
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.DescrambleRect
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DescrambledPageAndroidTest : UiTest() {
    @Test fun halfCropUsesRearrangedPixels() = runTest {
        withPage(backgroundScope) { context, loader, page ->
            val request = regionRequest(context, page, emptyMap(), PageRegion(crop = null, half = 1, rtl = false))
            val result = assertIs<SuccessResult>(loader.execute(request))
            val image = assertIs<BitmapImage>(result.image)
            assertEquals(1, image.width)
            assertEquals(2, image.height)
            assertEquals(Color.GREEN, image.bitmap.getPixel(0, 0))
            assertEquals(Color.YELLOW, image.bitmap.getPixel(0, 1))
        }
    }

    @Test fun invalidMappingCannotReuseAnotherSpecsPixels() = runTest {
        withPage(backgroundScope) { context, loader, page ->
            val swapped = assertIs<SuccessResult>(loader.execute(pageRequest(context, page, emptyMap())))
            val identity = page.copy(descramble = PageDescramble(2, 2, xorKey = "a5"))
            val kept = assertIs<SuccessResult>(loader.execute(pageRequest(context, identity, emptyMap())))
            assertNotEquals(assertNotNull(swapped.memoryCacheKey), assertNotNull(kept.memoryCacheKey))
            assertEquals(Color.RED, assertIs<BitmapImage>(kept.image).bitmap.getPixel(0, 0))

            val outside = DescrambleRect(sx = 0, sy = 0, sw = 2, sh = 2, dx = Int.MAX_VALUE, dy = 0)
            val invalid = identity.copy(descramble = PageDescramble(2, 2, listOf(outside), xorKey = "a5"))
            assertIs<ErrorResult>(loader.execute(pageRequest(context, invalid, emptyMap())))
        }
    }

    @Test fun exifOrientationIsAppliedBeforeTilePlacement() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val source = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888)
        for (y in 0 until 4) for (x in 0 until 8) source.setPixel(x, y, if (x < 4) Color.RED else Color.GREEN)
        val original = File.createTempFile("page-exif", ".jpg", context.cacheDir)
        val scrambled = File.createTempFile("page-exif-scrambled", ".jpg", context.cacheDir)
        val loader = ImageLoader.Builder(context)
            .components { addPlatformDecoders(backgroundScope) }
            .memoryCache(null)
            .diskCache(null)
            .build()
        try {
            assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 100, original.outputStream()))
            val oriented = withExifOrientation(original.readBytes(), 6)
            scrambled.writeBytes(oriented.map { (it.toInt() xor 0xa5).toByte() }.toByteArray())
            val page = PageImage(
                Uri.fromFile(scrambled).toString(),
                descramble = PageDescramble(
                    4,
                    8,
                    listOf(
                        DescrambleRect(sx = 0, sy = 0, sw = 4, sh = 4, dx = 0, dy = 4),
                        DescrambleRect(sx = 0, sy = 4, sw = 4, sh = 4, dx = 0, dy = 0),
                    ),
                    xorKey = "a5",
                ),
            )
            val result = assertIs<SuccessResult>(loader.execute(pageRequest(context, page, emptyMap())))
            val image = assertIs<BitmapImage>(result.image)
            assertEquals(4, image.width)
            assertEquals(8, image.height)
            val top = image.bitmap.getPixel(2, 1)
            val bottom = image.bitmap.getPixel(2, 6)
            assertTrue(Color.green(top) > 128 && Color.red(top) < 64, "top pixel should be green: 0x${Integer.toHexString(top)}")
            assertTrue(Color.red(bottom) > 128 && Color.green(bottom) < 64, "bottom pixel should be red: 0x${Integer.toHexString(bottom)}")
        } finally {
            loader.shutdown()
            original.delete()
            scrambled.delete()
        }
    }

    private fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        val exif = byteArrayOf(
            'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0,
            'I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0, 0x08, 0, 0, 0,
            0x01, 0, 0x12, 0x01, 0x03, 0, 0x01, 0, 0, 0, orientation.toByte(), 0, 0, 0,
            0, 0, 0, 0,
        )
        val length = exif.size + 2
        return jpeg.copyOfRange(0, 2) +
            byteArrayOf(0xFF.toByte(), 0xE1.toByte(), ((length shr 8) and 0xFF).toByte(), (length and 0xFF).toByte()) +
            exif +
            jpeg.copyOfRange(2, jpeg.size)
    }

    private suspend fun withPage(scope: CoroutineScope, test: suspend (PlatformContext, ImageLoader, PageImage) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        val source = Bitmap.createBitmap(intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW), 2, 2, Bitmap.Config.ARGB_8888)
        val png = ByteArrayOutputStream()
        assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, png))
        val scrambled = png.toByteArray().map { (it.toInt() xor 0xa5).toByte() }.toByteArray()
        val file = File.createTempFile("page", ".png", context.cacheDir)
        val loader = ImageLoader.Builder(context)
            .components { addPlatformDecoders(scope) }
            .memoryCache(MemoryCache.Builder().maxSizeBytes(1_000_000).build())
            .diskCache(null)
            .build()
        try {
            file.writeBytes(scrambled)
            val swappedColumns = listOf(
                DescrambleRect(sx = 0, sy = 0, sw = 1, sh = 2, dx = 1, dy = 0),
                DescrambleRect(sx = 1, sy = 0, sw = 1, sh = 2, dx = 0, dy = 0),
            )
            val page = PageImage(Uri.fromFile(file).toString(), descramble = PageDescramble(2, 2, swappedColumns, xorKey = "a5"))
            test(context, loader, page)
        } finally {
            loader.shutdown()
            file.delete()
        }
    }
}
