package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.net.InetAddress

internal fun InetAddress.toIpAddress(): IpAddress = IpAddress(address)

internal fun IpAddress.toInetAddress(): InetAddress = InetAddress.getByAddress(bytes)

// why: getByName parses a literal without a lookup; callers only pass what isIpLiteral accepted
internal actual fun resolveLiteral(host: String): IpAddress = InetAddress.getByName(host).toIpAddress()
