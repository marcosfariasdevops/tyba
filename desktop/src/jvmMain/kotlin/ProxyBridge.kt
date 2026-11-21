package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.core.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.core.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyAuthException
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.core.network.isProxyAuthFailure
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.util.Base64
import kotlin.concurrent.thread

/**
 * A loopback HTTP proxy for mpv and ffmpeg. They take only an HTTP proxy and ask the system resolver,
 * so they point here and every connection is dialed the way [AppNetwork] dials: through the SOCKS or HTTP proxy,
 * or to addresses from the DNS-over-HTTPS resolver.
 */
internal class ProxyBridge(private val dial: (String, Int) -> Upstream = ::dialLikeApp) {
    private val user = "tyba"
    // why: any local program can reach a loopback port; the password keeps it from borrowing the user's proxy
    private val password = ByteArray(18).also(SecureRandom()::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
    private val expected = "Basic " + Base64.getEncoder().encodeToString("$user:$password".toByteArray())
    private val server by lazy {
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { s ->
            thread(isDaemon = true, name = "proxy-bridge") { while (!s.isClosed) runCatching { s.accept() }.onSuccess { c -> thread(isDaemon = true) { serve(c) } } }
        }
    }

    /** The proxy URL for mpv and ffmpeg, or null while the app connects directly through the system resolver. */
    fun url(): String? {
        val s = AppNetwork.settings
        return if (s.proxy == null && s.doh == DohProvider.OFF) null else address()
    }

    internal fun address() = "http://$user:$password@127.0.0.1:${server.localPort}"

    private fun serve(client: Socket) = client.use {
        client.soTimeout = HEAD_TIMEOUT
        val input = BufferedInputStream(client.getInputStream())
        val out = client.getOutputStream()
        val head = readHead(input) ?: return
        val lines = head.split("\r\n")
        val (method, target, version) = lines[0].split(" ").takeIf { it.size == 3 } ?: return
        val headers = lines.drop(1).filter { it.isNotEmpty() }
        if (headers.none { it.name() == "proxy-authorization" && it.substringAfter(':').trim() == expected }) {
            out.write("HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"tyba\"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        val upstream = runCatching {
            if (method == "CONNECT") hostPort(target, 443).let { (h, p) -> dial(h, p) }
            else URI(target).takeIf { it.scheme == "http" && !it.host.isNullOrEmpty() }?.let { dial(it.host.removeSurrounding("[", "]"), if (it.port > 0) it.port else 80) }
                ?: throw IOException("not a proxy request")
        }
        val failure = upstream.exceptionOrNull() as? IOException
        if (upstream.getOrNull() == null) {
            // why: mpv and ffmpeg show only the status line, so a rejected proxy login says so there instead of a bare 502
            val reason = if (failure?.isProxyAuthFailure() == true) "Proxy Authentication Failed" else "Bad Gateway"
            out.write("HTTP/1.1 502 $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        val opened = upstream.getOrThrow()
        opened.socket.use { up ->
            if (method == "CONNECT") out.write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
            else {
                val uri = URI(target)
                // why: one request per connection, a kept-alive one could carry the next request to another host
                val kept = headers.filter { it.name() !in setOf("proxy-authorization", "proxy-connection", "connection") }
                val path = (uri.rawPath?.ifEmpty { null } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
                up.getOutputStream().write(("$method $path $version\r\n" + kept.joinToString("") { "$it\r\n" } + "Connection: close\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
            }
            client.soTimeout = 0
            val down = thread(isDaemon = true) { pipe(opened.input, out); runCatching { client.shutdownOutput() } }
            pipe(input, up.getOutputStream())
            runCatching { up.shutdownOutput() }
            down.join()
        }
    }

    internal class Upstream(val socket: Socket, val input: InputStream)

    companion object {
        val shared by lazy { ProxyBridge() }
    }
}

private const val HEAD_TIMEOUT = 30_000
private const val CONNECT_TIMEOUT = 10_000

private fun String.name() = substringBefore(':').trim().lowercase()

private fun pipe(from: InputStream, to: OutputStream) {
    runCatching { from.copyTo(to); to.flush() }
}

/** The request or response head up to the blank line, read without taking a byte past it; null if the stream ends first. */
internal fun readHead(input: InputStream, max: Int = 64 * 1024): String? {
    val buf = ByteArrayOutputStream()
    var tail = 0
    while (buf.size() < max) {
        val b = input.read()
        if (b < 0) return null
        buf.write(b)
        tail = (tail shl 8 or b) and 0xFFFFFFFF.toInt()
        if (tail == 0x0D0A0D0A) return buf.toString(Charsets.ISO_8859_1).removeSuffix("\r\n\r\n")
    }
    return null
}

internal fun hostPort(target: String, default: Int): Pair<String, Int> =
    if (target.startsWith("[")) target.substringBefore(']').removePrefix("[") to (target.substringAfter("]:", "").toIntOrNull() ?: default)
    else target.substringBeforeLast(':') to (target.substringAfterLast(':', "").toIntOrNull() ?: default)

private fun dialLikeApp(host: String, port: Int): ProxyBridge.Upstream {
    val proxy = AppNetwork.proxy()
    val socket = when (proxy?.type()) {
        // why: an unresolved address makes the SOCKS proxy look the name up, so no lookup leaves this machine; the login comes from AppNetwork's Authenticator
        Proxy.Type.SOCKS -> Socket(proxy).apply {
            try {
                connect(InetSocketAddress.createUnresolved(host, port), CONNECT_TIMEOUT)
            } catch (e: IOException) {
                close()
                throw if (e.isProxyAuthFailure()) ProxyAuthException(AppNetwork.authMessage(), e) else e
            }
        }
        Proxy.Type.HTTP -> return tunnel(proxy, host, port)
        else -> AppNetwork.lookup(host).firstNotNullOfOrNull { addr ->
            runCatching { Socket().apply { connect(InetSocketAddress(addr, port), CONNECT_TIMEOUT) } }.getOrNull()
        } ?: throw IOException("cannot reach $host")
    }
    return ProxyBridge.Upstream(socket, BufferedInputStream(socket.getInputStream()))
}

private fun tunnel(proxy: Proxy, host: String, port: Int): ProxyBridge.Upstream {
    val socket = Socket().apply { connect(proxy.address(), CONNECT_TIMEOUT) }
    val authority = if (':' in host) "[$host]:$port" else "$host:$port"
    val login = AppNetwork.settings.proxy?.takeIf { it.type == ProxyType.HTTP && it.hasCredentials }
        ?.let { "Proxy-Authorization: Basic " + Base64.getEncoder().encodeToString("${it.user}:${it.password}".toByteArray()) + "\r\n" }.orEmpty()
    socket.getOutputStream().write("CONNECT $authority HTTP/1.1\r\nHost: $authority\r\n$login\r\n".toByteArray())
    val input = BufferedInputStream(socket.getInputStream())
    val status = readHead(input)?.lineSequence()?.first()?.split(" ")?.getOrNull(1)
    if (status == "407") { socket.close(); throw ProxyAuthException(AppNetwork.authMessage()) }
    if (status != "200") { socket.close(); throw IOException("proxy refused $authority: $status") }
    return ProxyBridge.Upstream(socket, input)
}
