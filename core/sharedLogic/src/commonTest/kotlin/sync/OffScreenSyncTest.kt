package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.platformSyncSockets
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.IOException
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val GRACE_MILLIS = 200L

/** Sockets that open no listener while [unplugged], as iOS does with no network. */
private class Unplugged(private val real: SyncSockets = platformSyncSockets()) : SyncSockets by real {
    @Volatile var unplugged = false
    val refusals = MutableStateFlow(0)

    override fun tls(identity: DeviceIdentity): SyncTls = real.tls(identity).let { tls ->
        object : SyncTls by tls {
            override fun syncServerSocket(port: Int): TlsListener {
                if (!unplugged) return tls.syncServerSocket(port)
                refusals.value++
                throw IOException("no network")
            }
        }
    }
}

/** Work through another device, and whether sync was still up as it stopped. */
private class Relayed(private val isUp: () -> Boolean) : RelayedWork {
    val runs = MutableStateFlow(false)

    /** How often it was told to look for its devices. */
    val looks = MutableStateFlow(0)
    var stoppedInTime: Boolean? = null

    override suspend fun holdRelayed() {
        stoppedInTime = isUp()
        runs.value = false
    }

    override suspend fun goOnWhereRelayed() {
        looks.value++
    }

    override suspend fun goOnRelayed() {
        runs.value = true
    }
}

class OffScreenSyncTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private class Phone(val library: TestGraph, val relayed: Relayed, val sync: OffScreenSync) {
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

        // why: with sync off from the start, nothing says when start-up has done its first stop, which would end the pairing's server
        suspend fun pairsWithSyncOff() {
            withTimeout(10_000) { port.first { it != null } }
            library.prefs.set(SyncOnPref, false)
            withTimeout(10_000) { port.first { it == null } }
            library.deviceSync.openPairing()
            assertNotNull(port.value)
        }

