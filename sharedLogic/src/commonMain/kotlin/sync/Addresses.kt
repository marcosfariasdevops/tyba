package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress

/** One address of this device's interfaces with its prefix length; [vpn] when the interface is a tunnel. */
internal data class LocalNet(val address: IpAddress, val prefix: Int, val vpn: Boolean, val interfaceName: String = "")

/** The addresses of this device's interfaces that are up and not loopback; empty when the platform will not list them. */
internal expect fun localNets(): List<LocalNet>

internal fun LocalNet.contains(host: IpAddress): Boolean {
    val a = address.bytes
    val b = host.bytes
    if (a.size != b.size || prefix !in 0..a.size * 8) return false
    val full = prefix / 8
    if ((0 until full).any { a[it] != b[it] }) return false
    val rest = prefix % 8
    if (rest == 0) return true
    val mask = (0xff shl (8 - rest)) and 0xff
    return (a[full].toInt() and mask) == (b[full].toInt() and mask)
}

/**
 * The hosts a peer announced, best first: one on a LAN this device shares, then other private ones, then the rest, VPN subnets last.
 * This device's own addresses are dropped.
 */
// why: a VPN with LAN access on gives both devices a tunnel address too (some VPNs give every client the same one), and the peer may announce it
internal fun rankHosts(hosts: List<IpAddress>, locals: List<LocalNet>): List<IpAddress> = hosts.distinct().filter { h -> locals.none { it.address == h } }.sortedBy { h ->
    when {
        locals.any { !it.vpn && it.contains(h) } -> 0
        locals.any { it.vpn && it.contains(h) } -> 3
        h.isSiteLocal -> 1
        else -> 2
    }
}

/** This device's IPv4 addresses a user can type on another device, LAN ones first. */
public fun localAddresses(): List<String> = localNets().filter { it.address.isIpv4 }.sortedBy { it.vpn }.map { it.address.hostAddress }.distinct()

/** An address of this device, for the network check: [lan] when it is on a private network another device can share. */
public data class LocalAddress(val address: String, val interfaceName: String, val vpn: Boolean, val lan: Boolean, val qemuNat: Boolean = false)

/** Whether [host] is in 10.0.2.0/24, the network QEMU's user-mode NAT gives a guest: only the VM's host can dial into it. */
internal fun isQemuNat(host: IpAddress): Boolean {
    val b = host.bytes
    return b.size == 4 && b[0] == 10.toByte() && b[1] == 0.toByte() && b[2] == 2.toByte()
}

/** This device's IPv4 and global IPv6 addresses, LAN ones first. */
public fun localNetwork(): List<LocalAddress> = localNets().filter { it.address.isIpv4 || !it.address.isLinkLocal }
    .map { LocalAddress(it.address.hostAddress, it.interfaceName, it.vpn, !it.vpn && it.address.isSiteLocal, isQemuNat(it.address)) }
    .distinctBy { it.address }
    .sortedWith(compareBy({ !it.lan }, { it.vpn }, { ':' in it.address }))
