package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRunner
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActionRunnerTest {
    private fun withScope(body: suspend (CoroutineScope) -> Unit) = runBlocking {
        TestThreads().use { threads ->
            val scope = threads.scope()
            try {
                body(scope)
            } finally {
                scope.cancel()
            }
        }
    }

    private suspend fun until(cond: () -> Boolean) = withTimeout(5_000) { while (!cond()) delay(10) }

    @Test
    fun busyAtOnceAndUntilTheBlockEnds() = withScope { scope ->
        val runner = ActionRunner(scope)
        val gate = CompletableDeferred<Unit>()
        val job = runner.run { gate.await() }
        assertTrue(runner.busy)
        gate.complete(Unit)
        job.join()
        assertFalse(runner.busy)
    }

    @Test
    fun aFailureBecomesTheErrorText() = withScope { scope ->
        val runner = ActionRunner(scope)
        runner.run { throw IllegalStateException("boom") }.join()
        assertEquals("boom", runner.error)
        assertFalse(runner.busy)
    }

    @Test
    fun describeWrapsTheText() = withScope { scope ->
        val runner = ActionRunner(scope, describe = { "Failed: ${it.errorText()}" })
        runner.run { throw IllegalStateException("boom") }.join()
        assertEquals("Failed: boom", runner.error)
    }

    @Test
    fun reportTakesTheTextInsteadOfError() = withScope { scope ->
        val reported = mutableListOf<String>()
        val runner = ActionRunner(scope, report = { reported += it })
        runner.run { throw IllegalStateException("boom") }.join()
        assertEquals(listOf("boom"), reported)
        assertNull(runner.error)
    }

    @Test
    fun cancellationIsNotAFailure() = withScope { scope ->
        val runner = ActionRunner(scope)
        val job = runner.run { awaitCancellation() }
        job.cancelAndJoin()
        assertNull(runner.error)
        assertFalse(runner.busy)
    }

    @Test
    fun aNewRunClearsTheLastError() = withScope { scope ->
        val runner = ActionRunner(scope)
        runner.run { throw IllegalStateException("boom") }.join()
        assertNotNull(runner.error)
        runner.run { }.join()
        assertNull(runner.error)
    }

    @Test
    fun runIfIdleIsIgnoredWhileBusy() = withScope { scope ->
        val runner = ActionRunner(scope)
        val gate = CompletableDeferred<Unit>()
        val first = runner.run { gate.await() }
        var called = false
        assertNull(runner.runIfIdle { called = true })
        assertFalse(called)
        gate.complete(Unit)
        first.join()
        runner.runIfIdle { called = true }!!.join()
        assertTrue(called)
    }

    @Test
    fun overlappingRunsKeepBusyUntilTheLastEnds() = withScope { scope ->
        val runner = ActionRunner(scope)
        val a = CompletableDeferred<Unit>()
        val b = CompletableDeferred<Unit>()
        runner.run { a.await() }
        runner.run { b.await() }
        a.complete(Unit)
        delay(100)
        assertTrue(runner.busy)
        b.complete(Unit)
        until { !runner.busy }
    }

    @Test
    fun theErrorCanBeSetInsideTheBlock() = withScope { scope ->
        val runner = ActionRunner(scope)
        runner.run { runner.error = "unknown link" }.join()
        assertEquals("unknown link", runner.error)
    }

    @Test
    fun retryRunsTheFailedBlockAgainAndIsGoneOnceItWorks() = withScope { scope ->
        val runner = ActionRunner(scope)
        var calls = 0
        runner.run {
            calls++
            if (calls == 1) error("offline")
        }
        until { runner.error != null }
        val retry = runner.retry
        assertTrue(retry != null)
        retry()
        until { calls == 2 && !runner.busy }
        assertEquals(null, runner.error)
        assertEquals(null, runner.retry)
    }
}
