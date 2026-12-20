package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

private const val ULA_MASK = 0xfe
private const val ULA_PREFIX = 0xfc

/** Whether the IP literal [literal] is site-local (RFC 1918), link-local, loopback or in `fc00::/7`. Never resolves a name. */
internal fun isPrivateIpLiteral(literal: String): Boolean {
    val address = resolveLiteral(literal)
    return address.isSiteLocal || address.isLinkLocal || address.isLoopback ||
        (!address.isIpv4 && (address.bytes[0].toInt() and ULA_MASK) == ULA_PREFIX)
}
