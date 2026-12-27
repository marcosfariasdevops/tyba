package io.gitlab.marcosfariasdev.tyba.sharedlogic.queue

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.newRowId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toQueueEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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

/** [QueueRepository] over the Room queue table, in write transactions of [db]; [gatekeeper] hides the rows the player must skip. */
internal class RoomQueueRepository(private val db: TybaDatabase, private val gatekeeper: ContentGatekeeper) : QueueRepository {

    override fun queue(): Flow<List<QueueEntry>> = gatekeeper.gated(db.queue().observe())

    override fun navigationQueue(): Flow<List<QueueEntry>> = combine(db.queue().observe(), gatekeeper.contentGate()) { list, gate ->
        val shown = gate.visible(list).mapTo(HashSet()) { it.id }
        list.filter { it.current || it.id in shown }
    }

    override suspend fun enqueue(item: PlayItem): QueueResult {
        var result = QueueResult(QueueOutcome.Added)
        edit { q ->
            val existing = q.find { it.matches(item) }
            val at = q.indexOfFirst { it.matches(item) }
            result = QueueResult(if (existing != null && at > q.pointerIndex()) QueueOutcome.AlreadyQueued else QueueOutcome.Added, at.takeIf { it >= 0 }, q.upNext().isEmpty())
            if (result.outcome == QueueOutcome.AlreadyQueued) q else detach(q, existing) + (existing?.copy(current = false) ?: item.toQueueEntry(0))
        }
        return result
    }

    override suspend fun playNext(item: PlayItem): QueueResult {
        var result = QueueResult(QueueOutcome.Added)
        edit { q ->
            val existing = q.find { it.matches(item) }
            val at = q.indexOfFirst { it.matches(item) }
            val target = q.pointerIndex() + 1
            val pending = existing != null && at >= target
            result = QueueResult(
                when {
                    existing == null || !pending -> QueueOutcome.Added
                    at == target -> QueueOutcome.AlreadyNext
                    else -> QueueOutcome.MovedNext
                },
                at.takeIf { it >= 0 },
                q.upNext().isEmpty(),
            )
            if (result.outcome == QueueOutcome.AlreadyNext) return@edit q
            val rest = detach(q, existing)
            rest.toMutableList().apply { add(rest.pointerIndex() + 1, existing?.copy(current = false) ?: item.toQueueEntry(0)) }
        }
        return result
    }

    override suspend fun undoQueue(item: PlayItem, result: QueueResult) {
        val row = queue().first().find { it.matches(item) } ?: return
        when {
            result.outcome == QueueOutcome.AlreadyQueued || result.outcome == QueueOutcome.AlreadyNext -> Unit
            result.previousIndex == null -> removeFromQueue(row.id)
            else -> moveInQueue(row.id, result.previousIndex)
        }
    }

    override suspend fun removeFromQueue(item: PlayItem) {
        queue().first().find { it.matches(item) }?.let { removeFromQueue(it.id) }
    }

    override suspend fun removeFromQueue(id: Long) {
        edit { q -> detach(q, q.find { it.id == id }) }
    }

    override suspend fun restoreToQueue(entry: QueueEntry, to: Int) {
        edit { q ->
            if (q.any { it.source == entry.source && it.itemId == entry.itemId }) return@edit q
            val base = if (entry.current) q.map { it.copy(current = false) } else q
            base.toMutableList().apply { add(to.coerceIn(0, size), entry.copy(id = 0)) }
        }
    }

    override suspend fun moveInQueue(id: Long, to: Int) {
        edit { q ->
            val e = q.find { it.id == id } ?: return@edit q
            val rest = q - e
            rest.toMutableList().apply { add(to.coerceIn(0, rest.size), e) }
        }
    }

