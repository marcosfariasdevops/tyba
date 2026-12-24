package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.AnnounceEntry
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import okio.Path
import java.io.File
import java.io.RandomAccessFile
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val URGENT_BYTES = 4L * 1024 * 1024
private const val AHEAD_BYTES = 32L * 1024 * 1024
private const val DEADLINE_STEP_MS = 50
private const val MAX_PEOPLE = 100
private const val WEBSOCKET = "ws"
private val STATUS_EVERY = 500.milliseconds
private val LOOK_AGAIN = 250.milliseconds
private val STATE_WAIT = 10.seconds

/** The [TorrentEngine] over jlibtorrent (libtorrent inside the app's own process), the only code that knows it (ADR 0028). */
public class JlibtorrentEngine : TorrentEngine {
    private class Session(val setup: TorrentSetup) {
        val manager = SessionManager(false)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val open = mutableMapOf<String, JlibtorrentTorrent>()

        /** Moves whenever something arrived, or the session ended: what waits looks again. */
        val news = MutableStateFlow(0L)

        @Volatile var ended = false
    }

    // why: a call on a session that is being torn down crashes the process, so every call into the library takes its turn
    private val turn = Mutex()
    private var session: Session? = null

    override suspend fun start(setup: TorrentSetup): Unit = native {
        endSession()
        val next = Session(setup)
        session = next
        val params = SessionParams(pack(setup.route))
        // why: the default maps files into memory, and a full disk then kills the process instead of failing a write
        params.setPreadDiskIO()
        next.manager.addListener(object : AlertListener {
            override fun types() = intArrayOf(AlertType.PIECE_FINISHED.swig(), AlertType.METADATA_RECEIVED.swig(), AlertType.TORRENT_FINISHED.swig())

            override fun alert(alert: Alert<*>) = next.news.update { it + 1 }
        })
        next.manager.start(params)
        if (setup.route == TorrentRoute.Blocked) next.manager.pause()
    }

    override suspend fun changeRoute(route: TorrentRoute): Unit = native {
        val now = running()
        // why: paused first, so no packet leaves by the old way while the settings change
        now.manager.pause()
        now.manager.applySettings(pack(route))
        if (route == TorrentRoute.Blocked) return@native
        // why: the pause hung up on everyone, and libtorrent did not go back to them
        now.open.values.forEach { it.renew() }
        now.manager.resume()
    }

    override suspend fun open(source: TorrentSource): Torrent = native {
        val now = running()
        val params = when (source) {
            is TorrentSource.Link -> AddTorrentParams.parseMagnetUri(source.magnet)
            is TorrentSource.File -> AddTorrentParams().apply { torrentInfo(TorrentInfo(source.bytes.toByteArray())) }
        }
        val hashes = params.torrentInfo()?.infoHashes() ?: params.infoHashes
        val id = if (hashes.hasV1()) hashes.v1.toHex() else hashes.best.toHex()
        now.open.getOrPut(id) {
            val folder = now.setup.temporaryData / id
            if (!folder.toFile().isDirectory && !folder.toFile().mkdirs()) throw IOException("No folder for the torrent")
            params.savePath(folder.toString())
            params.trackers(params.trackers().filterNot { it.startsWith(WEBSOCKET) })
            // why: added at rest, so its trackers are gone through before the first connection
            params.flags(params.flags().and_(TorrentFlags.AUTO_MANAGED.inv()).or_(TorrentFlags.PAUSED).or_(libtorrent.getDefault_dont_download()))
            val handle = now.add(params)
            // why: WebTorrent goes over WebRTC, which follows no proxy, and the trackers inside a .torrent file are not in the parameters
            handle.replaceTrackers(handle.trackers().filterNot { it.url().startsWith(WEBSOCKET) }.map { AnnounceEntry(it.url()).apply { tier(it.tier().toShort()) } })
            // why: a .torrent file needs nobody until a file is chosen; connecting before that, libtorrent never went back to the people who hung up
            if (source is TorrentSource.Link) handle.unsetFlags(TorrentFlags.PAUSED)
            JlibtorrentTorrent(now, id, handle, folder)
        }
    }

