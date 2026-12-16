package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.toIpAddress
import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

/** [inner] with the [publicOnly] filter (ADR 0004). */
internal class PublicOnlyDns(private val inner: Dns) : Dns {
    override fun lookup(hostname: String): List<InetAddress> = publicOnly(hostname, inner.lookup(hostname)) { it.toIpAddress() } ?: throw UnknownHostException("$hostname resolves only to local addresses")
}
