@file:JvmName("LoopbackProxyPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.OkHttpRelayClients
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients
import kotlinx.coroutines.runBlocking
import okio.IOException
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

private const val HEAD_TIMEOUT = 30_000

private class SocketLoopbackProxy(
    private val dial: suspend (String, Int) -> Upstream,
    private val allowHost: (String) -> Boolean,
    private val headTimeoutMillis: Int,
) : LoopbackProxy {
    private val login = ProxyLogin()
    override val user: String get() = login.user
    override val password: String get() = login.password

    private val server by lazy {
        ServerSocket(0, 50, loopbackAddress()).also { s ->
            thread(isDaemon = true, name = "loopback-proxy") {
                // why: a client that stays silent or leaves is how connections end, and an error nobody catches ends the app on Android
                while (!s.isClosed) runCatching { s.accept() }.onSuccess { c -> thread(isDaemon = true) { val _ = runCatching { serve(c) } } }
            }
        }
    }

    override val port: Int get() = server.localPort

    override fun authorization(): String = login.authorization

    override fun close() {
        val _ = runCatching { server.close() }
    }

    private fun serve(client: Socket): Unit = client.use {
        client.soTimeout = headTimeoutMillis
        val input = BufferedInputStream(client.getInputStream())
        val out = client.getOutputStream()
        val head = readHead(input) ?: return
        val step = when (val s = proxyStep(head, login.authorization, allowHost)) {
            ProxyStep.Drop -> return
            is ProxyStep.Refuse -> return out.write(s.reply.toByteArray())
            is ProxyStep.Dial -> s
        }
        // why: each connection has a thread of its own that blocks on its sockets, so it also waits there for the dial to connect
        val upstream = runCatching { runBlocking { dial(step.host, step.port) } }.getOrElse { return out.write(gatewayFailure(it).toByteArray()) }
        upstream.use { opened ->
            require(opened is SocketUpstream)
            val up = opened.socket
            if (step.forward == null) {
                out.write(CONNECTION_ESTABLISHED.toByteArray())
            } else {
                up.getOutputStream().write(step.forward.toByteArray(Charsets.ISO_8859_1))
            }
            client.soTimeout = 0
            splice(client, input, up, opened.input)
        }
    }
}

/** The loopback proxies on java.net sockets, and relay clients on [network]'s OkHttp client; the platform modules bind it. */
public class SocketLoopbackProxies(private val network: AppNetwork, private val headTimeoutMillis: Int = HEAD_TIMEOUT) : LoopbackProxies {
    override fun open(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean): LoopbackProxy = SocketLoopbackProxy(dial, allowHost, headTimeoutMillis)

    override fun relayClients(proxy: LoopbackProxy): RelayClients = OkHttpRelayClients(network, proxy)
}

/** The request or response head up to the blank line, read without taking a byte past it; null if the stream ends first. */
public fun readHead(input: InputStream, max: Int = 64 * 1024): String? {
    val buf = ByteArrayOutputStream()
    var tail = 0
    while (buf.size() < max) {
        val b = input.read()
        if (b < 0) return null
        buf.write(b)
        tail = (tail shl 8 or b) and 0xFFFFFFFF.toInt()
        if (tail == 0x0D0A0D0A) return String(buf.toByteArray(), Charsets.ISO_8859_1).removeSuffix("\r\n\r\n")
    }
    return null
}
