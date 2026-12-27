package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.ConnectivityChecker
import coil3.network.NetworkFetcher
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.DescrambleRect
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageDescramble
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionSessionHeaders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SessionSafeNetworkClient
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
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

    @Test fun stripSliceUsesFullSizeSourceCoordinates() = runTest {
        withPage(backgroundScope) { loader, page ->
            val rightColumn = DescrambleRect(sx = 1, sy = 0, sw = 1, sh = 2, dx = 0, dy = 0)
            val narrow = page.copy(descramble = PageDescramble(1, 2, listOf(rightColumn), xorKey))
            val request = sliceRequest(context, narrow, emptyMap(), index = 1, count = 2, columnPx = 1)
            assertPixels(assertIs<SuccessResult>(loader.execute(request)), 1, 1, yellow)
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

    @Test fun rejectsSourceOverflowAndOverlappingDestinations() = runTest {
        withPage(backgroundScope) { loader, page ->
            val spec = assertNotNull(page.descramble)
            val sourceOverflow = spec.copy(rects = listOf(swappedColumns[0].copy(sx = Int.MAX_VALUE), swappedColumns[1]))
            val overlap = spec.copy(rects = listOf(swappedColumns[0].copy(dx = 0), swappedColumns[1]))
            for (invalid in listOf(sourceOverflow, overlap)) {
                assertIs<ErrorResult>(loader.execute(pageRequest(context, page.copy(descramble = invalid), emptyMap())))
            }
        }
    }

    @Test fun rejectsMalformedKeysBoundsLimitsAndMismatchedCanvas() = runTest {
        withPage(backgroundScope) { loader, page ->
            val spec = assertNotNull(page.descramble)
            for (key in listOf("", "a", "zz", "0a0", "hex:0g", "base64:abc", "base64:pQ", " a5", "a5 ")) {
                assertIs<ErrorResult>(loader.execute(pageRequest(context, page.copy(descramble = spec.copy(xorKey = key)), emptyMap())))
            }
            val oversizedCanvas = page.copy(descramble = PageDescramble(16_385, 1, xorKey = xorKey))
            assertIs<ErrorResult>(loader.execute(pageRequest(context, oversizedCanvas, emptyMap())))
            val tooManyTiles = page.copy(descramble = spec.copy(rects = List(1_025) { swappedColumns[0] }))
            assertIs<ErrorResult>(loader.execute(pageRequest(context, tooManyTiles, emptyMap())))
            val wrongCanvas = page.copy(descramble = PageDescramble(3, 2, xorKey = xorKey))
            assertIs<ErrorResult>(loader.execute(pageRequest(context, wrongCanvas, emptyMap())))
        }
    }

    @Test fun exifOrientationIsAppliedBeforeTilePlacement() = runTest {
        val file = createTempFile(suffix = ".jpg")
        val loader = ImageLoader.Builder(context)
            .components { addPlatformDecoders(backgroundScope) }
            .memoryCache(null)
            .diskCache(null)
            .build()
        try {
            file.writeBytes(scrambledOrientedJpeg(6))
            val page = PageImage(
                file.toUri().toASCIIString(),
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
            val top = image.bitmap.getColor(2, 1)
            val bottom = image.bitmap.getColor(2, 6)
            assertTrue(((top shr 8) and 0xff) > 128 && ((top shr 16) and 0xff) < 64, "top pixel should be green: 0x${Integer.toHexString(top)}")
            assertTrue(((bottom shr 16) and 0xff) > 128 && ((bottom shr 8) and 0xff) < 64, "bottom pixel should be red: 0x${Integer.toHexString(bottom)}")
        } finally {
            loader.shutdown()
            file.deleteIfExists()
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

    @Test fun offlineChapterRestoresDescrambleForPngExport() = runTest {
        val directory = createTempDirectory("tyba-offline-descramble").toFile()
        val graph = testGraph()
        val loader = ImageLoader.Builder(context).components { addPlatformDecoders(backgroundScope) }.build()
        try {
            directory.resolve("001.img").writeBytes(scrambledPng())
            directory.resolve("pages.json").writeText(
                """
                {"pages":[{"file":"001.img","descramble":{"width":2,"height":2,"xorKey":"a5","rects":[
                {"sx":0,"sy":0,"sw":1,"sh":2,"dx":1,"dy":0},{"sx":1,"sy":0,"sw":1,"sh":2,"dx":0,"dy":0}]}}]}
                """.trimIndent(),
            )
            graph.db.downloads().upsert(
                DownloadEntry(
                    "test.ext", "c1", ContentType.COMIC, "Chapter 1", "https://example.org/c1",
                    kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = directory.path, createdAtMillis = 1,
                ),
            )
            val pages = assertNotNull(graph.streams.localPages("test.ext", "c1"))
            val page = pages.images.single()
            assertEquals(PageDescramble(2, 2, swappedColumns, xorKey), page.descramble)
            assertTrue(page.url.startsWith("file:"))
            val png = assertNotNull(pagePng(loader, context, page, pages.headers, source = "test.ext"))
            val exported = assertNotNull(ImageIO.read(png.inputStream()))
            assertContentEquals(intArrayOf(green, red, yellow, blue), exported.getRGB(0, 0, 2, 2, null, 0, 2))
        } finally {
            loader.shutdown()
            graph.scope.cancel()
            graph.db.close()
            directory.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun cachedRawBytesCanBeDecodedUnderAnotherSpecWithNetworkDisabled() = runTest {
        val directory = createTempDirectory("tyba-descramble-cache").toFile()
        val disk = DiskCache.Builder().directory(directory.toOkioPath()).maxSizeBytes(1_000_000).build()
        val raw = scrambledPng()
        val http = HttpClient(
            MockEngine { respond(raw, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/octet-stream")) },
        )
        val loader = ImageLoader.Builder(context).components {
            add(ExtensionSessionHeaders { _, _, _ -> emptyMap() })
            add(
                NetworkFetcher.Factory(
                    networkClient = { SessionSafeNetworkClient(http) { _, _, _ -> emptyMap() } },
                    connectivityChecker = { ConnectivityChecker.ONLINE },
                ),
            )
            addPlatformDecoders(backgroundScope)
        }.memoryCache(null).diskCache(disk).build()
        try {
            val remote = PageImage("https://example.org/page.img", descramble = PageDescramble(2, 2, swappedColumns, xorKey))
            val first = assertIs<SuccessResult>(loader.execute(pageRequest(context, remote, emptyMap(), source = "test.ext")))
            assertPixels(first, 2, 2, green, red, yellow, blue)

            val identity = remote.copy(descramble = PageDescramble(2, 2, xorKey = "base64:pQ=="))
            val request = pageRequest(context, identity, emptyMap(), source = "test.ext").newBuilder()
                .networkCachePolicy(CachePolicy.DISABLED)
                .build()
            val second = assertIs<SuccessResult>(loader.execute(request))
            assertEquals(DataSource.DISK, second.dataSource)
            assertEquals(assertNotNull(first.diskCacheKey), second.diskCacheKey)
            assertPixels(second, 2, 2, red, green, blue, yellow)
        } finally {
            loader.shutdown()
            disk.shutdown()
            http.close()
            directory.deleteRecursively()
        }
    }

    private fun assertPixels(result: SuccessResult, width: Int, height: Int, vararg expected: Int) {
        val image = assertIs<BitmapImage>(result.image)
        assertEquals(width, image.width)
        assertEquals(height, image.height)
        val actual = IntArray(width * height) { index -> image.bitmap.getColor(index % width, index / width) }
        assertContentEquals(expected, actual)
    }

    private fun scrambledPng(): ByteArray {
        val image = BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, 2, 2, intArrayOf(red, green, blue, yellow), 0, 2)
        val png = ByteArrayOutputStream()
        assertTrue(ImageIO.write(image, "png", png))
        return png.toByteArray().map { (it.toInt() xor 0xa5).toByte() }.toByteArray()
    }

    private fun scrambledOrientedJpeg(orientation: Int): ByteArray {
        val image = BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 4) for (x in 0 until 8) image.setRGB(x, y, if (x < 4) red else green)
        val jpeg = ByteArrayOutputStream()
        assertTrue(ImageIO.write(image, "jpg", jpeg))
        val bytes = jpeg.toByteArray()
        val exif = byteArrayOf(
            'E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0,
            'I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0, 0x08, 0, 0, 0,
            0x01, 0, 0x12, 0x01, 0x03, 0, 0x01, 0, 0, 0, orientation.toByte(), 0, 0, 0,
            0, 0, 0, 0,
        )
        val length = exif.size + 2
        val oriented = bytes.copyOfRange(0, 2) +
            byteArrayOf(0xFF.toByte(), 0xE1.toByte(), ((length shr 8) and 0xFF).toByte(), (length and 0xFF).toByte()) +
            exif +
            bytes.copyOfRange(2, bytes.size)
        return oriented.map { (it.toInt() xor 0xa5).toByte() }.toByteArray()
    }

    private suspend fun withPage(scope: CoroutineScope, test: suspend (ImageLoader, PageImage) -> Unit) {
        val file = createTempFile(suffix = ".png")
        val loader = ImageLoader.Builder(context)
            .components { addPlatformDecoders(scope) }
            .memoryCache(MemoryCache.Builder().maxSizeBytes(1_000_000).build())
            .diskCache(null)
            .build()
        try {
            file.writeBytes(scrambledPng())
            val page = PageImage(file.toUri().toASCIIString(), descramble = PageDescramble(2, 2, swappedColumns, xorKey = xorKey))
            test(loader, page)
        } finally {
            loader.shutdown()
            file.deleteIfExists()
        }
    }
}
