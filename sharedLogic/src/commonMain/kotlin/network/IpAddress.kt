package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

/**
 * A numeric IPv4 (4 bytes) or IPv6 (16 bytes) address. An IPv4-mapped IPv6 address (`::ffff:a.b.c.d`) is held as its IPv4 address,
 * and the flags and [hostAddress] read as `java.net.InetAddress` reads them, so the classifiers that moved here answer as before.
 */
public class IpAddress(bytes: ByteArray) {
    private val octets: ByteArray = if (bytes.size == IPV6_SIZE && isIpv4Mapped(bytes)) bytes.copyOfRange(IPV6_SIZE - IPV4_SIZE, IPV6_SIZE) else bytes.copyOf()

    init {
        require(octets.size == IPV4_SIZE || octets.size == IPV6_SIZE) { "an IP address has 4 or 16 bytes, not ${bytes.size}" }
    }

    /** The address in network order, 4 or 16 bytes. */
    public val bytes: ByteArray get() = octets.copyOf()

    public val isIpv4: Boolean get() = octets.size == IPV4_SIZE

    private fun at(i: Int): Int = octets[i].toInt() and BYTE

    public val isAnyLocal: Boolean get() = octets.all { it == ZERO }

    public val isLoopback: Boolean get() = if (isIpv4) at(0) == 127 else (0 until IPV6_SIZE - 1).all { at(it) == 0 } && at(IPV6_SIZE - 1) == 1

    public val isLinkLocal: Boolean get() = if (isIpv4) at(0) == 169 && at(1) == 254 else at(0) == 0xfe && (at(1) and 0xc0) == 0x80

    /** RFC 1918 for IPv4, the deprecated `fec0::/10` for IPv6 (not `fc00::/7`), as `InetAddress.isSiteLocalAddress`. */
    public val isSiteLocal: Boolean get() = if (isIpv4) {
        at(0) == 10 || (at(0) == 172 && (at(1) and 0xf0) == 16) || (at(0) == 192 && at(1) == 168)
    } else {
        at(0) == 0xfe && (at(1) and 0xc0) == 0xc0
    }

    public val isMulticast: Boolean get() = if (isIpv4) (at(0) and 0xf0) == 0xe0 else at(0) == 0xff

    /** The text form `InetAddress.getHostAddress` writes: dotted IPv4, or eight unpadded lowercase hex groups with no `::` and no scope. */
    public val hostAddress: String get() = if (isIpv4) {
        (0 until IPV4_SIZE).joinToString(".") { at(it).toString() }
    } else {
        (0 until IPV6_SIZE / 2).joinToString(":") { ((at(2 * it) shl 8) or at(2 * it + 1)).toString(16) }
    }

    override fun equals(other: Any?): Boolean = other is IpAddress && octets.contentEquals(other.octets)

    override fun hashCode(): Int = octets.contentHashCode()

    override fun toString(): String = hostAddress
}

private const val IPV4_SIZE = 4
private const val IPV6_SIZE = 16
private const val BYTE = 0xff
private const val ZERO: Byte = 0

private fun isIpv4Mapped(b: ByteArray) = (0 until 10).all { b[it] == ZERO } && (b[10].toInt() and BYTE) == BYTE && (b[11].toInt() and BYTE) == BYTE

/** The address the IP literal [host] names, brackets not allowed; never asks a resolver. Fails on a malformed literal the way the platform does. */
internal expect fun resolveLiteral(host: String): IpAddress
