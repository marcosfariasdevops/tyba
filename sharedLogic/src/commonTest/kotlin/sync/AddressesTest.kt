package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals

private fun ip(s: String) = InetAddress.getByName(s)

class AddressesTest {
    private val wifi = LocalNet(ip("192.168.1.20"), 24, vpn = false)
    private val tunnel = LocalNet(ip("10.2.0.2"), 32, vpn = true)
    private val tailnet = LocalNet(ip("100.64.0.5"), 10, vpn = true)

    @Test fun theSharedLanComesFirstAndAVpnSubnetLast() {
        val ranked = rankHosts(listOf(ip("100.64.0.9"), ip("10.8.0.3"), ip("192.168.1.30")), listOf(wifi, tailnet))
        assertEquals(listOf("192.168.1.30", "10.8.0.3", "100.64.0.9"), ranked.map { it.hostAddress })
    }

    @Test fun anAddressThisDeviceHasItselfIsDropped() {
        val ranked = rankHosts(listOf(ip("10.2.0.2"), ip("192.168.1.30")), listOf(wifi, tunnel))
        assertEquals(listOf("192.168.1.30"), ranked.map { it.hostAddress })
    }

    @Test fun qemuUserNetworkingAddressesAreFlagged() {
        assertEquals(listOf(true, false, false), listOf("10.0.2.15", "10.0.3.15", "192.168.1.5").map { isQemuNat(ip(it)) })
    }

    @Test fun prefixesThatEndMidByteAreMatched() {
        val lan = LocalNet(ip("172.16.5.1"), 20, vpn = false)
        val ranked = rankHosts(listOf(ip("8.8.8.8"), ip("172.16.20.1"), ip("172.16.10.1")), listOf(lan))
        assertEquals(listOf("172.16.10.1", "172.16.20.1", "8.8.8.8"), ranked.map { it.hostAddress })
    }
}