    override suspend fun stop(): Unit = native { endSession() }

    private fun endSession() {
        val now = session ?: return
        session = null
        now.ended = true
        now.scope.cancel()
        now.manager.stop()
        now.news.update { it + 1 }
    }

    private fun running() = session ?: throw IOException("The engine is not running")

    private fun Session.add(params: AddTorrentParams): TorrentHandle {
        val error = ErrorCode(error_code())
        val handle = SessionHandle(manager.swig()).addTorrent(params, error)
        if (error.isError || !handle.isValid) throw IOException("The torrent could not be opened (${error.value()})")
        return handle
    }

    /** Runs [block] on a thread that may block, alone; the library's own failures come out as [IOException]. */
    private suspend fun <T> native(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        turn.withLock {
            // why: the library's messages can hold a file's name, which stays out of crash reports, so only the kind of failure is kept
            runCatching { block() }.getOrElse { throw if (it is IOException || it is CancellationException || it is Error) it else IOException("The torrent engine failed: ${it::class.simpleName}") }
        }
    }

    /** Runs [look] until it gives something, each time something arrives. */
    private suspend fun <T : Any> Session.await(look: suspend () -> T?): T {
        while (true) {
            val seen = news.value
            if (ended) throw IOException("The engine stopped")
            native { if (ended) null else look() }?.let { return it }
            withTimeoutOrNull(LOOK_AGAIN) { news.first { it != seen } }
        }
    }

    private fun pack(route: TorrentRoute) = SettingsPack().apply {
        val direct = route == TorrentRoute.Direct
        val udp = direct || (route as? TorrentRoute.Proxy)?.carriesUdp == true
        fun flag(which: bool_types, on: Boolean) = setBoolean(which.swigValue(), on)
        fun number(which: int_types, value: Int) = setInteger(which.swigValue(), value)
        // why: libtorrent looks up the names it starts the DHT from outside the proxy, so behind one the DHT stays off
        setEnableDht(direct)
        setEnableLsd(false)
        flag(bool_types.enable_upnp, false)
        flag(bool_types.enable_natpmp, false)
        flag(bool_types.enable_outgoing_utp, udp)
        flag(bool_types.enable_incoming_utp, udp)
        flag(bool_types.anonymous_mode, !direct)
        webtorrentStunServer = ""
        // why: until a file is chosen this side wants nothing, and two sides that want nothing hang up; it then takes a minute to come back
        flag(bool_types.close_redundant_connections, false)
        number(int_types.min_reconnect_time, 1)
        // why: what was asked before a seek arrives first, so a shorter queue is a shorter wait
        number(int_types.request_queue_time, 1)
        number(int_types.connections_limit, MAX_PEOPLE)
        // why: without a listening socket libtorrent announces to no tracker, so a proxied session listens where only the device reaches it
        listenInterfaces(if (direct) "0.0.0.0:0" else "127.0.0.1:0")
        val proxy = route as? TorrentRoute.Proxy
        proxyType(
            if (proxy == null) {
                ProxyType.NONE
            } else if (proxy.user.isEmpty()) {
                ProxyType.SOCKS5
            } else {
                ProxyType.SOCKS5_PW
            },
        )
        proxyHostname(proxy?.host.orEmpty())
        proxyPort(proxy?.port ?: 0)
        proxyUsername(proxy?.user.orEmpty())
        proxyPassword(proxy?.password.orEmpty())
        proxyHostnames(true)
        proxyPeerConnections(true)
        proxyTrackerConnections(true)
    }

