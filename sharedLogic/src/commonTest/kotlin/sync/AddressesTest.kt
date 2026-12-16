package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.resolveLiteral
import kotlin.test.Test
import kotlin.test.assertEquals

private fun ip(s: String) = resolveLiteral(s)

class AddressesTest {
    private val wifi = LocalNet(ip("192.168.1.20"), 24, vpn = false)
    private val tunnel = LocalNet(ip("10.2.0.2"), 32, vpn = true)
    private val tailnet = LocalNet(ip("100.64.0.5"), 10, vpn = true)

    @Test fun theSharedLanComesFirstAndAVpnSubnetLast() {
        val ranked = rankHosts(listOf(ip("100.64.0.9"), ip("10.8.0.3"), ip("192.168.1.30")), listOf(wifi, tailnet))
        assertEquals(listOf(ip("192.168.1.30"), ip("10.8.0.3"), ip("100.64.0.9")), ranked)
    }

    @Test fun anAddressThisDeviceHasItselfIsDropped() {
        val ranked = rankHosts(listOf(ip("10.2.0.2"), ip("192.168.1.30")), listOf(wifi, tunnel))
        assertEquals(listOf(ip("192.168.1.30")), ranked)
    }

    @Test fun qemuUserNetworkingAddressesAreFlagged() {
        assertEquals(listOf(true, false, false), listOf("10.0.2.15", "10.0.3.15", "192.168.1.5").map { isQemuNat(ip(it)) })
    }

    @Test fun prefixesThatEndMidByteAreMatched() {
        val lan = LocalNet(ip("172.16.5.1"), 20, vpn = false)
        val ranked = rankHosts(listOf(ip("8.8.8.8"), ip("172.16.20.1"), ip("172.16.10.1")), listOf(lan))
        assertEquals(listOf(ip("172.16.10.1"), ip("172.16.20.1"), ip("8.8.8.8")), ranked)
    }

    @Test fun anIpv4MappedAddressIsItsIpv4Address() {
        val mapped = ByteArray(16).also {
            it[10] = -1
            it[11] = -1
            it[12] = 192.toByte()
            it[13] = 168.toByte()
            it[14] = 1
            it[15] = 30
        }
        assertEquals(ip("192.168.1.30"), IpAddress(mapped))
        assertEquals("192.168.1.30", IpAddress(mapped).hostAddress)
    }

    @Test fun addressesAreWrittenTheWayTheJdkWritesThem() {
        assertEquals("2001:db8:0:0:0:0:0:1", ip("2001:db8::1").hostAddress)
        assertEquals("0:0:0:0:0:0:0:1", ip("::1").hostAddress)
        assertEquals("10.0.2.15", ip("10.0.2.15").hostAddress)
    }
}
