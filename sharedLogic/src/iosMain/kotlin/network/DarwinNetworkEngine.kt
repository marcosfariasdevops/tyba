@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import okio.IOException
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.posix.SOCK_STREAM
import platform.posix.addrinfo
import platform.posix.freeaddrinfo
import platform.posix.getaddrinfo

/** A route or a check the iOS network cannot honour yet; the request does not leave. */
public class RouteNotOnIosException(what: String) : IOException("Not implemented on iOS yet: $what")

/**
 * [AppNetwork] on NSURLSession, for direct connections only. A proxy, a DNS-over-HTTPS resolver, a tunnel or the public-addresses-only filter
 * refuses each request with [RouteNotOnIosException] instead of sending it another way. Its companion is the [NetworkEngine.Factory] of iOS.
 */
// why: NSURLSession resolves and connects by itself, so none of the four can be applied from here; a loopback proxy over POSIX sockets, which
// resolves, filters and dials like the other platforms, would give it all of them
public class DarwinNetworkEngine internal constructor(private val network: AppNetwork) : NetworkEngine {
    override fun reconfigure(settings: NetworkSettings): Unit = Unit

    // why: only direct connections are ever opened, and each request reads the settings again, so an idle one cannot carry a request of another route
    override fun evictConnections(): Unit = Unit

    override fun lookup(host: String): List<IpAddress> {
        if (isIpLiteral(host)) return listOf(resolveLiteral(host.removeSurrounding("[", "]")))
        if (!isLocalName(host) && network.settings.doh != DohProvider.OFF) throw RouteNotOnIosException("DNS over HTTPS")
        return systemLookup(host)
    }

    override fun dial(host: String, port: Int, publicOnly: Boolean): Upstream = throw RouteNotOnIosException("opening a connection to $host; POSIX sockets would do it")

    override fun httpClient(route: Route, publicOnlyDns: Boolean, block: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(Darwin) {
        engine {
            configureSession {
                // why: the other platforms' client keeps no cache, and what a source answered must not stay on disk
                setURLCache(null)
                setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
            }
        }
        block()
        install(
            // why: Send runs for every request that leaves, a redirect or a retry included
            createClientPlugin("TybaRoute") {
                on(Send) { request ->
                    admit(route, publicOnlyDns, request.url.host)
                    proceed(request)
                }
            },
        )
    }

    /** Waits for [route] as the other platforms do, then throws when this engine cannot honour it for [host]. */
    private suspend fun admit(route: Route, publicOnlyDns: Boolean, host: String) {
        if (route == Route.APP) network.ensureTunnel() else network.awaitStored()
        val settings = network.settings
        when {
            route == Route.APP && settings.tunnel != null -> throw RouteNotOnIosException("the WireGuard tunnel")

            settings.proxy != null -> throw RouteNotOnIosException("the ${settings.proxy.type.scheme} proxy")

            settings.doh != DohProvider.OFF && !isIpLiteral(host) && !isLocalName(host) -> throw RouteNotOnIosException("DNS over HTTPS")

            // why: ADR 0004, a public name must not reach this device's network, and a lookup made here could differ from the one NSURLSession makes
            publicOnlyDns && !isIpLiteral(host) && !isLocalName(host) -> throw RouteNotOnIosException("the check that $host is not a local address")
        }
    }

    /** Builds the engine of one [AppNetwork]; the platform module binds it as the [NetworkEngine.Factory] (ADR 0002). */
    public companion object : NetworkEngine.Factory {
        override fun create(network: AppNetwork): NetworkEngine = DarwinNetworkEngine(network)
    }
}

private fun systemLookup(host: String): List<IpAddress> = memScoped {
    val hints = alloc<addrinfo>().apply { ai_socktype = SOCK_STREAM }
    val first = alloc<CPointerVar<addrinfo>>()
    if (getaddrinfo(host, null, hints.ptr, first.ptr) != 0) throw IOException("cannot resolve $host")
    try {
        generateSequence<CPointer<addrinfo>>(first.value) { it.pointed.ai_next }.mapNotNull { it.pointed.ai_addr?.addressBytes()?.let(::IpAddress) }.distinct().toList()
    } finally {
        freeaddrinfo(first.value)
    }
}
