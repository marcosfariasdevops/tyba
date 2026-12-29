package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.consumeInbox
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.drawn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.hasDuration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.shareHistoryWithCopies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesChoicesOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.played
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.withoutSyncDeletes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.HistoryWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.ListedEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.finishedElsewhere
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workMarks
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone
import kotlin.math.abs

/**
 * What was watched, read and heard, and where to resume it (docs/library.md): the history, part progress and watch session rows.
 * Recording is a no-op while history is paused or off for the item's source; a mark set by hand counts anyway.
 */
public interface HistoryRepository {
    /** Upserts the row for [item] and its other copies. Live: the row is kept (it shows in History) but position stays 0 and finished false. */
    public suspend fun recordProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, live: Boolean)

    /**
     * Records that [pageIndex] (0-based) of the [pageCount] pages of the comic chapter [item] was seen: the row's position and duration hold
     * the page and the count ([HistoryEntry.pageIndex]), and the chapter is finished once its last page has been seen.
     */
    public suspend fun recordPageProgress(item: PlayItem, pageIndex: Int, pageCount: Int)

    /** The page to open [item] on: the last one seen, or 0 for a chapter never opened or already finished. */
    public suspend fun resumePage(item: PlayItem): Int

    /**
     * Records that the book entry [item] is open at text offset [offset] of its [length] (docs/reader.md): the row's position and duration
     * hold them ([HistoryEntry.textOffset]). [atEnd]: the end of the text is on screen, which finishes the entry.
     */
    public suspend fun recordBookProgress(item: PlayItem, offset: Int, length: Int, atEnd: Boolean)

    /** The offset to open [item] at: the last one recorded, or 0 for an entry never opened or already finished. */
    public suspend fun resumeOffset(item: PlayItem): Int

    /**
     * Upserts the part's row and the item's history row (partId/index/count/kind set; finished = this is the last part and it is
     * finished, so feeds show the whole item watched only at the end).
     */
    public suspend fun recordPartProgress(item: PlayItem, part: PartRef, positionMillis: Long, durationMillis: Long?)

    /** partId -> progress for one item. */
    public suspend fun partProgress(source: String, itemId: String): Map<String, PartProgress>

    public fun observePartProgress(source: String, itemId: String): Flow<Map<String, PartProgress>>

    /** Whether any item of [source] was played in parts here, so another of its items may have parts too. */
    public suspend fun playedParts(source: String): Boolean

    /** The part to resume: the history row's partId; if that part is finished, the next id in [partIds]; null when there is no row or the id is gone. */
    public suspend fun resumePart(item: PlayItem, partIds: List<String>): String?

    /** Like [resumePositionOf], for one part (the same rules as [Progress.resumeMillis]). */
    public suspend fun resumePartPosition(item: PlayItem, partId: String): Long

    /** Where to resume [item]; an episode goes on from where it was left on any source of its work (ADR 0030). */
    public suspend fun resumePosition(item: PlayItem): Long

    /** Newest first; [query] is a [TextSearch] over the title, the series and the creator (blank = all); [device] keeps the items it watched (docs/sync.md). */
    public fun entries(query: String = "", device: DeviceFilter = DeviceFilter.All): Flow<List<HistoryEntry>>

    /** "source/itemId" -> entry, for the feed's watched marks. */
    public fun watched(): Flow<Map<String, HistoryEntry>>

    /** Marked by hand, so it counts even while history is paused: the item's row and its other copies' read finished, and the resume point goes. */
    public suspend fun markWatched(item: PlayItem)

    /**
     * [markWatched] for [items] picked together, in the order they are watched in: all of them or, when it fails, none. Each reaches its row, its copies and
     * the Inbox, and a work they belong to is recounted once.
     */
    public suspend fun markWatched(items: List<PlayItem>)

    /**
     * Takes the item and its video copies out of history and drops their resume points; an entry copy (ADR 0006), or the same entry on another source of
     * the work (ADR 0030), only loses its finished mark, a comic's or a book's keeping its own position. The watch time stays in Stats.
     */
    public suspend fun markUnwatched(source: String, itemId: String)

    /** [markUnwatched] for [itemIds] picked together: all of them or none, each work they belong to recounted once. */
    public suspend fun markUnwatched(source: String, itemIds: List<String>)

    /** Removes one item's row, part progress and watch sessions. */
    public suspend fun remove(source: String, itemId: String)

    /** Clears every history row, part progress and watch session. */
    public suspend fun clear()

    /** Clears [source]'s history, part progress and watch sessions, as [clear] does for every source. */
    public suspend fun clear(source: String)

    /**
     * Deletes the history rows older than their source's effective retention, with their part progress; watch sessions stay.
     * Retention is local to each device (ADR 0007): the deletes leave no tombstone, so a peer keeps its rows; a later edit from a peer
     * brings a row back and the next prune takes it again. A manual removal or clear still travels. Returns how many rows went.
     */
    public suspend fun prune(nowMillis: Long): Int

    /** The device chips of History and Stats, kept current (docs/sync.md). */
    public fun deviceChoices(): Flow<List<DeviceChoice>>

    /** Upserts the session of [item] started at [startedAtMillis]; no-op while history is paused, off for the source, or under [WATCH_MIN_MILLIS]. */
    public suspend fun recordWatch(item: PlayItem, startedAtMillis: Long, watchedMillis: Long)

    /**
     * Stats of [period], of the sessions [device] played (docs/sync.md), under the content gate (docs/library.md): a hidden session is left out
     * of every figure and a blurred one marks its channel. A session takes the rating of its history row, else its source's default.
     */
    public fun watchStats(period: StatsPeriod, zone: TimeZone = systemTimeZone(), device: DeviceFilter = DeviceFilter.All): Flow<WatchStats>

    /** The watch total of media link [id] over [period], kept up to date; zero once the link is gone. [period] counts back from now, so [zone] changes nothing yet; it matches [watchStats]. */
    public fun mediaLinkTotals(id: Long, period: StatsPeriod = StatsPeriod.ALL, zone: TimeZone = systemTimeZone()): Flow<MediaLinkTotals>

    /** Marks chapter [part] of audiobook [item] heard or not heard (docs/library.md), and tells the source when it keeps the place. Not gated by history settings: the user asked. */
    public suspend fun markPartHeard(item: PlayItem, part: Part, heard: Boolean)

    /**
     * Takes the source's place for audiobook [item] (chapters [parts]) when it changed there (docs/library.md): its chapter and position become the history
     * row, and its heard chapters are marked. Returns whether it did.
     * [ListeningProgress.updatedAtMillis] is the source's own write time, on the source's clock, so it is compared with the local clock only the first
     * time this device reads the book's place. After that the place counts as changed when its time differs from the one last read, so a source clock
     * that runs ahead or behind neither wins every time nor never. A place that is only the echo of this device's last push changes nothing.
     */
    public suspend fun adoptProgress(item: PlayItem, parts: List<Part>, remote: ListeningProgress): Boolean

    /** Tells the source of audiobook [item] where its listening stands, when the source keeps it (docs/library.md). A failure is logged; playback never waits on it. */
    public suspend fun pushProgress(item: PlayItem, partId: String, positionMillis: Long, finished: Boolean)

    /** One item's status; emits on change only. Backed by one shared lookup for every item (history + downloads), so a list of cards runs two queries, not two per card. */
    public fun status(source: String, itemId: String): Flow<ItemStatus>

    /** The current value of [status] without waiting (the first frame of a card). */
    public fun statusNow(source: String, itemId: String): ItemStatus

    /**
     * Every item's status by "source/itemId" (an item not in it has [ItemStatus.NONE]), the shared lookup behind [status]; emits on change only.
     * For a ViewModel that draws a whole list of items from one collector.
     */
    public fun statuses(): Flow<Map<String, ItemStatus>>

    /** The current value of [statuses] without waiting (a list's first frame). */
    public fun statusesNow(): Map<String, ItemStatus>
}

