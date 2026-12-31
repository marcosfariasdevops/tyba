package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.jvm.javaio.toInputStream
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SIZE = 3 * 1024 * 1024

/** [ConnectionProxy] between real sockets, with OkHttp as the client that answers its 407 and with more bytes than the buffers hold. */
class ConnectionProxySocketTest {
    private val io = blocking()
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val body = Random(1625).nextBytes(SIZE)

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.IO used in a body
    private fun blocking(dispatcher: CoroutineDispatcher = Dispatchers.IO): CoroutineDispatcher = dispatcher

    /** Reads a head, then sends a response with [body] and hangs up. */
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { s ->
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val socket = runCatching { s.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    socket.use {
                        readHead(it.getInputStream())
                        it.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: $SIZE\r\nConnection: close\r\n\r\n".toByteArray() + body)
                    }
                }
            }
        }
    }

    private inner class SocketConnection(private val socket: Socket) : Connection {
        override val input = ByteChannel()
        override val output = ByteChannel()

        init {
            scope.launch {
                runCatchingUnlessCancelled {
                    val chunk = ByteArray(8 * 1024)
                    while (true) {
                        val n = socket.getInputStream().read(chunk)
                        if (n < 0) break
                        input.writeFully(chunk, 0, n)
                        input.flush()
                    }
                }
                input.flushAndClose()
            }
            scope.launch {
                val _ = runCatching { output.toInputStream().copyTo(socket.getOutputStream()) }
                val _ = runCatching { socket.shutdownOutput() }
            }.invokeOnCompletion { if (input.isClosedForWrite) socket.close() }
        }

        override fun close() {
            input.cancel(null)
            output.close()
        }
    }

    private val sockets = object : Sockets {
        override suspend fun connect(address: IpAddress, port: Int): Connection = withContext(io) { SocketConnection(Socket(InetAddress.getByAddress(address.bytes), port)) }

        override suspend fun resolve(host: String): List<IpAddress> = listOf(resolveLiteral("127.0.0.1"))

        override fun listen(port: Int, address: String): Listener {
            val listening = ServerSocket(port, 50, InetAddress.getByName(address))
            return object : Listener {
                override val port: Int = listening.localPort

                override suspend fun accept(): Connection = SocketConnection(runInterruptible(io) { listening.accept() })

                override fun close() = listening.close()
            }
        }
    }

    private val dialer = AppDialer(AppNetwork(OkHttpNetworkEngine), sockets) { _, _ -> error("no DNS over HTTPS") }
    private val proxy = ConnectionProxy(sockets, scope) { host, port -> dialer.dial(host, port, Route.APP, publicOnly = false) }

    @AfterTest fun end() {
        proxy.close()
        server.close()
        scope.cancel()
    }

    private fun client(password: String) = OkHttpClient.Builder()
        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxy.port)))
        .proxyAuthenticator { _, response -> response.request.takeIf { it.header("Proxy-Authorization") == null }?.newBuilder()?.header("Proxy-Authorization", Credentials.basic(proxy.user, password))?.build() }
        .build()

    @Test fun `a client gets a large response through the proxy once it logs in`() {
        val request = Request.Builder().url("http://a.example:${server.localPort}/x").build()
        client(proxy.password).newCall(request).execute().use {
            assertEquals(200, it.code)
            assertContentEquals(body, it.body.bytes())
        }
        client("wrong").newCall(request).execute().use { assertEquals(407, it.code) }
    }

    @Test fun `a tunnel carries a large response to its end`() {
        Socket(InetAddress.getLoopbackAddress(), proxy.port).use { socket ->
            socket.getOutputStream().write("CONNECT a.example:${server.localPort} HTTP/1.1\r\nProxy-Authorization: ${proxy.authorization()}\r\n\r\nGET / HTTP/1.1\r\n\r\n".toByteArray())
            val input = socket.getInputStream()
            assertTrue(readHead(input).orEmpty().startsWith("HTTP/1.1 200 Connection established"))
            assertTrue(readHead(input).orEmpty().startsWith("HTTP/1.1 200 OK"))
            assertContentEquals(body, input.readBytes())
        }
    }
}
