package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/**
 * A loopback HTTP proxy on this device whose every connection is a tunnel through the peer [deviceId] (ADR 0007), opened by [proxies]
 * over [dial]. A connection fails while that peer is not connected or does not relay; it never goes out directly.
 */
public class RelayProxy(public val deviceId: String, public val deviceName: String, proxies: LoopbackProxies, internal val dial: suspend (String, Int) -> Upstream) {
    internal val loopback: LoopbackProxy = proxies.open(dial)

    /** The proxy URL with its login, for mpv's http-proxy and ffmpeg's http_proxy. */
    public val url: String get() = loopback.address()

    internal val clients: RelayClients by lazy { proxies.relayClients(loopback) }

    /** A Ktor client through this proxy: the peer resolves the names, so the resolver here is not asked. [block] configures it like [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork.httpClient]. */
    public fun httpClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient = clients.httpClient(block)

    /** A Ktor client through this proxy without a request timeout, for downloads. */
    public val http: HttpClient by lazy {
        httpClient {
            followRedirects = false
            expectSuccess = false
        }
    }

    internal fun close() = loopback.close()
}

/** The platform clients of one [RelayProxy]: the app's client with the proxy and its login ([io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies.relayClients]). */
public fun interface RelayClients {
    /** A Ktor client through the proxy; [block] configures it. */
    public fun httpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient
}
