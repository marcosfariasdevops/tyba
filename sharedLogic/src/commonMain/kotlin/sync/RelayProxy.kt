package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient

/**
 * A loopback HTTP proxy on this device whose every connection is a tunnel through the peer [deviceId] (ADR 0037).
 * A connection fails while that peer is not connected or does not relay; it never goes out directly.
 */
public class RelayProxy internal constructor(public val deviceId: String, public val deviceName: String, private val proxy: LoopbackProxy) {
    /** The proxy URL with its login, for mpv's http-proxy and ffmpeg's http_proxy. */
    public val url: String get() = proxy.address()

    /** [AppNetwork.client] with this proxy: the peer resolves the names, so the resolver here is not asked. */
    public val okHttp: OkHttpClient by lazy {
        AppNetwork.client.newBuilder()
            .proxy(proxy.proxy())
            .proxyAuthenticator { _, response ->
                // why: a second 407 means the login was refused, so stop instead of looping
                if (response.request.header("Proxy-Authorization") != null) {
                    null
                } else {
                    response.request.newBuilder().header("Proxy-Authorization", proxy.authorization()).build()
                }
            }
            .build()
    }

    /** A Ktor client on [okHttp]; [block] configures it like [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient]. */
    public fun httpClient(block: io.ktor.client.HttpClientConfig<io.ktor.client.engine.okhttp.OkHttpConfig>.() -> Unit = {}): HttpClient = HttpClient(OkHttp) {
        engine { preconfigured = okHttp }
        block()
    }

    /** A Ktor client on [okHttp] without a request timeout, for downloads. */
    public val http: HttpClient by lazy { httpClient() }

    internal fun close() = proxy.close()
}
