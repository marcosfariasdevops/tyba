@file:JvmName("NetworkEnginePlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.PublicOnlyDns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.OkHttpRelayClients
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import okio.IOException
import java.io.BufferedInputStream
import java.net.Authenticator
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException
import kotlin.io.encoding.Base64

/**
 * [AppNetwork] on OkHttp, with java.net sockets for the proxies that dial like it. Reads [network]'s settings at each new connection.
 * Its companion is the [NetworkEngine.Factory] the platform modules bind.
 */
public class OkHttpNetworkEngine internal constructor(private val network: AppNetwork, private val proxyReplyTimeoutMillis: Int = CONNECT_TIMEOUT) : NetworkEngine {
    @Volatile private var resolver: Dns = Dns.SYSTEM
    private val plain = OkHttpClient()

    private val settings: NetworkSettings get() = network.settings

    private val selector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(proxy() ?: Proxy.NO_PROXY)

        // why: no fallback to a direct connection, a proxy that fails must not leak the request around it
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {}
    }

    // why: the JDK asks one process-wide Authenticator for a SOCKS5 login, so the engine built last answers (the app builds one network per process);
    // it answers only for the configured proxy's port, and with nothing for any other asker
    private val socksLogin = object : Authenticator() {
        override fun getPasswordAuthentication(): PasswordAuthentication? {
            val t = settings.tunnel
            if (t?.port != null && requestingProtocol.equals("SOCKS5", true) && requestingPort == t.port) return PasswordAuthentication(t.user, t.password.toCharArray())
            val p = settings.proxy ?: return null
            if (p.type != ProxyType.SOCKS || !requestingProtocol.equals("SOCKS5", true) || requestingPort != p.port) return null
            return PasswordAuthentication(p.user, p.password.toCharArray())
        }
    }

    init {
        Authenticator.setDefault(socksLogin)
    }

    private val outsideSelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(proxyOutsideTunnel() ?: Proxy.NO_PROXY)

        // why: no fallback to a direct connection, a proxy that fails must not leak the request around it
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: java.io.IOException?) {}
    }

    private val proxyAuthenticator = okhttp3.Authenticator { _, response ->
        val p = settings.proxy
        // why: a second 407 means the credentials were wrong, so stop instead of looping
        if (p == null || p.type != ProxyType.HTTP || !p.hasCredentials || response.request.header("Proxy-Authorization") != null) {
            null
        } else {
            response.request.newBuilder().header("Proxy-Authorization", Credentials.basic(p.user, p.password, Charsets.UTF_8)).build()
        }
    }

    private val proxyAuthGuard = Interceptor { chain ->
        // why: fail closed with a clear error, not a 407 page or a bare socket message
        val response = try {
            chain.proceed(chain.request())
        } catch (e: IOException) {
            if (settings.proxy != null && e.isProxyAuthFailure()) throw ProxyAuthException(network.authMessage(), e)
            throw e
        }
        if (response.code == 407 && settings.proxy?.type == ProxyType.HTTP) {
            response.close()
            throw ProxyAuthException(network.authMessage())
        }
        response
    }

    // why: OkHttp runs interceptors on its own blocking threads, so each request waits there for the stored settings and the tunnel
    internal val client: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(selector)
        .proxyAuthenticator(proxyAuthenticator)
        .addInterceptor { chain ->
            runBlocking { network.ensureTunnel() }
            chain.proceed(chain.request())
        }
        .addInterceptor(
            BlockSwitch(
                canSwitch = { settings.tunnel?.port != null && network.tunnelHooks?.canSwitch() == true },
                switch = {
                    network.tunnelHooks?.switchAfterBlock()
                    network.ensureTunnel()
                },
            ),
        )
        .addInterceptor(proxyAuthGuard)
        .dns { host -> lookupInet(host) }
        .build()

    /**
     * For the few requests that must not use the WireGuard tunnel: adding a provider and its first server list (ADR 0009).
     * The proxy and DoH still apply.
     */
    internal val outsideTunnel: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(outsideSelector)
        .proxyAuthenticator(proxyAuthenticator)
        .addInterceptor { chain ->
            runBlocking { network.awaitStored() }
            chain.proceed(chain.request())
        }
        .addInterceptor(proxyAuthGuard)
        .dns { host -> lookupInet(host) }
        .build()

    // why: selecting a proxy dynamically after the local check could send a request to a newly enabled proxy.
    private val localOnly = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .addInterceptor { chain ->
            if (network.addressHidden || !localDestination(chain.request().url.host)) throw IOException("Local route unavailable")
            chain.proceed(chain.request())
        }.build()

    internal fun client(route: Route): OkHttpClient = when (route) {
        Route.APP -> client
        Route.OUTSIDE_TUNNEL -> outsideTunnel
        Route.LOCAL_ONLY -> localOnly
    }

    /** The configured proxy as a [Proxy], ignoring the tunnel; null for a direct connection. */
    internal fun proxyOutsideTunnel(): Proxy? = settings.proxy?.let {
        Proxy(if (it.type == ProxyType.HTTP) Proxy.Type.HTTP else Proxy.Type.SOCKS, InetSocketAddress(it.host, it.port))
    }

    /** The proxy as a [Proxy], its address resolved by the system; null for a direct connection. */
    internal fun proxy(): Proxy? = settings.tunnel?.let {
        // why: port 1 has no listener, so a caller that skips the interceptor still fails closed
        Proxy(Proxy.Type.SOCKS, InetSocketAddress(loopbackAddress(), it.port ?: 1))
    } ?: proxyOutsideTunnel()

    /** [host]'s addresses through the chosen resolver. Local names always ask the system, a public resolver cannot know them. */
    internal fun lookupInet(host: String): List<InetAddress> = when {
        isIpLiteral(host) -> listOf(InetAddress.getByName(host.removeSurrounding("[", "]")))
        isLocalName(host) -> Dns.SYSTEM.lookup(host)
        else -> resolver.lookup(host)
    }

    override fun lookup(host: String): List<IpAddress> = lookupInet(host).map { it.toIpAddress() }

    override fun reconfigure(settings: NetworkSettings) {
        resolver = resolverFor(settings)
    }

    override fun evictConnections() {
        client.connectionPool.evictAll()
        outsideTunnel.connectionPool.evictAll()
        localOnly.connectionPool.evictAll()
    }

    private fun resolverFor(s: NetworkSettings): Dns {
        if (s.doh == DohProvider.OFF) return Dns.SYSTEM
        val url = (if (s.doh == DohProvider.CUSTOM) parseDohUrl(s.dohUrl) else s.doh.url)?.toHttpUrlOrNull()
            // why: a resolver that cannot be built fails every lookup instead of quietly asking the system
            ?: return Dns { throw UnknownHostException("no DNS-over-HTTPS URL") }
        return DnsOverHttps.Builder().client(plain).url(url)
            .apply { if (s.doh.bootstrap.isNotEmpty()) bootstrapDnsHosts(s.doh.bootstrap.map(InetAddress::getByName)) }
            .build()
    }

    override fun dial(host: String, port: Int, publicOnly: Boolean): Upstream = if (publicOnly) dialPublicOnly(host, port) else dialLikeApp(host, port)

    override fun httpClient(route: Route, publicOnlyDns: Boolean, block: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(OkHttp) {
        val base = client(route)
        engine {
            preconfigured = base
            // why: the dns reads the network's current resolver on every lookup, so a DoH change still applies
            if (publicOnlyDns) config { dns(PublicOnlyDns(base.dns)) }
        }
        block()
    }

    // why: ADR 0003, a WebView's direct connection resolves through PublicOnlyDns so a public name cannot rebind to the LAN or loopback
    private fun dialPublicOnly(host: String, port: Int): Upstream {
        if (proxy() != null) return dialLikeApp(host, port)
        val addrs = PublicOnlyDns(Dns { lookupInet(it) }).lookup(host)
        val socket = addrs.firstNotNullOfOrNull { addr ->
            val candidate = Socket()
            runCatching {
                candidate.connect(InetSocketAddress(addr, port), CONNECT_TIMEOUT)
                candidate
            }.onFailure {
                val _ = runCatching { candidate.close() }
            }.getOrNull()
        } ?: throw IOException("cannot reach $host")
        return SocketUpstream(socket, BufferedInputStream(socket.getInputStream()))
    }

    private fun dialLikeApp(host: String, port: Int): Upstream {
        val proxy = proxy()
        val socket = when (proxy?.type()) {
            // why: an unresolved address makes the SOCKS proxy look the name up, so no lookup leaves this machine; the login comes from the Authenticator above
            Proxy.Type.SOCKS -> Socket(proxy).apply {
                try {
                    connect(InetSocketAddress.createUnresolved(host, port), CONNECT_TIMEOUT)
                } catch (e: IOException) {
                    close()
                    throw if (e.isProxyAuthFailure()) ProxyAuthException(network.authMessage(), e) else e
                }
            }

            Proxy.Type.HTTP -> return tunnel(proxy, host, port)

            else -> lookupInet(host).firstNotNullOfOrNull { addr ->
                runCatching { Socket().apply { connect(InetSocketAddress(addr, port), CONNECT_TIMEOUT) } }.getOrNull()
            } ?: throw IOException("cannot reach $host")
        }
        return SocketUpstream(socket, BufferedInputStream(socket.getInputStream()))
    }

    private fun tunnel(proxy: Proxy, host: String, port: Int): Upstream {
        val socket = Socket().apply { connect(proxy.address(), CONNECT_TIMEOUT) }
        val authority = if (':' in host) "[$host]:$port" else "$host:$port"
        val login = settings.proxy?.takeIf { it.type == ProxyType.HTTP && it.hasCredentials }
            ?.let { "Proxy-Authorization: Basic " + Base64.encode("${it.user}:${it.password}".toByteArray()) + "\r\n" }.orEmpty()
        var opened = false
        try {
            // why: a proxy that takes the connection and never answers would hold this thread for as long as it likes
            socket.soTimeout = proxyReplyTimeoutMillis
            socket.getOutputStream().write("CONNECT $authority HTTP/1.1\r\nHost: $authority\r\n$login\r\n".toByteArray())
            val input = BufferedInputStream(socket.getInputStream())
            val status = readHead(input)?.lineSequence()?.first()?.split(" ")?.getOrNull(1)
            if (status == "407") throw ProxyAuthException(network.authMessage())
            if (status != "200") throw IOException("proxy refused $authority: $status")
            // why: what goes through the tunnel may stay quiet for as long as it wants
            socket.soTimeout = 0
            opened = true
            return SocketUpstream(socket, input)
        } finally {
            if (!opened) socket.close()
        }
    }

    /** Builds the engine of one [AppNetwork]; the platform modules bind it as the [NetworkEngine.Factory] (ADR 0002). */
    public companion object : NetworkEngine.Factory {
        override fun create(network: AppNetwork): NetworkEngine = OkHttpNetworkEngine(network)
    }
}

private const val CONNECT_TIMEOUT = 10_000

internal val AppNetwork.okHttpEngine: OkHttpNetworkEngine get() = engine as OkHttpNetworkEngine

/** The OkHttp client of this network, or of [relay] when it is set, for a player that takes one (Media3, the desktop's playlist fetch). */
public fun AppNetwork.okHttp(relay: RelayProxy? = null): OkHttpClient = relay?.let { (it.clients as OkHttpRelayClients).okHttp } ?: okHttpEngine.client

internal actual fun httpsUrlOrNull(text: String): String? = text.toHttpUrlOrNull()?.takeIf { it.isHttps && it.host.isNotEmpty() }?.toString()
