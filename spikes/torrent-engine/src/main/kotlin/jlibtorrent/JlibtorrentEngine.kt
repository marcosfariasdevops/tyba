package jlibtorrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.ErrorCode
import com.frostwire.jlibtorrent.Priority
import com.frostwire.jlibtorrent.ProxyType
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.SaveResumeDataAlert
import com.frostwire.jlibtorrent.swig.error_code
import com.frostwire.jlibtorrent.swig.libtorrent
import com.frostwire.jlibtorrent.swig.settings_pack.bool_types
import com.frostwire.jlibtorrent.swig.settings_pack.int_types
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import layer.Route
import layer.Torrent
import layer.TorrentEngine
import layer.TorrentFile
import layer.TorrentReader
import layer.TorrentSettings
import layer.TorrentSource
import layer.TorrentStatus
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories

private const val URGENT_BYTES = 4L * 1024 * 1024
private const val AHEAD_BYTES = 32L * 1024 * 1024
private const val DEADLINE_STEP_MS = 50

class JlibtorrentEngine : TorrentEngine {
    private val session = SessionManager(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var settings: TorrentSettings

    override suspend fun start(settings: TorrentSettings) = withContext(Dispatchers.IO) {
        this@JlibtorrentEngine.settings = settings
        val params = SessionParams(pack(settings.route))
        params.setPreadDiskIO()
        if (System.getProperty("spike.log") != null) {
            params.settings = params.settings.setInteger(int_types.alert_mask.swigValue(), 0x7fffffff)
            session.addListener(object : com.frostwire.jlibtorrent.AlertListener {
                override fun types(): IntArray? = null
                override fun alert(alert: com.frostwire.jlibtorrent.alerts.Alert<*>) = System.err.println("alert ${alert.type()} ${alert.message()}")
            })
        }
        session.start(params)
        if (settings.route == Route.Blocked) session.pause()
    }

    override suspend fun changeRoute(route: Route) = withContext(Dispatchers.IO) {
        // why: paused first, so no packet leaves by the old way while the settings change
        session.pause()
        settings = settings.copy(route = route)
        session.applySettings(pack(route))
        if (route != Route.Blocked) session.resume()
    }

    private fun pack(route: Route) = SettingsPack().apply {
        val direct = route == Route.Direct
        val udp = direct || (route as? Route.Proxy)?.carriesUdp == true
        fun flag(which: bool_types, on: Boolean) = setBoolean(which.swigValue(), on)
        // why: libtorrent looks up the names it starts the DHT from outside the proxy, so behind one the DHT stays off
        setEnableDht(direct || (udp && System.getProperty("spike.keepDht") != null))
        setEnableLsd(false)
        flag(bool_types.enable_upnp, false)
        flag(bool_types.enable_natpmp, false)
        flag(bool_types.enable_outgoing_utp, udp)
        flag(bool_types.enable_incoming_utp, udp)
        flag(bool_types.anonymous_mode, !direct)
        // why: until a file is chosen this side wants nothing, and two sides that want nothing hang up; without these it takes a minute to come back
        flag(bool_types.close_redundant_connections, false)
        // why: what was asked before a seek arrives first, so a shorter queue is a shorter wait
        setInteger(int_types.request_queue_time.swigValue(), 1)
        setInteger(int_types.min_reconnect_time.swigValue(), 1)
        setInteger(int_types.upload_rate_limit.swigValue(), (settings.uploadLimit ?: 0).toInt())
        System.getProperty("spike.dht")?.let { dhtBootstrapNodes = it }
        if (System.getProperty("spike.keepWebsocket") == null) webtorrentStunServer = ""
        // why: without a listening socket libtorrent announces to no tracker, so a proxied session listens where only the device reaches it
        listenInterfaces(if (direct) "0.0.0.0:0" else "127.0.0.1:0")
        if (route is Route.Proxy) {
            proxyType(if (route.user != null) ProxyType.SOCKS5_PW else ProxyType.SOCKS5)
            proxyHostname(route.host)
            proxyPort(route.port)
            proxyUsername(route.user.orEmpty())
            proxyPassword(route.password.orEmpty())
            proxyHostnames(true)
            proxyPeerConnections(true)
            proxyTrackerConnections(true)
        } else {
            proxyType(ProxyType.NONE)
        }
    }

    private suspend fun resumeData(handle: TorrentHandle): AddTorrentParams {
        val done = CompletableDeferred<AddTorrentParams>()
        val listener = object : AlertListener {
            override fun types() = intArrayOf(AlertType.SAVE_RESUME_DATA.swig(), AlertType.SAVE_RESUME_DATA_FAILED.swig())

            override fun alert(alert: Alert<*>) {
                // why: an alert's memory is gone after this call, so the state is copied out as bytes
                if (alert is SaveResumeDataAlert) done.complete(AddTorrentParams.readResumeData(AddTorrentParams.writeResumeData(alert.params()).bencode()))
            }
        }
        session.addListener(listener)
        handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT.or_(TorrentHandle.FLUSH_DISK_CACHE))
        return done.await().also { session.removeListener(listener) }
    }

