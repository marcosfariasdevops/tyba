package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val GRACE_MILLIS = 200L

class OffScreenSyncTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private class Phone(val library: TestGraph) {
        val needed = MutableStateFlow(true)
        val awake = MutableStateFlow(false)

        /** Whether everything was closed when the system was told that it may suspend the app. */
        var closedInTime: Boolean? = null
        val port get() = library.deviceSync.boundPort

        fun stayAwake(): () -> Unit {
            awake.value = true
            return {
                closedInTime = port.value == null && library.watchTogether.active.value == null
                awake.value = false
            }
        }

        suspend fun leaves() {
            needed.value = false
            withTimeout(10_000) { awake.first { it } }
            withTimeout(10_000) { awake.first { !it } }
        }
    }

    private fun phone(syncOn: Boolean = true, graceMillis: Long = GRACE_MILLIS, block: suspend CoroutineScope.(Phone) -> Unit) = runBlocking<Unit> {
        val phone = Phone(testGraph())
        phone.library.prefs.set(SyncOnPref, syncOn)
        val jobs = listOf(
            launch(threads.dispatcher) { phone.library.startup.runDeviceSync() },
            launch(threads.dispatcher) { phone.library.run { OffScreenSync(syncHost, deviceSync, watchTogether, graceMillis) }.run(phone.needed, phone::stayAwake) },
        )
        try {
            block(phone)
        } finally {
            jobs.forEach { it.cancelAndJoin() }
            phone.library.watchTogether.end()
            phone.library.deviceSync.stop()
        }
    }

    @Test fun aShortLookAtAnotherAppKeepsTheConnections() = phone(graceMillis = 60_000) { phone ->
        val port = withTimeout(10_000) { phone.port.first { it != null } }
        phone.needed.value = false
        withTimeout(10_000) { phone.awake.first { it } }
        delay(300)
        assertEquals(port, phone.port.value)
        phone.needed.value = true
        withTimeout(10_000) { phone.awake.first { !it } }
        assertEquals(port, phone.port.value)
        assertTrue(phone.library.syncHost.deviceSyncAllowed.value)
    }

    @Test fun afterTheGraceEverythingIsClosedBeforeTheAppMaySleep() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        phone.library.watchTogether.host()
        phone.leaves()
        assertEquals(true, phone.closedInTime)
        assertFalse(phone.library.syncHost.deviceSyncAllowed.value)
    }

    @Test fun comingBackListensAgain() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        repeat(3) {
            phone.leaves()
            assertNull(phone.port.value)
            phone.needed.value = true
            assertNotNull(withTimeout(10_000) { phone.port.first { it != null } })
        }
    }

    // why: the person who pairs with sync off leaves for the system's settings to allow the local network, and comes back to the open dialog
    @Test fun theServerOfAnOpenPairingComesBackToo() = phone(syncOn = false) { phone ->
        phone.library.deviceSync.openPairing()
        assertNotNull(phone.port.value)
        phone.leaves()
        assertEquals(true, phone.closedInTime)
        phone.needed.value = true
        withTimeout(10_000) { phone.port.first { it != null } }
    }

    @Test fun nothingStartsWhereSyncIsOff() = phone(syncOn = false) { phone ->
        phone.leaves()
        phone.needed.value = true
        delay(300)
        assertNull(phone.port.value)
    }
}
