package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TorrentAccessTest {
    private val direct = NetworkSettings()
    private val socks = NetworkSettings(ProxySetting(ProxyType.SOCKS, "proxy.test", 1080, "u", "p"))
    private val http = NetworkSettings(ProxySetting(ProxyType.HTTP, "proxy.test", 8080))
    private val resolver = NetworkSettings(doh = DohProvider.QUAD9)
    private val tunnel = direct.copy(tunnel = TunnelRoute(4000, "tyba", "secret"))
    private val tunnelDown = socks.copy(tunnel = TunnelRoute(null))

    private fun access(network: NetworkSettings, metered: Boolean = false, wifiOnly: Boolean = true, routedOnly: Boolean = false) = torrentAccess(network, metered, wifiOnly, routedOnly)

    private fun way(network: NetworkSettings) = torrentWay(access(network), network)

    @Test fun aDirectNetworkIsOpenUnlessARouteIsAskedFor() {
        assertEquals(TorrentAccess.OPEN, access(direct))
        assertEquals(TorrentAccess.NEEDS_ROUTE, access(direct, routedOnly = true))
    }

    @Test fun aResolverIsNoRouteThatHidesTheAddress() {
        assertEquals(TorrentAccess.THROUGH_RESOLVER, access(resolver))
        assertEquals(TorrentAccess.NEEDS_ROUTE, access(resolver, routedOnly = true))
    }

    @Test fun aProxyOrATunnelIsNamedByWhatCarriesTheTraffic() {
        for (network in listOf(socks, http)) assertEquals(TorrentAccess.THROUGH_PROXY, access(network, routedOnly = true))
        assertEquals(TorrentAccess.THROUGH_TUNNEL, access(tunnel, routedOnly = true))
    }

    @Test fun aTunnelThatIsDownBlocksEvenWithAProxySet() {
        assertEquals(TorrentAccess.ROUTE_DOWN, access(tunnelDown))
        assertEquals(TorrentWay.By(TorrentRoute.Blocked), way(tunnelDown))
    }

    @Test fun aMeteredNetworkBlocksOnlyWhileTorrentsWaitForWifi() {
        assertEquals(TorrentAccess.NEEDS_WIFI, access(tunnel, metered = true))
        assertEquals(TorrentAccess.OPEN, access(direct, metered = true, wifiOnly = false))
    }

    @Test fun everyBlockedAccessBlocksTheWay() {
        for (access in TorrentAccess.entries.filter { it.blocked }) assertEquals(TorrentWay.By(TorrentRoute.Blocked), torrentWay(access, direct))
        assertEquals(setOf(TorrentAccess.OPEN, TorrentAccess.THROUGH_TUNNEL, TorrentAccess.THROUGH_PROXY, TorrentAccess.THROUGH_RESOLVER), TorrentAccess.entries.filterNot { it.blocked }.toSet())
    }

    @Test fun eachNetworkHasItsWay() {
        assertEquals(TorrentWay.By(TorrentRoute.Direct), way(direct))
        assertEquals(TorrentWay.By(TorrentRoute.Proxy("proxy.test", 1080, "u", "p")), way(socks))
        assertEquals(TorrentWay.By(TorrentRoute.Proxy("127.0.0.1", 4000, "tyba", "secret", carriesUdp = true)), way(tunnel))
        assertEquals(TorrentWay.Bridge(http), way(http))
        assertEquals(TorrentWay.Bridge(resolver), way(resolver))
    }

    @Test fun aTorrentsContentAndTheLoginStayOutOfTheirText() {
        val texts = listOf(TorrentSource.Link("magnet:secret"), TorrentFile("secret.mkv", 1), TorrentRoute.Proxy("h", 1, "secret", "secret"))
        for (it in texts) assertFalse("secret" in "$it", "$it")
    }
}