    override suspend fun open(source: TorrentSource): Torrent = withContext(Dispatchers.IO) {
        val params = when (source) {
            is TorrentSource.Link -> AddTorrentParams.parseMagnetUri(source.magnet)
            is TorrentSource.File -> AddTorrentParams().apply { torrentInfo(TorrentInfo(source.bytes)) }
        }
        if (settings.route != Route.Direct && System.getProperty("spike.keepWebsocket") == null) {
            // why: WebTorrent goes over WebRTC, which does not follow the proxy
            params.trackers(params.trackers().filterNot { it.startsWith("ws") })
        }
        val hashes = params.torrentInfo()?.infoHashes() ?: params.infoHashes
        val id = if (hashes.hasV1()) hashes.v1.toHex() else hashes.best.toHex()
        val folder = settings.temporaryData.resolve(id).createDirectories()
        params.savePath(folder.toString())
        val unmanaged = params.flags().and_(TorrentFlags.AUTO_MANAGED.inv()).and_(TorrentFlags.PAUSED.inv())
        val idle = unmanaged.or_(libtorrent.getDefault_dont_download())
        // why: a .torrent file needs nobody until a file is chosen; connecting before that, libtorrent never went back to the people who hung up
        params.flags(if (source is TorrentSource.File) idle.or_(TorrentFlags.PAUSED) else idle)
        val handle = SessionHandle(session.swig()).addTorrent(params, ErrorCode(error_code()))
        JlibtorrentTorrent(id, handle, folder)
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        scope.cancel()
        session.stop()
    }

    private inner class JlibtorrentTorrent(override val id: String, private var handle: TorrentHandle, private val folder: Path) : Torrent {
        override val status = MutableStateFlow(TorrentStatus())
        private val focus = Focus()
        private val watch = scope.launch {
            while (true) {
                val now = handle.takeIf { it.isValid }?.status() ?: break
                status.value = TorrentStatus(
                    people = now.numPeers(),
                    downloadSpeed = now.downloadPayloadRate().toLong(),
                    uploadSpeed = now.uploadPayloadRate().toLong(),
                    downloaded = now.allTimeDownload(),
                    uploaded = now.allTimeUpload(),
                )
                delay(250)
            }
        }

        private suspend fun details(): TorrentInfo {
            while (true) handle.torrentFile()?.takeIf { it.isValid && it.numFiles() > 0 }?.let { return it } ?: delay(50)
        }

        /**
         * Once everything wanted has arrived, libtorrent forgets how to go back to the people who then hung up, and the next file waits for ever.
         * Adding the torrent again from its own state, without checking the data, starts with a clean list of people.
         */
        private suspend fun choose(file: TorrentFile) = withContext(Dispatchers.IO) {
            val info = details()
            val now = handle.status()
            if (now.isFinished && now.totalDone() > 0 && handle.filePriority(info.indexOf(file)) == Priority.IGNORE) {
                handle.pause()
                val state = resumeData(handle)
                val old = handle
                session.remove(old)
                while (old.inSession()) delay(5)
                handle = SessionHandle(session.swig()).addTorrent(state, ErrorCode(error_code()))
            }
            // why: with priority 0 libtorrent keeps the bytes in its part file, not in the file
            handle.filePriority(info.indexOf(file), Priority.NORMAL)
            handle.unsetFlags(TorrentFlags.PAUSED)
        }

        override suspend fun files(): List<TorrentFile> = details().files().let { all ->
            (0 until all.numFiles()).filterNot(all::padFileAt).map { TorrentFile(all.filePath(it), all.fileSize(it)) }
        }

        override suspend fun reader(file: TorrentFile): TorrentReader {
            choose(file)
            return JlibtorrentReader({ handle }, details(), file, folder, focus)
        }

        override suspend fun download(file: TorrentFile, target: Path) = withContext(Dispatchers.IO) {
            val info = details()
            choose(file)
            val pieces = pieces(info, file)
            handle.prioritizePieces(Array(info.numPieces()) { if (it in pieces) Priority.NORMAL else Priority.IGNORE })
            while (!pieces.all(handle::havePiece)) delay(100)
            handle.flushCache()
            target.parent.createDirectories()
            Files.copy(folder.resolve(file.path), target, StandardCopyOption.REPLACE_EXISTING)
            Unit
        }

        override suspend fun stopSharing() = handle.setFlags(TorrentFlags.PAUSED)

        override suspend fun remove() {
            watch.cancel()
            session.remove(handle, SessionHandle.DELETE_FILES.or_(SessionHandle.DELETE_PARTFILE))
        }
    }
}

