package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.network.NetworkResponse
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalRetryPolicy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RetryPolicy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.delay
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.DelicateCoilApi::class)
class ThumbnailRetryUiTest {
    private val requested = CopyOnWriteArrayList<String>()
    private val threads = TestThreads()

    // why: the fake loader is process-wide and would make every later test in this JVM fail setSingletonImageLoaderFactory
    @kotlin.test.AfterTest fun resetLoader() {
        SingletonImageLoader.reset()
        threads.close()
    }

    /** Fails every URL but "ok" with [code]; serves a 1x1 bitmap for "ok". */
    private fun fakeLoader(code: Int) = SingletonImageLoader.setUnsafe { context ->
        ImageLoader.Builder(context).components {
            add(
                Interceptor { chain ->
                    val url = chain.request.data.toString()
                    requested += url
                    if (url == "ok") {
                        val bmp = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(1, 1) }
                        SuccessResult(bmp.asImage(), chain.request, DataSource.NETWORK) as ImageResult
                    } else {
                        ErrorResult(null, chain.request, HttpException(NetworkResponse(code = code)))
                    }
                },
            )
        }.build()
    }

    @Test
    fun permanentFailureStepsToTheNextCandidate() = runComposeUiTest {
        fakeLoader(404)
        setContent { Thumbnail(listOf("bad", "ok"), ContentType.VIDEO, Modifier.size(160.dp)) }
        waitUntil(timeoutMillis = 5_000L) { "ok" in requested }
        assertEquals(listOf("bad", "ok"), requested.toList())
    }

    @Test
    fun sparedSourceMakesNoAutomaticRetry() = runComposeUiTest {
        fakeLoader(500)
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalRetryPolicy provides RetryPolicy { true }) {
                Thumbnail(listOf("slow"), ContentType.VIDEO, Modifier.size(160.dp), itemSource = "ext")
            }
        }
        mainClock.advanceTimeBy(500)
        threads.run { delay(500) }
        mainClock.advanceTimeBy(2_500)
        threads.run { delay(300) }
        mainClock.advanceTimeBy(500)
        assertEquals(1, requested.size)
    }

    @Test
    fun exhaustedShowsRetryButtonThatRequestsAgain() = runComposeUiTest {
        fakeLoader(404)
        setContent { Thumbnail(listOf("bad1", "bad2"), ContentType.VIDEO, Modifier.size(160.dp)) }
        val button = onNodeWithContentDescription("Retry loading the thumbnail")
        waitUntil(timeoutMillis = 5_000L) { requested.size >= 2 && runCatching { button.assertExists() }.isSuccess }
        val before = requested.size
        button.performClick()
        waitUntil(timeoutMillis = 5_000L) { requested.size > before }
        assertTrue(requested.size > before)
    }
}
