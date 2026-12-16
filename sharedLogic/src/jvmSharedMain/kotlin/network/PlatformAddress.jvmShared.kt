package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.net.InetAddress

private const val ULA_MASK = 0xfe
private const val ULA_PREFIX = 0xfc

internal actual fun isPrivateIpLiteral(literal: String): Boolean {
    val address = InetAddress.getByName(literal)
    return address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress ||
        (address.address.size == 16 && (address.address[0].toInt() and ULA_MASK) == ULA_PREFIX)
}
