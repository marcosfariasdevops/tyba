package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import okio.IOException

private const val MAX_RESOLVER_CONNECTIONS = 8

/** Told what an engine's clients do, for the proof in `ios.yml` that NSURLSession takes the proxy it was given. */
public interface TrafficWatch {
    /** A request for [host] starts; [proxied] when it must go through the loopback proxy. */
    public fun request(host: String, proxied: Boolean)

    /** A client that passed the loopback proxy's login asked it for a connection to [host]. */
    public fun connection(host: String)
}

/**
 * [AppNetwork] on NSURLSession. A request goes straight from it only on a direct route with no filter; the tunnel, a proxy, a DNS-over-HTTPS
 * resolver or the public-addresses-only filter sends it through a loopback proxy of this engine, whose [AppDialer] resolves, filters and
 * connects like the other platforms. TLS is between NSURLSession and the host either way. Its companion is the [NetworkEngine.Factory] of iOS.
 */
// why: NSURLSession resolves and connects by itself, with no way to see or choose the address
public class DarwinNetworkEngine internal constructor(private val network: AppNetwork, private val watch: TrafficWatch? = null) : NetworkEngine {
    /** A loopback proxy for one kind of client: its [route], and whether names keep only their public addresses. */
    private inner class Gate(private val route: Route, private val publicOnly: Boolean) {
        val failures = DialFailures()
        val literals = NamedLiterals()
        val proxy = ReopenedProxy { ConnectionProxy(KtorSockets, KtorSockets.scope, clients, dial = ::dial) }

        private suspend fun dial(host: String, port: Int): Connection = failures.recording(host, port) {
            watch?.connection(host)
            // why: a literal passes the filter, so one that no request names is a name resolved before it came here (ADR 0004)
            if (publicOnly && !literals.admits(host)) throw IOException("$host was not asked for")
            dialer.dial(host, port, route, publicOnly)
        }
    }

    private val clients = Semaphore(MAX_PROXY_CONNECTIONS)
    private val engines = concurrentSet<RoutedDarwinEngine>()
    private val gates = Route.entries.flatMap { route -> listOf(true, false).map { (route to it) to Gate(route, it) } }.toMap()

    /** Reaches the DNS-over-HTTPS resolver alone, at its own addresses, so asking it never asks the system. */
    private val resolverProxy = ReopenedProxy {
        ConnectionProxy(KtorSockets, KtorSockets.scope, Semaphore(MAX_RESOLVER_CONNECTIONS)) { host, port ->
            val addresses = network.settings.dohBootstrap(host).ifEmpty { if (isIpLiteral(host)) listOf(resolveLiteral(host.removeSurrounding("[", "]"))) else KtorSockets.resolve(host) }
            KtorSockets.connectAny(host, addresses, port)
        }
    }

    private val resolverClient: HttpClient by lazy {
        HttpClient(RoutedDarwinEngine.Factory({ resolverProxy.current() }, engines::add, engines::remove)) { followRedirects = false }
    }

    private val dialer = AppDialer(network, KtorSockets) { url, host -> dohLookup(resolverClient, url, host) }

    // why: every lookup and dial reads the network's settings, so there is no resolver to build
    override fun reconfigure(settings: NetworkSettings): Unit = Unit

    override fun evictConnections() {
        for (engine in engines) engine.evict()
    }

    // why: the interface blocks, as the java.net calls of the other platforms do
    override fun lookup(host: String): List<IpAddress> = runBlocking { dialer.lookup(host) }

    override fun dial(host: String, port: Int, publicOnly: Boolean): Upstream = runBlocking { ConnectionUpstream(dialer.dial(host, port, Route.APP, publicOnly)) }

    override fun httpClient(route: Route, publicOnlyDns: Boolean, block: HttpClientConfig<*>.() -> Unit): HttpClient {
        val gate = gates.getValue(route to publicOnlyDns)
        return HttpClient(RoutedDarwinEngine.Factory({ host -> proxyFor(route, publicOnlyDns, gate).also { watch?.request(host, proxied = it != null) } }, engines::add, engines::remove)) {
            block()
            install(
                // why: Send runs for every request that leaves, a redirect or a retry included
                createClientPlugin("TybaRoute") {
                    on(Send) { request ->
                        val url = request.url.build()
                        if (route == Route.LOCAL_ONLY && !localDestination(url.host)) throw IOException("Not a local destination")
                        val start = gate.failures.now()
                        gate.literals.during(url.host) {
                            try {
                                asIoFailure { proceed(request) }
                            } catch (e: IOException) {
                                // why: NSURLSession says only that the connection failed; a refused proxy login or a local address must read as what it is
                                throw gate.failures.reason(url.host, url.port, since = start) ?: e
                            }
                        }
                    }
                },
            )
        }
    }

    /** Waits for [route] as the other platforms do, then returns the proxy a request must take; null when it may go straight. */
    private suspend fun proxyFor(route: Route, publicOnlyDns: Boolean, gate: Gate): ConnectionProxy? {
        if (route == Route.APP) network.ensureTunnel() else network.awaitStored()
        if (route == Route.LOCAL_ONLY) {
            if (network.addressHidden || publicOnlyDns) throw IOException("Local route unavailable")
            return null
        }
        val settings = network.settings
        val routed = publicOnlyDns || settings.proxy != null || settings.doh != DohProvider.OFF || (route == Route.APP && settings.tunnel != null)
        return if (routed) gate.proxy.current() else null
    }

    /** Builds the engine of one [AppNetwork]; the platform module binds it as the [NetworkEngine.Factory] (ADR 0002). */
    public companion object : NetworkEngine.Factory {
        override fun create(network: AppNetwork): NetworkEngine = DarwinNetworkEngine(network)

        /** The same engine, which also tells [watch] what its clients do. */
        public fun watchedBy(watch: TrafficWatch): NetworkEngine.Factory = NetworkEngine.Factory { DarwinNetworkEngine(it, watch) }
    }
}
