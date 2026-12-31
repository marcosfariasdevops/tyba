package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.toIpAddress
import java.net.NetworkInterface

private val TUNNEL_NAMES = listOf("tun", "tap", "wg", "ppp", "utun", "ipsec", "tailscale", "zt", "nordlynx", "proton", "mullvad")

private fun NetworkInterface.isTunnel(): Boolean = isPointToPoint || TUNNEL_NAMES.any { name.lowercase().startsWith(it) }

internal actual fun localNets(): List<LocalNet> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { i ->
        val vpn = i.isTunnel()
        i.interfaceAddresses.mapNotNull { a -> a.address?.let { LocalNet(it.toIpAddress(), a.networkPrefixLength.toInt(), vpn, i.displayName ?: i.name) } }
    }
}.getOrDefault(emptyList())
