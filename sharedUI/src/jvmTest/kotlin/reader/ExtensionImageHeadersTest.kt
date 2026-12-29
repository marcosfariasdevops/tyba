package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.ConnectivityChecker
import coil3.network.NetworkFetcher
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.httpHeaders
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.size.Scale
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionImageId
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionSessionHeaders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SessionSafeNetworkClient
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.extensionSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.fixture
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.testing.brokenBodyEngine
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.IOException
import okio.Path.Companion.toOkioPath
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val context = PlatformContext.INSTANCE
private val page = PageImage("https://example.org/c1/1.png")

private fun request(url: String, source: String? = null, headers: NetworkHeaders? = null): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .apply { if (headers != null) httpHeaders(headers) }
    .extensionSource(source, url)
    .build()

private fun loader(captured: MutableList<ImageRequest>, lookup: suspend (String, String, Collection<String>) -> Map<String, String>): ImageLoader = ImageLoader.Builder(context).components {
    add(ExtensionSessionHeaders(lookup))
    add(object : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            captured += chain.request
            return ErrorResult(null, chain.request, IllegalStateException("captured"))
        }
    })
}.build()

private fun ImageRequest.header(name: String): List<String>? = httpHeaders.asMap().entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

@OptIn(ExperimentalCoilApi::class)
private fun cachingLoader(
    disk: DiskCache,
    scope: CoroutineScope,
    captured: MutableList<ImageRequest>,
    fetches: MutableList<String>,
    lookup: suspend (String, String, Collection<String>) -> Map<String, String>,
): ImageLoader {
    val http = HttpClient(
        MockEngine { req ->
            fetches += req.url.toString()
            respond(fixture("still.gif"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/gif"))
        },
    )
    return ImageLoader.Builder(context).components {
        add(ExtensionSessionHeaders(lookup))
        add(object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                captured += chain.request
                return chain.proceed()
            }
        })
        add(
            NetworkFetcher.Factory(
                networkClient = { SessionSafeNetworkClient(http, lookup) },
                connectivityChecker = { ConnectivityChecker.ONLINE },
            ),
        )
        addPlatformDecoders(scope)
    }.memoryCache(MemoryCache.Builder().maxSizeBytes(1_000_000).build())
        .diskCache(disk)
        .build()
}

class ExtensionImageHeadersTest {
    @Test fun pageRequestsCarryOwningExtensionOnlyForExtensionWebImages() {
        assertEquals("test.ext", pageRequest(context, page, emptyMap(), source = "test.ext#main").getExtra(ExtensionImageId))
        assertEquals("test.ext", pagedRequest(context, page, emptyMap(), PageRegion(CropAxes.ALL, 0, false), source = "test.ext").getExtra(ExtensionImageId))
        assertEquals("test.ext", columnRequest(context, page, emptyMap(), ColumnItem(0, 1, 2), 4, CropAxes.ALL, source = "test.ext").getExtra(ExtensionImageId))
        assertEquals("test.ext", regionRequest(context, page, emptyMap(), PageRegion(null, 1, false), source = "test.ext").getExtra(ExtensionImageId))
        assertEquals("test.ext", sliceRequest(context, page, emptyMap(), 0, 2, 4, source = "test.ext").getExtra(ExtensionImageId))
        assertEquals("test.ext", pageRequest(context, page, emptyMap(), source = "test.ext").preloadedAt(true, 100, 200, Scale.FIT).getExtra(ExtensionImageId))

        assertNull(pageRequest(context, page, emptyMap(), source = "rss").getExtra(ExtensionImageId))
        assertNull(pageRequest(context, page, emptyMap(), source = RSS_SOURCE).getExtra(ExtensionImageId))
        assertNull(pageRequest(context, page, emptyMap(), source = LOCAL_SOURCE).getExtra(ExtensionImageId))
        assertNull(pageRequest(context, page, emptyMap(), source = null).getExtra(ExtensionImageId))
        assertNull(pageRequest(context, PageImage("file:///tmp/page.png"), emptyMap(), source = "test.ext").getExtra(ExtensionImageId))
        assertNull(pageRequest(context, PageImage("data:image/png;base64,AA"), emptyMap(), source = "test.ext").getExtra(ExtensionImageId))
    }

    @Test fun sourceImageModelTagsOnlyExtensionWebUrls() {
        val extensionModel = sourceImageModel(context, page.url, "test.ext")
        assertIs<ImageRequest>(extensionModel)
        assertEquals("test.ext", extensionModel.getExtra(ExtensionImageId))
        assertEquals(page.url, sourceImageModel(context, page.url, "rss"))
        assertEquals(page.url, sourceImageModel(context, page.url, null))
        assertEquals("file:///tmp/page.png", sourceImageModel(context, "file:///tmp/page.png", "test.ext"))
    }

