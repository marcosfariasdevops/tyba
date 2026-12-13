package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals

// why: the classifiers moved from java.net.InetAddress to the common IpAddress (#714); these are the InetAddress versions they replaced, kept as the oracle
private fun oldIsPublicAddress(a: InetAddress): Boolean {
    if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isSiteLocalAddress || a.isLinkLocalAddress || a.isMulticastAddress) return false
    val b = a.address
    return when (a) {
        is Inet4Address -> {
            val x = b[0].toInt() and 0xff
            val y = b[1].toInt() and 0xff
            val z = b[2].toInt() and 0xff
            !(x == 0 || x >= 224 || (x == 100 && y in 64..127) || (x == 198 && y in 18..19) || (x == 192 && y == 0 && z == 0))
        }

        is Inet6Address -> {
            val u = b.map { it.toInt() and 0xff }
            if (u.subList(0, 12).all { it == 0 }) return false
            if (u.subList(0, 6) == listOf(0x00, 0x64, 0xff, 0x9b, 0x00, 0x01)) return false
            if (u.subList(0, 4) == listOf(0x20, 0x01, 0x00, 0x00)) return false
            val nat64 = u[0] == 0x00 && u[1] == 0x64 && u[2] == 0xff && u[3] == 0x9b && u.subList(4, 12).all { it == 0 }
            val embedded = when {
                nat64 -> b.copyOfRange(12, 16)
                u[0] == 0x20 && u[1] == 0x02 -> b.copyOfRange(2, 6)
                else -> null
            }
            if (embedded != null) oldIsPublicAddress(InetAddress.getByAddress(embedded)) else (u[0] and 0xfe) != 0xfc
        }

        else -> false
    }
}

private fun oldContains(net: InetAddress, prefix: Int, host: InetAddress): Boolean {
    val a = net.address
    val b = host.address
    if (a.size != b.size || prefix !in 0..a.size * 8) return false
    val full = prefix / 8
    if ((0 until full).any { a[it] != b[it] }) return false
    val rest = prefix % 8
    if (rest == 0) return true
    val mask = (0xff shl (8 - rest)) and 0xff
    return (a[full].toInt() and mask) == (b[full].toInt() and mask)
}

private fun oldIsQemuNat(host: InetAddress): Boolean {
    val b = host.address
    return b.size == 4 && b[0] == 10.toByte() && b[1] == 0.toByte() && b[2] == 2.toByte()
}

private val VECTORS = listOf(
    // IPv4: public, loopback, unspecified, private, link-local, CGNAT, benchmarking, IETF, multicast, reserved, broadcast, QEMU NAT
    "8.8.8.8", "1.1.1.1", "93.184.215.14", "127.0.0.1", "127.255.0.1", "0.0.0.0", "0.1.2.3", "10.1.2.3", "172.16.0.1", "172.31.255.255", "172.32.0.1",
    "192.168.1.1", "169.254.1.1", "100.63.255.255", "100.64.0.1", "100.100.100.100", "100.127.255.254", "100.128.0.1", "198.17.255.255", "198.18.0.1",
    "198.19.255.1", "198.20.0.1", "192.0.0.8", "192.0.1.1", "224.0.0.251", "239.255.255.250", "240.0.0.1", "255.255.255.255", "10.0.2.15", "10.0.3.15",
    // IPv6: loopback, unspecified, link-local, site-local, ULA, multicast, global, documentation
    "::1", "::", "fe80::1", "febf::1", "fec0::1", "fd7a:115c:a1e0::1", "fc00::1", "fe00::1", "ff02::fb", "2001:db8::1",
    "2606:2800:21f:cb07:6820:80da:af6b:8b2c", "2a01:db8:1:2::5",
    // IPv4-mapped, IPv4-compatible, NAT64 (well-known and local-use), 6to4, Teredo
    "::ffff:192.168.1.1", "::ffff:8.8.8.8", "::ffff:10.0.2.15", "::a00:1", "::808:808", "64:ff9b::a00:1", "64:ff9b::5db8:d70e", "64:ff9b:1::1",
    "2002:a00:1::1", "2002:808:808::1", "2001:0:4136:e378::1", "2001:1::1",
)

class AddressParityTest {
    private val pairs = VECTORS.map { InetAddress.getByName(it).let { a -> a to IpAddress(a.address) } }

    @Test fun theCommonClassifierAgreesWithTheInetAddressOne() {
        pairs.forEach { (old, new) ->
            assertEquals(oldIsPublicAddress(old), isPublicAddress(new), old.hostAddress)
            assertEquals(oldIsQemuNat(old), isQemuNat(new), old.hostAddress)
            assertEquals(old.hostAddress, new.hostAddress)
            assertEquals(old is Inet4Address, new.isIpv4, old.hostAddress)
            assertEquals(old.isSiteLocalAddress, new.isSiteLocal, old.hostAddress)
            assertEquals(old.isLinkLocalAddress, new.isLinkLocal, old.hostAddress)
            assertEquals(old.isLoopbackAddress, new.isLoopback, old.hostAddress)
            assertEquals(old.isAnyLocalAddress, new.isAnyLocal, old.hostAddress)
            assertEquals(old.isMulticastAddress, new.isMulticast, old.hostAddress)
        }
    }

    @Test fun anIpv4MappedAddressIsTheSameAddressBothWays() {
        val mapped = InetAddress.getByName("::ffff:192.168.1.1")
        assertEquals(IpAddress(InetAddress.getByName("192.168.1.1").address), IpAddress(mapped.address))
        val raw = ByteArray(16) { i ->
            if (i == 10 || i == 11) {
                -1
            } else if (i >= 12) {
                8
            } else {
                0
            }
        }
        assertEquals(InetAddress.getByAddress(raw).hostAddress, IpAddress(raw).hostAddress)
    }

    @Test fun prefixMatchingAgreesWithTheInetAddressOne() {
        val nets = listOf("192.168.1.20" to 24, "172.16.5.1" to 20, "10.0.2.15" to 8, "100.64.0.5" to 10, "93.184.215.5" to 0, "2a01:db8:1:2::5" to 64, "fd00::1" to 7, "fe80::1" to 10, "10.2.0.2" to 32, "1.2.3.4" to 33)
        nets.forEach { (net, prefix) ->
            val old = InetAddress.getByName(net)
            val local = LocalNet(IpAddress(old.address), prefix, vpn = false)
            pairs.forEach { (host, new) -> assertEquals(oldContains(old, prefix, host), local.contains(new), "$net/$prefix vs ${host.hostAddress}") }
        }
    }

    @Test fun rankingAgreesWithTheInetAddressOne() {
        val locals = listOf(LocalNet(IpAddress(InetAddress.getByName("192.168.1.20").address), 24, vpn = false), LocalNet(IpAddress(InetAddress.getByName("100.64.0.5").address), 10, vpn = true))
        val ranked = rankHosts(pairs.map { it.second }, locals).map { it.hostAddress }
        val old = pairs.map { it.first }.distinct().filter { h -> h.hostAddress != "192.168.1.20" && h.hostAddress != "100.64.0.5" }.sortedBy { h ->
            when {
                oldContains(InetAddress.getByName("192.168.1.20"), 24, h) -> 0
                oldContains(InetAddress.getByName("100.64.0.5"), 10, h) -> 3
                h.isSiteLocalAddress -> 1
                else -> 2
            }
        }.map { it.hostAddress }
        assertEquals(old, ranked)
    }
}
