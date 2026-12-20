package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import okio.Closeable
import okio.IOException

/**
 * Dials [host]:[port] through this network with fail-closed semantics:
 * - Active-but-down WireGuard tunnel throws [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException].
 * - Active HTTP/SOCKS5 proxy or tunnel routes the way [AppNetwork.dialLikeApp] does.
 * - Direct/DoH mode resolves through [publicOnly] over [AppNetwork.lookup] so public domains cannot rebind to LAN/loopback.
 * Waits for the stored settings and the tunnel first, then connects on the caller's thread.
 */
public suspend fun AppNetwork.dialWebViewUpstream(host: String, port: Int): Upstream {
    ensureTunnel()
    return engine.dial(host, port, publicOnly = true)
}

/**
 * Per-session authenticated loopback HTTP proxy, opened by [proxies], enforcing [policy] and routing via [dial].
 * Rejects any disallowed host with `403 Forbidden` before dialing.
 */
public class WebViewProxy(
    public val policy: WebViewPolicy,
    proxies: LoopbackProxies,
    dial: suspend (String, Int) -> Upstream,
) : Closeable {
    private val proxy = proxies.open(
        dial = { host, port ->
            if (!policy.isHostAllowed(host)) throw IOException("blocked host: $host")
            dial(host, port)
        },
        allowHost = policy::isHostAllowed,
    )

    public val port: Int get() = proxy.port
    public val user: String get() = proxy.user
    public val password: String get() = proxy.password

    /** Loopback proxy URL with embedded per-run credentials. */
    public fun address(): String = proxy.address()

    /** Host and port (`127.0.0.1:<port>`) for proxy configuration APIs that pass credentials separately. */
    public fun hostPort(): String = "127.0.0.1:$port"

    /** Basic `Proxy-Authorization` header value accepted by this proxy. */
    public fun authorization(): String = proxy.authorization()

    override fun close(): Unit = proxy.close()
}

/** Opens the [WebViewProxy] of each WebView session: a loopback proxy from [proxies] that dials through [relay] when routed, else [network] ([dialWebViewUpstream]). */
public class WebViewProxies(private val network: AppNetwork, private val proxies: LoopbackProxies) {
    public fun open(policy: WebViewPolicy, relay: RelayProxy? = null): WebViewProxy = WebViewProxy(policy, proxies) { host, port ->
        if (relay != null) relay.dial(host, port) else network.dialWebViewUpstream(host, port)
    }
}