    private inner class JlibtorrentTorrent(private val session: Session, override val id: String, private var handle: TorrentHandle, private val folder: Path) : Torrent {
        override val status = MutableStateFlow(TorrentStatus())

        /** How many readers and downloads want each file, by its number. */
        private val wanted = mutableMapOf<Int, Int>()

        // why: a player that seeks leaves its old connection waiting for bytes it no longer wants, so the reader that moved last leads
        private var leader: Reader? = null

        init {
            session.scope.launch {
                while (true) {
                    native { if (!session.ended && handle.isValid) status.value = read(handle.status()) }
                    delay(STATUS_EVERY)
                }
            }
        }

        private fun read(now: com.frostwire.jlibtorrent.TorrentStatus) = TorrentStatus(
            people = now.numPeers(),
            downloadSpeed = now.downloadPayloadRate().toLong(),
            uploadSpeed = now.uploadPayloadRate().toLong(),
            downloaded = now.allTimeDownload(),
            uploaded = now.allTimeUpload(),
        )

        private suspend fun details(): TorrentInfo = session.await { open().torrentFile()?.takeIf { it.isValid && it.numFiles() > 0 } }

        private fun open() = handle.takeIf { it.isValid } ?: throw IOException("The torrent is closed")

        private fun TorrentInfo.path(index: Int) = files().filePath(index).replace(File.separatorChar, '/')

        override suspend fun files(): List<TorrentFile> = details().let { info ->
            (0 until info.numFiles()).filterNot(info.files()::padFileAt).map { TorrentFile(info.path(it), info.files().fileSize(it)) }
        }

        /** Where [file] is in the torrent's pieces. */
        private suspend fun place(file: TorrentFile): Place {
            val info = details()
            val index = (0 until info.numFiles()).firstOrNull { info.path(it) == file.path } ?: throw IOException("No such file in the torrent")
            return Place(index, info.files().fileOffset(index), info.files().fileSize(index), info.pieceLength().toLong(), File(folder.toFile(), info.files().filePath(index)))
        }

        /** Adds the torrent again from its own state, with what is wanted of it, so it starts with a clean list of people and asks its trackers again. */
        suspend fun renew() {
            if (!handle.isValid) return
            val state = session.stateOf(handle)
            val old = handle
            session.manager.remove(old)
            while (old.inSession()) delay(5)
            handle = session.add(state)
            leader?.forget()
        }

        /** Starts to fetch the file at [place]. */
        private suspend fun want(place: Place) = native {
            if (session.ended) throw IOException("The engine stopped")
            val now = open().status()
            // why: once everything wanted has arrived, or while only the file list was wanted, libtorrent forgets how to go back to the people who then hung up, and the next file
            // waits for ever; added again from its own state, the torrent starts with a clean list of people
            if (now.isFinished && !place.pieces.all(handle::havePiece)) {
                renew()
            }
            wanted[place.index] = (wanted[place.index] ?: 0) + 1
            handle.filePriority(place.index, Priority.NORMAL)
            handle.uploadLimit = 0
            handle.unsetFlags(TorrentFlags.PAUSED)
        }

        /** Stops fetching the file at [place] once nobody wants it. */
        private suspend fun leave(place: Place, reader: Reader? = null) = native {
            if (session.ended || !handle.isValid) return@native
            reader?.release()
            if (leader === reader) leader = null
            val left = (wanted[place.index] ?: 1) - 1
            wanted[place.index] = left
            if (left == 0) handle.filePriority(place.index, Priority.IGNORE)
        }

        override suspend fun reader(file: TorrentFile): TorrentReader = place(file).let { place ->
            want(place)
            Reader(place)
        }

        override suspend fun download(file: TorrentFile, target: Path) {
            val place = place(file)
            want(place)
            try {
                session.await { true.takeIf { place.pieces.all(open()::havePiece) } }
                native {
                    target.toFile().absoluteFile.parentFile.mkdirs()
                    if (place.size > 0) place.file.copyTo(target.toFile(), overwrite = true) else target.toFile().writeBytes(ByteArray(0))
                }
            } finally {
                session.scope.launch { leave(place) }
            }
        }

        override suspend fun stopSharing(): Unit = native {
            // why: libtorrent cannot fetch without also offering, so while a file still arrives the rate goes to its lowest instead
            if (open().status().isFinished) handle.setFlags(TorrentFlags.PAUSED) else handle.uploadLimit = 1
        }

        override suspend fun remove(): Unit = native {
            if (session.ended) return@native
            session.open -= id
            session.manager.remove(handle)
            while (handle.inSession()) delay(5)
            session.news.update { it + 1 }
            folder.toFile().deleteRecursively()
        }

        private inner class Reader(private val place: Place) : TorrentReader {
            override val size: Long get() = place.size
            private val ahead = sortedSetOf<Int>()
            private var data: RandomAccessFile? = null
            private var next = -1L

            @Volatile private var closed = false

            override suspend fun read(position: Long, into: ByteArray): Int {
                if (position >= size) return -1
                val at = place.offset + position
                val piece = (at / place.pieceLength).toInt()
                // why: a read that follows the one before it keeps its place in the queue; a jump takes the lead
                var jumped = position != next
                val file = session.await {
                    if (closed) throw IOException("The reader is closed")
                    if (jumped) lead()
                    jumped = false
                    if (leader === this) fetch(piece)
                    if (open().havePiece(piece)) data ?: RandomAccessFile(place.file, "r").also { data = it } else null
                }
                val take = minOf(into.size.toLong(), (piece + 1) * place.pieceLength - at, size - position).toInt()
                withContext(Dispatchers.IO) {
                    file.seek(position)
                    file.readFully(into, 0, take)
                }
                next = position + take
                return take
            }

            private fun lead() {
                leader?.takeIf { it !== this }?.release()
                leader = this
            }

            /** Asks for [first] and what follows before everything else. */
            private fun fetch(first: Int) {
                if (ahead.isNotEmpty() && ahead.first() == first) return
                val urgent = first + maxOf(2, (URGENT_BYTES / place.pieceLength).toInt())
                val window = first..minOf(place.pieces.last, first + (AHEAD_BYTES / place.pieceLength).toInt())
                ahead.filterNot(window::contains).forEach(::drop)
                for (piece in window) {
                    if (handle.havePiece(piece)) continue
                    if (ahead.add(piece)) handle.piecePriority(piece, Priority.SIX)
                    if (piece <= urgent) handle.setPieceDeadline(piece, (piece - first) * DEADLINE_STEP_MS)
                }
                ahead += first
            }

            private fun drop(piece: Int) {
                ahead -= piece
                if (handle.havePiece(piece)) return
                handle.resetPieceDeadline(piece)
                handle.piecePriority(piece, Priority.NORMAL)
            }

            /** Asks for everything again at the next read, since the torrent was added anew. */
            fun forget() = ahead.clear()

            fun release() = ahead.toList().forEach(::drop)

            override fun close() {
                if (closed) return
                closed = true
                session.news.update { it + 1 }
                session.scope.launch { leave(place, this@Reader) }
                data?.close()
            }
        }
    }

