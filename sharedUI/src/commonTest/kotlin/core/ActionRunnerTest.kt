package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ActionRunnerTest {
    @Test
    fun busyAtOnceAndUntilTheBlockEnds() = runTest {
        val runner = ActionRunner(this)
        val gate = CompletableDeferred<Unit>()
        val job = runner.run { gate.await() }
        assertTrue(runner.busy)
        advanceUntilIdle()
        assertTrue(runner.busy)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(job.isCompleted)
        assertFalse(runner.busy)
    }

    @Test
    fun aFailureBecomesTheErrorText() = runTest {
        val runner = ActionRunner(this)
        runner.run { throw IllegalStateException("boom") }
        advanceUntilIdle()
        assertEquals("boom", runner.error)
        assertFalse(runner.busy)
    }

    @Test
    fun describeWrapsTheText() = runTest {
        val runner = ActionRunner(this, describe = { "Failed: ${it.errorText()}" })
        runner.run { throw IllegalStateException("boom") }
        advanceUntilIdle()
        assertEquals("Failed: boom", runner.error)
    }

    @Test
    fun reportTakesTheTextInsteadOfError() = runTest {
        val reported = mutableListOf<String>()
        val runner = ActionRunner(this, report = { reported += it })
        runner.run { throw IllegalStateException("boom") }
        advanceUntilIdle()
        assertEquals(listOf("boom"), reported)
        assertNull(runner.error)
    }

    @Test
    fun cancellationBeforeDispatchCleansUp() = runTest {
        val runner = ActionRunner(this)
        var entered = false
        val job = runner.run { entered = true }
        assertTrue(runner.busy)
        job.cancel()
        advanceUntilIdle()
        assertFalse(entered)
        assertFalse(runner.busy)
        assertNull(runner.error)
    }

    @Test
    fun cancellationIsNotAFailure() = runTest {
        val runner = ActionRunner(this)
        val job = runner.run { awaitCancellation() }
        advanceUntilIdle()
        assertTrue(runner.busy)
        job.cancelAndJoin()
        advanceUntilIdle()
        assertNull(runner.error)
        assertFalse(runner.busy)
    }

    @Test
    fun aNewRunClearsTheLastError() = runTest {
        val runner = ActionRunner(this)
        runner.run { throw IllegalStateException("boom") }
        advanceUntilIdle()
        assertNotNull(runner.error)
        runner.run { }
        advanceUntilIdle()
        assertNull(runner.error)
    }

    @Test
    fun runIfIdleIsIgnoredWhileBusy() = runTest {
        val runner = ActionRunner(this)
        val gate = CompletableDeferred<Unit>()
        val first = runner.run { gate.await() }
        var called = false
        assertNull(runner.runIfIdle { called = true })
        assertFalse(called)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(first.isCompleted)
        val second = runner.runIfIdle { called = true }
        assertNotNull(second)
        advanceUntilIdle()
        assertTrue(called)
    }

    @Test
    fun overlappingRunsKeepBusyUntilTheLastEnds() = runTest {
        val runner = ActionRunner(this)
        val a = CompletableDeferred<Unit>()
        val b = CompletableDeferred<Unit>()
        runner.run { a.await() }
        runner.run { b.await() }
        advanceUntilIdle()
        a.complete(Unit)
        advanceUntilIdle()
        assertTrue(runner.busy)
        b.complete(Unit)
        advanceUntilIdle()
        assertFalse(runner.busy)
    }

    @Test
    fun theErrorCanBeSetInsideTheBlock() = runTest {
        val runner = ActionRunner(this)
        runner.run { runner.error = "unknown link" }
        advanceUntilIdle()
        assertEquals("unknown link", runner.error)
    }

    @Test
    fun retryRunsTheFailedBlockAgainAndIsGoneOnceItWorks() = runTest {
        val runner = ActionRunner(this)
        var calls = 0
        runner.run {
            calls++
            if (calls == 1) error("offline")
        }
        advanceUntilIdle()
        assertEquals(1, calls)
        assertNotNull(runner.error)
        val retry = runner.retry
        assertNotNull(retry)
        retry()
        advanceUntilIdle()
        assertEquals(2, calls)
        assertFalse(runner.busy)
        assertNull(runner.error)
        assertNull(runner.retry)
    }
}
