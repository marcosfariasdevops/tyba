package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.ImageFetchResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val STALL_MILLIS = 10_000L

/** How the requests for one image wait for the one that downloads it, in virtual time (docs/network.md). */
@OptIn(ExperimentalCoilApi::class, ExperimentalCoroutinesApi::class)
class SharedDownloadsTest {
    private val downloads = SharedDownloads()
    private val picture: FetchResult = ImageFetchResult(ColorImage(), isSampled = false, dataSource = DataSource.NETWORK)
    private var running = 0
    private var most = 0
    private var fetches = 0

    private fun TestScope.request(key: String = "page", fetch: suspend () -> FetchResult): Deferred<Result<FetchResult>> = async {
        runCatchingUnlessCancelled {
            downloads.apply(key) {
                fetches++
                most = maxOf(most, ++running)
                try {
                    fetch()
                } finally {
                    running--
                }
            }
        }
    }

    @Test fun theOthersReadWhatTheFirstDownloaded() = runTest {
        val here = CompletableDeferred<Unit>()
        val first = request { here.await().let { picture } }
        val others = List(4) { request { picture.also { assertTrue(here.isCompleted, "a request read before the download was over") } } }
        runCurrent()
        assertEquals(1, fetches)
        here.complete(Unit)
        (others + first).awaitAll().forEach { assertTrue(it.isSuccess) }
    }

    @Test fun differentImagesDoNotWaitForEachOther() = runTest {
        request("one") { CompletableDeferred<FetchResult>().await() }.also { stuck ->
            assertTrue(request("two") { picture }.await().isSuccess)
            stuck.cancel()
        }
    }

    // why: a host that takes connections and never answers fails each try after a stall, so waiting for every request's own try in turn would hold the error, and its Retry, back for a stall each
    @Test fun aHostThatStallsFailsEveryRequestWithinThreeStalls() = runTest {
        val all = List(8) {
            request {
                delay(STALL_MILLIS)
                throw IOException("timeout")
            }
        }
        all.awaitAll().forEach { assertTrue(it.exceptionOrNull() is IOException) }
        assertEquals(8, fetches)
        assertTrue(currentTime <= 3 * STALL_MILLIS, "took $currentTime ms")
    }

    @Test fun aFailedDownloadIsTriedByOneRequestAtATime() = runTest {
        var kept = false
        val all = List(5) { i ->
            request {
                if (!kept) {
                    delay(STALL_MILLIS)
                    if (i == 0) throw IOException("gone")
                    kept = true
                }
                picture
            }
        }
        assertEquals(listOf(false, true, true, true, true), all.awaitAll().map { it.isSuccess })
        assertEquals(1, most)
    }

    @Test fun anyNumberOfRequestsMayLeaveBeforeOneStays() = runTest {
        val leaving = List(4) { request { CompletableDeferred<FetchResult>().await() } }
        val staying = List(3) {
            request {
                delay(STALL_MILLIS)
                picture
            }
        }
        runCurrent()
        leaving.forEach {
            assertEquals(1, running)
            it.cancel()
            runCurrent()
        }
        assertEquals(1, running)
        staying.awaitAll().forEach { assertTrue(it.isSuccess) }
    }

    // why: a timeout inside the fetch is a cancellation by its type, but the request that hit it is still there, so it counts as a failure
    @Test fun aTimeoutInsideTheDownloadIsAFailureLikeAnother() = runTest {
        val all = List(8) { request { withTimeout(STALL_MILLIS) { CompletableDeferred<FetchResult>().await() } } }
        all.awaitAll().forEach { assertTrue(it.exceptionOrNull() is TimeoutCancellationException) }
        assertTrue(currentTime <= 3 * STALL_MILLIS, "took $currentTime ms")
    }
}
