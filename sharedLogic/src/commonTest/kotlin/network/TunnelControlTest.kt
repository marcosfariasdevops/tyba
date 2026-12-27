package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs what is dispatched during [holding] only once [release] is called, as a thread that gets no processor would. */
private class LateDispatcher(private val inner: CoroutineDispatcher) : CoroutineDispatcher() {
    private val held = copyOnWriteList<Pair<CoroutineContext, Runnable>>()

    @Volatile private var isHolding = false

    val holds get() = held.isNotEmpty()

    fun holding(block: () -> Unit) {
        isHolding = true
        block()
        isHolding = false
    }

    fun release() = held.forEach { (context, task) -> inner.dispatch(context, task) }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (isHolding) held += context to block else inner.dispatch(context, block)
    }
}

class TunnelControlTest {
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private fun conf(host: String) = "[Interface]\nPrivateKey = $key\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $key\nEndpoint = $host:51820\n"

    private fun lib(tunnel: Tunnel?, startup: Job? = null, graph: TestGraph = TestGraph(testDatabase(), tunnel = tunnel)) = graph.also {
        it.network.startup = startup
        it.tunnelControl.start()
    }

    private suspend fun TunnelControl.reach(match: (TunnelState) -> Boolean) = withTimeout(10_000) { state.first(match) }

