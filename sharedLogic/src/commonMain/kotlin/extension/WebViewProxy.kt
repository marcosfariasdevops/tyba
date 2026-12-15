package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.openLoopbackProxy
import okio.Closeable
import okio.IOException

/**
 * Dials [host]:[port] through [AppNetwork] with fail-closed semantics:
 * - Active-but-down WireGuard tunnel throws [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException].
 * - Active HTTP/SOCKS5 proxy or tunnel routes through [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.dialLikeApp].
 * - Direct/DoH mode resolves through [publicOnly] over [AppNetwork.lookup] so public domains cannot rebind to LAN/loopback.
 * Waits for the stored settings and the tunnel first, then connects on the caller's thread.
 */
public suspend fun dialWebViewUpstream(host: String, port: Int): Upstream {
    AppNetwork.ensureTunnel()
    return AppNetwork.engine.dial(host, port, publicOnly = true)
}

/**
 * Per-session authenticated loopback HTTP proxy enforcing [policy] and routing via [dial] ([AppNetwork]).
 * Rejects any disallowed host with `403 Forbidden` before dialing.
 */
public class WebViewProxy(
    public val policy: WebViewPolicy,
    dial: suspend (String, Int) -> Upstream = ::dialWebViewUpstream,
) : Closeable {
    private val proxy = openLoopbackProxy(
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
