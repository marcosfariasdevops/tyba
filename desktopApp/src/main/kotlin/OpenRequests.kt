package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.MAX_TORRENT_FILE_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.looksLikeTorrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.URI
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.util.UUID

private val log = System.getLogger("tyba.open")

// why: longer than any magnet link that is taken (docs/torrents.md)
private const val MAX_REQUEST_BYTES = 256 * 1024

/**
 * How a start that was given a link or a file ([OpenRequests.handOver]) passes it to the app already open on the same library, which listens on a socket in
 * the data folder. Only the user reaches that folder, so nobody else can ask.
 */
internal class OpenRequests private constructor(private val server: ServerSocketChannel, private val socket: File, private val onOpen: (List<String>) -> Unit) : Closeable {
    private fun listen() {
        while (server.isOpen) {
            try {
                val client = server.accept()
                // why: a client that never finishes must not keep the next one waiting
                Thread.ofVirtual().start { answer(client) }
            } catch (_: IOException) {
                return
            }
        }
    }

    private fun answer(client: SocketChannel) = try {
        // why: a start that only asks whether the app is open sends nothing
        client.use(::read).takeIf { it.isNotEmpty() }?.let(onOpen)
    } catch (e: IOException) {
        log.log(System.Logger.Level.WARNING, "A request to open something could not be read: ${e::class.simpleName}")
    }

    private fun read(client: SocketChannel): List<String> {
        val all = ByteArrayOutputStream()
        val input = Channels.newInputStream(client)
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return all.toString(Charsets.UTF_8).split(END).filter { it.isNotEmpty() }
            all.write(buffer, 0, read)
            if (all.size() > MAX_REQUEST_BYTES) throw IOException("The request is too long")
        }
    }

    override fun close() {
        server.close()
        socket.delete()
    }

    companion object {
        private const val END = '\u0000'

        private fun socketIn(dataDir: File) = File(dataDir, "open.sock")

        /** Passes [args] to the app that is open on [dataDir]; false when none is. */
        fun handOver(dataDir: File, args: List<String>): Boolean {
            val socket = socketIn(dataDir)
            if (!socket.exists()) return false
            return try {
                SocketChannel.open(UnixDomainSocketAddress.of(socket.path)).use { channel ->
                    val bytes = ByteBuffer.wrap(args.joinToString(END.toString()).encodeToByteArray())
                    while (bytes.hasRemaining()) channel.write(bytes)
                }
                true
            } catch (_: IOException) {
                // why: an app that was killed leaves its socket behind, and this start opens the window itself
                false
            }
        }

        /** Whether an app is open on [dataDir] and listens there. */
        fun isOpen(dataDir: File): Boolean = socketIn(dataDir).let { it.exists() && answers(it) }

        /** Listens for the starts that come after this one; null when another app listens already or the system has no such sockets. */
        fun listen(dataDir: File, onOpen: (List<String>) -> Unit): OpenRequests? {
            val socket = socketIn(dataDir)
            return try {
                if (socket.exists() && !isOpen(dataDir)) Files.delete(socket.toPath())
                val server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socket.path))
                OpenRequests(server, socket, onOpen).also { Thread.ofVirtual().start(it::listen) }
            } catch (e: IOException) {
                log.log(System.Logger.Level.WARNING, "Links from other apps cannot reach this window: ${e::class.simpleName}")
                null
            } catch (e: UnsupportedOperationException) {
                log.log(System.Logger.Level.WARNING, "Links from other apps cannot reach this window: ${e::class.simpleName}")
                null
            }
        }

        private fun answers(socket: File) = try {
            SocketChannel.open(UnixDomainSocketAddress.of(socket.path)).close()
            true
        } catch (_: IOException) {
            false
        }
    }
}

private const val BESIDE = "beside-"

/**
 * The folder in [cacheDir] for the data of torrents. A start [beside] an app that is already open gets one of its own, since each deletes whatever it finds
 * there and does not use; the next start that is alone deletes those.
 */
internal fun torrentDir(cacheDir: File, beside: Boolean): File {
    if (beside) return File(cacheDir, "$BESIDE${UUID.randomUUID()}")
    cacheDir.listFiles { file -> file.name.startsWith(BESIDE) }.orEmpty().forEach { it.deleteRecursively() }
    return cacheDir
}

/** [arg] with the path of a file made whole, since the open app that gets it runs in another folder; a link and anything else stay as they are. */
internal fun wholePath(arg: String): String = File(arg).takeIf { it.isFile }?.absolutePath ?: arg

/** The torrent that [arg], one the app was started with, is about: a magnet link or the path or `file:` address of a `.torrent` file. Null for anything else. */
internal fun torrentRequest(arg: String): TorrentRequest? {
    if (looksLikeTorrentLink(arg)) return TorrentRequest.Link(arg)
    val file = try {
        if (arg.startsWith("file:", ignoreCase = true)) File(URI(arg)) else File(arg)
    } catch (_: java.net.URISyntaxException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (!file.name.endsWith(".torrent", ignoreCase = true) || !file.isFile) return null
    val bytes = try {
        file.takeIf { it.length() <= MAX_TORRENT_FILE_BYTES }?.readBytes()?.toByteString()
    } catch (_: IOException) {
        null
    }
    return TorrentRequest.File(file.name, bytes)
}
