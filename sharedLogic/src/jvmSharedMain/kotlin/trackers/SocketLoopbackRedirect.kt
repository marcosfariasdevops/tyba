package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/** [LoopbackRedirects] on server sockets, the same on the JVM and Android; accepts on [ioDispatcher]. */
public class SocketLoopbackRedirects(private val ioDispatcher: CoroutineDispatcher) : LoopbackRedirects {
    override fun open(port: Int): LoopbackRedirect = SocketLoopbackRedirect(port, ioDispatcher)
}

internal class SocketLoopbackRedirect(port: Int, ioDispatcher: CoroutineDispatcher) : LoopbackRedirect {
    private val sockets: List<ServerSocket>
    override val port: Int
    private val result = CompletableDeferred<String?>()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    init {
        val first = bound(port, "127.0.0.1")
        val second = runCatching { bound(first.localPort, "::1") }.getOrNull()
        sockets = listOfNotNull(first, second)
        this.port = first.localPort
        for (s in sockets) scope.launch { accept(s) }
    }

    // why: reuseAddress lets a sign-in started right after a timeout or a close rebind the fixed port
    private fun bound(port: Int, host: String): ServerSocket = ServerSocket().apply {
        reuseAddress = true
        try {
            bind(InetSocketAddress(InetAddress.getByName(host), port), 8)
        } catch (e: IOException) {
            close()
            throw e
        }
    }

    private fun accept(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: IOException) {
                return
            }
            scope.launch { client.use { runCatching { serve(it) } } }
        }
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = 5_000
        val input = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val line = input.readLine() ?: return
        // why: the headers are read and dropped so the browser sees a clean close
        var header = input.readLine()
        var count = 0
        while (!header.isNullOrEmpty() && count++ < 100) header = input.readLine()
        val reply = redirectReply(line, port) ?: return
        val out = socket.getOutputStream()
        out.write(reply.toBytes())
        out.flush()
        reply.url?.let { result.complete(it) }
    }

    internal val boundAddresses: List<InetAddress> get() = sockets.map { it.inetAddress }

    override val isClosed: Boolean get() = sockets.all { it.isClosed }

    override suspend fun await(timeoutMillis: Long): String? = try {
        withTimeoutOrNull(timeoutMillis) { result.await() }
    } finally {
        close()
    }

    override fun close() {
        sockets.forEach { runCatching { it.close() } }
        scope.cancel()
        result.complete(null)
    }
}
