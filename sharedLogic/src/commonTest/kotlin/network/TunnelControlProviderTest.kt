package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TunnelControlProviderTest {
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private val account = WindscribeAccount(key, listOf("10.0.0.2/32"), key, 1443, listOf("10.255.255.1"))
    private val ca1 = ProviderServer("ca-1", "ca", "Canada", "Toronto", key, "1.1.1.1")
    private val ca2 = ProviderServer("ca-2", "ca", "Canada", "Toronto", key, "1.1.1.2")
    private val de1 = ProviderServer("de-1", "de", "Germany", "Berlin", key, "2.2.2.1")
    private val relays = ProviderRelays(Long.MAX_VALUE / 2, listOf(ca1, ca2, de1))

    @AfterTest fun reset() {
        AppNetwork.apply(NetworkSettings())
        AppNetwork.tunnelHooks = null
    }

    private suspend fun lib(tunnel: FakeTunnel, files: Boolean = false): Library {
        val http = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) })
        val lib = Library(testDatabase(), http = http, tunnel = tunnel)
        lib.prefs.set(TunnelProviderPref, account)
        lib.prefs.set(TunnelRelaysPref, relays)
        lib.prefs.set(TunnelSourcePref, if (files) TunnelSource.FILES else TunnelSource.PROVIDER)
        lib.tunnelControl.start()
        return lib
    }

    private suspend fun TunnelControl.reach(match: (TunnelState) -> Boolean) = withTimeout(10_000) { state.first(match) }

    @Test fun `provider source is up on the first server with the account config`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        val peer = tunnel.configs.last().peer
        assertEquals("1.1.1.1", peer.endpointHost)
        assertEquals(1443, peer.endpointPort)
        assertEquals(key, peer.presharedKey)
    }

    @Test fun `a filter moves the tunnel to a server inside it`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.prefs.set(TunnelFilterPref, ServerFilter("de"))
        lib.tunnelControl.reach { it == TunnelState.Up("de-1") }
        assertEquals(listOf("ca-1", "de-1"), tunnel.started)
    }

    @Test fun `a block moves round robin and stores the hostname`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        for (expected in listOf("ca-2", "de-1", "ca-1")) {
            lib.tunnelControl.switchAfterBlock()
            assertEquals(TunnelState.Up(expected), lib.tunnelControl.state.value)
            assertEquals(expected, lib.prefs.prefValue(TunnelProviderCurrentPref))
        }
    }

    @Test fun `a filter that matches nothing fails closed`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.prefs.set(TunnelFilterPref, ServerFilter("fr"))
        val failed = lib.tunnelControl.reach { it is TunnelState.Failed }
        assertEquals(null, assertIs<TunnelState.Failed>(failed).server)
        assertEquals(TunnelRoute(null), lib.tunnelControl.route.value)
        assertTrue(lib.prefs.prefValue(TunnelOnPref))
    }

    @Test fun `a reordered relay list does not restart the tunnel`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.prefs.set(TunnelProviderCurrentPref, "ca-1")
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        lib.prefs.set(TunnelRelaysPref, ProviderRelays(Long.MAX_VALUE / 2, listOf(de1, ca2, ca1)))
        delay(300)
        assertEquals(listOf("ca-1"), tunnel.started)
    }

    @Test fun `files source ignores the provider until the source changes`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel, files = true)
        lib.tunnelControl.importServer("a.conf", "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = a.example:51820\n")
        lib.tunnelControl.importServer("b.conf", "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = b.example:51820\n")
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        lib.prefs.set(TunnelSourcePref, TunnelSource.PROVIDER)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        assertEquals(listOf("a", "ca-1"), tunnel.started)
    }

    @Test fun `canSwitch needs two candidates`() = runBlocking {
        val lib = lib(FakeTunnel())
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("ca-1") }
        assertTrue(lib.tunnelControl.canSwitch)
        lib.prefs.set(TunnelFilterPref, ServerFilter("de"))
        lib.tunnelControl.reach { it == TunnelState.Up("de-1") }
        assertFalse(lib.tunnelControl.canSwitch)
        assertEquals(1, lib.tunnelControl.providerCandidates().size)
    }

    @Test fun `removing the last file keeps the tunnel on with a provider source`() = runBlocking {
        val lib = lib(FakeTunnel())
        lib.tunnelControl.importServer("a.conf", "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = a.example:51820\n")
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.removeServer("a")
        assertTrue(lib.prefs.prefValue(TunnelOnPref))
    }
}
