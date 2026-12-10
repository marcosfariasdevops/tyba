package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.dialLikeApp
import okhttp3.Dns
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

private const val DIAL_TIMEOUT_MILLIS = 10_000

/**
 * Dials [host]:[port] through [AppNetwork] with fail-closed semantics:
 * - Active-but-down WireGuard tunnel throws [io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException].
 * - Active HTTP/SOCKS5 proxy or tunnel routes through [dialLikeApp].
 * - Direct/DoH mode resolves through [PublicOnlyDns] over [AppNetwork.lookup] so public domains cannot rebind to LAN/loopback.
 */
public fun dialWebViewUpstream(host: String, port: Int): Upstream {
    AppNetwork.ensureTunnel()
    if (AppNetwork.proxy() != null) return dialLikeApp(host, port)
    val addrs = PublicOnlyDns(Dns { AppNetwork.lookup(it) }).lookup(host)
    val socket = addrs.firstNotNullOfOrNull { addr ->
        val candidate = Socket()
        runCatching {
            candidate.connect(InetSocketAddress(addr, port), DIAL_TIMEOUT_MILLIS)
            candidate
        }.onFailure {
            runCatching { candidate.close() }
        }.getOrNull()
    } ?: throw IOException("cannot reach $host")
    return Upstream(socket, BufferedInputStream(socket.getInputStream()))
}

/**
 * Per-session authenticated loopback HTTP proxy enforcing [policy] and routing via [dial] ([AppNetwork]).
 * Rejects any disallowed host with `403 Forbidden` before dialing.
 */
public class WebViewProxy(
    public val policy: WebViewPolicy,
    dial: (String, Int) -> Upstream = ::dialWebViewUpstream,
) : Closeable {
    private val proxy = LoopbackProxy(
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
