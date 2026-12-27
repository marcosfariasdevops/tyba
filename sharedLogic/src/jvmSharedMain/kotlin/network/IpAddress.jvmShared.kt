package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.net.InetAddress

internal fun InetAddress.toIpAddress(): IpAddress = IpAddress(address)

// why: by its number, since a system may answer ::1 as its loopback address (Android), and the app's loopback servers are given out as 127.0.0.1
internal fun loopbackAddress(): InetAddress = InetAddress.getByName(LOOPBACK_IPV4)

// why: getByName parses a literal without a lookup; callers only pass what isIpLiteral accepted
internal actual fun resolveLiteral(host: String): IpAddress = InetAddress.getByName(host).toIpAddress()
