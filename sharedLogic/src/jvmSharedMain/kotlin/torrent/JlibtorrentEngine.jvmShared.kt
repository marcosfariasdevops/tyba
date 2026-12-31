package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.AnnounceEntry
import com.frostwire.jlibtorrent.ErrorCode
import com.frostwire.jlibtorrent.InfoHash
import com.frostwire.jlibtorrent.Priority
import com.frostwire.jlibtorrent.ProxyType
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.TorrentStatus.State
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.SaveResumeDataAlert
import com.frostwire.jlibtorrent.swig.error_code
import com.frostwire.jlibtorrent.swig.libtorrent
import com.frostwire.jlibtorrent.swig.settings_pack.bool_types
import com.frostwire.jlibtorrent.swig.settings_pack.int_types
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import java.nio.file.Path as NioPath

private const val URGENT_BYTES = 4L * 1024 * 1024
private const val AHEAD_BYTES = 32L * 1024 * 1024
private const val DEADLINE_STEP_MS = 50
private const val MAX_PEOPLE = 100
private const val WEBSOCKET = "ws"
private val STATUS_EVERY = 500.milliseconds
private val LOOK_AGAIN = 250.milliseconds
private val STATE_WAIT = 10.seconds
private val GIVE_BACK_WAIT = 2.seconds
private val LINGER = 5.seconds
private const val COPY_BYTES = 256 * 1024
private const val SAME_ROOM_BYTES = 64L * 1024 * 1024

// why: a disk that is full can still show some blocks as free, more of them the larger they are
private const val NO_ROOM_BYTES = 1024L * 1024

// why: nothing listens there, so an engine that dialed while blocked would reach nobody
private val NOWHERE = TorrentRoute.Proxy("127.0.0.1", 1)

/** A failure in this file's own words, which name no torrent and no file. */
private class EngineException(message: String) : IOException(message)

