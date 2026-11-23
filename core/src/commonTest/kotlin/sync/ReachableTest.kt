package io.gitlab.marcosfariasdev.tyba.core.sync

import io.gitlab.marcosfariasdev.tyba.core.library.runDeviceSync
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReachableTest {
    @Test fun syncRunsOnlyWhileOnAndAllowedOrReachable() {
        assertTrue(syncShouldRun(on = true, allowed = true, reachable = false))
        assertTrue(syncShouldRun(on = true, allowed = false, reachable = true))
        assertFalse(syncShouldRun(on = true, allowed = false, reachable = false))
        assertFalse(syncShouldRun(on = false, allowed = true, reachable = true))
    }

    @Test fun reachableIsOffByDefault() = assertFalse(SyncReachablePref.default)

    @Test fun aReachableDeviceKeepsListeningAfterTheAppLeavesTheScreen() = runBlocking {
        val l = testLibrary()
        l.set(SyncOnPref, true)
        l.set(SyncReachablePref, true)
        val job = launch(Dispatchers.Default) { l.runDeviceSync() }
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