    override suspend fun shuffleUpNext(random: Random): List<Long> {
        val gate = gatekeeper.contentGateNow()
        var before = emptyList<Long>()
        edit { q ->
            val next = q.upNext()
            before = next.map { it.id }
            // why: a hidden row keeps its place, or trading places with one would leave what the user sees as it was
            val shown = gate.visible(next)
            val mixed = shown.shuffled(random).let { if (it == shown) shown.drop(1) + shown.take(1) else it }.iterator()
            q.take(q.size - next.size) + next.map { if (it in shown) mixed.next() else it }
        }
        return before
    }

    override suspend fun orderUpNext(ids: List<Long>) {
        val place = ids.withIndex().associate { (i, id) -> id to i }
        edit { q ->
            val next = q.upNext()
            // why: after Previous the item that was playing is the first up next, and it is still to play before the rest
            val ahead = next.takeWhile { it.id !in place }
            q.take(q.size - next.size) + ahead + next.drop(ahead.size).sortedBy { place[it.id] ?: ids.size }
        }
    }

    override suspend fun clearQueue() {
        db.useWriterConnection { tx -> tx.immediateTransaction { db.queue().deleteAll() } }
    }

    override suspend fun clearPlayed() {
        edit { q -> q.drop(q.pointerIndex().coerceAtLeast(0)) }
    }

    override suspend fun advanceQueue(): PlayItem? {
        val gate = gatekeeper.contentGateNow()
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val dao = db.queue()
                val q = dao.list()
                // why: the pointer index is taken on the whole table; rows the gate hides are skipped, never played
                val shown = gate.visible(q).mapTo(HashSet()) { it.id }
                val next = q.drop(q.pointerIndex() + 1).firstOrNull { it.id in shown } ?: return@immediateTransaction null
                dao.setCurrent(next.id)
                val surplus = q.indexOf(next) - MAX_PLAYED
                q.take(surplus.coerceAtLeast(0)).forEach { dao.delete(it.id) }
                next.toPlayItem()
            }
        }
    }

    override suspend fun retreatQueue(playing: PlayItem): PlayItem? {
        val gate = gatekeeper.contentGateNow()
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val dao = db.queue()
                val q = dao.list()
                val at = q.pointerIndex()
                if (at < 0 || !q[at].matches(playing)) return@immediateTransaction null
                val shown = gate.visible(q).mapTo(HashSet()) { it.id }
                val prev = q.take(at).lastOrNull { it.id in shown }
                dao.setCurrent(prev?.id)
                prev?.toPlayItem()
            }
        }
    }

    override suspend fun playFromQueue(id: Long): PlayItem? = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val entry = db.queue().list().find { it.id == id } ?: return@immediateTransaction null
            db.queue().setCurrent(id)
            entry.toPlayItem()
        }
    }

    /** Applies [change] to the queue in one transaction: new entries (id 0) are inserted, dropped ones deleted, the rest renumbered. */
    private suspend fun edit(change: (List<QueueEntry>) -> List<QueueEntry>) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val dao = db.queue()
                val old = dao.list()
                val new = change(old).let { l -> l.filterIndexed { i, e -> l.indexOfFirst { it.source == e.source && it.itemId == e.itemId } == i } }
                val keep = new.filter { it.id != 0L }.map { it.id }.toSet()
                old.filter { it.id !in keep }.forEach { dao.delete(it.id) }
                dao.update(new.renumbered().filter { it.id != 0L })
                new.renumbered().filter { it.id == 0L }.forEach { dao.insert(it.copy(id = newRowId())) }
            }
        }
    }
}

private fun QueueEntry.matches(i: PlayItem) = source == i.source && itemId == i.itemId

/** [q] without [entry]; when it held the pointer, the pointer falls back to the row before it. */
private fun detach(q: List<QueueEntry>, entry: QueueEntry?): List<QueueEntry> {
    if (entry == null) return q
    val rest = q.toMutableList()
    val at = rest.indexOf(entry)
    rest.removeAt(at)
    if (entry.current && at > 0) rest[at - 1] = rest[at - 1].copy(current = true)
    return rest
}

private fun List<QueueEntry>.renumbered() = mapIndexed { i, e -> e.copy(position = i) }
