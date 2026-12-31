package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import kotlinx.coroutines.CoroutineDispatcher
import kotlin.coroutines.CoroutineContext

/** Runs work on [delegate] and counts how often a coroutine was dispatched to it. */
internal class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    var dispatches: Int = 0
        private set

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        dispatches++
        delegate.dispatch(context, block)
    }
}
