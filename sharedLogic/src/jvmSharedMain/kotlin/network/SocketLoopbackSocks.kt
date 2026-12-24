package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.runBlocking
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

private const val LOOPBACK = "127.0.0.1"
private const val HANDSHAKE_TIMEOUT = 30_000
private const val VERSION = 5
private const val LOGIN_VERSION = 1
private const val LOGIN_METHOD = 2
private const val NO_METHOD = 0xff
private const val CONNECT = 1
private const val IPV4 = 1
private const val NAME = 3
private const val IPV6 = 4
private const val FAILED = 1
private const val NOT_SUPPORTED = 7

/**
 * [LoopbackSocks] on java.net sockets: a SOCKS5 server (RFC 1928, with the login of RFC 1929) that takes TCP only and opens each
 * connection with [dial]. A random password per run keeps other local programs out.
 */
public class SocketLoopbackSocks(private val dial: suspend (String, Int) -> Upstream) : LoopbackSocks {
    private class Running(val server: ServerSocket) {
        val login = ProxyLogin()
        val open: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
    }

    private var running: Running? = null

    // why: by its number, since a system may answer ::1 as its loopback address, and the clients get this one
    @Synchronized
    private fun start(): Running = running ?: Running(ServerSocket(0, 50, InetAddress.getByName(LOOPBACK))).also { now ->
        running = now
        thread(isDaemon = true, name = "loopback-socks") {
            while (!now.server.isClosed) runCatching { now.server.accept() }.onSuccess { client -> thread(isDaemon = true) { serve(now, client) } }
        }
    }

    @Synchronized
    private fun stop() {
        val now = running ?: return
        running = null
        runCatching { now.server.close() }
        now.open.forEach { runCatching { it.close() } }
    }

    override suspend fun open(): SocksAddress = start().let { SocksAddress(LOOPBACK, it.server.localPort, it.login.user, it.login.password) }

    override suspend fun close(): Unit = stop()

    private fun serve(now: Running, client: Socket) {
        now.open += client
        // why: one side leaving mid-transfer is how connections end, and there is nobody to tell
        runCatching {
            // why: a client taken while the bridge closed was not in the set that closing went through
            if (!now.server.isClosed) client.use { talk(now, it) } else client.close()
        }
        now.open -= client
    }

    private fun talk(now: Running, client: Socket) {
        client.soTimeout = HANDSHAKE_TIMEOUT
        val input = DataInputStream(client.getInputStream().buffered())
        val (host, port) = admit(now.login, client, input) ?: return
        val upstream = runCatching { runBlocking { dial(host, port) } }.getOrElse { return client.reply(FAILED) }
        upstream.use { opened ->
            require(opened is SocketUpstream)
            now.open += opened.socket
            try {
                // why: like the client in serve, a dial that ended while the server closed was not in the set
                if (now.server.isClosed) return
                client.reply(0)
                client.soTimeout = 0
                splice(client, input, opened.socket, opened.input)
            } finally {
                now.open -= opened.socket
            }
        }
    }

    /** Reads the greeting, the login and the request; null once the client was refused. */
    private fun admit(login: ProxyLogin, client: Socket, input: DataInputStream): Pair<String, Int>? {
        if (input.readUnsignedByte() != VERSION) return null
        val methods = input.readText(input.readUnsignedByte())
        if (methods.none { it.code == LOGIN_METHOD }) {
            client.send(VERSION, NO_METHOD)
            return null
        }
        client.send(VERSION, LOGIN_METHOD)
        input.readUnsignedByte()
        val user = input.readText(input.readUnsignedByte())
        val password = input.readText(input.readUnsignedByte())
        val welcome = user == login.user && password == login.password
        client.send(LOGIN_VERSION, if (welcome) 0 else FAILED)
        if (!welcome) return null
        input.readUnsignedByte()
        val command = input.readUnsignedByte()
        input.readUnsignedByte()
        val host = when (input.readUnsignedByte()) {
            IPV4 -> input.address(4)
            IPV6 -> input.address(16)
            NAME -> input.readText(input.readUnsignedByte())
            else -> null
        }
        val port = input.readUnsignedShort()
        if (command != CONNECT || host == null) {
            client.reply(NOT_SUPPORTED)
            return null
        }
        // why: the name goes into the CONNECT head of an HTTP proxy, where a line break would add headers of its own
        if (host.any { it <= ' ' }) {
            client.reply(FAILED)
            return null
        }
        return host to port
    }

    private fun DataInputStream.address(size: Int): String? = InetAddress.getByAddress(ByteArray(size).also(::readFully)).hostAddress

    private fun DataInputStream.readText(size: Int) = String(ByteArray(size).also(::readFully), Charsets.ISO_8859_1)

    private fun Socket.send(vararg bytes: Int) = getOutputStream().write(ByteArray(bytes.size) { bytes[it].toByte() })

    private fun Socket.reply(code: Int) = send(VERSION, code, 0, IPV4, 0, 0, 0, 0, 0, 0)
}
