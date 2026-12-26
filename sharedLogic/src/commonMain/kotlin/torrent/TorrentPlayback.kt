package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.decodeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Arrival
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivalHold
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Nobody sent anything of the file for a while. */
public class TorrentNobodyException : IOException("Nobody is sharing this now")

/** How long [TorrentPlayback] and [TorrentDownloads] wait. */
internal class TorrentWaits(
    /** Without a byte while the player or a download waits for one; the time without a network that torrents may use does not count. */
    val patience: Duration = 2.minutes,
    /** For the subtitles, from the first bytes of the torrent on. */
    val subtitles: Duration = 10.seconds,
    /** Before a torrent the player let go of closes, so the next episode or a retry finds the people still there. */
    val linger: Duration = 10.seconds,
    /** Before a download gives up its turn for want of a network that torrents may use: a tunnel that comes right back costs nothing. */
    val network: Duration = 30.seconds,
)

/** Plays a file of an added torrent while it arrives (docs/torrents.md): each open gets an address of [server] for the players, until it is closed. */
public class TorrentPlayback internal constructor(
    private val added: AddedTorrents,
    private val torrents: Torrents,
    private val prefs: PrefStore,
    /** Null where the platform has none. */
    private val server: FileServer?,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** Holds the subtitles of what is being watched. */
    private val folder: Path,
    private val fileSystem: FileSystem,
    private val waits: TorrentWaits,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher]. */
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val lock = Mutex()

    /** What is open, the ones that linger included. */
    private val sessions = mutableListOf<Session>()

    /** The sizes of the files watched of each open torrent: their data stays until it closes. */
    private val watched = mutableMapOf<String, MutableMap<String, Long>>()

    /**
     * Opens [itemId], an entry of [entries]; [link] brings its torrent when it is not on this device ([AddedTorrents.bring]). Throws
     * [TorrentsUnavailableException] without an engine, [TorrentsOffException] while torrents are off and [TorrentSpaceException] for a file that does not fit.
     */
    public suspend fun open(itemId: String, link: String? = null): ResolvedMedia {
        // why: before anything is added or asked for
        if (!torrents.available) throw TorrentsUnavailableException()
        if (!prefs.prefValue(TorrentsOnPref)) throw TorrentsOffException()
        val id = itemId.substringBefore('/')
        val path = itemId.substringAfter('/')
        val torrent = try {
            added.bring(id, link)
        } catch (e: IOException) {
            // why: turned off while it looked for the files, which says why better than that they did not arrive
            throw if (prefs.prefValue(TorrentsOnPref)) e else TorrentsOffException()
        }
        val entry = torrent?.content?.entries?.firstOrNull { it.file.path == path }
        val source = added.source(id)
        if (server == null || entry == null || source == null) throw IOException("This torrent is not on this device")
        val session = lock.withLock {
            makeRoom(id, entry.file)
            val torrent = torrents.open(source)
            var served = false
            try {
                Session(id, entry, torrent, server).also {
                    sessions += it
                    watched.getOrPut(id, ::mutableMapOf)[path] = entry.file.size
                    served = true
                }
            } finally {
                if (!served) withContext(NonCancellable) { torrent.close() }
            }
        }
        return ResolvedMedia(null, Streams(listOf(Stream(session.url, StreamKind.PROGRESSIVE))), null, null, arriving = session)
    }

    /** The link this device has of the torrent of file [itemId]: in the list, the history or the library. */
    public suspend fun link(itemId: String): String? = added.link(itemId.substringBefore('/'))

    /** Whether file [itemId] is of a torrent that is here with its files known; asks and opens nothing. */
    public suspend fun has(itemId: String): Boolean {
        val here = added.torrent(itemId.substringBefore('/')).first()
        return prefs.prefValue(TorrentsOnPref) && here?.content?.entries.orEmpty().any { it.file.path == itemId.substringAfter('/') }
    }

    /** Closes what lingers when [file] of torrent [id] does not fit beside it, and fails when it does not fit at all. */
    private suspend fun makeRoom(id: String, file: TorrentFile) {
        // why: what it stored of a file that did not fit is the first to go
        sessions.filter { it.closed && it.arrival.value.failure is TorrentDiskException }.forEach { release(it) }
        val allowed = prefs.prefValue(TorrentSpacePref)
        if (file.size > allowed) throw TorrentSpaceException(file.size, allowed)
        val others = watched.flatMap { (torrent, files) -> files.filterKeys { torrent != id || it != file.path }.values }.sum()
        // why: what is there of a file that was already watched is not known, so only a new one is held against the disk
        val short = watched[id]?.contains(file.path) != true && torrents.freeBytes()?.let { it < file.size } == true
        if (others + file.size > allowed || short) sessions.filter { it.closed }.forEach { release(it) }
    }

    /** Deletes what an app that was closed while something played left behind, unless something is open. */
    public suspend fun tidy(): Unit = lock.withLock {
        if (sessions.isNotEmpty()) return@withLock
        withContext(ioDispatcher) {
            try {
                fileSystem.deleteRecursively(folder)
            } catch (_: IOException) {
                // why: the next start tries again
            }
            torrents.tidy()
        }
    }

    // why: the caller holds the lock; a torrent that was let go of must close even when its caller is cancelled
    private suspend fun release(session: Session) = withContext(NonCancellable) {
        if (!sessions.remove(session)) return@withContext
        // why: letting go of a file hangs up on everyone for a moment, so what was watched before goes with the last one of its torrent
        sessions.firstOrNull { it.id == session.id }?.takeOver(session) ?: watched.remove(session.id)
        session.end()
    }

    private inner class Session(val id: String, private val entry: TorrentEntry, private val torrent: OpenTorrent, override val server: FileServer) :
        ArrivingMedia,
        ArrivingFile {
        /** How many reads wait for their bytes. */
        private val waiting = MutableStateFlow(0)
        private val starving = MutableStateFlow(true)
        private val _arrival = MutableStateFlow(Arrival())
        override val arrival: StateFlow<Arrival> = _arrival

        @Volatile
        var closed = false
            private set

        /** The subtitles it wrote. */
        @Volatile
        private var files = emptyList<Path>()
        private val served = server.serve(this)
        private val following: Job = scope.launch { follow() }

        val url: String get() = served.url
        override val size: Long get() = entry.file.size

        private suspend fun follow() = coroutineScope {
            launch {
                combine(torrent.status, torrents.access, ::Pair).collect { (status, access) ->
                    _arrival.update { it.copy(people = status.people, speed = status.downloadSpeed, hold = access.hold) }
                }
            }
            launch {
                torrent.ended.first { it }
                fail(IOException("The torrent was closed"))
            }
            combine(combine(waiting, starving) { reads, now -> reads > 0 && now }, torrents.access.map { it.blocked }, torrent.status.map { it.downloaded to it.checking }, ::Triple).distinctUntilChanged().collectLatest { (waits, blocked, status) ->
                // why: what a download left of the torrent is checked before anything of it is asked for
                if (waits && !blocked && !status.second) {
                    delay(this@TorrentPlayback.waits.patience)
                    fail(TorrentNobodyException())
                }
            }
        }

        private suspend fun fail(cause: IOException) {
            if (closed) return
            val told = if (prefs.prefValue(TorrentsOnPref)) cause else TorrentsOffException()
            _arrival.update { if (it.failure == null) it.copy(failure = told) else it }
        }

        private suspend fun <T> waitingFor(over: () -> Boolean = { false }, block: suspend () -> T): T {
            waiting.update { it + 1 }
            try {
                return block()
            } catch (e: IOException) {
                // why: a seek closes a reader that waits, which is no failure of the torrent
                if (!over()) fail(e)
                throw e
            } finally {
                waiting.update { it - 1 }
            }
        }

        override suspend fun open(range: LongRange): ArrivingReader {
            val reader = waitingFor { torrent.reader(entry.file) }
            return object : ArrivingReader {
                @Volatile private var done = false

                override suspend fun read(position: Long, into: ByteArray): Int = waitingFor({ done }) { reader.read(position, into) }

                override fun close() {
                    done = true
                    reader.close()
                }
            }
        }

        override fun starving(now: Boolean) {
            starving.value = now
        }

        // why: read, decoded and written off the caller's thread, which is the player's
        override suspend fun subtitles(): List<Subtitle> = withContext(ioDispatcher) { arrivingSubtitles() }

        private suspend fun arrivingSubtitles(): List<Subtitle> {
            val wanted = entry.keptSubtitles()
            val got = MutableStateFlow(emptyList<Subtitle>())
            if (wanted.isEmpty()) return got.value
            coroutineScope {
                val reading = launch {
                    for (subtitle in wanted) {
                        val kept = keep(subtitle) ?: break
                        got.update { it + kept }
                    }
                }
                val limit = launch {
                    torrent.status.first { it.downloaded > 0 }
                    delay(waits.subtitles)
                    reading.cancel()
                }
                val failing = launch {
                    arrival.first { it.failure != null }
                    reading.cancel()
                }
                reading.join()
                limit.cancelAndJoin()
                failing.cancelAndJoin()
            }
            return got.value
        }

        /** Reads all of [subtitle] into [folder]; null when it cannot be read. */
        private suspend fun keep(subtitle: TorrentSubtitle): Subtitle? = try {
            val bytes = ByteArray(subtitle.file.size.toInt())
            var at = 0
            // why: one that cannot be read is left out, and the video goes on
            waitingFor({ true }) { torrent.reader(subtitle.file) }.use { reader ->
                while (at < bytes.size) {
                    val part = ByteArray(bytes.size - at)
                    val read = waitingFor({ true }) { reader.read(at.toLong(), part) }
                    if (read <= 0) throw IOException("The subtitles ended before their size")
                    part.copyInto(bytes, at, 0, read)
                    at += read
                }
            }
            val target = folder / "${sha1Of("$id/${subtitle.file.path}".encodeToByteArray()).toHexString()}.${subtitle.file.extension()}"
            fileSystem.createDirectories(folder)
            files += target
            fileSystem.write(target) { writeUtf8(decodeText(bytes)) }
            subtitle.at(target)
        } catch (_: IOException) {
            // why: the video plays without them, and the message could name the file (ADR 0028)
            null
        }

        override fun close() {
            if (closed) return
            closed = true
            served.close()
            following.cancel()
            scope.launch {
                delay(waits.linger)
                lock.withLock { release(this@Session) }
            }
        }

        suspend fun takeOver(other: Session) = torrent.hold(other.torrent.held.value)

        suspend fun end() {
            // why: a retry of the same video writes the same files while this one lingers
            for (file in files.filter { file -> sessions.none { file in it.files } }) {
                try {
                    fileSystem.delete(file)
                } catch (_: IOException) {
                    // why: Windows keeps a file the player still has open; the next one of the same name takes its place
                }
            }
            try {
                torrent.close()
            } catch (_: IOException) {
                // why: it is let go of even when the engine complains, and nobody here can be told
            }
        }
    }
}

private val TorrentAccess.hold: ArrivalHold?
    get() = when (this) {
        TorrentAccess.NEEDS_WIFI -> ArrivalHold.WIFI
        TorrentAccess.NEEDS_ROUTE -> ArrivalHold.ROUTE
        TorrentAccess.ROUTE_DOWN -> ArrivalHold.TUNNEL
        TorrentAccess.OPEN, TorrentAccess.THROUGH_TUNNEL, TorrentAccess.THROUGH_PROXY, TorrentAccess.THROUGH_RESOLVER -> null
    }
