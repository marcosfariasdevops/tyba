package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

internal const val PLAYED_CAP = 50
internal const val RESTART_MILLIS = 5_000L

/** The playing entry's section as far as the player keeps it; [failed] when the way to the playing entry was cut short, so whether anything is beside it is not known. */
internal data class EntriesPage(val items: List<Item>, val cursor: String?, val last: Boolean, val failed: Boolean = false)

/** What the player moves through besides the playing item's parts: the persisted queue and the playing entry's section walk. */
internal interface NavigationSource {
    val queue: Flow<List<QueueEntry>>
    suspend fun advanceQueue(): PlayItem?
    suspend fun retreatQueue(playing: PlayItem): PlayItem?

    /** The entry after / before the playing one ([SectionWalk.next]/[SectionWalk.previous]); null at the end or when it is not loaded. Source errors propagate. */
    suspend fun nextEntry(np: NowPlaying): PlayItem?
    suspend fun previousEntry(np: NowPlaying): PlayItem?

    /** The section of [item]'s entry [ref] as far as the page that holds it, from the cache when it does; what was read before a page that failed (logged). Null when there is nothing to list. */
    suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage?

    /** [np]'s entries with the next page appended; null when it failed (logged). */
    suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage?
}

/** [NavigationSource] over the repositories: the queue and the series' [SectionWalk]. */
internal class RepositoryNavigation(private val queueRepository: QueueRepository, private val series: SeriesRepository) : NavigationSource {
    override val queue: Flow<List<QueueEntry>> = queueRepository.navigationQueue()

    override suspend fun advanceQueue(): PlayItem? = queueRepository.advanceQueue()

    override suspend fun retreatQueue(playing: PlayItem): PlayItem? = queueRepository.retreatQueue(playing)

    private fun walkOf(np: NowPlaying, ref: EntryRef) = series.walk(np.item.source, ref, np.entries, np.entriesCursor)

    override suspend fun nextEntry(np: NowPlaying): PlayItem? {
        val ref = np.entryRef ?: return null
        return walkOf(np, ref).next(np.item.itemId)?.toPlayItem(np.item.source, np.item.sourceId)
    }

    override suspend fun previousEntry(np: NowPlaying): PlayItem? {
        val ref = np.entryRef ?: return null
        return walkOf(np, ref).previous(np.item.itemId)?.toPlayItem(np.item.source, np.item.sourceId)
    }

    override suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage? {
        var read: SectionWalk? = null
        val walk = runCatchingExceptions {
            series.walk(item.source, ref).firstPage(item.itemId).also { read = it }.reach(item.itemId) { read = it }
        }.getOrElse { e ->
            println("(tyba.player) section ${ref.seriesId}/${ref.sectionId} failed: ${e.errorText()}")
            // why: the Episodes panel lists what there is and asks for the rest again as it scrolls
            return EntriesPage(read?.items.orEmpty(), read?.cursor, last = false, failed = true)
        }
        return EntriesPage(walk.items, walk.cursor, walk.isLast(item.itemId))
    }

    override suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage? {
        val walk = runCatchingExceptions {
            walkOf(np, ref).more()
        }.getOrElse { e ->
            println("(tyba.player) section ${ref.seriesId}/${ref.sectionId} page failed: ${e.errorText()}")
            return null
        }
        return EntriesPage(walk.items, walk.cursor, walk.isLast(np.item.itemId))
    }
}

/**
 * Where next and previous go, and whether they can (ADR 0019 for entries). One rule answers both, so the buttons never promise what the player will not do.
 * Not thread-safe: called from the controller's scope only.
 */
internal class Navigation(val source: NavigationSource) {
    private val played = ArrayDeque<PlayItem>()
    private var queue: List<QueueEntry> = emptyList()

    /** The queue as the source last emitted it. */
    fun queueChanged(queue: List<QueueEntry>) {
        this.queue = queue
    }

    /** [item] was playing when another one started with push: it goes on the back-stack ([PLAYED_CAP] newest kept). */
    fun left(item: PlayItem) {
        played.addLast(item)
        while (played.size > PLAYED_CAP) played.removeFirst()
    }

    /** previous() restarts the playing item instead of moving. */
    fun restarts(positionMillis: Long): Boolean = positionMillis > RESTART_MILLIS

    fun nextPart(np: NowPlaying?): Int? = np?.partIndex?.plus(1)?.takeIf { it < np.parts.size }

    fun previousPart(np: NowPlaying?): Int? = np?.partIndex?.takeIf { it > 0 }?.minus(1)

    // why: a list that failed to load says nothing about what is beside the entry, so both ways stay open and going there tries it again
    private fun entryMayFollow(np: NowPlaying): Boolean = np.entryRef != null && (np.entriesFailed || (np.entryIndex != null && !np.lastEntry))

    private fun entryMayPrecede(np: NowPlaying): Boolean {
        val ref = np.entryRef ?: return false
        if (np.entriesFailed) return true
        val at = np.entryIndex ?: return false
        return at > 0 || ref.section != 1
    }

    private fun queueHasNext(): Boolean = queue.upNext().isNotEmpty()

    private fun queueCanGoBack(item: PlayItem): Boolean {
        val at = queue.pointerIndex()
        return at > 0 && queue[at].source == item.source && queue[at].itemId == item.itemId
    }

    /**
     * The queue's next item, else the next entry when one may follow, both looked for in [walking]: [playing] is asked for the playing item once its entries are there.
     * Source errors propagate.
     */
    suspend fun nextItem(walking: CoroutineContext = EmptyCoroutineContext, playing: suspend () -> NowPlaying?): PlayItem? = // why: the cached queue can lag the table by one emission, so the table decides
        source.advanceQueue() ?: withContext(walking) { playing()?.takeIf(::entryMayFollow)?.let { source.nextEntry(it.known()) } }

    /** The queue's item before [item], else the previous entry (as [nextItem] finds the next), else the back-stack's last (removed); null: restart. An error of the source propagates with nothing else to go to. */
    suspend fun previousItem(item: PlayItem, walking: CoroutineContext = EmptyCoroutineContext, playing: suspend () -> NowPlaying?): PlayItem? {
        // why: the queue wins; only without it does the series walk (and its source) get asked
        source.retreatQueue(item)?.let { return it }
        val entry = runCatchingExceptions { withContext(walking) { playing()?.takeIf(::entryMayPrecede)?.let { source.previousEntry(it.known()) } } }
        return entry.getOrNull() ?: played.removeLastOrNull() ?: entry.getOrThrow()
    }

    // why: with the entries failed once more there is no place to go on from
    private fun NowPlaying.known(): NowPlaying = if (entriesFailed) throw WalkUnfinishedException() else this

    /** (hasPrevious, hasNext) for [PlayerEngine.setQueueNavigation]. */
    fun buttons(np: NowPlaying?): Pair<Boolean, Boolean> {
        if (np == null) return false to queueHasNext()
        val previous = played.isNotEmpty() || queueCanGoBack(np.item) || previousPart(np) != null || entryMayPrecede(np)
        val next = queueHasNext() || nextPart(np) != null || entryMayFollow(np)
        return previous to next
    }
}
