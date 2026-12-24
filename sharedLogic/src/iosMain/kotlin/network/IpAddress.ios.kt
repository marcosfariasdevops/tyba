@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import okio.IOException
import platform.darwin.inet_pton
import platform.posix.AF_INET
import platform.posix.AF_INET6
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.sockaddr_in6

private const val IPV4_BYTES = 4
private const val IPV6_BYTES = 16

internal actual fun resolveLiteral(host: String): IpAddress {
    val v4 = host.split('.').takeIf { ':' !in host && it.size == IPV4_BYTES }?.map { part -> part.toIntOrNull()?.takeIf { it in 0..255 } }
    val bytes = when {
        ':' in host -> ByteArray(IPV6_BYTES).takeIf { out -> out.usePinned { inet_pton(AF_INET6, host, it.addressOf(0)) } == 1 }
        else -> v4?.takeIf { null !in it }?.let { parts -> ByteArray(IPV4_BYTES) { parts[it]!!.toByte() } }
    }
    return IpAddress(bytes ?: throw IOException("not an IP address: $host"))
}

/** The address bytes a socket address holds, IPv4 or IPv6; null for any other family. */
internal fun CPointer<sockaddr>.addressBytes(): ByteArray? = when (pointed.sa_family.toInt()) {
    AF_INET -> reinterpret<sockaddr_in>().pointed.sin_addr.ptr.readBytes(IPV4_BYTES)
    AF_INET6 -> reinterpret<sockaddr_in6>().pointed.sin6_addr.ptr.readBytes(IPV6_BYTES)
    else -> null
}