/** The [TorrentEngine] over jlibtorrent (libtorrent inside the app's own process), the only code that knows it (ADR 0028). */
public class JlibtorrentEngine(
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Gives the second file a second name, the first, for the same data; fails where the system has no such thing. */
    private val link: (NioPath, NioPath) -> Unit = { name, file -> Files.createLink(name, file) },
    /** The bytes that can be written now to the disk of a folder that exists, without what the system could clear: on Android that counts this very data. */
    private val usableBytes: (File) -> Long,
) : TorrentEngine {
    private class Session(val setup: TorrentSetup, ioDispatcher: CoroutineDispatcher) {
        val manager = SessionManager(false)
        val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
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
        val next = Session(setup, ioDispatcher)
        session = next
        val params = SessionParams(pack(setup.route))
        // why: the default maps files into memory, and a full disk then kills the process instead of failing a write; the pread one says that a piece is there
        // some milliseconds before it is on the disk, and a reader then gets zeros
        params.setPosixDiskIO()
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
        val id = hashes.id()
        now.open.getOrPut(id) {
            val folder = now.setup.temporaryData / id
            if (!folder.toFile().isDirectory && !folder.toFile().mkdirs()) throw EngineException("No folder for the torrent")
            params.savePath(folder.toString())
            params.trackers(params.trackers().filterNot { it.startsWith(WEBSOCKET) })
            // why: libtorrent looks up the DHT nodes a link or a file names by itself, outside any proxy
            params.dhtNodes(emptyList())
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

    override suspend fun details(file: TorrentSource.File): TorrentDetails = native {
        val info = TorrentInfo(file.bytes.toByteArray())
        TorrentDetails(info.infoHashes().id(), info.name(), info.list(), info.makeMagnetUri())
    }

    override suspend fun freeBytes(folder: Path): Long? = files { generateSequence(folder.toFile().absoluteFile) { it.parentFile }.firstOrNull { it.exists() }?.let(usableBytes) }

    override suspend fun stop(): Unit = native { endSession() }

    private fun endSession() {
        val now = session ?: return
        session = null
        now.ended = true
        now.scope.cancel()
        now.manager.stop()
        now.news.update { it + 1 }
    }

    private fun InfoHash.id() = if (hasV1()) v1.toHex() else best.toHex()

    private fun TorrentInfo.path(index: Int) = files().filePath(index).replace(File.separatorChar, '/')

    private fun TorrentInfo.numbers() = (0 until numFiles()).filterNot(files()::padFileAt)

    private fun TorrentInfo.list() = numbers().map { TorrentFile(path(it), files().fileSize(it)) }

    private fun running() = session ?: throw EngineException("The engine is not running")

    private fun Session.add(params: AddTorrentParams): TorrentHandle {
        val error = ErrorCode(error_code())
        val handle = SessionHandle(manager.swig()).addTorrent(params, error)
        if (error.isError || !handle.isValid) throw EngineException("The torrent could not be opened (${error.value()})")
        return handle
    }

    // why: asked anew, since the wrapper's answer can be from before the check began
    private fun TorrentHandle.isChecking() = status(true).state().let { it == State.CHECKING_FILES || it == State.CHECKING_RESUME_DATA }

    /** Takes the torrent out of the session; with [forGood], what it keeps of files nobody chose goes too. */
    private suspend fun Session.letGo(handle: TorrentHandle, forGood: Boolean = false) {
        // why: the library writes that file once more when it frees the torrent, which can be after its folder was deleted, unless it deletes it itself
        if (forGood) manager.remove(handle, SessionHandle.DELETE_PARTFILE) else manager.remove(handle)
        // why: the library frees the torrent on a thread of its own, and a question about a freed one is an error
        while (runCatching { handle.inSession() }.getOrDefault(false)) delay(5)
    }

    /** Runs [block] on a thread that may block, alone; every failure comes out as [IOException]. */
    private suspend fun <T> native(block: suspend () -> T): T = files { turn.withLock { block() } }

    /** Runs [block] on a thread that may block. */
    private suspend fun <T> files(block: suspend () -> T): T = withContext(ioDispatcher) {
        // why: the library's and the system's messages can hold a file's name, which stays out of crash reports, so only the kind of failure is kept
        runCatchingContained { block() }.getOrElse {
            throw when (it) {
                // why: a library that this device cannot load leaves torrents unusable, not the app
                is LinkageError -> TorrentsUnavailableException()

                is EngineException, is TorrentDiskException, is TorrentsUnavailableException, is Error -> it

                else -> EngineException("The torrent engine failed: ${it::class.simpleName}")
            }
        }
    }

    /** Runs [look] until it gives something, each time something arrives. */
    private suspend fun <T : Any> Session.await(look: suspend () -> T?): T {
        while (true) {
            val seen = news.value
            if (ended) throw EngineException("The engine stopped")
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
        // why: the goodbye to a tracker would leave by the old way when the route changes
        number(int_types.stop_tracker_timeout, 0)
        // why: what was asked before a seek arrives first, so a shorter queue is a shorter wait
        number(int_types.request_queue_time, 1)
        number(int_types.connections_limit, MAX_PEOPLE)
        // why: without a listening socket libtorrent announces to no tracker, so a proxied session listens where only the device reaches it
        listenInterfaces(if (direct) "0.0.0.0:0" else "127.0.0.1:0")
        val proxy = if (route == TorrentRoute.Blocked) NOWHERE else route as? TorrentRoute.Proxy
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

        @Volatile private var removed = false

        /** The engine gave up on the torrent, which happens when it cannot write to the disk. */
        @Volatile private var broken = false

        /** The people libtorrent refuses may only have sent what a full disk then lost. */
        private var refusedUnheard = false

        /** How much had arrived damaged at the last look. */
        private var damaged = 0L

        /** Nothing more is sent until a file is wanted again. */
        private var silenced = false

        // why: what still tidies up after a removed torrent would ask about one that the library is freeing right then, which is an error
        private val isThere get() = !session.ended && !removed && handle.isValid

        private val watching = session.scope.launch {
            while (true) {
                native {
                    if (!isThere) return@native
                    val now = handle.status()
                    status.value = read(now)
                    lookForFullDisk(now)
                }
                delay(STATUS_EVERY)
            }
        }

        // why: without being told to ask again, the library's wrapper gives the same answer for half a second
        private fun statusNow() = handle.status(true)

        private fun lookForFullDisk(now: com.frostwire.jlibtorrent.TorrentStatus) {
            // why: a disk whose room cannot be read is not known to be full
            val lost = now.totalFailedBytes() > damaged && runCatching { usableBytes(folder.toFile()) }.getOrDefault(Long.MAX_VALUE) < NO_ROOM_BYTES
            damaged = now.totalFailedBytes()
            // why: a full disk is no error to libtorrent, which then only stops asking for more; and it never tells that the last few KB of a write
            // found no room, so the piece only looks damaged
            if ((now.errorCode().isError || handle.hasFlag(TorrentFlags.UPLOAD_MODE) || lost) && !broken) {
                broken = true
                refusedUnheard = true
                session.news.update { it + 1 }
            }
        }

        private fun read(now: com.frostwire.jlibtorrent.TorrentStatus) = TorrentStatus(
            people = now.numPeers(),
            downloadSpeed = now.downloadPayloadRate().toLong(),
            uploadSpeed = now.uploadPayloadRate().toLong(),
            downloaded = now.allTimeDownload(),
            uploaded = now.allTimeUpload(),
            checking = now.state() == State.CHECKING_FILES || now.state() == State.CHECKING_RESUME_DATA,
        )

        // why: the details live in the library's memory, which goes with the torrent, so they are read inside the turn and never handed out
        private suspend fun <T : Any> details(read: (TorrentInfo) -> T): T = session.await { open().torrentFile()?.takeIf { it.isValid && it.numFiles() > 0 }?.let(read) }

        private fun open(): TorrentHandle {
            if (broken) throw TorrentDiskException()
            return handle.takeIf { isThere } ?: throw EngineException("The torrent is closed")
        }

        override suspend fun files(): List<TorrentFile> = details { it.list() }

        /** Where [file] is in the torrent's pieces, for who wants it: a torrent that could not be stored gets another try. */
        private suspend fun place(file: TorrentFile): Place {
            native { recover() }
            return details { info -> info.place((0 until info.numFiles()).firstOrNull { info.path(it) == file.path } ?: throw EngineException("No such file in the torrent")) }
        }

        private fun TorrentInfo.place(index: Int) = Place(index, files().fileOffset(index), files().fileSize(index), pieceLength().toLong(), File(folder.toFile(), files().filePath(index)))

        private fun recover() {
            if (!broken || !isThere) return
            handle.swig().clear_error()
            handle.unsetFlags(TorrentFlags.UPLOAD_MODE)
            // why: some errors pause it as well
            if (!silenced) handle.unsetFlags(TorrentFlags.PAUSED)
            broken = false
        }

        /** Adds the torrent again from its own state, with what is wanted of it, so it starts with a clean list of people and asks its trackers again; at rest when [paused], and without the data of [dropped]. */
        suspend fun renew(paused: Boolean = false, dropped: List<Place> = emptyList()) {
            if (!isThere) return
            // why: what was lost since the last look would be forgotten with the old torrent, and the people refused for it stay refused in the new one
            lookForFullDisk(statusNow())
            recover()
            val state = session.stateOf(handle)
            // why: a disk that filled just now is not known to be full yet, and the state would keep the torrent from writing
            state.flags(state.flags().and_(TorrentFlags.UPLOAD_MODE.inv()))
            if (paused) state.flags(state.flags().or_(TorrentFlags.PAUSED))
            if (refusedUnheard) {
                state.peers(state.peers() + state.bannedPeers())
                state.bannedPeers(emptyList())
                state.forgetUnfinished()
            }
            state.forget(dropped.flatMap { it.pieces })
            // why: a caller cancelled in between would leave every other holder without the torrent
            withContext(NonCancellable) {
                session.letGo(handle)
                dropped.forEach { it.file.delete() }
                handle = session.add(state)
                refusedUnheard = false
                damaged = 0
                leader?.forget()
            }
        }

        // why: libtorrent also counts what a full disk lost as written; a piece whose parts all count is then checked against a file without them at every
        // new try, which stops the torrent again or leaves the piece waiting for ever, so a piece that was not checked yet comes anew
        private fun AddTorrentParams.forgetUnfinished() {
            val params = swig()
            params.set_unfinished_pieces(params.get_unfinished_pieces().apply { clear() })
        }

        private fun AddTorrentParams.forget(pieces: List<Int>) {
            if (pieces.isEmpty()) return
            val params = swig()
            val (have, verified, unfinished) = Triple(params.get_have_pieces(), params.get_verified_pieces(), params.get_unfinished_pieces())
            for (piece in pieces) {
                if (piece < have.size()) have.clear_bit(piece)
                if (piece < verified.size()) verified.clear_bit(piece)
                unfinished.remove(piece)
            }
            params.set_have_pieces(have)
            params.set_verified_pieces(verified)
            params.set_unfinished_pieces(unfinished)
        }

        override suspend fun drop(paths: Set<String>): Unit = withContext(NonCancellable) {
            native {
                if (!isThere) return@native
                val info = handle.torrentFile()?.takeIf { it.isValid } ?: return@native
                val places = info.numbers().filter { info.path(it) in paths }.map { info.place(it) }
                val here = places.filter { it.file.exists() }
                val edges = info.edges(here)
                // why: an error since the last look has paused the torrent, which is not the same as one that was at rest
                lookForFullDisk(statusNow())
                recover()
                val resting = handle.flags().and_(TorrentFlags.PAUSED).non_zero()
                // why: libtorrent never forgets a piece it has, nor whom it refused, so the torrent is added again without them
                if (here.isNotEmpty() || refusedUnheard) renew(paused = true, here)
                places.forEach { handle.filePriority(it.index, Priority.IGNORE) }
                giveBack(edges)
                if (!resting) handle.unsetFlags(TorrentFlags.PAUSED)
            }
        }

        /** The pieces that hold both the end of a file of [gone] and a part of one that stays, as the files have them now. */
        private fun TorrentInfo.edges(gone: List<Place>): Map<Int, ByteArray> {
            val all = numbers().map { place(it) }
            val leaving = gone.map { it.index }.toSet()
            return gone.filter { it.size > 0 }.flatMap { listOf(it.pieces.first, it.pieces.last) }.distinct().filter(handle::havePiece).mapNotNull { piece ->
                val parts = all.filter { piece in it.pieces }
                // why: what came with a piece of a file nobody chose is not in that file
                val readable = parts.any { it.index !in leaving } && parts.all { it.file.exists() }
                val bytes = ByteArray(pieceSize(piece))
                // why: a file that was cut short since has nothing to give back
                if (readable && runCatching { parts.forEach { it.read(piece, bytes) } }.isSuccess) piece to bytes else null
            }.toMap()
        }

        /** Puts the pieces of [edges] back, so the file that stays is still whole and can be shared. */
        private suspend fun giveBack(edges: Map<Int, ByteArray>) {
            if (edges.isEmpty()) return
            // why: libtorrent ignores what it is given before it has looked at its own state; without the pieces the file only has to fetch them again
            withTimeoutOrNull(GIVE_BACK_WAIT) {
                while (handle.isChecking()) delay(5)
                edges.forEach { (piece, bytes) -> handle.addPiece(piece, bytes) }
                while (!edges.keys.all(handle::havePiece)) delay(5)
            }
        }

        /**
         * Ends that a finished download is one with the torrent's data where a piece of it that [place] needs is missing: it was edited since, and the engine would
         * write what others send into it.
         */
        private suspend fun partFromEdited(place: Place) {
            val near = details { info -> info.numbers().map { info.place(it) }.filter { it.pieces.any(place.pieces::contains) } }
            val twice = files { near.filter { it.file.hasTwoNames() } }
            if (twice.isEmpty()) return
            val edited = session.await {
                val missing = twice.filter { other -> other.pieces.any { it in place.pieces && !open().havePiece(it) } }
                val known = missing.isEmpty() || !open().isChecking()
                // why: a torrent at rest is not looked through
                if (!known) handle.unsetFlags(TorrentFlags.PAUSED)
                missing.takeIf { known }
            }
            files {
                for (one in edited) {
                    if (usableBytes(folder.toFile()) < one.file.length()) throw TorrentDiskException()
                    val own = File.createTempFile("own", null, folder.toFile())
                    copy(one.file, own)
                    Files.move(own.toPath(), one.file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            }
        }

        // why: Windows does not say how many names a file has
        private fun File.hasTwoNames() = isFile && runCatching { Files.getAttribute(toPath(), "unix:nlink") as Int > 1 }.getOrDefault(false)

        /** Starts to fetch the file at [place]; the caller calls [leave] for it. */
        private suspend fun want(place: Place) {
            // why: libtorrent stops looking through what is on the disk when the priorities change meanwhile, and fetches what it had not reached.
            // One at rest only starts to look once it goes on, so there is nothing to wait for
            session.await { true.takeUnless { open().let { !it.hasFlag(TorrentFlags.PAUSED) && it.isChecking() } } }
            // why: a caller cancelled once the file is wanted would never leave it
            withContext(NonCancellable) { native { start(place) } }
        }

        private suspend fun start(place: Place) {
            if (session.ended) throw EngineException("The engine stopped")
            val now = open().status()
            // why: once everything wanted has arrived, or while only the file list was wanted, libtorrent forgets how to go back to the people who then hung up, and the next file
            // waits for ever; added again from its own state, the torrent starts with a clean list of people
            if ((now.isFinished || refusedUnheard) && !place.pieces.all(handle::havePiece)) {
                // why: at rest until the file is wanted; connected before that, it hangs up again and waits for ever
                renew(paused = true)
            }
            wanted[place.index] = (wanted[place.index] ?: 0) + 1
            handle.filePriority(place.index, Priority.NORMAL)
            handle.uploadLimit = 0
            silenced = false
            handle.unsetFlags(TorrentFlags.PAUSED)
        }

        /** Stops fetching the file at [place] once nobody wants it. */
        private suspend fun leave(place: Place) = native {
            if (!isThere) return@native
            val left = (wanted[place.index] ?: 1) - 1
            wanted[place.index] = left
            if (left == 0) handle.filePriority(place.index, Priority.IGNORE)
            // why: once nothing more is to be stored, what is here can be shared again
            if (wanted.values.all { it == 0 }) recover()
        }

        // why: a file not begun yet; how much of one that was is on the disk is not known
        private suspend fun findRoom(place: Place) = files { if (!place.file.exists() && usableBytes(folder.toFile()) < place.size) throw TorrentDiskException() }

        /** Fails when a copy of the file at [place] will not fit beside its data, in the folder of [target], before anything of it is fetched. */
        private suspend fun findRoomForCopy(place: Place, target: File) = files {
            val here = folder.toFile()
            val into = target.folder()
            if (place.size == 0L || canLink(here, into)) return@files
            val toCome = if (place.file.exists() || !sharesRoom(here, into)) 0 else place.size
            // why: a file that is replaced leaves its room to the new one
            if (usableBytes(into) + target.length() < place.size + toCome) throw TorrentDiskException()
        }

        private fun File.folder() = absoluteFile.parentFile?.also { it.mkdirs() } ?: throw TorrentDiskException()

        private fun canLink(here: File, into: File): Boolean {
            val probe = File.createTempFile("probe", null, here)
            val name = File(into, probe.name)
            val linked = runCatching { link(name.toPath(), probe.toPath()) }.isSuccess
            name.delete()
            probe.delete()
            return linked
        }

        // why: Android shows one disk under two names, so its numbers tell, and those move a little while other apps write
        private fun sharesRoom(one: File, other: File) = one.totalSpace == other.totalSpace && abs(one.freeSpace - other.freeSpace) < SAME_ROOM_BYTES

        override suspend fun reader(file: TorrentFile): TorrentReader = place(file).let { place ->
            findRoom(place)
            partFromEdited(place)
            want(place)
            Reader(place)
        }

        override suspend fun download(file: TorrentFile, target: Path, onProgress: (Long) -> Unit) {
            val place = place(file)
            findRoom(place)
            findRoomForCopy(place, target.toFile())
            partFromEdited(place)
            want(place)
            try {
                session.await {
                    // why: libtorrent counts the parts of a piece that is not whole yet, so all the bytes can be there while the last piece still waits for somebody
                    onProgress(open().fileProgress()[place.index].coerceIn(0, maxOf(0, place.size - 1)))
                    true.takeIf { place.pieces.all(handle::havePiece) }
                }
                onProgress(place.size)
                files { give(place, target.toFile()) }
            } finally {
                session.scope.launch { leave(place) }
            }
        }

        /** Puts the whole file at [target]: as a second name of the same data where the system lets it, which takes no room, else as a copy. */
        private suspend fun give(place: Place, target: File) {
            val into = target.folder()
            if (target.isFile) target.delete()
            val linked = place.size > 0 && runCatching { link(target.toPath(), place.file.toPath()) }.isSuccess
            if (linked) return
            if (usableBytes(into) < place.size) throw TorrentDiskException()
            if (place.size == 0L) target.createNewFile() else copy(place.file, target)
            if (target.length() != place.size) {
                target.delete()
                throw EngineException("The file is not whole")
            }
        }

        // why: outside the turn, since a large file takes minutes, and a change of route or a stop must not wait for it
        private suspend fun copy(file: File, target: File) {
            var whole = false
            try {
                target.outputStream().use { out ->
                    file.inputStream().use { from ->
                        val part = ByteArray(COPY_BYTES)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            if (session.ended || removed) throw EngineException("The torrent is closed")
                            val count = from.read(part)
                            if (count < 0) break
                            out.write(part, 0, count)
                        }
                    }
                }
                whole = true
            } finally {
                if (!whole) target.delete()
            }
        }

        override suspend fun stopSharing(): Unit = native {
            // why: libtorrent cannot fetch without also offering, so while a file still arrives the rate goes to its lowest instead
            if (open().status().isFinished) {
                silenced = true
                handle.setFlags(TorrentFlags.PAUSED)
            } else {
                handle.uploadLimit = 1
            }
        }

        override suspend fun remove(keepData: Boolean): Unit = withContext(NonCancellable) {
            native {
                val wasThere = isThere
                removed = true
                watching.cancel()
                if (session.ended) return@native
                session.open -= id
                if (wasThere) session.letGo(handle, forGood = !keepData)
                session.news.update { it + 1 }
                if (!keepData) folder.toFile().deleteRecursively()
            }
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
                // why: a read that follows the one before it keeps its place in the queue; a jump takes the lead, and so does any read once the leader is gone
                var jumped = position != next
                val file = session.await {
                    if (closed) throw EngineException("The reader is closed")
                    if (jumped || leader == null) lead()
                    jumped = false
                    if (leader === this) fetch(piece)
                    if (open().havePiece(piece)) data ?: RandomAccessFile(place.file, "r").also { data = it } else null
                }
                val take = minOf(into.size.toLong(), (piece + 1) * place.pieceLength - at, size - position).toInt()
                files {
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
                session.scope.launch {
                    native {
                        if (isThere) release()
                        if (leader === this@Reader) leader = null
                    }
                    // why: a player that seeks closes one reader and opens the next, and a file nobody wants in between hangs up on everyone
                    delay(LINGER)
                    leave(place)
                }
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
                    done.completeExceptionally(EngineException("The torrent's state could not be read"))
                }
            }
        }
        manager.addListener(listener)
        try {
            handle.saveResumeData(TorrentHandle.SAVE_INFO_DICT.or_(TorrentHandle.FLUSH_DISK_CACHE))
            return withTimeoutOrNull(STATE_WAIT) { done.await() } ?: throw EngineException("The torrent's state did not come")
        } finally {
            manager.removeListener(listener)
        }
    }

    private fun Alert<*>.isFor(handle: TorrentHandle) = (this as? com.frostwire.jlibtorrent.alerts.TorrentAlert<*>)?.handle()?.infoHash() == handle.infoHash()

    /** A file's number, first byte and size in the torrent, and the [file] on disk that holds what arrived of it. */
    private class Place(val index: Int, val offset: Long, val size: Long, val pieceLength: Long, val file: File) {
        val pieces: IntRange = if (size == 0L) IntRange.EMPTY else (offset / pieceLength).toInt()..((offset + size - 1) / pieceLength).toInt()

        /** Puts what [piece] has of this file where it belongs in the [bytes] of that piece. */
        fun read(piece: Int, bytes: ByteArray) {
            val start = piece * pieceLength
            val from = maxOf(offset, start)
            val until = minOf(offset + size, start + bytes.size)
            RandomAccessFile(file, "r").use {
                it.seek(from - offset)
                it.readFully(bytes, (from - start).toInt(), (until - from).toInt())
            }
        }
    }
}
