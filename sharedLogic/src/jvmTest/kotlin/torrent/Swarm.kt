package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.ErrorCode
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.TorrentBuilder
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.swig.error_code
import com.frostwire.jlibtorrent.swig.settings_pack.bool_types
import com.sun.net.httpserver.HttpServer
import okio.ByteString.Companion.toByteString
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import kotlin.random.Random

/**
 * One person who has a whole torrent, and the tracker that knows them, both on 127.0.0.1. Its first file has [size] bytes.
 * With [joined] the last bytes of a file and the first of the next are in one piece, as in most torrents; else padding keeps them apart.
 */
class Swarm(size: Int = 3_000_000, joined: Boolean = false) : AutoCloseable {
    private val folder = Files.createTempDirectory("tyba-swarm")
    private val loopback = InetAddress.getLoopbackAddress()

    /** Listens where the torrent's WebSocket tracker is said to be, so a client that asks it is seen. */
    val webSocketTracker = ServerSocket(0, 1, loopback)

    /** What each announce to the tracker said, and the port it came from. */
    val announces = ConcurrentLinkedQueue<Pair<String, Int>>()
    private val tracker = HttpServer.create(InetSocketAddress(loopback, 0), 0).apply {
        createContext("/") { exchange ->
            announces += exchange.requestURI.query to exchange.remoteAddress.port
            val people = byteArrayOf(127, 0, 0, 1, (port shr 8).toByte(), port.toByte())
            val answer = "d8:intervali5e5:peers${people.size}:".toByteArray() + people + "e".toByteArray()
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        start()
    }
    private val session = SessionManager(false)

    // why: the port the person really got; one looked up before could be taken meanwhile by another test, which never answers
    private val port: Int by lazy {
        val deadline = System.nanoTime() + 10_000_000_000
        var listens = SessionHandle(session.swig()).listenPort
        while (listens == 0 && System.nanoTime() < deadline) {
            Thread.sleep(5)
            listens = SessionHandle(session.swig()).listenPort
        }
        listens.also { check(it != 0) { "The person does not listen" } }
    }
    val contents = mapOf("Pack/one.bin" to Random(1).nextBytes(size), "Pack/two.bin" to Random(2).nextBytes(200_000))
    private val info: TorrentInfo
    private val handle: TorrentHandle
    val file: TorrentSource.File
    val link: TorrentSource.Link
    val id: String get() = info.infoHashes().v1.toHex()

    init {
        contents.forEach { (path, bytes) -> folder.resolve(path).also { it.parent.createDirectories() }.writeBytes(bytes) }
        val torrent = TorrentBuilder().path(folder.resolve("Pack").toFile()).pieceSize(16 * 1024)
            .apply { if (joined) flags(TorrentBuilder.V1_ONLY) }
            .addTracker("http://127.0.0.1:${tracker.address.port}/announce")
            .addTracker("ws://127.0.0.1:${webSocketTracker.localPort}/announce", 1)
            .generate().entry().bencode()
        info = TorrentInfo(torrent)
        file = TorrentSource.File(torrent.toByteString())
        link = TorrentSource.Link(info.makeMagnetUri())
        val pack = SettingsPack().listenInterfaces("127.0.0.1:0")
        // why: every client of the tests has the same address
        pack.setBoolean(bool_types.allow_multiple_connections_per_ip.swigValue(), true)
        pack.setEnableDht(false)
        pack.setEnableLsd(false)
        session.start(SessionParams(pack))
        val params = AddTorrentParams().apply {
            torrentInfo(info)
            savePath(folder.toString())
            flags(TorrentFlags.SEED_MODE)
        }
        handle = SessionHandle(session.swig()).addTorrent(params, ErrorCode(error_code()))
        check(handle.isValid)
        check(port != 0)
    }

    /** Sends at most [bytesPerSecond], so the order in which pieces are asked for shows. */
    fun slowDown(bytesPerSecond: Int) {
        handle.uploadLimit = bytesPerSecond
    }

    override fun close() {
        session.stop()
        tracker.stop(0)
        webSocketTracker.close()
        folder.toFile().deleteRecursively()
    }
}
