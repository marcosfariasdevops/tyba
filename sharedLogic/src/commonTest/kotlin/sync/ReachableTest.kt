package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.runDeviceSync
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// why: real threads are the point of these tests (Room flows, sockets, timeouts run outside the test scheduler); the default makes the dispatcher a parameter
private fun defaultDispatcher(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineDispatcher = dispatcher

class ReachableTest {
    @Test fun syncRunsOnlyWhileOnAndAllowedOrReachable() {
        assertTrue(syncShouldRun(on = true, allowed = true, reachable = false))
        assertTrue(syncShouldRun(on = true, allowed = false, reachable = true))
        assertFalse(syncShouldRun(on = true, allowed = false, reachable = false))
        assertFalse(syncShouldRun(on = false, allowed = true, reachable = true))
    }

    @Test fun reachableIsOffByDefault() = assertFalse(SyncReachablePref.default)

    @Test fun aMeteredNetworkStopsSyncAndUnmeteredStartsItAgain() = runBlocking {
        val l = testLibrary()
        l.set(SyncOnPref, true)
        val job = launch(defaultDispatcher()) { l.runDeviceSync() }
        try {
            withTimeout(10_000) { while (!l.deviceSync.isRunning) delay(10) }
            l.syncHost.network.value = SyncNetwork(unmetered = false)
            withTimeout(10_000) { while (l.deviceSync.isRunning) delay(10) }
            l.syncHost.network.value = SyncNetwork(unmetered = true)
            withTimeout(10_000) { while (!l.deviceSync.isRunning) delay(10) }
        } finally {
            job.cancel()
            l.deviceSync.stop()
        }
    }

    @Test fun batterySaverOffScreenStopsSync() = runBlocking {
        val l = testLibrary()
        l.set(SyncOnPref, true)
        val job = launch(defaultDispatcher()) { l.runDeviceSync() }
        try {
            withTimeout(10_000) { while (!l.deviceSync.isRunning) delay(10) }
            l.syncHost.network.value = SyncNetwork(powerSave = true)
            l.syncHost.onScreen.value = false
            withTimeout(10_000) { while (l.deviceSync.isRunning) delay(10) }
        } finally {
            job.cancel()
            l.deviceSync.stop()
        }
    }

    @Test fun aReachableDeviceKeepsListeningAfterTheAppLeavesTheScreen() = runBlocking {
        val l = testLibrary()
        l.set(SyncOnPref, true)
        l.set(SyncReachablePref, true)
        val job = launch(defaultDispatcher()) { l.runDeviceSync() }
        try {
            withTimeout(10_000) { while (l.deviceSync.boundPort.value == null) delay(10) }
            l.syncHost.deviceSyncAllowed.value = false
            delay(300)
            assertTrue(l.deviceSync.boundPort.value != null)
            l.set(SyncReachablePref, false)
            withTimeout(10_000) { while (l.deviceSync.boundPort.value != null) delay(10) }
            assertNull(l.deviceSync.boundPort.value)
        } finally {
            job.cancel()
            l.deviceSync.stop()
        }
    }
}