    @Test fun interceptorAppliesSessionHeadersAndPreservesExplicitOnes() = runBlocking<Unit> {
        val captured = mutableListOf<ImageRequest>()
        val calls = mutableListOf<Triple<String, String, Collection<String>>>()
        val loader = loader(captured) { extensionId, url, existing ->
            calls += Triple(extensionId, url, existing)
            mapOf("Cookie" to "sid=1", "User-Agent" to "Agent/1")
        }
        assertIs<ErrorResult>(loader.execute(request(page.url, source = "test.ext#main")))
        assertEquals("test.ext", calls.single().first)
        assertEquals(page.url, calls.single().second)
        val tagged = captured.single()
        assertEquals("test.ext", tagged.getExtra(ExtensionImageId))
        assertEquals(listOf("sid=1"), tagged.header("Cookie"))
        assertEquals(listOf("Agent/1"), tagged.header("User-Agent"))

        val explicitCaptured = mutableListOf<ImageRequest>()
        val explicitCalls = mutableListOf<Collection<String>>()
        val explicitLoader = loader(explicitCaptured) { _, _, existing ->
            explicitCalls += existing.toList()
            mapOf("Cookie" to "bad", "User-Agent" to "Agent/1")
        }
        val explicitRequest = request(
            page.url,
            source = "test.ext",
            headers = NetworkHeaders.Builder().set("cookie", "explicit=1").build(),
        )
        assertIs<ErrorResult>(explicitLoader.execute(explicitRequest))
        assertEquals(true, explicitCalls.single().any { it.equals("cookie", ignoreCase = true) })
        val explicit = explicitCaptured.single()
        assertEquals(listOf("explicit=1"), explicit.header("Cookie"))
        assertEquals(listOf("Agent/1"), explicit.header("User-Agent"))
        assertEquals(1, explicit.httpHeaders.asMap().keys.count { it.equals("Cookie", ignoreCase = true) })
    }

    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun cacheKeysIsolateOwnersForSameUrlEvenWithEmptyLookupAndExplicitDiskKeys() = runTest {
        val captured = mutableListOf<ImageRequest>()
        val fetches = mutableListOf<String>()
        val directory = createTempDirectory("tyba-coil").toFile()
        val disk = DiskCache.Builder().directory(directory.toOkioPath()).maxSizeBytes(1_000_000).build()
        val loader = cachingLoader(disk, backgroundScope, captured, fetches) { _, _, _ -> emptyMap() }
        try {
            assertIs<SuccessResult>(loader.execute(request(page.url, source = "a.ext")))
            val firstB = assertIs<SuccessResult>(loader.execute(request(page.url, source = "b.ext")))
            val againA = assertIs<SuccessResult>(loader.execute(request(page.url, source = "a.ext")))
            assertEquals(DataSource.MEMORY_CACHE, againA.dataSource)
            assertNotEquals(DataSource.MEMORY_CACHE, firstB.dataSource)
            assertEquals(2, fetches.size)

            val (firstA, otherB, secondA) = captured
            val firstAMemory = firstA.memoryCacheKey ?: firstA.memoryCacheKeyExtras
            val otherBMemory = otherB.memoryCacheKey ?: otherB.memoryCacheKeyExtras
            val secondAMemory = secondA.memoryCacheKey ?: secondA.memoryCacheKeyExtras
            assertNotEquals(firstAMemory, otherBMemory)
            assertEquals(firstAMemory, secondAMemory)
            val firstADisk = assertNotNull(firstA.diskCacheKey)
            val otherBDisk = assertNotNull(otherB.diskCacheKey)
            val secondADisk = assertNotNull(secondA.diskCacheKey)
            assertNotEquals(firstADisk, otherBDisk)
            assertEquals(firstADisk, secondADisk)

            captured.clear()
            fun explicitDisk(source: String, key: String) = request(page.url, source = source).newBuilder().memoryCacheKey("same").diskCacheKey(key).build()
            listOf(
                explicitDisk("a.ext", "disk-a"),
                explicitDisk("b.ext", "disk-a"),
                explicitDisk("a.ext", "disk-b"),
                explicitDisk("a.ext", "disk-a"),
            ).forEach { assertIs<SuccessResult>(loader.execute(it)) }
            val (diskA, diskB, diskOther, diskAAgain) = captured
            val diskAKey = assertNotNull(diskA.diskCacheKey)
            val diskBKey = assertNotNull(diskB.diskCacheKey)
            val diskOtherKey = assertNotNull(diskOther.diskCacheKey)
            val diskAAgainKey = assertNotNull(diskAAgain.diskCacheKey)
            assertNotEquals("disk-a", diskAKey)
            assertNotEquals(diskAKey, diskBKey)
            assertNotEquals(diskAKey, diskOtherKey)
            assertEquals(diskAKey, diskAAgainKey)
            assertNotEquals(diskA.memoryCacheKey, diskB.memoryCacheKey)
            loader.memoryCache?.clear()
            val fromDisk = assertIs<SuccessResult>(loader.execute(explicitDisk("a.ext", "disk-a")))
            assertEquals(DataSource.DISK, fromDisk.dataSource)
        } finally {
            loader.shutdown()
            disk.shutdown()
            directory.deleteRecursively()
        }
    }

