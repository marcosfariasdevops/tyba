package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone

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
