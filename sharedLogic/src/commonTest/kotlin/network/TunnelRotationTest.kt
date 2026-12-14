package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TunnelRotationTest {
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private val account = WindscribeAccount(key, listOf("10.0.0.2/32"), key, 1443, listOf("10.255.255.1"))
    private val ca1 = ProviderServer("ca-1", "ca", "Canada", "Toronto", key, "1.1.1.1")
    private val ca2 = ProviderServer("ca-2", "ca", "Canada", "Toronto", key, "1.1.1.2")
    private val de1 = ProviderServer("de-1", "de", "Germany", "Berlin", key, "2.2.2.1")
    private val allNames = setOf("ca-1", "ca-2", "de-1")

    /** A [FakeTunnel] whose starts wait for [hold] once it is set, so a switch can be caught holding the switch lock. */
    private class HeldTunnel(private val inner: FakeTunnel = FakeTunnel()) : Tunnel by inner {
        val started: List<String> get() = inner.started

        @Volatile var hold: CompletableDeferred<Unit>? = null

        override suspend fun start(server: WireGuardConfig): TunnelRoute = inner.start(server).also { hold?.await() }
    }

    @AfterTest fun reset() {
        AppNetwork.apply(NetworkSettings())
        AppNetwork.tunnelHooks = null
    }

    private fun conf(host: String) = "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = $host:51820\n"

    private suspend fun lib(tunnel: Tunnel, files: Boolean = false, before: suspend (Library) -> Unit = {}): Library {
        val http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) })
        val lib = Library(testDatabase(), http = http, tunnel = tunnel)
        lib.prefs.set(TunnelProviderPref, account)
        lib.prefs.set(TunnelRelaysPref, ProviderRelays(Long.MAX_VALUE / 2, listOf(ca1, ca2, de1)))
        lib.prefs.set(TunnelSourcePref, if (files) TunnelSource.FILES else TunnelSource.PROVIDER)
        if (files) listOf("a", "b", "c").forEach { lib.tunnelControl.importServer("$it.conf", conf("$it.example")) }
        lib.tunnelControl.random = Random(7)
        lib.tunnelControl.minuteMillis = 20
        before(lib)
        lib.tunnelControl.start()
        return lib
    }

    private suspend fun TunnelControl.reach(match: (TunnelState) -> Boolean) = withTimeout(10_000) { state.first(match) }

    @Test fun `rotate on each video moves to another server and returns once it is up`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelRotateVideoPref, true)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.tunnelControl.beforeNewVideo()
        val up = lib.tunnelControl.state.value
        assertTrue(up is TunnelState.Up && up.server != "ca-1", "$up")
        assertEquals(2, tunnel.started.size)
        assertEquals(up.server, lib.prefs.prefValue(TunnelProviderCurrentPref))
    }

    @Test fun `with rotate on each video off nothing starts`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.tunnelControl.beforeNewVideo()
        delay(200)
        assertEquals(listOf("ca-1"), tunnel.started)
    }

    @Test fun `rotation stays inside the filter`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel) { it.prefs.set(TunnelFilterPref, ServerFilter("ca")) }
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Up }
        repeat(6) { assertTrue(lib.tunnelControl.rotate()) }
        assertTrue(tunnel.started.size >= 7)
        assertFalse("de-1" in tunnel.started, "${tunnel.started}")
    }

    @Test fun `a rotate the moment the tunnel is up is not undone by the current server write`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Up }
        assertTrue(lib.tunnelControl.rotate())
        val up = lib.tunnelControl.state.value
        assertTrue(up is TunnelState.Up && up.server != "ca-1", "$up")
        // why: a late write of the first server would put it back and restart the tunnel on it
        delay(300)
        assertEquals(2, tunnel.started.size, "${tunnel.started}")
        assertEquals(up.server, lib.prefs.prefValue(TunnelProviderCurrentPref))
    }

    @Test fun `the timed switch waits for playback to stop`() = runBlocking {
        val tunnel = FakeTunnel()
        // why: the timer is due 20 ms after the tunnel turns on, so playback starts before that, not once the test sees the tunnel up
        val lib = lib(tunnel) {
            it.prefs.set(TunnelRotateMinutesPref, 1)
            it.tunnelControl.playbackActive(true)
        }
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        delay(300)
        assertEquals(listOf("ca-1"), tunnel.started)
        lib.tunnelControl.playbackActive(false)
        withTimeout(5_000) { while (tunnel.started.size < 2) delay(10) }
        assertNotEquals("ca-1", tunnel.started[1])
    }

    @Test fun `a timed switch held behind another switch does not run once playback has started`() = runBlocking {
        val tunnel = HeldTunnel()
        val lib = lib(tunnel) {
            it.prefs.set(TunnelRotateMinutesPref, 1)
            it.tunnelControl.playbackActive(true)
        }
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        tunnel.hold = CompletableDeferred()
        // why: the switch for a new video holds the switch lock while its server starts
        val newVideo = launch { lib.tunnelControl.rotate() }
        withTimeout(5_000) { while (tunnel.started.size < 2) delay(10) }
        val waiters = lib.tunnelControl.playbackWaiters
        // why: the timer is due and waits for playback to stop
        withTimeout(5_000) { waiters.first { it == 1 } }
        lib.tunnelControl.playbackActive(false)
        // why: the timer has left the playback wait and is queued on the switch lock
        withTimeout(5_000) { waiters.first { it == 0 } }
        lib.tunnelControl.playbackActive(true)
        tunnel.hold?.complete(Unit)
        newVideo.join()
        // why: the timer is back waiting for playback to stop, so it has had the lock and decided
        withTimeout(5_000) { waiters.first { it == 1 } }
        assertEquals(2, tunnel.started.size, "${tunnel.started}")
    }

    @Test fun `rotate at start writes a valid server before the first start`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel) {
            it.prefs.set(TunnelRotateStartPref, true)
            it.prefs.set(TunnelOnPref, true)
        }
        lib.tunnelControl.reach { it is TunnelState.Up }
        assertEquals(1, tunnel.started.size)
        assertTrue(tunnel.started.first() in allNames)
        assertEquals(tunnel.started.first(), lib.prefs.prefValue(TunnelProviderCurrentPref))
    }

    @Test fun `files source rotates to another imported file`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel, files = true)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertTrue(lib.tunnelControl.rotate())
        val up = lib.tunnelControl.state.value
        assertTrue(up is TunnelState.Up && up.server != "a", "$up")
        assertEquals(2, tunnel.started.size)
    }

    @Test fun `rotate is false when the tunnel is not up`() = runBlocking {
        val tunnel = FakeTunnel().also { it.failNext = true }
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Failed }
        assertFalse(lib.tunnelControl.rotate())
        assertEquals(listOf("ca-1"), tunnel.started)
    }

    @Test fun `an empty current hostname is written once up and a reordered list does not restart`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        assertEquals("", lib.prefs.prefValue(TunnelProviderCurrentPref))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        withTimeout(5_000) { while (lib.prefs.prefValue(TunnelProviderCurrentPref).isEmpty()) delay(10) }
        assertEquals("ca-1", lib.prefs.prefValue(TunnelProviderCurrentPref))
        lib.prefs.set(TunnelRelaysPref, ProviderRelays(Long.MAX_VALUE / 2, listOf(de1, ca2, ca1)))
        delay(300)
        assertEquals(listOf("ca-1"), tunnel.started)
    }
}
