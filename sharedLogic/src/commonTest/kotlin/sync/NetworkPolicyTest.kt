package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkPolicyTest {
    private fun verdict(
        policy: SyncNetworkPolicy = SyncNetworkPolicy.AUTOMATIC,
        wifis: List<String> = emptyList(),
        vpnToo: Boolean = true,
        net: SyncNetwork = SyncNetwork(),
        onScreen: Boolean = false,
    ) = networkVerdict(policy, wifis, vpnToo, net, onScreen)

    @Test fun batterySaverStopsSyncOffScreenOnly() {
        val saver = SyncNetwork(powerSave = true)
        assertEquals(NetworkVerdict.NONE, verdict(SyncNetworkPolicy.ALWAYS, net = saver, onScreen = false))
        assertEquals(NetworkVerdict.ALL, verdict(SyncNetworkPolicy.ALWAYS, net = saver, onScreen = true))
    }

    @Test fun alwaysIgnoresTheNetwork() =
        assertEquals(NetworkVerdict.ALL, verdict(SyncNetworkPolicy.ALWAYS, net = SyncNetwork(connected = false, unmetered = false)))

    @Test fun automaticSyncsOnUnmetered() = assertEquals(NetworkVerdict.ALL, verdict(net = SyncNetwork(unmetered = true)))

    @Test fun automaticOverAVpnDialsOnlyManualAddresses() =
        assertEquals(NetworkVerdict.MANUAL_ONLY, verdict(net = SyncNetwork(unmetered = false, vpn = true)))

    @Test fun automaticOnMobileDataStops() = assertEquals(NetworkVerdict.NONE, verdict(net = SyncNetwork(unmetered = false)))

    @Test fun aListedWifiSyncs() =
        assertEquals(NetworkVerdict.ALL, verdict(SyncNetworkPolicy.WIFI_LIST, listOf("home"), net = SyncNetwork(unmetered = false, wifi = "home")))

    @Test fun anUnlistedWifiStopsUnlessVpnIsAllowed() {
        val other = SyncNetwork(wifi = "cafe")
        assertEquals(NetworkVerdict.NONE, verdict(SyncNetworkPolicy.WIFI_LIST, listOf("home"), net = other))
        val vpn = SyncNetwork(wifi = "cafe", vpn = true)
        assertEquals(NetworkVerdict.MANUAL_ONLY, verdict(SyncNetworkPolicy.WIFI_LIST, listOf("home"), vpnToo = true, net = vpn))
        assertEquals(NetworkVerdict.NONE, verdict(SyncNetworkPolicy.WIFI_LIST, listOf("home"), vpnToo = false, net = vpn))
    }

    @Test fun noNetworkStops() = assertEquals(NetworkVerdict.NONE, verdict(net = SyncNetwork(connected = false)))

    @Test fun theDesktopDefaultAllowsAll() = assertEquals(NetworkVerdict.ALL, verdict(onScreen = true))

    @Test fun theWifiListRoundTrips() {
        val names = listOf("home", "a \"quoted\" one")
        assertEquals(names, SyncWifiNetworksPref.decode(SyncWifiNetworksPref.encode(names)))
    }
}
