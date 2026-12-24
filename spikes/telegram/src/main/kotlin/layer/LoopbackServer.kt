package layer

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.Executors

/** Stands in for #1629: one file on 127.0.0.1, with ranges, over any [RangeReader]. */
class LoopbackServer(private val mime: String, private val open: suspend () -> RangeReader) : AutoCloseable {
    private val path = "/${UUID.randomUUID()}"
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
    val url get() = "http://127.0.0.1:${server.address.port}$path"

    init {
        server.executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        server.createContext("/") { exchange -> exchange.use(::answer) }
        server.start()
    }

    private fun answer(exchange: HttpExchange) = runBlocking {
        if (exchange.requestURI.path != path) return@runBlocking exchange.sendResponseHeaders(404, -1)
        open().use { reader ->
            val range = exchange.requestHeaders.getFirst("Range")?.let { Regex("bytes=(\\d+)-(\\d*)").find(it) }
            val from = range?.groupValues?.get(1)?.toLong() ?: 0
            val to = minOf(range?.groupValues?.get(2)?.toLongOrNull() ?: Long.MAX_VALUE, reader.size - 1)
            exchange.responseHeaders["Accept-Ranges"] = "bytes"
            exchange.responseHeaders["Content-Type"] = mime
            if (from >= reader.size) return@use exchange.sendResponseHeaders(416, -1)
            if (range != null) exchange.responseHeaders["Content-Range"] = "bytes $from-$to/${reader.size}"
            exchange.sendResponseHeaders(if (range != null) 206 else 200, to - from + 1)
            val buffer = ByteArray(256 * 1024)
            var position = from
            try {
                while (position <= to) {
                    val got = reader.read(position, buffer)
                    if (got < 0) break
                    val take = minOf(got.toLong(), to - position + 1).toInt()
                    exchange.responseBody.write(buffer, 0, take)
                    position += take
                }
            } catch (_: IOException) {
                // why: a player closes the connection on every seek
            }
        }
    }

    override fun close() = server.stop(0)
}