    @Test fun interceptorSkipsUntaggedAndLocalRequests() = runBlocking<Unit> {
        val captured = mutableListOf<ImageRequest>()
        val calls = mutableListOf<String>()
        val loader = loader(captured) { extensionId, url, _ ->
            calls += "$extensionId|$url"
            mapOf("Cookie" to "sid=1")
        }
        assertIs<ErrorResult>(loader.execute(request(page.url)))
        assertIs<ErrorResult>(loader.execute(request(page.url, source = RSS_SOURCE)))
        val local = ImageRequest.Builder(context).data("file:///tmp/page.png").apply { extras[ExtensionImageId] = "test.ext" }.build()
        assertIs<ErrorResult>(loader.execute(local))
        assertEquals(emptyList(), calls)
        assertNull(captured.first().header("Cookie"))
    }

    @OptIn(ExperimentalCoilApi::class)
    @Test
    fun networkClientReResolvesSessionHeadersOnEveryRedirectHop() = runBlocking<Unit> {
        val seen = mutableMapOf<String, Map<String, String?>>()
        val http = HttpClient(
            MockEngine { req ->
                val url = req.url.toString()
                seen[url] = mapOf(
                    "Cookie" to req.headers[HttpHeaders.Cookie],
                    "User-Agent" to req.headers[HttpHeaders.UserAgent],
                    "Referer" to req.headers[HttpHeaders.Referrer],
                )
                when (url) {
                    "https://example.org/a.png" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://cdn.example.org/b.png"))
                    "https://cdn.example.org/b.png" -> respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.org/c.png"))
                    else -> respond(byteArrayOf(1, 2, 3), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/png"))
                }
            },
        )
        val lookups = mutableListOf<Collection<String>>()
        val lookup: suspend (String, String, Collection<String>) -> Map<String, String> = { _, url, existing ->
            lookups += existing.toList()
            when {
                url.startsWith("https://example.org/") -> mapOf("Cookie" to "sid=a", "User-Agent" to "Agent/1")
                url.startsWith("https://cdn.example.org/") -> mapOf("Cookie" to "sid=b", "User-Agent" to "Agent/1")
                else -> emptyMap()
            }
        }
        val imageLoader = ImageLoader.Builder(context).components {
            add(ExtensionSessionHeaders(lookup))
            add(
                NetworkFetcher.Factory(
                    networkClient = { SessionSafeNetworkClient(http, lookup) },
                    connectivityChecker = { ConnectivityChecker.ONLINE },
                ),
            )
        }.build()
        val result = imageLoader.execute(
            request(
                "https://example.org/a.png",
                source = "test.ext",
                headers = NetworkHeaders.Builder().set("Referer", "https://example.org/").build(),
            ),
        )
        assertIs<ErrorResult>(result)
        assertEquals("sid=a", seen.getValue("https://example.org/a.png")["Cookie"])
        assertEquals("sid=b", seen.getValue("https://cdn.example.org/b.png")["Cookie"])
        assertEquals("https://example.org/", seen.getValue("https://cdn.example.org/b.png")["Referer"])
        assertNull(seen.getValue("https://evil.org/c.png")["Cookie"])
        assertNull(seen.getValue("https://evil.org/c.png")["User-Agent"])
        assertEquals("https://example.org/", seen.getValue("https://evil.org/c.png")["Referer"])
        assertTrue(lookups.isNotEmpty())
        assertTrue(lookups.none { names -> names.any { it.equals("Cookie", true) || it.equals("User-Agent", true) } })
    }

    @Test fun aPictureThatMovedFromHttpsToHttpIsRefused() = runTest {
        val asked = mutableListOf<String>()
        val http = HttpClient(
            MockEngine { req ->
                asked += req.url.toString()
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://example.org/b.png"))
            },
        )
        val client = SessionSafeNetworkClient(http) { _, _, _ -> emptyMap() }
        assertFailsWith<IOException> { client.executeRequest(NetworkRequest("https://example.org/a.png")) { } }
        assertEquals(listOf("https://example.org/a.png"), asked)
    }

    // why: Coil keeps what it reads in its disk cache, where half a picture would stay
    @Test fun aPictureThatBrokeOffIsNotKept() = runTest {
        val client = SessionSafeNetworkClient(HttpClient(brokenBodyEngine())) { _, _, _ -> emptyMap() }
        assertFailsWith<IOException> { client.executeRequest(NetworkRequest("https://example.org/a.gif")) { it.body?.writeTo(Buffer()) } }
    }
}
