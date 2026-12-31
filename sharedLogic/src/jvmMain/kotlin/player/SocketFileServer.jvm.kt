package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.loopbackSecret
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

private const val HEAD_TIMEOUT = 30_000
private const val BUFFER = 64 * 1024

/** The [FileServer] for a player that takes only web addresses (mpv): HTTP on java.net sockets, one request per connection. It listens while it serves a file. */
public class SocketFileServer(io: CoroutineDispatcher = Dispatchers.IO) : FileServer {
    private class Item(val file: ArrivingFile) {
        val open: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
    }

    private class Running(val server: ServerSocket) {
        val origin = "http://127.0.0.1:${server.localPort}"
        val items = ConcurrentHashMap<String, Item>()
    }

    private val scope = CoroutineScope(SupervisorJob() + io)

    @Volatile private var running: Running? = null

    override val origin: String? get() = running?.origin

    @Synchronized
    override fun serve(file: ArrivingFile): ServedFile {
        val now = running ?: start()
        val token = loopbackSecret()
        now.items[token] = Item(file)
        return object : ServedFile {
            override val url = "${now.origin}/$token"
            override fun close() = revoke(now, token)
        }
    }

    private fun start() = Running(ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))).also { now ->
        running = now
        thread(isDaemon = true, name = "file-server") {
            while (!now.server.isClosed) runCatching { now.server.accept() }.onSuccess { client -> thread(isDaemon = true) { client.use { answer(now, it) } } }
        }
    }

    @Synchronized
    private fun revoke(now: Running, token: String) {
        val item = now.items.remove(token) ?: return
        item.open.forEach { val _ = runCatching { it.close() } }
        if (now.items.isNotEmpty()) return
        running = null
        val _ = runCatching { now.server.close() }
    }

    // why: a player that leaves is how most connections end, and there is nobody to tell
    private fun answer(now: Running, client: Socket): Unit = runCatching {
        client.soTimeout = HEAD_TIMEOUT
        val input = client.getInputStream().buffered()
        val head = readHead(input) ?: return
        val token = fileToken(head, now.origin)
        val item = token?.let(now.items::get)
        val reply = fileReply(head, item?.file?.size)
        if (item == null || reply.body.isEmpty()) return client.getOutputStream().write(reply.head.toByteArray())
        item.open += client
        // why: a connection taken while the file was revoked was not in the set that went through
        if (now.items[token] !== item) return
        client.soTimeout = 0
        val sending = scope.launch { client.use { runCatchingUnlessCancelled { send(item.file, reply, it) } } }
        // why: a player that seeks hangs up, and only a read of the socket tells while the bytes it waited for have not come
        val _ = runCatching {
            do {
                val more = input.read() >= 0
            } while (more)
        }
        sending.cancel()
        item.open -= client
    }.getOrDefault(Unit)

    private suspend fun send(file: ArrivingFile, reply: FileReply, client: Socket) {
        val out = client.getOutputStream()
        val reader = runCatchingUnlessCancelled { file.open(reply.body) }.getOrElse { return out.write(GONE.toByteArray()) }
        reader.use {
            out.write(reply.head.toByteArray())
            val buffer = ByteArray(BUFFER)
            var position = reply.body.first
            while (position <= reply.body.last) {
                val read = reader.read(position, buffer)
                if (read <= 0) return
                val count = minOf(read.toLong(), reply.body.last - position + 1).toInt()
                out.write(buffer, 0, count)
                position += count
            }
        }
    }
}
