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
