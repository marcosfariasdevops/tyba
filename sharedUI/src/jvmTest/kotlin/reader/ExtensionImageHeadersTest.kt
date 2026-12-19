package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.size.Scale
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionImageId
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionSessionHeaders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.extensionSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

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
}
