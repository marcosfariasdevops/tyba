package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class TunnelControlTest {
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private fun conf(host: String) = "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = $host:51820\n"

    @AfterTest fun reset() {
        AppNetwork.apply(NetworkSettings())
        AppNetwork.tunnelHooks = null
    }

    private fun lib(tunnel: Tunnel?) = Library(testDatabase(), tunnel = tunnel).also { it.tunnelControl.start() }

    private suspend fun TunnelControl.reach(match: (TunnelState) -> Boolean) = withTimeout(10_000) { state.first(match) }

    @Test fun `on with two servers is up on the first, and a block moves round robin`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        assertEquals(TunnelImport.Added("a"), lib.tunnelControl.importServer("a.conf", conf("a.example")))
        assertEquals(TunnelImport.Added("b"), lib.tunnelControl.importServer("b.conf", conf("b.example")))
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(1080, lib.tunnelControl.route.value?.port)
        lib.tunnelControl.switchAfterBlock()
        assertEquals(TunnelState.Up("b"), lib.tunnelControl.state.value)
        lib.tunnelControl.switchAfterBlock()
        assertEquals(TunnelState.Up("a"), lib.tunnelControl.state.value)
        assertEquals(listOf("a", "b", "a"), tunnel.started)
    }

    @Test fun `adding another server leaves a running tunnel alone`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        lib.tunnelControl.importServer("b.conf", conf("b.example"))
        delay(300)
        assertEquals(listOf("a"), tunnel.started)
    }

    @Test fun `a start that fails is Failed with no port`() = runBlocking {
        val tunnel = FakeTunnel().also { it.failNext = true }
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.set(TunnelOnPref, true)
        val failed = lib.tunnelControl.reach { it is TunnelState.Failed }
        assertEquals("a", assertIs<TunnelState.Failed>(failed).server)
        assertNull(lib.tunnelControl.route.value?.port)
        assertEquals(TunnelRoute(null), lib.tunnelControl.route.value)
    }

    @Test fun `removing the current server keeps the index valid`() = runBlocking {
        val lib = lib(FakeTunnel())
        listOf("a", "b", "c").forEach { lib.tunnelControl.importServer("$it.conf", conf("$it.example")) }
        lib.set(TunnelCurrentPref, 2)
        lib.tunnelControl.removeServer("a")
        assertEquals(1, lib.prefValue(TunnelCurrentPref))
        lib.tunnelControl.removeServer("c")
        assertEquals(0, lib.prefValue(TunnelCurrentPref))
        assertEquals(listOf("b"), lib.prefValue(TunnelServersPref).map { it.name })
        lib.set(TunnelOnPref, true)
        lib.tunnelControl.removeServer("b")
        assertEquals(false, lib.prefValue(TunnelOnPref))
    }

    @Test fun `without a client the tunnel is unavailable`() = runBlocking {
        val lib = lib(null)
        assertEquals(TunnelState.Unavailable, lib.tunnelControl.state.value)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.set(TunnelOnPref, true)
        // why: the state is Unavailable from the start, so only the route tells that the tunnel being on was seen
        withTimeout(10_000) { lib.tunnelControl.route.first { it != null } }
        assertEquals(TunnelState.Unavailable, lib.tunnelControl.state.value)
        assertEquals(TunnelRoute(null), lib.tunnelControl.route.value)
    }

    @Test fun `the three keys are in no backup section`() {
        listOf(TunnelOnPref, TunnelServersPref, TunnelCurrentPref).forEach { assertNull(backupSectionOf(it.key), it.key) }
    }

    @Test fun `an invalid import stores nothing`() = runBlocking {
        val lib = lib(FakeTunnel())
        assertEquals(TunnelImport.Invalid(ConfigProblem.NO_PEER), lib.tunnelControl.importServer("a.conf", "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n"))
        assertEquals(emptyList(), lib.prefValue(TunnelServersPref))
    }
}