        suspend fun leaves() {
            needed.value = false
            withTimeout(10_000) { awake.first { it } }
            withTimeout(10_000) { awake.first { !it } }
        }
    }

    private fun phone(syncOn: Boolean = true, graceMillis: Long = GRACE_MILLIS, relayWaitMillis: Long = GRACE_MILLIS, library: TestGraph = testGraph(), block: suspend CoroutineScope.(Phone) -> Unit) = runBlocking<Unit> {
        val relayed = Relayed { library.deviceSync.boundPort.value != null }
        val phone = Phone(library, relayed, library.run { OffScreenSync(syncHost, deviceSync, watchTogether, relayed, graceMillis, relayWaitMillis) })
        phone.library.prefs.set(SyncOnPref, syncOn)
        val jobs = listOf(
            launch(threads.dispatcher) { phone.library.startup.runDeviceSync() },
            launch(threads.dispatcher) { phone.sync.run(phone.needed, phone::stayAwake) },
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

    @Test fun whatGoesThroughAnotherDeviceStopsBeforeSyncClosesAndGoesOnAfterTheReturn() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        withTimeout(10_000) { phone.relayed.runs.first { it } }
        phone.leaves()
        assertEquals(true, phone.relayed.stoppedInTime)
        assertFalse(phone.relayed.runs.value)
        phone.sync.during { assertFalse(phone.relayed.runs.value) }
        phone.needed.value = true
        withTimeout(10_000) { phone.relayed.runs.first { it } }
    }

    // why: the first device to relay may not be the one that a source goes through
    @Test fun eachDeviceThatConnectsIsToldAndTheWaitGoesOn() = phone(relayWaitMillis = 60_000) { phone ->
        val other = testGraph()
        other.prefs.set(RelayOnPref, true)
        withTimeout(10_000) { phone.port.first { it != null } }
        withTimeout(10_000) { phone.relayed.looks.first { it == 1 } }
        try {
            other.deviceSync.openPairing()
            val here = phone.library.deviceSync
            here.pair("127.0.0.1:${other.deviceSync.boundPort.value}")
            val ours = withTimeout(30_000) { here.pairing.mapNotNull { it as? PairingState.Compare }.first() }
            val theirs = withTimeout(30_000) { other.deviceSync.pairing.mapNotNull { it as? PairingState.Compare }.first() }
            here.answer(ours.peerId, true)
            other.deviceSync.answer(theirs.peerId, true)
            withTimeout(30_000) { here.offers.first { it.isNotEmpty() } }
            withTimeout(10_000) { phone.relayed.looks.first { it > 1 } }
            assertFalse(phone.relayed.runs.value)
        } finally {
            other.deviceSync.stop()
        }
    }

    // why: a round that ends within the grace closes sync before the grace does
    @Test fun workOffTheScreenStopsWhatGoesThroughAnotherDeviceBeforeItCloses() = phone(graceMillis = 60_000) { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        withTimeout(10_000) { phone.relayed.runs.first { it } }
        phone.needed.value = false
        withTimeout(10_000) { phone.awake.first { it } }
        phone.sync.during { assertTrue(phone.relayed.runs.value) }
        assertEquals(true, phone.relayed.stoppedInTime)
        assertNull(phone.port.value)
    }

    // why: the person who pairs with sync off leaves for the system's settings to allow the local network, and comes back to the open dialog
    @Test fun theServerOfAnOpenPairingComesBackToo() = phone { phone ->
        phone.pairsWithSyncOff()
        phone.leaves()
        assertEquals(true, phone.closedInTime)
        phone.needed.value = true
        withTimeout(10_000) { phone.port.first { it != null } }
    }

    @Test fun aReturnWithNoNetworkDoesNotEndTheWatchOverTheScreen() {
        val sockets = Unplugged()
        phone(library = testGraph(syncSockets = sockets)) { phone ->
            phone.pairsWithSyncOff()
            phone.leaves()
            sockets.unplugged = true
            phone.needed.value = true
            withTimeout(10_000) { sockets.refusals.first { it > 1 } }
            sockets.unplugged = false
            phone.leaves()
            assertFalse(phone.library.syncHost.deviceSyncAllowed.value)
        }
    }

    @Test fun workOffTheScreenHasSyncUpAndClosesItAfter() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        phone.leaves()
        assertNotNull(phone.sync.during { phone.port.value })
        assertNull(phone.port.value)
        phone.needed.value = true
        withTimeout(10_000) { phone.port.first { it != null } }
    }

    @Test fun workThatFailsClosesSyncToo() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        phone.leaves()
        assertFailsWith<IOException> { phone.sync.during { throw IOException("no answer") } }
        assertNull(phone.port.value)
    }

    @Test fun anAppOpenedDuringTheWorkKeepsSync() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        phone.leaves()
        phone.sync.during {
            phone.needed.value = true
            withTimeout(10_000) { phone.library.syncHost.deviceSyncAllowed.first { it } }
        }
        delay(300)
        assertNotNull(phone.port.value)
        assertTrue(phone.library.syncHost.deviceSyncAllowed.value)
    }

    // why: iOS starts the app for the work alone, so the grace runs beside it
    @Test fun workLongerThanTheGraceKeepsSyncUp() = phone { phone ->
        phone.needed.value = false
        withTimeout(10_000) { phone.awake.first { it } }
        phone.sync.during {
            withTimeout(10_000) { phone.port.first { it != null } }
            withTimeout(10_000) { phone.awake.first { !it } }
            delay(300)
            assertNotNull(phone.port.value)
        }
        assertNull(phone.port.value)
    }

    @Test fun nothingWaitsForAClosingThatNobodyElseDoes() = phone { phone ->
        withTimeout(10_000) { phone.port.first { it != null } }
        phone.leaves()
        var done = TimeSource.Monotonic.markNow()
        phone.sync.during { done = TimeSource.Monotonic.markNow() }
        assertTrue(done.elapsedNow() < 2.seconds, "closing took ${done.elapsedNow()}")
    }

    @Test fun nothingStartsWhereSyncIsOff() = phone(syncOn = false) { phone ->
        phone.leaves()
        phone.needed.value = true
        delay(300)
        assertNull(phone.port.value)
    }
}