private fun TorrentInfo.indexOf(file: TorrentFile) = (0 until numFiles()).first { files().filePath(it) == file.path }

private fun pieces(info: TorrentInfo, file: TorrentFile): IntRange {
    val from = info.files().fileOffset(info.indexOf(file))
    return (from / info.pieceLength()).toInt()..((from + file.size - 1).coerceAtLeast(from) / info.pieceLength()).toInt()
}

/** The reader that moved last says what to fetch: a player that seeks leaves its old connection waiting for bytes it no longer wants. */
private class Focus {
    private val readers = mutableListOf<JlibtorrentReader>()

    @Synchronized
    fun take(reader: JlibtorrentReader) {
        readers.lastOrNull()?.takeIf { it !== reader }?.release()
        readers -= reader
        readers += reader
    }

    @Synchronized
    fun has(reader: JlibtorrentReader) = readers.lastOrNull() === reader

    @Synchronized
    fun drop(reader: JlibtorrentReader) {
        reader.release()
        readers -= reader
    }
}

private class JlibtorrentReader(
    private val current: () -> TorrentHandle,
    info: TorrentInfo,
    file: TorrentFile,
    folder: Path,
    private val focus: Focus,
) : TorrentReader {
    override val size = file.size
    private val length = info.pieceLength().toLong()
    private val offset = info.files().fileOffset(info.indexOf(file))
    private val last = pieces(info, file).last
    private val path = folder.resolve(file.path).toFile()
    private val wanted = sortedSetOf<Int>()
    private var data: RandomAccessFile? = null
    private var next = -1L

    private val handle get() = current()

    override suspend fun read(position: Long, into: ByteArray): Int {
        if (position >= size) return -1
        val at = offset + position
        val piece = (at / length).toInt()
        // why: a read that follows the one before it keeps its place in the queue; a jump takes the lead
        if (position != next) focus.take(this)
        while (true) {
            if (focus.has(this)) want(piece)
            if (handle.havePiece(piece)) break
            delay(10)
        }
        val take = minOf(into.size.toLong(), (piece + 1) * length - at, size - position).toInt()
        return withContext(Dispatchers.IO) {
            val source = data ?: RandomAccessFile(path, "r").also { data = it }
            source.seek(position)
            source.readFully(into, 0, take)
            next = position + take
            take
        }
    }

    @Synchronized
    private fun want(first: Int) {
        if (wanted.isNotEmpty() && wanted.first() == first) return
        val urgent = first + maxOf(2, (URGENT_BYTES / length).toInt())
        val window = first..minOf(last, first + (AHEAD_BYTES / length).toInt())
        wanted.filterNot(window::contains).forEach(::unwant)
        for (piece in window) {
            if (handle.havePiece(piece)) continue
            if (wanted.add(piece)) handle.piecePriority(piece, Priority.SIX)
            if (piece <= urgent) handle.setPieceDeadline(piece, (piece - first) * DEADLINE_STEP_MS)
        }
        wanted += first
    }

    private fun unwant(piece: Int) {
        wanted -= piece
        if (handle.havePiece(piece)) return
        handle.resetPieceDeadline(piece)
        handle.piecePriority(piece, Priority.NORMAL)
    }

    @Synchronized
    fun release() = wanted.toList().forEach(::unwant)

    override fun close() {
        focus.drop(this)
        data?.close()
    }
}
