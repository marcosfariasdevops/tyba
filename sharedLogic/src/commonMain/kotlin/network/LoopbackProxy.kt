package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import okio.IOException
import kotlin.io.encoding.Base64

/** One connection a [LoopbackProxy] dialed, created by the network engine or the socket factory. Closing it closes the connection. */
public abstract class Upstream internal constructor() : AutoCloseable

/**
 * A loopback HTTP proxy: each CONNECT, or plain-http request in absolute form, goes to a connection its dialer opens for its host and port.
 * Clients that take only an HTTP proxy (mpv, ffmpeg, OkHttp) point here; a random password per run keeps other local programs out.
 */
public interface LoopbackProxy : AutoCloseable {
    /** The loopback port; reading it starts the proxy. */
    public val port: Int
    public val user: String
    public val password: String

    /** The proxy URL with its login, for mpv and ffmpeg. */
    public fun address(): String = "http://$user:$password@127.0.0.1:$port"

    /** The Proxy-Authorization value this proxy takes. */
    public fun authorization(): String

    override fun close()
}

/** Opens the app's loopback proxies and the clients that go through one; the platform modules bind it (ADR 0002). */
public interface LoopbackProxies {
    /**
     * Opens a [LoopbackProxy] on 127.0.0.1 whose connections [dial] opens; a target [allowHost] refuses gets `403 Forbidden` before any
     * dial (ADR 0003). It listens from the first read of [LoopbackProxy.port].
     */
    public fun open(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean = { true }): LoopbackProxy

    /** The app's clients through [proxy], with its login: the far end resolves the names, so the resolver here is not asked (ADR 0007). */
    public fun relayClients(proxy: LoopbackProxy): RelayClients
}

/**
 * Opens a [LoopbackProxy] on 127.0.0.1 whose connections [dial] opens; a target [allowHost] refuses gets `403 Forbidden` before any dial
 * (ADR 0003). It listens from the first read of [LoopbackProxy.port].
 */
public expect fun openLoopbackProxy(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean = { true }): LoopbackProxy

/** [openLoopbackProxy] that allows every host. */
public fun LoopbackProxy(dial: suspend (String, Int) -> Upstream): LoopbackProxy = openLoopbackProxy(dial)

/** The login of one proxy run: [user], a random [password], and the [authorization] it takes. */
internal class ProxyLogin {
    val user: String = "tyba"

    // why: any local program can reach a loopback port; the password keeps it from borrowing what the proxy dials through
    val password: String = secureRandom().nextBytes(18).let { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(it) }
    val authorization: String = "Basic " + Base64.encode("$user:$password".encodeToByteArray())
}

/** What a [LoopbackProxy] does with one request head. */
internal sealed interface ProxyStep {
    /** Not a request line: close without a reply. */
    data object Drop : ProxyStep

    /** Answer [reply] and close. */
    data class Refuse(val reply: String) : ProxyStep

    /** Dial [host]:[port], then answer a CONNECT with [CONNECTION_ESTABLISHED], or send [forward] (the request in origin form) upstream. */
    data class Dial(val host: String, val port: Int, val forward: String?) : ProxyStep
}

internal const val CONNECTION_ESTABLISHED = "HTTP/1.1 200 Connection established\r\n\r\n"
private const val AUTH_REQUIRED = "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"tyba\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
private const val FORBIDDEN = "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

private fun String.name() = substringBefore(':').trim().lowercase()

/** Reads [head] (without its blank line) as a proxy request that must carry [authorization]; [allowHost] gates its target. */
internal fun proxyStep(head: String, authorization: String, allowHost: (String) -> Boolean): ProxyStep {
    val lines = head.split("\r\n")
    val (method, target, version) = lines[0].split(" ").takeIf { it.size == 3 } ?: return ProxyStep.Drop
    val headers = lines.drop(1).filter { it.isNotEmpty() }
    if (headers.none { it.name() == "proxy-authorization" && it.substringAfter(':').trim() == authorization }) return ProxyStep.Refuse(AUTH_REQUIRED)
    val connect = method == "CONNECT"
    val uri = if (connect) null else parseUri(target)?.takeIf { it.scheme.equals("http", ignoreCase = true) && !it.host.isNullOrEmpty() }
    val endpoint = when {
        connect -> hostPort(target, 443)
        uri != null -> uri.host.orEmpty().removeSurrounding("[", "]") to (if (uri.port > 0) uri.port else 80)
        else -> null
    }
    if (endpoint == null) return ProxyStep.Refuse(gatewayFailure(IOException("not a proxy request")))
    if (!allowHost(endpoint.first)) return ProxyStep.Refuse(FORBIDDEN)
    val forward = uri?.let {
        // why: one request per connection, a kept-alive one could carry the next request to another host
        val kept = headers.filter { h -> h.name() !in setOf("proxy-authorization", "proxy-connection", "connection") }
        val path = (it.rawPath?.ifEmpty { null } ?: "/") + (it.rawQuery?.let { q -> "?$q" } ?: "")
        "$method $path $version\r\n" + kept.joinToString("") { h -> "$h\r\n" } + "Connection: close\r\n\r\n"
    }
    return ProxyStep.Dial(endpoint.first, endpoint.second, forward)
}

/** The reply when the dial failed with [failure]. */
// why: mpv and ffmpeg show only the status line, so a rejected proxy login says so there instead of a bare 502
internal fun gatewayFailure(failure: Throwable?): String {
    val reason = if ((failure as? IOException)?.isProxyAuthFailure() == true) "Proxy Authentication Failed" else "Bad Gateway"
    return "HTTP/1.1 502 $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
}

public fun hostPort(target: String, default: Int): Pair<String, Int> = if (target.startsWith("[")) {
    target.substringBefore(']').removePrefix("[") to (target.substringAfter("]:", "").toIntOrNull() ?: default)
} else {
    target.substringBeforeLast(':') to (target.substringAfterLast(':', "").toIntOrNull() ?: default)
}

/**
 * Opens a connection to [host]:[port] the way [AppNetwork] dials: through its SOCKS or HTTP proxy, or to addresses from its resolver.
 * Waits for the stored settings and the tunnel ([AppNetwork.ensureTunnel]), then connects on the caller's thread.
 */
public suspend fun dialLikeApp(host: String, port: Int): Upstream {
    // why: fails closed while a tunnel is on but not up, like the shared client (ADR 0009)
    AppNetwork.ensureTunnel()
    return AppNetwork.engine.dial(host, port, publicOnly = false)
}
