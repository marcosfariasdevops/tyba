@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.addressBytes
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.IFF_LOOPBACK
import platform.posix.IFF_UP

// why: iOS marks the mobile data interface (pdp_ip0) point-to-point too, so only the names tell a tunnel
private val TUNNEL_NAMES = listOf("utun", "ipsec", "ppp", "tun", "tap")

internal actual fun localNets(): List<LocalNet> = memScoped {
    val first = alloc<CPointerVar<ifaddrs>>()
    if (getifaddrs(first.ptr) != 0) return emptyList()
    try {
        generateSequence(first.value) { it.pointed.ifa_next }.mapNotNull(::localNet).toList()
    } finally {
        freeifaddrs(first.value)
    }
}

private fun localNet(entry: CPointer<ifaddrs>): LocalNet? {
    val i = entry.pointed
    val flags = i.ifa_flags.toInt()
    if (flags and IFF_UP == 0 || flags and IFF_LOOPBACK != 0) return null
    val address = i.ifa_addr?.addressBytes() ?: return null
    val name = i.ifa_name?.toKString().orEmpty()
    // why: a netmask carries its address family only on some interfaces, so an unknown one is read as a single host
    val prefix = i.ifa_netmask?.addressBytes()?.sumOf { (it.toInt() and 0xff).countOneBits() } ?: (address.size * Byte.SIZE_BITS)
    return LocalNet(IpAddress(address), prefix, TUNNEL_NAMES.any { name.startsWith(it) }, name)
}
