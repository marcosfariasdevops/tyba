package io.gitlab.marcosfariasdev.tyba.testing

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.newFixedThreadPoolContext
import kotlinx.coroutines.withContext

/**
 * Real threads that one test owns, for work that has to leave the test scheduler: sockets, Room's query threads, wall-clock
 * timeouts. The test closes it when it ends, so no thread outlives the test.
 */
@OptIn(DelicateCoroutinesApi::class)
public class TestThreads(threads: Int = 8) : AutoCloseable {
    private val pool = newFixedThreadPoolContext(threads, "test-threads")

    /** The pool's dispatcher, to inject where the code under test takes one. */
    public val dispatcher: CoroutineDispatcher = pool

    /** A scope on the pool whose failed children do not cancel their siblings. */
    public fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

    /** Runs [block] on the pool and returns its result. */
    public suspend fun <T> run(block: suspend CoroutineScope.() -> T): T = withContext(dispatcher, block)

    override fun close(): Unit = pool.close()
}
