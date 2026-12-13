package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isIpLiteral
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isLocalName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.isPublicAddress
import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

// why: a granted name must not reach this device's network (ADR 0004), so a public name keeps only public addresses.
// A host that is itself local (an IP literal, `localhost`, `.local`, `.lan`, `.home.arpa`, `.internal`) passes unchanged: the manifest or a grant named it and the allowlist already passed.
internal class PublicOnlyDns(private val inner: Dns) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val all = inner.lookup(hostname)
        if (isIpLiteral(hostname) || hostname.contains(':') || isLocalName(hostname)) return all
        return all.filter { isPublicAddress(IpAddress(it.address)) }.ifEmpty { throw UnknownHostException("$hostname resolves only to local addresses") }
    }
}