/** [HistoryRepository] over the Room history, part progress and watch session tables of [db], with the settings, this device, tracking and the content gate. */
public class RoomHistoryRepository(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val thisDevice: ThisDevice,
    private val deviceSync: SyncService,
    private val tracking: TrackingRepository,
    // why: lazy, since the media links reach history back through series and streams, a cycle Koin cannot build eagerly; only the watch
    // stats read them
    mediaLinks: Lazy<MediaLinkRepository>,
    private val gatekeeper: ContentGatekeeper,
    private val sourceCalls: SourceCalls,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for searching the entries in memory. */
    private val defaultDispatcher: CoroutineDispatcher,
    private val listed: ListedEntries,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : HistoryRepository {
    private val mediaLinks: MediaLinkRepository by mediaLinks

    override suspend fun recordProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, live: Boolean) {
        val pos = if (live) 0 else positionMillis
        writeProgress(item, pos, durationMillis, !live && Progress.reached(item.type, pos, durationMillis))
    }

    override suspend fun recordPageProgress(item: PlayItem, pageIndex: Int, pageCount: Int) {
        val last = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        writeProgress(item, last.toLong(), pageCount.toLong(), pageCount > 0 && Progress.reached(ContentType.COMIC, last.toLong(), pageCount.toLong()))
    }

    override suspend fun resumePage(item: PlayItem): Int = db.history().get(item.source, item.itemId)?.progress?.resumePage ?: 0

    override suspend fun recordBookProgress(item: PlayItem, offset: Int, length: Int, atEnd: Boolean) {
        val at = offset.coerceIn(0, (length - 1).coerceAtLeast(0)).toLong()
        writeProgress(item, at, length.toLong(), atEnd || (length > 0 && Progress.reached(ContentType.BOOK, at, length.toLong())))
    }

    override suspend fun resumeOffset(item: PlayItem): Int = db.history().get(item.source, item.itemId)?.progress?.resumeOffset ?: 0

    private suspend fun writeProgress(item: PlayItem, positionMillis: Long, durationMillis: Long?, finished: Boolean) {
        if (!prefs.recordsHistory(item.source)) return
        val (id, name) = thisDevice.idAndName()
        val entry = HistoryEntry(
            item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail,
            positionMillis, durationMillis, clock(), finished, deviceId = id, deviceName = name, entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating, kind = item.kind,
        )
        val wasFinished = db.history().get(item.source, item.itemId)?.finished == true
        db.history().upsert(entry)
        consumeInbox(db, entry.source, entry.itemId, entry.entry, entry.lastWatchedAtMillis)
        shareHistoryWithCopies(entry, db, tracking::recountTracked)
        tracking.trackAfterHistory(listOf(item), entry.finished && !wasFinished)
    }

    override suspend fun recordPartProgress(item: PlayItem, part: PartRef, positionMillis: Long, durationMillis: Long?) {
        if (!prefs.recordsHistory(item.source)) return
        val done = Progress.reached(item.type, positionMillis, durationMillis)
        val now = clock()
        val (id, name) = thisDevice.idAndName()
        val wasFinished = db.history().get(item.source, item.itemId)?.finished == true
        db.partProgress().upsert(PartProgress(item.source, item.itemId, part.id, positionMillis, durationMillis, done, now))
        db.history().upsert(
            HistoryEntry(
                item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail,
                positionMillis, durationMillis, now, done && part.index == part.count,
                part.id, part.index, part.count, part.kind, id, name, item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating, kind = item.kind,
            ),
        )
        consumeInbox(db, item.source, item.itemId, item.entry, now)
        tracking.trackAfterHistory(listOf(item), done && part.index == part.count && !wasFinished)
    }

    override suspend fun partProgress(source: String, itemId: String): Map<String, PartProgress> = db.partProgress().forItem(source, itemId).associateBy { it.partId }

    override fun observePartProgress(source: String, itemId: String): Flow<Map<String, PartProgress>> = db.partProgress().observeForItem(source, itemId).map { rows -> rows.associateBy { it.partId } }

    override suspend fun playedParts(source: String): Boolean = db.partProgress().anyOfSource(source)

    override suspend fun resumePart(item: PlayItem, partIds: List<String>): String? {
        val id = db.history().get(item.source, item.itemId)?.partId ?: return null
        val i = partIds.indexOf(id)
        if (i < 0) return null
        return if (db.partProgress().get(item.source, item.itemId, id)?.finished == true) partIds.getOrElse(i + 1) { id } else id
    }

    override suspend fun resumePartPosition(item: PlayItem, partId: String): Long = db.partProgress().get(item.source, item.itemId, partId)?.progress(item.type)?.resumeMillis ?: 0

    override suspend fun resumePosition(item: PlayItem): Long {
        val own = db.history().get(item.source, item.itemId)
        val entry = item.entry
        // why: an episode of another source of the work is one video with this one, so the one played last says where to go on
        val others = if (item.type == ContentType.VIDEO && entry != null) workMarks(db, item.source, entry.seriesId)?.of(item.source, item.itemId, entry).orEmpty() else emptyList()
        val last = (listOfNotNull(own) + others.mapNotNull { db.history().get(it.source, it.itemId) }).maxByOrNull { it.lastWatchedAtMillis }
        return (last?.progress ?: Progress.none(item.type)).resumeMillis
    }

    // shortcut: search filters in memory over the whole table; move to SQL LIKE if history grows past a few thousand rows
    override fun entries(query: String, device: DeviceFilter): Flow<List<HistoryEntry>> {
        val search = TextSearch(query)
        val rows = gatekeeper.gated(db.history().observe()).map { all -> all.filter { search.matches(it.title, it.entry?.seriesTitle, it.creatorName) } }.flowOn(defaultDispatcher)
        if (device == DeviceFilter.All) return rows
        return combine(rows, db.watchSessions().observeItemDevices()) { all, sessions -> filterHistory(all, sessions, device) }
    }

    override fun watched(): Flow<Map<String, HistoryEntry>> = db.history().observe().map { all -> all.associateBy { "${it.source}/${it.itemId}" } }.distinctUntilChanged()

    override suspend fun markWatched(item: PlayItem): Unit = markWatched(listOf(item))

    override suspend fun markWatched(items: List<PlayItem>) {
        if (items.isEmpty()) return
        val (id, name) = thisDevice.idAndName()
        val now = clock()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val finished = mutableSetOf<ItemKey>()
                val copied = mutableSetOf<SubKey>()
                val history = HistoryWrites(db)
                items.forEachIndexed { i, item ->
                    val row = db.history().get(item.source, item.itemId)
                    if (row?.finished != true) finished += ItemKey(item.source, item.itemId)
                    // why: a series continues after the entry finished last, so entries marked together keep the order they were given in
                    val entry = watchedRow(item, row, now + i).copy(deviceId = id, deviceName = name)
                    history.upsert(entry)
                    consumeInbox(db, entry.source, entry.itemId, item.entry ?: entry.entry, entry.lastWatchedAtMillis)
                    shareHistoryWithCopies(entry, db, { source, seriesId -> copied += SubKey(source, seriesId) }, history)
                }
                val works = items.filter { it.entry != null }.groupBy { SubKey(it.source, checkNotNull(it.entry).seriesId) }
                for (entries in works.values) {
                    val new = entries.filter { ItemKey(it.source, it.itemId) in finished }
                    tracking.trackAfterHistory(new.ifEmpty { entries }, new.isNotEmpty())
                }
                for (item in items) if (item.entry == null) tracking.trackAfterHistory(listOf(item), ItemKey(item.source, item.itemId) in finished)
                (copied - works.keys).forEach { tracking.recountTracked(it.source, it.creatorId) }
            }
        }
    }

    /** [row], or a new one for [item], as watched to its end at [atMillis]. */
    private fun watchedRow(item: PlayItem, row: HistoryEntry?, atMillis: Long): HistoryEntry {
        val timed = item.type.hasDuration
        // why: a comic's or a book's duration column is its page count or text length (docs/reader.md, docs/reader.md), never a length in seconds, and its position is the last page or the last character
        val duration = row?.durationMillis ?: if (timed) item.durationSeconds?.let { it * 1000 } else null
        val position = if (timed) duration ?: 0 else (duration?.minus(1) ?: 0).coerceAtLeast(0)
        return (row ?: HistoryEntry(item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail, lastWatchedAtMillis = atMillis, entry = item.entry, thumbnails = item.thumbnails, contentRating = item.contentRating, kind = item.kind))
            .copy(positionMillis = position, durationMillis = duration, lastWatchedAtMillis = atMillis, finished = true)
    }

    override suspend fun markUnwatched(source: String, itemId: String): Unit = markUnwatched(source, listOf(itemId))

    override suspend fun markUnwatched(source: String, itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val works = mutableSetOf<SubKey>()
                val history = HistoryWrites(db)
                for (itemId in itemIds) works += unwatch(source, itemId, history)
                works.forEach { tracking.recountTracked(it.source, it.creatorId) }
            }
        }
    }

    /** Takes one item and its copies out of the watched ones, for [markUnwatched]; returns the works whose progress it changed. */
    private suspend fun unwatch(source: String, itemId: String, history: HistoryWrites): Set<SubKey> {
        val works = mutableSetOf<SubKey>()
        val copies = db.matches().copiesOf(source, itemId)
        val row = db.history().get(source, itemId)
        val entry = row?.entry ?: db.feed().get(source, itemId)?.entry ?: listed.entryOf(source, itemId)
        val elsewhere = entry?.let { history.marksOf(source, it.seriesId)?.of(source, itemId, it) }.orEmpty()
        val gone = listOf(ItemKey(source, itemId)) + copies.filter { it.entry == null }.map { ItemKey(it.source, it.itemId) }
        for (key in gone) {
            // why: a video of no series may be a film of the library, whose row has the progress of that one item
            works += SubKey(key.source, db.history().get(key.source, key.itemId)?.entry?.seriesId ?: filmId(key.itemId))
            history.delete(key.source, key.itemId)
            db.partProgress().deleteForItem(key.source, key.itemId)
        }
        gone.filter { it.source == TORRENT_SOURCE }.mapTo(mutableSetOf()) { torrentOf(it.itemId) }.takeIf { it.isNotEmpty() }?.let { forgetTorrents(it) }
        for (c in copies) {
            val ref = c.entry ?: continue
            val row = db.history().get(c.source, c.itemId)?.takeIf { it.finished } ?: continue
            history.upsert(row.copy(finished = false))
            works += SubKey(c.source, ref.seriesId)
        }
        for (mark in elsewhere) {
            val other = db.history().get(mark.source, mark.itemId) ?: continue
            val next = other.copy(finished = false, positionMillis = if (other.type == ContentType.VIDEO) 0 else other.positionMillis)
            if (next != other) history.upsert(next)
            works += SubKey(mark.source, mark.entry.seriesId)
        }
        return works
    }

    override suspend fun remove(source: String, itemId: String) {
        db.history().delete(source, itemId)
        db.partProgress().deleteForItem(source, itemId)
        db.watchSessions().deleteForItem(source, itemId)
        if (source == TORRENT_SOURCE) forgetTorrents(setOf(torrentOf(itemId)))
    }

    override suspend fun clear() {
        db.history().deleteAll()
        db.partProgress().deleteAll()
        db.watchSessions().deleteAll()
        forgetTorrents()
    }

    override suspend fun clear(source: String) {
        db.history().deleteForSource(source)
        db.partProgress().deleteForSource(source)
        db.watchSessions().deleteForSource(source)
        if (source == TORRENT_SOURCE) forgetTorrents()
    }

    // why: the key of a choice names its torrent, and what names a torrent goes with the history (docs/torrents.md)
    private suspend fun forgetTorrents() = db.settings().deletePrefix(seriesChoicesOf(TORRENT_SOURCE))

    /** [forgetTorrents], for those of [ids] that the history has nothing of any more. */
    private suspend fun forgetTorrents(ids: Set<String>) = (ids - torrents()).forEach { db.settings().deletePrefix("${seriesChoicesOf(TORRENT_SOURCE)}$it.") }

    private suspend fun torrents() = db.history().itemIds(TORRENT_SOURCE).map(::torrentOf).toSet()

    private fun torrentOf(itemId: String) = itemId.substringBefore('/')

    override suspend fun prune(nowMillis: Long): Int {
        val global = prefs.prefValue(HistoryKeepPref)
        val cutoffs = db.history().sources().mapNotNull { s ->
            retentionCutoff(effectiveRetention(global, prefs.prefValue(historyKeepPref(s))), nowMillis)?.let { s to it }
        }
        // why: one write transaction, so observers see one change instead of two per row
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                withoutSyncDeletes {
                    var removed = 0
                    val torrents = if (cutoffs.any { (source) -> source == TORRENT_SOURCE }) torrents() else emptySet()
                    for ((source, cutoff) in cutoffs) {
                        db.partProgress().deleteOfHistoryOlderThan(source, cutoff)
                        removed += db.history().deleteOlderThan(source, cutoff)
                    }
                    forgetTorrents(torrents)
                    removed
                }
            }
        }
    }

    override fun deviceChoices(): Flow<List<DeviceChoice>> = flow {
        val me = deviceSync.deviceId()
        emitAll(combine(db.sync().observeDevices(), db.history().observeDevices()) { paired, seen -> deviceChoices(me, paired.map { it.id to it.name }, seen) })
    }

    override suspend fun recordWatch(item: PlayItem, startedAtMillis: Long, watchedMillis: Long) {
        if (watchedMillis < WATCH_MIN_MILLIS || !prefs.recordsHistory(item.source)) return
        val (id, name) = thisDevice.idAndName()
        db.watchSessions().upsert(
            WatchSession(item.source, item.itemId, item.type, item.title, item.creatorId, item.creatorName, startedAtMillis, clock(), watchedMillis, id, name),
        )
    }

    override fun watchStats(period: StatsPeriod, zone: TimeZone, device: DeviceFilter): Flow<WatchStats> {
        val since = period.days?.let { clock() - it * 24 * 60 * 60 * 1000 } ?: 0
        // why: distinct, so the playback ticks that write history rows do not sum the sessions again
        val ratings = db.history().observe().map { rows -> rows.associate { ItemKey(it.source, it.itemId) to it.contentRating } }.distinctUntilChanged()
        return combine(db.watchSessions().observeSince(since), mediaLinks.mediaLinks(), ratings, gatekeeper.contentGate()) { rows, links, rated, gate ->
            val verdicts = rows.filter { device.takes(it.deviceId) }.associateWith { gate.visibility(it.source, rated[ItemKey(it.source, it.itemId)], it.creatorId, stored = true) }
            watchStats(verdicts.filterValues { it != ContentVisibility.HIDE }.keys.toList(), zone, links) { verdicts[it] == ContentVisibility.BLUR }
        }
    }

    override fun mediaLinkTotals(id: Long, period: StatsPeriod, zone: TimeZone): Flow<MediaLinkTotals> {
        val since = period.days?.let { clock() - it * 24 * 60 * 60 * 1000 } ?: 0
        return combine(db.watchSessions().observeSince(since), mediaLinks.mediaLinks()) { rows, links -> mediaLinkTotals(rows, links.byId(id)) }
    }

    override suspend fun markPartHeard(item: PlayItem, part: Part, heard: Boolean) {
        val length = part.durationSeconds?.times(MILLIS)
        val row = db.partProgress().get(item.source, item.itemId, part.id)
        val position = if (heard) length ?: row?.positionMillis ?: 0 else 0
        db.partProgress().upsert(PartProgress(item.source, item.itemId, part.id, position, length ?: row?.durationMillis, heard, clock()))
        pushProgress(item, part.id, position, heard)
    }

    override suspend fun adoptProgress(item: PlayItem, parts: List<Part>, remote: ListeningProgress): Boolean {
        val pref = remoteSyncPref(item.source, item.itemId)
        val sync = prefs.prefValue(pref)
        prefs.set(pref, sync.copy(seen = remote.updatedAtMillis))
        val echo = remote.partId != null && remote.partId == sync.pushedPartId && sync.pushedSeconds?.let { abs(it - remote.positionSeconds) <= ECHO_SECONDS } == true
        val seen = sync.seen
        val changed = when {
            echo -> false
            seen != null -> remote.updatedAtMillis != seen
            else -> remote.updatedAtMillis > (db.history().get(item.source, item.itemId)?.lastWatchedAtMillis ?: 0)
        }
        if (!changed) return false
        val at = parts.indexOfFirst { it.id == remote.partId }
        if (at >= 0) {
            val p = parts[at]
            recordPartProgress(item, PartRef(p.id, at + 1, parts.size, "parts"), (remote.positionSeconds * MILLIS).toLong().coerceAtLeast(0), p.durationSeconds?.times(MILLIS))
        }
        val now = clock()
        parts.filter { it.id in remote.finishedPartIds }.forEach { p ->
            val length = p.durationSeconds?.times(MILLIS)
            val row = db.partProgress().get(item.source, item.itemId, p.id)
            db.partProgress().upsert(PartProgress(item.source, item.itemId, p.id, length ?: row?.positionMillis ?: 0, length ?: row?.durationMillis, true, now))
        }
        return true
    }

    override suspend fun pushProgress(item: PlayItem, partId: String, positionMillis: Long, finished: Boolean) {
        if (item.type != ContentType.AUDIOBOOK || item.source == RSS_SOURCE) return
        runCatchingExceptions {
            val seconds = positionMillis / MILLIS.toDouble()
            val told = sourceCalls.callSourceOrNull(item.source, item.sourceId) { rt -> rt.hasProgress().also { if (it) rt.setProgress(item.itemId, partId, seconds, finished) } } == true
            if (told) {
                val pref = remoteSyncPref(item.source, item.itemId)
                prefs.set(pref, prefs.prefValue(pref).copy(pushedPartId = partId, pushedSeconds = seconds))
            }
        }.onFailure { e ->
            println("(tyba.audiobook) saving progress of ${item.itemId} failed: ${e.errorText()}")
        }
    }

    // why: one shared lookup for every card ("source/itemId" -> status), so a list runs two queries, not two per card
    private val statusLookup: StateFlow<Map<String, ItemStatus>> by lazy {
        // why: only the columns a card reads, and the map is compared before it is emitted, so a playback or download progress tick that does not change what is drawn emits nothing
        val history = db.history().observeStatus().map { rows ->
            rows.associate { "${it.source}/${it.itemId}" to Progress.of(it.type, it.positionMillis, it.durationMillis, it.finished).let { p -> ItemStatus(p.finished, p.fraction?.drawn()) } }
        }.distinctUntilChanged()
        val downloads = db.downloads().observeStates().distinctUntilChanged().map { rows -> rows.associate { "${it.source}/${it.itemId}" to downloadOffer(it.status, it.error) } }
        val elsewhere = finishedElsewhere(db, listed).map { items -> items.mapTo(HashSet()) { "${it.source}/${it.itemId}" } }
        combine(history, downloads, elsewhere) { byKey, offers, finished ->
            (byKey.keys + offers.keys + finished).associateWith { key ->
                val offer = offers[key]
                val own = byKey[key] ?: ItemStatus.NONE
                own.copy(watched = own.watched || key in finished, downloaded = offer == DownloadOffer.DONE, downloading = offer == DownloadOffer.QUEUED, undownloadable = offer == DownloadOffer.UNAVAILABLE)
            }
        }.distinctUntilChanged().stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    }

    override fun status(source: String, itemId: String): Flow<ItemStatus> {
        val key = "$source/$itemId"
        return statusLookup.map { it[key] ?: ItemStatus.NONE }.distinctUntilChanged()
    }

    override fun statusNow(source: String, itemId: String): ItemStatus = statusLookup.value["$source/$itemId"] ?: ItemStatus.NONE

    override fun statuses(): Flow<Map<String, ItemStatus>> = statusLookup

    override fun statusesNow(): Map<String, ItemStatus> = statusLookup.value
}

// why: the source may round the position it stores, so its echo of our own push is matched within this many seconds
private const val ECHO_SECONDS = 1.0
