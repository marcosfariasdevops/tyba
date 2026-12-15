package io.gitlab.marcosfariasdev.tyba.sharedui.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.internal.MainDispatcherFactory
import kotlin.coroutines.CoroutineContext

/**
 * The Main dispatcher of the :sharedUI JVM tests, found by `ServiceLoader` (`META-INF/services`). `collectAsStateWithLifecycle` collects on
 * `Dispatchers.Main.immediate`, and the tests exclude `kotlinx-coroutines-swing`, so without this a screen test has no Main. A test that calls
 * `Dispatchers.setMain` still replaces it.
 */
@OptIn(InternalCoroutinesApi::class)
class ImmediateMainDispatcherFactory : MainDispatcherFactory {
    override val loadPriority: Int get() = 0

    override fun createDispatcher(allFactories: List<MainDispatcherFactory>): MainCoroutineDispatcher = ImmediateMain
}

@OptIn(ExperimentalCoroutinesApi::class)
private object ImmediateMain : MainCoroutineDispatcher() {
    override val immediate: MainCoroutineDispatcher get() = this

    override fun isDispatchNeeded(context: CoroutineContext) = false

    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}
