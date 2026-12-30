package io.gitlab.marcosfariasdev.tyba.testing

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CloseableCoroutineDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.newFixedThreadPoolContext
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Real threads that one test owns, for work that has to leave the test scheduler: sockets, Room's query threads, wall-clock
 * timeouts. The test closes it when it ends, so no thread outlives the test.
 */
@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
public class TestThreads(threads: Int = 8) : AutoCloseable {
    private val pool = newFixedThreadPoolContext(threads, "test-threads")

    /** The pool's dispatcher, to inject where the code under test takes one. */
    public val dispatcher: CoroutineDispatcher = OwnedDispatcher(pool)

    /** A scope on the pool whose failed children do not cancel their siblings. */
    public fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

    /** Runs [block] on the pool and returns its result. */
    public suspend fun <T> run(block: suspend CoroutineScope.() -> T): T = withContext(dispatcher, block)

    override fun close(): Unit = pool.close()
}

/** [pool], where a coroutine that comes back once it is closed is cancelled and ends elsewhere: the JVM's pool does so, and Kotlin/Native's throws, which ends the process. */
@OptIn(ExperimentalCoroutinesApi::class)
private class OwnedDispatcher(private val pool: CloseableCoroutineDispatcher, private val elsewhere: CoroutineDispatcher = Dispatchers.Default) : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        try {
            pool.dispatch(context, block)
        } catch (closed: IllegalStateException) {
            context.cancel(CancellationException("The test's threads are closed", closed))
            elsewhere.dispatch(context, block)
        }
    }
}
