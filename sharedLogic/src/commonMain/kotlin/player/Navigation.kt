package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.advanceQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.navigationQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.queue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.retreatQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.upNext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

internal const val PLAYED_CAP = 50
internal const val RESTART_MILLIS = 5_000L

/** One page of the playing entry's section as the player keeps it. */
internal data class EntriesPage(val items: List<Item>, val cursor: String?, val last: Boolean)

/** What the player moves through besides the playing item's parts: the persisted queue and the playing entry's section walk. */
internal interface NavigationSource {
    val queue: Flow<List<QueueEntry>>
    suspend fun advanceQueue(): PlayItem?
    suspend fun retreatQueue(playing: PlayItem): PlayItem?

    /** The entry after / before the playing one ([SectionWalk.next]/[SectionWalk.previous]); null at the end, when it is not loaded, or when the source fails (logged). */
    suspend fun nextEntry(np: NowPlaying): PlayItem?
    suspend fun previousEntry(np: NowPlaying): PlayItem?

    /** The section of [item]'s entry [ref], from the cache when it holds it; null when it failed (logged). */
    suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage?

    /** [np]'s entries with the next page appended; null when it failed (logged). */
    suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage?
}

/** [NavigationSource] over the Library: its queue table and [SectionWalk]. */
internal class LibraryNavigation(private val library: Library) : NavigationSource {
    override val queue: Flow<List<QueueEntry>> = library.navigationQueue()

    override suspend fun advanceQueue(): PlayItem? = library.advanceQueue()

    override suspend fun retreatQueue(playing: PlayItem): PlayItem? = library.retreatQueue(playing)

    private fun walkOf(np: NowPlaying, ref: EntryRef) = SectionWalk(library, np.item.source, ref, np.entries, np.entriesCursor)

    override suspend fun nextEntry(np: NowPlaying): PlayItem? {
        val ref = np.entryRef ?: return null
        val item = try {
            walkOf(np, ref).next(np.item.itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            println("(tyba.player) next entry failed: ${e.errorText()}")
            null
        }
        return item?.toPlayItem(np.item.source, np.item.sourceId)
    }

    override suspend fun previousEntry(np: NowPlaying): PlayItem? {
        val ref = np.entryRef ?: return null
        val item = try {
            walkOf(np, ref).previous(np.item.itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            println("(tyba.player) previous entry failed: ${e.errorText()}")
            null
        }
        return item?.toPlayItem(np.item.source, np.item.sourceId)
    }

    override suspend fun entries(item: PlayItem, ref: EntryRef): EntriesPage? {
        val walk = try {
            SectionWalk(library, item.source, ref).load(item.itemId, cached = true)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            println("(tyba.player) section ${ref.seriesId}/${ref.sectionId} failed: ${e.errorText()}")
            return null
        }
        return EntriesPage(walk.items, walk.cursor, walk.isLast(item.itemId))
    }

    override suspend fun moreEntries(np: NowPlaying, ref: EntryRef): EntriesPage? {
        val walk = try {
            walkOf(np, ref).more()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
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

    private fun entryMayFollow(np: NowPlaying): Boolean = np.entryRef != null && np.entryIndex != null && !np.lastEntry

    private fun entryMayPrecede(np: NowPlaying): Boolean {
        val ref = np.entryRef ?: return false
        val at = np.entryIndex ?: return false
        return at > 0 || ref.section != 1
    }

    private fun queueHasNext(): Boolean = queue.upNext().isNotEmpty()

    private fun queueCanGoBack(item: PlayItem): Boolean {
        val at = queue.pointerIndex()
        return at > 0 && queue[at].source == item.source && queue[at].itemId == item.itemId
    }

    /** The queue's next item, else the next entry when one may follow. */
    suspend fun nextItem(np: NowPlaying?): PlayItem? = // why: the cached queue can lag the table by one emission, so the table decides
        source.advanceQueue() ?: if (np != null && entryMayFollow(np)) source.nextEntry(np) else null

    /** The queue's previous item, else the previous entry, else the back-stack's last (removed); null: restart. */
    suspend fun previousItem(np: NowPlaying): PlayItem? {
        // why: the queue wins; only without it does the series walk (and its source) get asked
        return source.retreatQueue(np.item)
            ?: (if (entryMayPrecede(np)) source.previousEntry(np) else null)
            ?: played.removeLastOrNull()
    }

    /** (hasPrevious, hasNext) for [PlayerEngine.setQueueNavigation]. */
    fun buttons(np: NowPlaying?): Pair<Boolean, Boolean> {
        if (np == null) return false to queueHasNext()
        val previous = played.isNotEmpty() || queueCanGoBack(np.item) || previousPart(np) != null || entryMayPrecede(np)
        val next = queueHasNext() || nextPart(np) != null || entryMayFollow(np)
        return previous to next
    }
}
