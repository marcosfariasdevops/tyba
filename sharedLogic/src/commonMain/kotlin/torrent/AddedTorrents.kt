package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TorrentListed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TorrentRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString
import okio.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** The largest `.torrent` file taken. */
public const val MAX_TORRENT_FILE_BYTES: Int = 10_000_000

/** What the search for a torrent's list of files, which a magnet link does not hold, has come to. */
public enum class TorrentSearch {
    /** Nobody is asked now. */
    IDLE,

    /** Asking the people who share it, or waiting for a network that torrents may use. */
    LOOKING,

    /** Nobody answered in time. */
    NOBODY,

    /** The engine failed. */
    FAILED,
}

/** A torrent the person added. [title] is null when nothing names it yet, and [content] until the list of its files is known. */
public data class AddedTorrent(val id: String, val title: String?, val content: TorrentContent?, val size: Long, val addedAtMillis: Long, val search: TorrentSearch) {
    override fun toString(): String = "AddedTorrent"
}

@Serializable
private class StoredFile(val path: String, val size: Long)

/**
 * The torrents the person added (docs/torrents.md), kept until they are removed. Adding one fetches nothing of its files; for a magnet link
 * [search] asks other people for the list of them, on [scope], so it goes on when the page closes.
 */
public class AddedTorrents(
    private val db: TybaDatabase,
    private val torrents: Torrents,
    private val clock: () -> Long,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** How long the people are looked for, not counting the time without a network that torrents may use. */
    private val patience: Duration = 2.minutes,
) {
    private val lock = Mutex()
    private val searches = MutableStateFlow(emptyMap<String, TorrentSearch>())
    private val running = mutableMapOf<String, Job>()

    /** Every one, the last added first. */
    public val all: Flow<List<AddedTorrent>> = combine(db.torrents().observeAll(), searches) { rows, now -> rows.map { it.shown(now[it.id]) } }.distinctUntilChanged()

    /** The one with [id]; null when it is not there. */
    public fun torrent(id: String): Flow<AddedTorrent?> = combine(db.torrents().observe(id), searches) { row, now -> row?.shown(now[id]) }.distinctUntilChanged()

    /** Adds the torrent of [link], or finds it when it is there, and returns its id. Connects to nobody: [search] does. */
    public suspend fun add(link: TorrentLink): String {
        db.torrents().add(TorrentRow(link.id, link.magnet, null, link.name, null, clock()))
        return link.id
    }

    /** Adds the torrent of a `.torrent` [file] and returns its id; its list of files is known at once. Throws [IOException] when it is not one, and [TorrentsOffException] while torrents are off. */
    public suspend fun add(file: ByteString): String {
        if (file.size > MAX_TORRENT_FILE_BYTES) throw IOException("The file is too large for a torrent")
        val details = torrents.details(TorrentSource.File(file))
        if (details.files.isEmpty()) throw IOException("The torrent has no files")
        val files = details.files.stored()
        db.torrents().add(TorrentRow(details.id, null, file.toByteArray(), cleanTorrentName(details.name), files, clock()))
        // why: the same torrent may be there from a link that never found its list
        db.torrents().setFiles(details.id, files)
        return details.id
    }

    /** Looks for the list of files of [id], unless it is known or being looked for. */
    public suspend fun search(id: String) {
        lock.withLock {
            if (running[id]?.isActive == true) return
            val row = db.torrents().get(id)?.takeIf { it.files == null } ?: return
            val source = row.source() ?: return
            set(id, TorrentSearch.LOOKING)
            running[id] = scope.launch(start = CoroutineStart.LAZY) { set(id, look(id, source)) }.also { it.start() }
        }
    }

    /** Forgets [id]. */
    public suspend fun remove(id: String) {
        lock.withLock { running.remove(id) }?.cancel()
        searches.update { it - id }
        db.torrents().delete(id)
    }

    /** What opens [id] in [Torrents]; null when it is not there. */
    public suspend fun source(id: String): TorrentSource? = db.torrents().get(id)?.source()

    private fun set(id: String, now: TorrentSearch) = searches.update { it + (id to now) }

    private suspend fun look(id: String, source: TorrentSource): TorrentSearch = try {
        val open = torrents.open(source)
        try {
            val files = patiently { open.files() }
            if (files == null) {
                TorrentSearch.NOBODY
            } else {
                db.torrents().setFiles(id, files.stored())
                TorrentSearch.IDLE
            }
        } finally {
            open.close()
        }
    } catch (_: TorrentsOffException) {
        TorrentSearch.IDLE
    } catch (_: IOException) {
        // why: its message can name what is in the torrent, so only that it failed is told (ADR 0028)
        TorrentSearch.FAILED
    }

    /** [block], or null once [patience] is over; it starts again when the network blocked torrents meanwhile. */
    private suspend fun <T : Any> patiently(block: suspend () -> T): T? {
        while (true) {
            torrents.access.first { !it.blocked }
            withTimeoutOrNull(patience) { block() }?.let { return it }
            if (!torrents.access.first().blocked) return null
        }
    }
}

private fun TorrentRow.source() = magnet?.let(TorrentSource::Link) ?: file?.let { TorrentSource.File(ByteString.of(*it)) }

private fun List<TorrentFile>.stored() = Json.encodeToString(map { StoredFile(it.path, it.size) })

private fun TorrentListed.shown(search: TorrentSearch?): AddedTorrent {
    val list = files?.let { Json.decodeFromString<List<StoredFile>>(it) }?.map { TorrentFile(it.path, it.size) }
    val content = list?.let { torrentContent(name, it) }
    return AddedTorrent(id, content?.title ?: name?.let(::torrentTitle), content, list.orEmpty().sumOf { it.size }, addedAtMillis, search ?: TorrentSearch.IDLE)
}
