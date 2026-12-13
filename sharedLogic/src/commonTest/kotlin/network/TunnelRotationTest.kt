package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

    @AfterTest fun reset() {
        AppNetwork.apply(NetworkSettings())
        AppNetwork.tunnelHooks = null
    }

    private fun conf(host: String) = "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = $host:51820\n"

    private suspend fun lib(tunnel: FakeTunnel, files: Boolean = false, before: suspend (Library) -> Unit = {}): Library {
        val http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) })
        val lib = Library(testDatabase(), http = http, tunnel = tunnel)
        lib.set(TunnelProviderPref, account)
        lib.set(TunnelRelaysPref, ProviderRelays(Long.MAX_VALUE / 2, listOf(ca1, ca2, de1)))
        lib.set(TunnelSourcePref, if (files) TunnelSource.FILES else TunnelSource.PROVIDER)
        if (files) listOf("a", "b", "c").forEach { lib.importTunnelServer("$it.conf", conf("$it.example")) }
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
        lib.set(TunnelRotateVideoPref, true)
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.tunnelControl.beforeNewVideo()
        val up = lib.tunnelControl.state.value
        assertTrue(up is TunnelState.Up && up.server != "ca-1", "$up")
        assertEquals(2, tunnel.started.size)
        assertEquals(up.server, lib.prefValue(TunnelProviderCurrentPref))
    }

    @Test fun `with rotate on each video off nothing starts`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.tunnelControl.beforeNewVideo()
        delay(200)
        assertEquals(listOf("ca-1"), tunnel.started)
    }

    @Test fun `rotation stays inside the filter`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel) { it.set(TunnelFilterPref, ServerFilter("ca")) }
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Up }
        // why: once up, the control writes the current hostname itself; a rotate before that write races it and the write can put the old server back
        withTimeout(5_000) { lib.pref(TunnelProviderCurrentPref).first { it.isNotEmpty() } }
        repeat(6) { assertTrue(lib.tunnelControl.rotate()) }
        assertTrue(tunnel.started.size >= 7)
        assertFalse("de-1" in tunnel.started, "${tunnel.started}")
    }

    @Test fun `a rotate the moment the tunnel is up is not undone by the current server write`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Up }
        assertTrue(lib.tunnelControl.rotate())
        val up = lib.tunnelControl.state.value
        assertTrue(up is TunnelState.Up && up.server != "ca-1", "$up")
        // why: a late write of the first server would put it back and restart the tunnel on it
        delay(300)
        assertEquals(2, tunnel.started.size, "${tunnel.started}")
        assertEquals(up.server, lib.prefValue(TunnelProviderCurrentPref))
    }

    @Test fun `the timed switch waits for playback to stop`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel) { it.set(TunnelRotateMinutesPref, 1) }
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.tunnelControl.playbackActive(true)
        delay(300)
        assertEquals(listOf("ca-1"), tunnel.started)
        lib.tunnelControl.playbackActive(false)
        withTimeout(5_000) { while (tunnel.started.size < 2) delay(10) }
        assertNotEquals("ca-1", tunnel.started[1])
    }

    @Test fun `rotate at start writes a valid server before the first start`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel) {
            it.set(TunnelRotateStartPref, true)
            it.set(TunnelOnPref, true)
        }
        lib.tunnelControl.reach { it is TunnelState.Up }
        assertEquals(1, tunnel.started.size)
        assertTrue(tunnel.started.first() in allNames)
        assertEquals(tunnel.started.first(), lib.prefValue(TunnelProviderCurrentPref))
    }

    @Test fun `files source rotates to another imported file`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel, files = true)
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertTrue(lib.tunnelControl.rotate())
        val up = lib.tunnelControl.state.value
        assertTrue(up is TunnelState.Up && up.server != "a", "$up")
        assertEquals(2, tunnel.started.size)
    }

    @Test fun `rotate is false when the tunnel is not up`() = runBlocking {
        val tunnel = FakeTunnel().also { it.failNext = true }
        val lib = lib(tunnel)
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Failed }
        assertFalse(lib.tunnelControl.rotate())
        assertEquals(listOf("ca-1"), tunnel.started)
    }

    @Test fun `an empty current hostname is written once up and a reordered list does not restart`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        assertEquals("", lib.prefValue(TunnelProviderCurrentPref))
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        withTimeout(5_000) { while (lib.prefValue(TunnelProviderCurrentPref).isEmpty()) delay(10) }
        assertEquals("ca-1", lib.prefValue(TunnelProviderCurrentPref))
        lib.set(TunnelRelaysPref, ProviderRelays(Long.MAX_VALUE / 2, listOf(de1, ca2, ca1)))
        delay(300)
        assertEquals(listOf("ca-1"), tunnel.started)
    }
}
