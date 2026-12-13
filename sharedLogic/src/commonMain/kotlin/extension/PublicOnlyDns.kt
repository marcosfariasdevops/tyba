package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isIpLiteral
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isLocalName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.isPublicAddress

// why: a granted name must not reach this device's network (ADR 0004), so a public name keeps only public addresses.
// A host that is itself local (an IP literal, `localhost`, `.local`, `.lan`, `.home.arpa`, `.internal`) passes unchanged: the manifest or a grant named it and the allowlist already passed.

/** The answers of [all] for [hostname] a connection may use, in order; null when a public name resolved only to local addresses. */
internal fun <T> publicOnly(hostname: String, all: List<T>, address: (T) -> IpAddress): List<T>? {
    if (isIpLiteral(hostname) || hostname.contains(':') || isLocalName(hostname)) return all
    return all.filter { isPublicAddress(address(it)) }.ifEmpty { null }
}
