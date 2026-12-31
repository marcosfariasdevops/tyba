package io.gitlab.marcosfariasdev.tyba.sharedlogic.queue

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

/** The play queue (docs/player.md): played rows above the pointer, the pointer row, and up next; the player walks it with [advanceQueue] and [retreatQueue]. */
public interface QueueRepository {
    public fun queue(): Flow<List<QueueEntry>>

    /** [queue] for the player: the pointer row stays even when the gate hides it, so [pointerIndex] keeps its place and up next holds only visible rows. */
    public fun navigationQueue(): Flow<List<QueueEntry>>

    /** Appends [item] as up next; a played or current row is moved to the end, an already pending one stays. */
    public suspend fun enqueue(item: PlayItem): QueueResult

    /** Puts [item] right after the pointer, moving it if already queued. */
    public suspend fun playNext(item: PlayItem): QueueResult

    /** Reverts what [enqueue] or [playNext] did to [item]: a new row is removed, a moved one goes back to its old index. */
    public suspend fun undoQueue(item: PlayItem, result: QueueResult)

    public suspend fun removeFromQueue(item: PlayItem)

    public suspend fun removeFromQueue(id: Long)

    /** Puts a removed [entry] back at index [to] (clamped); a removed pointer row takes the pointer back. */
    public suspend fun restoreToQueue(entry: QueueEntry, to: Int)

    /** Moves entry [id] to index [to] (clamped); the pointer stays on its own row, so crossing it changes played or up next. */
    public suspend fun moveInQueue(id: Long, to: Int)

    /** Puts what is up next in another order, a random one, and returns the ids in the order they had, for [orderUpNext] to undo it. */
    public suspend fun shuffleUpNext(random: Random = Random.Default): List<Long>

    /** Puts what is up next in the order of [ids]; a row that is not among them stays ahead of them when it is, else follows, in the order it has. */
    public suspend fun orderUpNext(ids: List<Long>)

    public suspend fun clearQueue()

    /** Drops everything above the pointer; the pointer row and up next stay. */
    public suspend fun clearPlayed()

    /** Moves the pointer to the first row after it and returns that item, or null at the end (the pointer stays). */
    public suspend fun advanceQueue(): PlayItem?

    /**
     * Previous for a queue-driven item: when [playing] is the pointer row, moves the pointer one row back and returns
     * that item. On the first row the pointer is cleared (the row is up next again) and null is returned.
     */
    public suspend fun retreatQueue(playing: PlayItem): PlayItem?

    /** Moves the pointer to entry [id] (a tap) and returns its item. */
    public suspend fun playFromQueue(id: Long): PlayItem?
}
