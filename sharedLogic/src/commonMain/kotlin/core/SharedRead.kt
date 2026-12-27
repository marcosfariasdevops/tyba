package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One running read of [source] in [scope] for all the collectors of [flow] there are at a time. The read ends with the last of them, so a later
 * collector starts a new one and never gets an old value, which `shareIn` cannot promise. A failure of [source] reaches every collector.
 */
internal class SharedRead<T>(private val scope: CoroutineScope, private val source: Flow<T>) {
    private inner class Run {
        val latest = MutableSharedFlow<Result<T>>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        var collectors = 0
        val job: Job = scope.launch(start = CoroutineStart.LAZY) {
            source.map { Result.success(it) }.catch { emit(Result.failure(it)) }.collect { latest.emit(it) }
        }
    }

    private val lock = newLock()
    private var run: Run? = null

    val flow: Flow<T> = flow {
        val joined = lock.withLock { (run ?: Run().also { run = it }).also { it.collectors++ } }
        try {
            joined.job.start()
            emitAll(joined.latest.map { it.getOrThrow() })
        } finally {
            val last = lock.withLock {
                joined.collectors--
                (joined.collectors == 0).also { if (it) run = null }
            }
            if (last) withContext(NonCancellable) { joined.job.cancelAndJoin() }
        }
    }
}
