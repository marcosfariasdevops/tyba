package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * The desktop's redirect target (ADR 0097): a one-shot HTTP server on the loopback addresses (IPv4, and IPv6 when it binds)
 * that the browser reaches after the sign-in. [port] 0 picks a free one. Throws [IOException] from the constructor when the port is taken.
 */
public class LoopbackRedirect(port: Int = TrackerRedirects.LOOPBACK_PORT, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : Closeable {
    private val sockets: List<ServerSocket>

    /** The port the sockets are bound to. */
    public val port: Int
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
        val target = line.split(' ').getOrNull(1) ?: return
        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "")
        when {
            path == "/callback" && query.isNotEmpty() -> finish(socket, "http://localhost:$port/callback?$query")
            path == "/token" && query.isNotEmpty() -> finish(socket, "http://localhost:$port/callback#$query")
            path == "/callback" -> respond(socket, 200, FRAGMENT_PAGE)
            path == "/token" -> respond(socket, 400, "Nothing came back from the sign-in. Close this tab and try again.")
            else -> respond(socket, 404, "Not found")
        }
    }

    private fun finish(socket: Socket, url: String) {
        respond(socket, 200, DONE_PAGE)
        result.complete(url)
    }

    private fun respond(socket: Socket, status: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            else -> "Not Found"
        }
        val out = socket.getOutputStream()
        out.write("HTTP/1.1 $status $reason\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        out.write(bytes)
        out.flush()
    }

    internal val isClosed: Boolean get() = sockets.all { it.isClosed }

    /** The redirect URL the browser reached (a `/callback` URL on [port]), or null after [timeoutMillis] or when closed. Closes the sockets either way. */
    public suspend fun await(timeoutMillis: Long = 5 * 60_000): String? = try {
        withTimeoutOrNull(timeoutMillis) { result.await() }
    } finally {
        close()
    }

    override fun close() {
        sockets.forEach { runCatching { it.close() } }
        scope.cancel()
        result.complete(null)
    }

    private companion object {
        const val DONE_PAGE = "<!doctype html><meta charset=utf-8><title>Tyba</title><p>You are signed in. You can close this tab and go back to Tyba.</p>"
        const val FRAGMENT_PAGE = "<!doctype html><meta charset=utf-8><title>Tyba</title><script>location.replace('/token?' + location.hash.slice(1))</script><noscript><p>Turn on JavaScript to finish signing in.</p></noscript>"
    }
}