    @Test fun `on with two servers is up on the first, and a block moves round robin`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        assertEquals(TunnelImport.Added("a"), lib.tunnelControl.importServer("a.conf", conf("a.example")))
        assertEquals(TunnelImport.Added("b"), lib.tunnelControl.importServer("b.conf", conf("b.example")))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(1080, lib.tunnelControl.route.value?.port)
        lib.tunnelControl.switchAfterBlock()
        assertEquals(TunnelState.Up("b"), lib.tunnelControl.state.value)
        lib.tunnelControl.switchAfterBlock()
        assertEquals(TunnelState.Up("a"), lib.tunnelControl.state.value)
        assertEquals(listOf("a", "b", "a"), tunnel.started)
    }

    // why: the server's address is looked up as the tunnel starts, so it must go to the stored resolver, never the system's
    @Test fun `the tunnel starts only once the stored settings apply`() = runBlocking {
        val tunnel = FakeTunnel()
        val startup = Job()
        val lib = lib(tunnel, startup)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Connecting("a") }
        delay(300)
        assertEquals(emptyList(), tunnel.started)
        startup.complete()
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(listOf("a"), tunnel.started)
    }

    @Test fun `stored settings that cannot be read end the tunnel Failed, and it never starts`() = runBlocking {
        val tunnel = FakeTunnel()
        val startup = Job()
        val lib = lib(tunnel, startup)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Connecting("a") }
        startup.cancel()
        val failed = lib.tunnelControl.reach { it is TunnelState.Failed }
        assertEquals("a", assertIs<TunnelState.Failed>(failed).server)
        assertEquals(emptyList(), tunnel.started)
    }

    @Test fun `adding another server leaves a running tunnel alone`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        lib.tunnelControl.importServer("b.conf", conf("b.example"))
        delay(300)
        assertEquals(listOf("a"), tunnel.started)
    }

    @Test fun `a restart starts the same server again, and nothing while the tunnel is off`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.tunnelControl.restart()
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(listOf("a"), tunnel.started)
        lib.tunnelControl.restart()
        withTimeout(10_000) { while (tunnel.started.size < 2) delay(10) }
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(listOf("a", "a"), tunnel.started)
    }

    // why: a slow thread can hand on the news of a restart after the tunnel it was not meant for has started
    @Test fun `a restart asked while the tunnel is off does not start it twice when its news comes late`() = runBlocking {
        TestThreads().use { threads ->
            val late = LateDispatcher(threads.dispatcher)
            val tunnel = FakeTunnel()
            val lib = lib(tunnel, graph = TestGraph(testDatabase(), tunnel = tunnel, scope = CoroutineScope(SupervisorJob() + late)))
            lib.tunnelControl.importServer("a.conf", conf("a.example"))
            withTimeout(10_000) {
                while (!late.holds) {
                    late.holding { lib.tunnelControl.restart() }
                    delay(10)
                }
            }
            lib.prefs.set(TunnelOnPref, true)
            // why: a control that waits for the news before it starts is right too, so the news comes in any case
            withTimeoutOrNull(500) { while (tunnel.started.isEmpty()) delay(5) }
            late.release()
            lib.tunnelControl.reach { it == TunnelState.Up("a") }
            delay(300)
            assertEquals(listOf("a"), tunnel.started)
            lib.stop()
        }
    }

    @Test fun `a tunnel that is up and gets its sockets back does not start again after a pause, and one that does not starts anew`() = runBlocking {
        val tunnel = FakeTunnel()
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        val before = lib.tunnelControl.restartsAsked

        lib.tunnelControl.goOn { true }
        assertEquals(before, lib.tunnelControl.restartsAsked)

        lib.tunnelControl.goOn { false }
        withTimeout(10_000) { while (tunnel.started.size < 2) delay(10) }
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(listOf("a", "a"), tunnel.started)
    }

    // why: the tunnel is off a moment before the network drops its route, and a request in between must not wait for a tunnel that never comes
    @Test fun `a request that finds the route of a tunnel switched off goes on once the network drops it`() = runBlocking {
        val lib = lib(FakeTunnel())
        lib.network.tunnelHooks = lib.tunnelControl
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        lib.network.apply(NetworkSettings(tunnel = lib.tunnelControl.route.value))
        lib.prefs.set(TunnelOnPref, false)
        withTimeout(10_000) { lib.tunnelControl.route.first { it == null } }

        val request = async(start = CoroutineStart.UNDISPATCHED) { lib.network.ensureTunnel() }
        delay(300)
        assertTrue(request.isActive)
        lib.network.apply(NetworkSettings())

        withTimeout(5_000) { request.await() }
    }

    // why: the time a suspended app loses can end a start by itself, and then no tunnel runs whose sockets could open again
    @Test fun `a tunnel that failed starts again after a pause`() = runBlocking {
        val tunnel = FakeTunnel().also { it.failNext = true }
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.reach { it is TunnelState.Failed }

        lib.tunnelControl.goOn { true }

        assertEquals(TunnelState.Up("a"), lib.tunnelControl.reach { it is TunnelState.Up })
    }

    @Test fun `a tunnel that was still starting starts again after a pause`() = runBlocking {
        val tunnel = FakeTunnel().also { it.hangNext = true }
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        withTimeout(10_000) { while (tunnel.started.isEmpty()) delay(10) }

        lib.tunnelControl.goOn { true }

        lib.tunnelControl.reach { it == TunnelState.Up("a") }
        assertEquals(listOf("a", "a"), tunnel.started)
    }

    @Test fun `a pause changes nothing while the tunnel is off`() = runBlocking {
        val lib = lib(FakeTunnel())
        val before = lib.tunnelControl.restartsAsked

        lib.tunnelControl.goOn { error("no tunnel runs") }

        assertEquals(before, lib.tunnelControl.restartsAsked)
    }

    @Test fun `a start that fails is Failed with no port`() = runBlocking {
        val tunnel = FakeTunnel().also { it.failNext = true }
        val lib = lib(tunnel)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
        val failed = lib.tunnelControl.reach { it is TunnelState.Failed }
        assertEquals("a", assertIs<TunnelState.Failed>(failed).server)
        assertNull(lib.tunnelControl.route.value?.port)
        assertEquals(TunnelRoute(null), lib.tunnelControl.route.value)
    }

    @Test fun `removing the current server keeps the index valid`() = runBlocking {
        val lib = lib(FakeTunnel())
        listOf("a", "b", "c").forEach { lib.tunnelControl.importServer("$it.conf", conf("$it.example")) }
        lib.prefs.set(TunnelCurrentPref, 2)
        lib.tunnelControl.removeServer("a")
        assertEquals(1, lib.prefs.prefValue(TunnelCurrentPref))
        lib.tunnelControl.removeServer("c")
        assertEquals(0, lib.prefs.prefValue(TunnelCurrentPref))
        assertEquals(listOf("b"), lib.prefs.prefValue(TunnelServersPref).map { it.name })
        lib.prefs.set(TunnelOnPref, true)
        lib.tunnelControl.removeServer("b")
        assertEquals(false, lib.prefs.prefValue(TunnelOnPref))
    }

    @Test fun `without a client the tunnel is unavailable`() = runBlocking {
        val lib = lib(null)
        assertEquals(TunnelState.Unavailable, lib.tunnelControl.state.value)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        lib.prefs.set(TunnelOnPref, true)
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
        assertEquals(emptyList(), lib.prefs.prefValue(TunnelServersPref))
    }

    @Test fun `a server the secret store cannot take is not stored and says why`() = runBlocking {
        val vault = FakeSecretVault()
        val lib = TestGraph(testDatabase(), tunnel = FakeTunnel(), secretVault = vault)
        lib.tunnelControl.importServer("a.conf", conf("a.example"))
        vault.available = false
        vault.failure = SecretFailure.NOT_ENTITLED
        assertEquals(TunnelImport.NotStored(SecretFailure.NOT_ENTITLED), lib.tunnelControl.importServer("b.conf", conf("b.example")))
        vault.available = true
        assertEquals(listOf("a"), lib.prefs.prefValue(TunnelServersPref).map { it.name })
    }
}
