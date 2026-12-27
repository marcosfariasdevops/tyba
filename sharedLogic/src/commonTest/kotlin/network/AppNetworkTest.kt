package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** [AppNetwork] over the engine its platform gives it (ADR 0002): each network keeps its own settings and asks only its own engine. */
class AppNetworkTest {
    private val engine = FakeNetworkEngine()
    private val network = AppNetwork { engine }

    @Test fun eachNetworkKeepsItsOwnSettings() {
        val other = AppNetwork { FakeNetworkEngine() }
        network.apply(NetworkSettings(doh = DohProvider.QUAD9))
        assertEquals(DohProvider.OFF, other.settings.doh)
    }

    @Test fun applyGivesTheEngineTheResolverFirstThenDropsIdleConnectionsOncePerChange() {
        val next = NetworkSettings(doh = DohProvider.CLOUDFLARE)
        network.apply(next)
        network.apply(next)
        assertEquals(listOf(next), engine.reconfigured)
        assertEquals(1, engine.evictions)
        assertEquals(next, network.settings)
        assertEquals(next, network.changes.value)
    }

    @Test fun clientsComeFromTheEngineOnTheirRoute() {
        network.httpClient(publicOnlyDns = true)
        network.outsideTunnelHttp
        assertEquals(listOf(FakeNetworkEngine.Client(Route.APP, true), FakeNetworkEngine.Client(Route.OUTSIDE_TUNNEL, false)), engine.clients)
    }

    @Test fun dialLikeAppFailsClosedWhileTheTunnelIsDownElseDialsThroughTheEngine() = runTest {
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        assertFailsWith<TunnelDownException> { network.dialLikeApp("example.org", 443) }
        assertTrue(engine.dialed.isEmpty())
        network.apply(NetworkSettings())
        assertFailsWith<IOException> { network.dialLikeApp("example.org", 443) }
        assertEquals(listOf(FakeNetworkEngine.Dial("example.org", 443, publicOnly = false)), engine.dialed)
    }

    @Test fun lookupAsksTheEngine() {
        engine.addresses["example.org"] = listOf(IpAddress(byteArrayOf(93, -72, -40, 34)))
        assertEquals("93.184.216.34", network.lookup("example.org").single().hostAddress)
    }

    @Test fun theGraphBuildsOneNetworkOverThePlatformEngineAndTheStoredSettingsApplyToIt() = runTest {
        val graph = testGraph(networkEngine = { engine })
        assertSame(graph.network, graph.get<AppNetwork>())
        graph.networkPreferences.pickDohService(DohService.QUAD9)
        graph.networkPreferences.applyStored()
        assertEquals(DohProvider.QUAD9, graph.network.settings.doh)
        assertEquals(DohProvider.QUAD9, engine.reconfigured.last().doh)
    }
}
