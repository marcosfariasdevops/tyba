package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.annotation.ExperimentalCoilApi
import coil3.fetch.FetchResult
import coil3.network.ConcurrentRequestStrategy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * Lets requests for one image share its download: the first one downloads while the others wait, then read what it left in the disk cache.
 * The key is the disk cache key, which names the owning extension ([ExtensionSessionHeaders]), so two sources never share one.
 * A request that is cancelled or fails ends alone, and another takes over; the download starts again from its beginning.
 */
// why: not Coil's DeDupeConcurrentRequestStrategy, whose waiters try one after another however often it fails: on a host that takes connections and never answers, each would wait out the timeouts of all before it
@OptIn(ExperimentalCoilApi::class)
class SharedDownloads : ConcurrentRequestStrategy {
    private enum class End { DONE, FAILED, CANCELLED }

    private val running = concurrentMap<String, CompletableDeferred<End>>()

    override suspend fun apply(key: String, block: suspend () -> FetchResult): FetchResult {
        var failures = 0
        while (failures < PATIENCE) {
            val mine = CompletableDeferred<End>()
            val other = running.putIfMissing(key, mine) ?: return download(key, mine, block)
            when (other.await()) {
                End.DONE -> return block()
                End.FAILED -> failures++
                End.CANCELLED -> Unit
            }
        }
        return block()
    }

    private suspend fun download(key: String, mine: CompletableDeferred<End>, block: suspend () -> FetchResult): FetchResult {
        var done = false
        try {
            return block().also { done = true }
        } finally {
            running.removeIf(key, mine)
            mine.complete(
                when {
                    done -> End.DONE

                    // why: asked of the request and not of the exception, as a timeout inside the download is a CancellationException too
                    currentCoroutineContext().isActive -> End.FAILED

                    else -> End.CANCELLED
                },
            )
        }
    }

    private companion object {
        /** Failed downloads a request waits out before it tries by itself, beside the others. */
        const val PATIENCE = 2
    }
}
