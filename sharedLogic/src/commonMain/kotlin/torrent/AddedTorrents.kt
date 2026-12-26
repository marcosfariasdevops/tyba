package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TorrentListed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TorrentRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString
import okio.ByteString.Companion.toByteString
import okio.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** The largest `.torrent` file taken. */
public const val MAX_TORRENT_FILE_BYTES: Int = 10_000_000

/** The most files of a torrent that are kept. */
private const val MAX_FILES = 10_000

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

/**
 * A torrent the person added. [title] is null when nothing names it yet, and [content] until the list of its files is known. [link] finds it on
 * another device: it goes with its entries into the history, the queue and the playlists. Null when no short one does.
 */
public data class AddedTorrent(val id: String, val title: String?, val content: TorrentContent?, val size: Long, val addedAtMillis: Long, val search: TorrentSearch, val link: String? = null) {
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
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
    /** How long the people are looked for, not counting the time without a network that torrents may use. */
    private val patience: Duration = 2.minutes,
) {
    private val lock = Mutex()
    private val searches = MutableStateFlow(emptyMap<String, TorrentSearch>())
    private val running = mutableMapOf<String, Job>()

    /** Every one, the last added first. */
    public val all: Flow<List<AddedTorrent>> = combine(sorted(db.torrents().observeAll()) { rows -> rows.map { it.shown() } }, searches) { list, now -> list.map { it.searched(now) } }.distinctUntilChanged()

    /** How many there are, without reading what is in them. */
    public val count: Flow<Int> = db.torrents().count().distinctUntilChanged()

    /** The one with [id]; null when it is not there. */
    public fun torrent(id: String): Flow<AddedTorrent?> = combine(sorted(db.torrents().observe(id)) { it?.shown() }, searches) { torrent, now -> torrent?.searched(now) }.distinctUntilChanged()

    // why: a torrent can list thousands of files, which are sorted out off the caller's thread and only when what is stored changes
    private fun <A, B> sorted(rows: Flow<A>, shown: (A) -> B): Flow<B> = rows.distinctUntilChanged().map { shown(it) }.flowOn(defaultDispatcher)

    private fun AddedTorrent.searched(now: Map<String, TorrentSearch>) = now[id]?.let { copy(search = it) } ?: this

    /** Adds the torrent of [link], or finds it when it is there, and returns its id. Connects to nobody: [search] does. */
    public suspend fun add(link: TorrentLink): String {
        db.torrents().add(TorrentRow(link.id, link.magnet, null, link.name, null, clock()))
        return link.id
    }

    /** Adds the torrent of a `.torrent` [file] and returns its id; its list of files is known at once. Throws [IOException] when it is not one, and as [Torrents.details] does. */
    public suspend fun add(file: ByteString): String {
        if (file.size > MAX_TORRENT_FILE_BYTES) throw IOException("The file is too large for a torrent")
        val details = torrents.details(TorrentSource.File(file))
        if (details.files.isEmpty()) throw IOException("The torrent has no files")
        val files = withContext(defaultDispatcher) { details.files.stored() }
        db.torrents().add(TorrentRow(details.id, torrentLink(details.link)?.takeIf { it.id == details.id }?.magnet, file.toByteArray(), cleanTorrentName(details.name), files, clock()))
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

    /** The link of [id] that the history or the library keeps, from this device or a paired one; null when neither has it. */
    public fun kept(id: String): Flow<TorrentLink?> = combine(db.history().observeAddressOfSeries(TORRENT_SOURCE, id), db.tracked().observeOne(TORRENT_SOURCE, id)) { opened, saved ->
        listOfNotNull(opened, saved?.url).firstNotNullOfOrNull { linkOf(id, it) }
    }.distinctUntilChanged()

    /** The link of [id] this device has: of the torrent itself, or the one [kept]. */
    internal suspend fun link(id: String): String? = torrent(id).first()?.link ?: kept(id).first()?.magnet

    /** What the torrent [id] was played as last; null when the history has nothing of it. */
    internal suspend fun keptType(id: String): ContentType? = db.history().observeLastOfSeries(TORRENT_SOURCE, id).first()?.type

    /** What the history and the library call the torrent [id]; null when neither has it. */
    internal suspend fun keptTitle(id: String): String? = db.history().observeLastOfSeries(TORRENT_SOURCE, id).first()?.entry?.seriesTitle?.ifEmpty { null } ?: db.tracked().get(TORRENT_SOURCE, id)?.title?.ifEmpty { null }

    /**
     * The torrent [id] with its list of files, for something the person plays: added from [link], which goes with an entry, when it is not here, and
     * searched when its files are not known. Null when that link does not name it. Throws [TorrentNobodyException] when nobody has the list.
     */
    public suspend fun bring(id: String, link: String?): AddedTorrent? {
        if (torrent(id).first() == null) add(link?.let { linkOf(id, it) } ?: return null)
        search(id)
        // why: the player cannot say what a list of files waits for, and the torrent's page does
        val blocked = combine(torrent(id), torrents.access, ::Pair).first { (now, access) -> now?.search != TorrentSearch.LOOKING || access.blocked }.second.blocked
        // why: read anew, since the end of the search can be told before the list it stored
        val found = torrent(id).first()
        return when {
            found == null || found.content != null -> found
            found.search == TorrentSearch.NOBODY -> throw TorrentNobodyException()
            blocked -> throw IOException("The network does not let torrents look for the files now")
            else -> throw IOException("The list of files did not arrive")
        }
    }

    // why: a link from another device is checked like one the person pastes
    private fun linkOf(id: String, link: String) = torrentLink(link)?.takeIf { it.id == id }

    /** Forgets [id] and the frame of its video that is its cover. The history and the library keep its link. */
    public suspend fun remove(id: String) {
        lock.withLock { running.remove(id) }?.cancel()
        searches.update { it - id }
        val frame = db.torrents().frame(id)
        val cover = db.customCovers().observe(TORRENT_SOURCE, id).first()?.image
        // why: a cover the person chose stays, as for any work of the history or the library
        if (frame != null && frame == cover?.toByteString()?.sha256()?.hex()) db.customCovers().delete(TORRENT_SOURCE, id)
        db.torrents().delete(id)
    }

    /** What opens [id] in [Torrents]; null when it is not there. */
    public suspend fun source(id: String): TorrentSource? = db.torrents().get(id)?.source()

    private fun set(id: String, now: TorrentSearch) = searches.update { it + (id to now) }

    private suspend fun look(id: String, source: TorrentSource): TorrentSearch = try {
        val open = torrents.open(source)
        try {
            val files = patiently(open) { open.files() }
            if (files == null) {
                TorrentSearch.NOBODY
            } else {
                db.torrents().setFiles(id, withContext(defaultDispatcher) { files.stored() })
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

    /** [block], or null once [patience] is over; it starts again when the network blocked torrents meanwhile, and fails when [open] ends before it lets them go on. */
    private suspend fun <T : Any> patiently(open: OpenTorrent, block: suspend () -> T): T? {
        while (true) {
            val (ended) = combine(open.ended, torrents.access) { ended, access -> ended to access.blocked }.first { (ended, blocked) -> ended || !blocked }
            if (ended) throw IOException("The torrent was closed")
            withTimeoutOrNull(patience) { block() }?.let { return it }
            if (!torrents.access.first().blocked) return null
        }
    }
}

// why: the file holds the list of files, so nobody has to be asked for it
private fun TorrentRow.source() = file?.let { TorrentSource.File(it.toByteString()) } ?: magnet?.let(TorrentSource::Link)

// why: past the limit, what plays is kept before what does not
private fun List<TorrentFile>.kept() = if (size <= MAX_FILES) this else partition { it.isUsed() }.let { (used, others) -> used.take(MAX_FILES) + others.take((MAX_FILES - used.size).coerceAtLeast(0)) }

private fun List<TorrentFile>.stored() = Json.encodeToString(kept().map { StoredFile(it.path, it.size) })

private fun TorrentListed.shown(): AddedTorrent {
    val list = files?.let { Json.decodeFromString<List<StoredFile>>(it) }?.map { TorrentFile(it.path, it.size) }
    val content = list?.let { torrentContent(name, it) }
    return AddedTorrent(id, content?.title ?: name?.let(::torrentTitle), content, list.orEmpty().sumOf { it.size }, addedAtMillis, TorrentSearch.IDLE, magnet?.let(::torrentLink)?.short()?.magnet)
}
