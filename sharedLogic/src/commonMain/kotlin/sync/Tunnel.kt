package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.dialLikeApp
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/** "Let my devices stream through this one" (ADR 0037): this device answers its group's tunnels. */
public val RelayOnPref: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref<Boolean> = boolPref("device.sync.relay", PrefScope.DEVICE, false)

/** The most tunnels a relaying device keeps open at once, for all its peers together. */
public const val MAX_TUNNELS: Int = 16

/** The only ports a tunnel may reach. */
public val RELAY_PORTS: Set<Int> = setOf(80, 443)

internal const val BYE_RELAY_OFF = "relay off"
internal const val BYE_PROXY_SET = "proxy set"
internal const val BYE_BUSY = "busy"
internal const val BYE_REFUSED = "refused"
internal const val BYE_UNREACHABLE = "unreachable"
internal const val BYE_NOT_CONNECTED = "not connected"

/** A tunnel the peer did not open, or a target this device does not relay to; [reason] is the peer's [Message.Bye] reason. */
public class TunnelException(public val reason: String) : IOException("relay: $reason")

/** True for an address on the public internet: not loopback, unspecified, private, link-local, carrier-grade NAT, unique-local, multicast or broadcast. */
public fun isPublicAddress(a: InetAddress): Boolean {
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
            // why: NAT64 (64:ff9b::/96) and 6to4 (2002::/16) carry an IPv4 address that a gateway would dial
            val nat64 = u[0] == 0x00 && u[1] == 0x64 && u[2] == 0xff && u[3] == 0x9b && u.subList(4, 12).all { it == 0 }
            val embedded = when {
                nat64 -> b.copyOfRange(12, 16)
                u[0] == 0x20 && u[1] == 0x02 -> b.copyOfRange(2, 6)
                else -> null
            }
            if (embedded != null) isPublicAddress(InetAddress.getByAddress(embedded)) else (u[0] and 0xfe) != 0xfc
        }

        else -> false
    }
}

/**
 * The address a tunnel to [host]:[port] dials: [host] resolved by [lookup], where every address must be public, on a port of [RELAY_PORTS].
 * Throws [TunnelException] otherwise, so a paired device cannot reach this device's own network.
 */
public fun relayTarget(host: String, port: Int, lookup: (String) -> List<InetAddress>): InetAddress {
    if (port !in RELAY_PORTS) throw TunnelException(BYE_REFUSED)
    val all = runCatching { lookup(host) }.getOrElse { throw TunnelException(BYE_UNREACHABLE) }
    // why: one private address among public ones would let a name the requester controls point the tunnel inward
    if (all.isEmpty()) throw TunnelException(BYE_UNREACHABLE)
    if (!all.all(::isPublicAddress)) throw TunnelException(BYE_REFUSED)
    return all.first()
}

/** How a relaying device dials a tunnel's target: checked by [relayTarget], then dialed like the app. A device with a proxy set does not relay. */
internal fun dialPublic(host: String, port: Int): Upstream = dialLikeApp(relayTarget(host, port, AppNetwork::lookup).hostAddress!!, port)
