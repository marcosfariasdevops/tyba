package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppLockTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private fun TestScope.lock(enabled: Boolean = true, timeout: LockTimeout = LockTimeout.ONE_MINUTE) = AppLock(backgroundScope) { testScheduler.currentTime }.apply { configure(enabled, timeout) }

    @Test fun coldStartLocksOnlyWhenEnabled() = runTest {
        val unread = AppLock(backgroundScope) { 0 }
        assertEquals(LockState.CHECKING, unread.state.value)
        assertEquals(LockState.LOCKED, lock().state.value)
        assertEquals(LockState.OPEN, lock(enabled = false).state.value)
    }

    @Test fun turningItOnLeavesTheAppOpen() = runTest {
        val l = lock(enabled = false)
        l.configure(true, LockTimeout.ONE_MINUTE)
        assertEquals(LockState.OPEN, l.state.value)
    }

    @Test fun turningItOffOpens() = runTest {
        val l = lock()
        l.configure(false, LockTimeout.ONE_MINUTE)
        assertEquals(LockState.OPEN, l.state.value)
    }

    @Test fun shortAbsenceKeepsItOpen() = runTest {
        val l = lock().apply { unlock() }
        l.away()
        advanceTimeBy(59_000)
        l.back()
        advanceTimeBy(120_000)
        assertEquals(LockState.OPEN, l.state.value)
    }

    @Test fun timeoutAwayLocksWhileStillAway() = runTest {
        val l = lock().apply { unlock() }
        l.away()
        advanceTimeBy(60_001)
        assertEquals(LockState.LOCKED, l.state.value)
    }

    @Test fun backAfterTheTimeoutLocksEvenIfTheTimerDidNotFire() = runTest {
        var now = 0L
        val l = AppLock(backgroundScope) { now }.apply {
            configure(true, LockTimeout.FIVE_MINUTES)
            unlock()
        }
        l.away()
        now = 300_000
        l.back()
        assertEquals(LockState.LOCKED, l.state.value)
    }

    @Test fun immediatelyLocksOnLeaving() = runTest {
        val l = lock(timeout = LockTimeout.IMMEDIATELY).apply { unlock() }
        l.away()
        assertEquals(LockState.LOCKED, l.state.value)
    }

    @Test fun immediatelyDoesNotRelockAnUnlockThatCameBeforeBack() = runTest {
        val l = lock(timeout = LockTimeout.IMMEDIATELY).apply { unlock() }
        l.away()
        l.unlock()
        l.back()
        assertEquals(LockState.OPEN, l.state.value)
    }

    @Test fun repeatedAwayKeepsTheFirstTime() = runTest {
        val l = lock().apply { unlock() }
        l.away()
        advanceTimeBy(40_000)
        l.away()
        advanceTimeBy(30_000)
        l.back()
        assertEquals(LockState.LOCKED, l.state.value)
    }

    @Test fun lockNowNeedsTheLockOn() = runTest {
        val off = lock(enabled = false)
        off.lockNow()
        assertEquals(LockState.OPEN, off.state.value)
        val on = lock().apply { unlock() }
        on.lockNow()
        assertEquals(LockState.LOCKED, on.state.value)
    }

    @Test fun followsTheSettings() = runTest {
        val lib = testLibrary()
        lib.set(AppLockPref, true)
        val android = AppLock.following(lib, backgroundScope, needsSecret = false)
        assertEquals(LockState.LOCKED, android.state.settled { it != LockState.CHECKING })
        val desktop = AppLock.following(lib, backgroundScope, needsSecret = true)
        assertEquals(LockState.OPEN, desktop.state.settled { it != LockState.CHECKING })
        LockSecrets(lib).setSecret(SecretKind.PIN, "1234", iterations = 1)
        assertEquals(true, desktop.enabled.settled { it })
    }

    // why: the prefs come from the database on a real dispatcher, so the test scheduler cannot drive them.
    private suspend fun <T> StateFlow<T>.settled(until: (T) -> Boolean): T = withContext(threads.dispatcher) { withTimeout(5_000) { first(until) } }

    @Test fun whenOpenRunsAtOnceWhenOpen() = runTest {
        var runs = 0
        lock(enabled = false).whenOpen { runs++ }
        assertEquals(1, runs)
    }

    @Test fun whenOpenWaitsForTheUnlockAndRunsOnce() = runTest {
        var runs = 0
        val l = lock()
        l.whenOpen { runs++ }
        assertEquals(0, runs)
        l.unlock()
        l.lockNow()
        l.unlock()
        assertEquals(1, runs)
    }

    @Test fun whenOpenWaitsThroughChecking() = runTest {
        var runs = 0
        val l = AppLock(backgroundScope) { 0 }
        l.whenOpen { runs++ }
        l.configure(false, LockTimeout.ONE_MINUTE)
        assertEquals(1, runs)
    }

    @Test fun latestWhenOpenWins() = runTest {
        val ran = mutableListOf<Int>()
        val l = lock()
        l.whenOpen { ran += 1 }
        l.whenOpen { ran += 2 }
        l.unlock()
        assertEquals(listOf(2), ran)
    }

    @Test fun goingAwayDropsTheHeldAction() = runTest {
        var runs = 0
        val l = lock()
        l.whenOpen { runs++ }
        l.away()
        l.back()
        l.unlock()
        assertEquals(0, runs)
    }

    @Test fun repeatedAwayKeepsTheHeldAction() = runTest {
        var runs = 0
        val l = lock().apply { unlock() }
        l.away()
        l.lockNow()
        l.whenOpen { runs++ }
        l.away()
        l.unlock()
        assertEquals(1, runs)
    }
}