    /** What libtorrent needs to take the torrent up again without checking its data. */
    private suspend fun Session.stateOf(handle: TorrentHandle): AddTorrentParams {
        val done = CompletableDeferred<AddTorrentParams>()
        val listener = object : AlertListener {
            override fun types() = intArrayOf(AlertType.SAVE_RESUME_DATA.swig(), AlertType.SAVE_RESUME_DATA_FAILED.swig())

            override fun alert(alert: Alert<*>) {
                if (!alert.isFor(handle)) return
                // why: an alert's memory is gone after this call, so the state is copied out as bytes
                if (alert is SaveResumeDataAlert) {
                    done.complete(AddTorrentParams.readResumeData(AddTorrentParams.writeResumeData(alert.params()).bencode()))
                } else {
                    done.completeExceptionally(IOException("The torrent's state could not be read"))
                }
            }
        }
        manager.addListener(listener)
        try {
            handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT.or_(TorrentHandle.FLUSH_DISK_CACHE))
            return withTimeoutOrNull(STATE_WAIT) { done.await() } ?: throw IOException("The torrent's state did not come")
        } finally {
            manager.removeListener(listener)
        }
    }

    private fun Alert<*>.isFor(handle: TorrentHandle) = (this as? com.frostwire.jlibtorrent.alerts.TorrentAlert<*>)?.handle()?.infoHash() == handle.infoHash()

    /** A file's number, first byte and size in the torrent, and the [file] on disk that holds what arrived of it. */
    private class Place(val index: Int, val offset: Long, val size: Long, val pieceLength: Long, val file: File) {
        val pieces: IntRange = if (size == 0L) IntRange.EMPTY else (offset / pieceLength).toInt()..((offset + size - 1) / pieceLength).toInt()
    }
}
