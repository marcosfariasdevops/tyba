package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import okio.IOException
import kotlin.io.encoding.Base64

/** One connection a [LoopbackProxy] dialed, created by the network engine or the socket factory. Closing it closes the connection. */
public abstract class Upstream internal constructor() : AutoCloseable

/**
 * A loopback HTTP proxy: each CONNECT, or plain-http request in absolute form, goes to a connection its dialer opens for its host and port.
 * Clients that take only an HTTP proxy (mpv, OkHttp) point here; a random password per run keeps other local programs out.
 */
public interface LoopbackProxy : AutoCloseable {
    /** The loopback port; reading it starts the proxy. */
    public val port: Int
    public val user: String
    public val password: String

    /** The proxy URL with its login, for mpv. */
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

/** A random text for an address on a loopback port, which any local program can reach: only who was given it gets in. */
internal fun loopbackSecret(): String = secureRandom().nextBytes(18).let { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(it) }

/** The login of one proxy run: [user], a random [password], and the [authorization] it takes. */
internal class ProxyLogin {
    val user: String = "tyba"

    // why: any local program can reach a loopback port; the password keeps it from borrowing what the proxy dials through
    val password: String = loopbackSecret()
    val authorization: String = "Basic " + Base64.encode("$user:$password".encodeToByteArray())
}

/** What a [LoopbackProxy] does with one request head. */
internal sealed interface ProxyStep {
    /** Nothing this proxy can read: close without a reply. */
    data object Drop : ProxyStep

    /** Answer [reply] and close. */
    data class Refuse(val reply: String) : ProxyStep

    /** Dial [host]:[port], then answer a CONNECT with [CONNECTION_ESTABLISHED], or send [forward] (the request in origin form) upstream. */
    data class Dial(val host: String, val port: Int, val forward: String?) : ProxyStep
}

internal const val CONNECTION_ESTABLISHED = "HTTP/1.1 200 Connection established\r\n\r\n"
private const val FORBIDDEN = "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"

private const val UNESCAPED = "\"<>[\\]^`{|}"
private const val HEX = 16
private val RANGE_START = Regex("""^bytes=(\d+)-""")
private val BARE_PERCENT = Regex("%(?![0-9A-Fa-f]{2})")

/** The absolute URI [target] with what [parseUri] does not take after its host escaped: a player asks for an address of a playlist as it is written there. */
private fun escaped(target: String): String {
    val path = target.indexOf('/', target.indexOf("://") + "://".length).let { if (it < 0) target.length else it }
    return target.take(path) + target.drop(path).replace(BARE_PERCENT, "%25").map { if (it in UNESCAPED) "%" + it.code.toString(HEX).uppercase() else it.toString() }.joinToString("")
}

// why: FFmpeg takes the start of its range from the answer, and before FFmpeg 9 it gives the segment up when a 407 names none, instead of sending the password
private fun authRequired(headers: List<String>): String {
    val start = headers.firstOrNull { it.name() == "range" }?.let { RANGE_START.find(it.substringAfter(':').trim()) }?.groupValues?.get(1)
    val range = if (start == null) "" else "Content-Range: bytes $start-$start\r\n"
    return "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"tyba\"\r\n${range}Content-Length: 0\r\nConnection: close\r\n\r\n"
}

private fun String.name() = substringBefore(':').trim().lowercase()

/** Reads [head] (without its blank line) as a proxy request that must carry [authorization]; [allowHost] gates its target. */
internal fun proxyStep(head: String, authorization: String, allowHost: (String) -> Boolean): ProxyStep {
    val lines = head.split("\r\n")
    val (method, target, version) = lines[0].split(" ").takeIf { it.size == 3 } ?: return ProxyStep.Drop
    val headers = lines.drop(1).filter { it.isNotEmpty() }
    if (headers.none { it.name() == "proxy-authorization" && it.substringAfter(':').trim() == authorization }) return ProxyStep.Refuse(authRequired(headers))
    val connect = method == "CONNECT"
    val uri = if (connect) null else (parseUri(target) ?: parseUri(escaped(target)))?.takeIf { it.scheme.equals("http", ignoreCase = true) && !it.host.isNullOrEmpty() }
    val endpoint = when {
        connect -> hostPort(target, 443)
        uri != null -> uri.host.orEmpty().removeSurrounding("[", "]") to (if (uri.port > 0) uri.port else 80)
        else -> null
    }
    // why: with a reply, FFmpeg takes an address that cannot be read for a part that the server lacks, and skips it
    if (endpoint == null) return ProxyStep.Drop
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
// why: mpv shows only the status line, so a rejected proxy login says so there instead of a bare 502
internal fun gatewayFailure(failure: Throwable?): String {
    val reason = if ((failure as? IOException)?.isProxyAuthFailure() == true) "Proxy Authentication Failed" else "Bad Gateway"
    return "HTTP/1.1 502 $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
}

public fun hostPort(target: String, default: Int): Pair<String, Int> = if (target.startsWith("[")) {
    target.substringBefore(']').removePrefix("[") to (target.substringAfter("]:", "").toIntOrNull() ?: default)
} else {
    target.substringBeforeLast(':') to (target.substringAfterLast(':', "").toIntOrNull() ?: default)
}
