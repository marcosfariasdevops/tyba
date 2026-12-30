package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReportUncaughtTest {
    private fun open() = CrashReports.open(tempDirectory("uncaught")) { CrashEnvironment("1", "Linux", "pc") }

    @AfterTest fun reset() {
        CrashReports.store = null
        CrashReports.errors = null
    }

    @Test fun aFailedCoroutineBecomesAReportAndTheScopeGoesOn() = runTest {
        val store = open()
        val scope = reportingScope(UnconfinedTestDispatcher(testScheduler))
        val go = CompletableDeferred<Unit>()
        var other = false
        scope.launch {
            go.await()
            other = true
        }
        scope.launch { throw IllegalStateException("boom") }
        go.complete(Unit)
        assertTrue(other)
        assertTrue("boom" in store.reports().single().summary)
        scope.cancel()
    }

    @Test fun anErrorGoesOnToThePlatform() {
        val store = open()
        val fatal = AssertionError("fatal")
        assertSame<Throwable>(fatal, assertFailsWith<AssertionError> { reportUncaught.handleException(EmptyCoroutineContext, fatal) })
        assertEquals(emptyList(), store.reports())
    }

    @Test fun anExceptionThatWrapsAnErrorGoesOnToThePlatform() {
        val store = open()
        val wrapped = IllegalStateException("wrapped", RuntimeException(AssertionError("fatal")))
        assertSame<Throwable>(wrapped, assertFailsWith<IllegalStateException> { reportUncaught.handleException(EmptyCoroutineContext, wrapped) })
        assertEquals(emptyList(), store.reports())
    }

    @Test fun aFailureNobodyCanRecordGoesOnToThePlatform() {
        val early = IllegalStateException("early")
        assertSame<Throwable>(early, assertFailsWith<IllegalStateException> { reportUncaught.handleException(EmptyCoroutineContext, early) })
    }
}
