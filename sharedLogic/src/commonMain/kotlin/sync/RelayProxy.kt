package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/**
 * A loopback HTTP proxy on this device whose every connection is a tunnel through the peer [deviceId] (ADR 0007).
 * A connection fails while that peer is not connected or does not relay; it never goes out directly.
 */
public class RelayProxy(public val deviceId: String, public val deviceName: String, internal val loopback: LoopbackProxy) {
    /** The proxy URL with its login, for mpv's http-proxy and ffmpeg's http_proxy. */
    public val url: String get() = loopback.address()

    internal val clients: RelayClients by lazy { relayClients(loopback) }

    /** A Ktor client through this proxy: the peer resolves the names, so the resolver here is not asked. [block] configures it like [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient]. */
    public fun httpClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient = clients.httpClient(block)

    /** A Ktor client through this proxy without a request timeout, for downloads. */
    public val http: HttpClient by lazy { httpClient() }

    internal fun close() = loopback.close()
}

/** The platform clients of one [RelayProxy]: the app's client with the proxy and its login ([io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies.relayClients]). */
public fun interface RelayClients {
    /** A Ktor client through the proxy; [block] configures it. */
    public fun httpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient
}

internal expect fun relayClients(proxy: LoopbackProxy): RelayClients
