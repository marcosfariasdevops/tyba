package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttpEngine
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy

internal class OkHttpRelayClients(private val network: AppNetwork, private val proxy: LoopbackProxy) : RelayClients {
    /** [network]'s client with this proxy: the peer resolves the names, so the resolver here is not asked. */
    val okHttp: OkHttpClient by lazy {
        network.okHttpEngine.client.newBuilder()
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(InetAddress.getLoopbackAddress(), proxy.port)))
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

    override fun httpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(OkHttp) {
        engine { preconfigured = okHttp }
        block()
    }
}

internal actual fun relayClients(proxy: LoopbackProxy): RelayClients = OkHttpRelayClients(AppNetwork, proxy)
