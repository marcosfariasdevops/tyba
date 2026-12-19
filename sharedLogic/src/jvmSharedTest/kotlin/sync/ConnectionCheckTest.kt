package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConnectionCheckTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private fun ka(a: String) = KnownAddress(a, AddressSource.FOUND)
    private fun ok(a: String) = Probe(a, Reach.REACHABLE, 1)

    private class Fixture(val addresses: Map<String, List<KnownAddress>>, dispatcher: CoroutineDispatcher, val failing: Boolean = false) {
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val gates = ConcurrentHashMap<String, CompletableDeferred<Probe>>()
        val calls = ConcurrentHashMap<String, Int>()
        val check = ConnectionCheck(
            scope,
            { addresses[it].orEmpty() },
            { a ->
                // why: the gate is taken before the call is counted, so a test that saw the call knows which gate the call waits on
                val g = gate(a)
                calls.merge(a, 1, Int::plus)
                if (failing) throw IllegalStateException("boom")
                g.await()
            },
        )

        // why: each call of a round gets its own gate, so a cancelled waiter does not hold the next round
        fun gate(a: String): CompletableDeferred<Probe> = gates.computeIfAbsent(a) { CompletableDeferred() }
        fun renew(a: String) {
            gates[a] = CompletableDeferred()
        }
        suspend fun until(cond: (CheckState) -> Boolean) = withTimeout(5_000) { check.state.first(cond) }
        suspend fun calledTimes(a: String, n: Int) = withTimeout(5_000) { while ((calls[a] ?: 0) < n) delay(10) }
        fun close() = scope.cancel()
    }

    private fun run(addresses: Map<String, List<KnownAddress>>, failing: Boolean = false, body: suspend Fixture.() -> Unit) = runBlocking {
        val f = Fixture(addresses, threads.dispatcher, failing)
        try {
            f.body()
        } finally {
            f.close()
        }
    }

    @Test fun beforeAnyRoundNothingRuns() = run(emptyMap()) {
        assertEquals(CheckState(), check.state.value)
        assertFalse(check.state.value.running)
    }

    @Test fun aRoundRunsUntilEveryAddressAnswered() = run(mapOf("d" to listOf(ka("a1"), ka("a2")))) {
        check.start(listOf("d"))
        until { it.devices["d"]?.addresses != null }
        assertTrue(check.state.value.running)
        assertNull(check.state.value.devices.getValue("d").probes["a1"])
        gate("a1").complete(ok("a1"))
        until { it.devices.getValue("d").probes["a1"] != null }
        assertTrue(check.state.value.running)
        gate("a2").complete(ok("a2"))
        until { !it.running }
        assertEquals(ok("a1"), check.state.value.devices.getValue("d").probes["a1"])
        assertEquals(ok("a2"), check.state.value.devices.getValue("d").probes["a2"])
    }

    @Test fun aDeviceWithoutAddressesEndsAtOnce() = run(mapOf("d" to emptyList())) {
        check.start(listOf("d"))
        until { it.devices["d"]?.addresses != null }
        assertEquals(emptyList(), check.state.value.devices.getValue("d").addresses)
        assertFalse(check.state.value.running)
    }

    @Test fun restartMidRunForgetsTheRoundBefore() = run(mapOf("d" to listOf(ka("a1")))) {
        check.start(listOf("d"))
        // why: the first round's probe must be running (waiting on its gate) before the restart, or the restart cancels it before it starts
        calledTimes("a1", 1)
        val first = gate("a1")
        renew("a1")
        check.start(listOf("d"))
        calledTimes("a1", 2)
        assertTrue(first.isCompleted.not())
        first.complete(ok("late"))
        assertNull(check.state.value.devices.getValue("d").probes["a1"])
        gate("a1").complete(ok("a1"))
        until { !it.running }
        assertEquals(ok("a1"), check.state.value.devices.getValue("d").probes["a1"])
    }

    @Test fun aSlowProbeHoldsOnlyItsOwnLine() = run(mapOf("d1" to listOf(ka("x")), "d2" to listOf(ka("y")))) {
        check.start(listOf("d1", "d2"))
        gate("x").complete(ok("x"))
        until { it.devices["d1"]?.done == true }
        assertTrue(check.state.value.running)
        assertFalse(check.state.value.devices.getValue("d2").done)
    }

    @Test fun aFailingProbeEndsTheRound() = run(mapOf("d" to listOf(ka("a1"))), failing = true) {
        check.start(listOf("d"))
        until { !it.running && it.devices["d"]?.addresses != null }
        assertEquals(Reach.NO_ROUTE, assertNotNull(check.state.value.devices.getValue("d").probes.getValue("a1")).reach)
    }

    @Test fun resultsAreKeptPerDeviceAndAddress() = run(mapOf("ab" to listOf(ka("c:1")), "a" to listOf(ka("bc:1")))) {
        check.start(listOf("ab", "a"))
        gate("c:1").complete(ok("c:1"))
        gate("bc:1").complete(Probe("bc:1", Reach.REFUSED))
        until { !it.running && it.devices.size == 2 && it.devices.values.all { d -> d.addresses != null } }
        assertEquals(ok("c:1"), check.state.value.devices.getValue("ab").probes["c:1"])
        assertEquals(Reach.REFUSED, assertNotNull(check.state.value.devices.getValue("a").probes.getValue("bc:1")).reach)
        assertNull(check.state.value.devices.getValue("a").probes["c:1"])
    }

    @Test fun aTypedProbeRunsAndClears() = run(emptyMap()) {
        check.probe(" 1.2.3.4:5 ")
        assertEquals(TypedProbe("1.2.3.4:5"), check.state.value.typed)
        gate("1.2.3.4:5").complete(ok("1.2.3.4:5"))
        until { it.typed?.result != null }
        check.clearTyped()
        assertNull(check.state.value.typed)

        val first = gate("9.9.9.9:1")
        check.probe("9.9.9.9:1")
        calledTimes("9.9.9.9:1", 1)
        check.probe("8.8.8.8:1")
        first.complete(ok("9.9.9.9:1"))
        assertEquals(TypedProbe("8.8.8.8:1"), check.state.value.typed)
        gate("8.8.8.8:1").complete(ok("8.8.8.8:1"))
        until { it.typed?.result != null }
        assertEquals("8.8.8.8:1", checkNotNull(check.state.value.typed).address)
    }
}
