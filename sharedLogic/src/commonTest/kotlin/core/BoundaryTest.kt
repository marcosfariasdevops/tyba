package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class BoundaryFatal : Error("fatal")

class BoundaryTest {
    @Test fun successCarriesTheValue() {
        val r = runCatchingExceptions { 7 }
        assertEquals(7, r.getOrNull())
        assertNull(r.exceptionOrNull())
    }

    @Test fun anExceptionBecomesTheFailure() {
        val boom = IllegalStateException("boom")
        assertSame(boom, runCatchingExceptions { throw boom }.exceptionOrNull())
    }

    @Test fun anExtensionRejectionBecomesTheFailure() {
        val rejected = ExtensionRejected("no")
        assertSame(rejected, runCatchingExceptions { throw rejected }.exceptionOrNull())
    }

    @Test fun aFailureAfterASuspendCallBecomesTheFailure() = runBlocking<Unit> {
        val r = runCatchingExceptions {
            yield()
            error("late")
        }
        assertEquals("late", r.exceptionOrNull()?.message)
    }

    @Test fun cancellationPropagates() {
        val stop = CancellationException("stop")
        assertSame(stop, assertFailsWith<CancellationException> { runCatchingExceptions { throw stop } })
    }

    @Test fun anErrorPropagates() {
        assertFailsWith<BoundaryFatal> { runCatchingExceptions { throw BoundaryFatal() } }
    }

    @Test fun aCancelledCoroutineStopsInsteadOfContinuing() = runBlocking<Unit> {
        var continued = false
        val job = launch {
            val r = runCatchingExceptions { delay(Long.MAX_VALUE) }
            continued = true
            assertTrue(r.isFailure)
        }
        yield()
        job.cancel()
        job.join()
        assertFalse(continued)
    }
}
