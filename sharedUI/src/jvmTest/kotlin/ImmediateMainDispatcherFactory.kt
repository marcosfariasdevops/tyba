package io.gitlab.marcosfariasdev.tyba.sharedui

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.internal.MainDispatcherFactory
import kotlin.coroutines.CoroutineContext

/**
 * The Main dispatcher of the :sharedUI JVM tests, found by `ServiceLoader` (`META-INF/services`): `collectAsStateWithLifecycle` collects on
 * `Dispatchers.Main.immediate`, and the tests exclude `kotlinx-coroutines-swing`, so without this a screen test has no Main. It runs work inline
 * on the calling thread, so a `viewModelScope` in a screen test runs on the test thread. A test that calls `Dispatchers.setMain` replaces it, and
 * `resetMain` brings it back.
 */
// why: `MainDispatcherFactory` is @InternalCoroutinesApi, the hook kotlinx-coroutines-test itself uses; a public `setMain` would have to run in every
// one of the ~90 screen tests (they share no base class or rule), and a ServiceLoader entry covers them all. Revisit if a coroutines release drops the hook.
@OptIn(InternalCoroutinesApi::class)
class ImmediateMainDispatcherFactory : MainDispatcherFactory {
    override val loadPriority: Int get() = 0

    override fun createDispatcher(allFactories: List<MainDispatcherFactory>): MainCoroutineDispatcher = ImmediateMain()
}

@OptIn(ExperimentalCoroutinesApi::class)
private class ImmediateMain(private val unconfined: CoroutineDispatcher = Dispatchers.Unconfined) : MainCoroutineDispatcher() {
    override val immediate: MainCoroutineDispatcher get() = this

    override fun isDispatchNeeded(context: CoroutineContext) = false

    // why: reached only through yield(); Unconfined's event loop keeps a yield in a loop from nesting the stack
    override fun dispatch(context: CoroutineContext, block: Runnable) = unconfined.dispatch(context, block)
}
