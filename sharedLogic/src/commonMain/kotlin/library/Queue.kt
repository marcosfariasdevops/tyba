package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Played entries kept above the pointer; the oldest are trimmed when advancing. */
public const val MAX_PLAYED: Int = 50

public fun Library.queue(): Flow<List<QueueEntry>> = gated(db.queue().observe())

/** [queue] for the player: the pointer row stays even when the gate hides it, so [pointerIndex] keeps its place and up next holds only visible rows. */
internal fun Library.navigationQueue(): Flow<List<QueueEntry>> = combine(db.queue().observe(), contentGate()) { list, gate ->
    val shown = gate.visible(list).mapTo(HashSet()) { it.id }
    list.filter { it.current || it.id in shown }
}

/** Index of the pointer row, or -1 when nothing has been played from the queue yet. */
public fun List<QueueEntry>.pointerIndex(): Int = indexOfFirst { it.current }

public fun List<QueueEntry>.played(): List<QueueEntry> = take(pointerIndex().coerceAtLeast(0))

public fun List<QueueEntry>.upNext(): List<QueueEntry> = drop(pointerIndex() + 1)

/** What an enqueue or play-next did, so the UI can say it. */
public enum class QueueOutcome {
    /** A new row, or a played one moved back to up next. */
    Added,

    /** Already up next; nothing changed. */
    AlreadyQueued,

    /** An up-next row moved to right after the pointer. */
    MovedNext,

    /** Already right after the pointer; nothing changed. */
    AlreadyNext,
}

/** [previousIndex] is where an existing row sat before it moved, for undo; [upNextWasEmpty] tells a play next on an empty queue from a real jump. */
public data class QueueResult(val outcome: QueueOutcome, val previousIndex: Int? = null, val upNextWasEmpty: Boolean = false)

/** Appends [item] as up next; a played or current row is moved to the end, an already pending one stays. */
public suspend fun Library.enqueue(item: PlayItem): QueueResult {
    var result = QueueResult(QueueOutcome.Added)
    edit { q ->
        val existing = q.find { it.matches(item) }
        val at = q.indexOfFirst { it.matches(item) }
        result = QueueResult(if (existing != null && at > q.pointerIndex()) QueueOutcome.AlreadyQueued else QueueOutcome.Added, at.takeIf { it >= 0 }, q.upNext().isEmpty())
        if (result.outcome == QueueOutcome.AlreadyQueued) q else detach(q, existing) + (existing?.copy(current = false) ?: item.toQueueEntry(0))
    }
    return result
}

/** Puts [item] right after the pointer, moving it if already queued. */
public suspend fun Library.playNext(item: PlayItem): QueueResult {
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

/** Reverts what [enqueue] or [playNext] did to [item]: a new row is removed, a moved one goes back to its old index. */
public suspend fun Library.undoQueue(item: PlayItem, result: QueueResult) {
    val row = queue().first().find { it.matches(item) } ?: return
    when {
        result.outcome == QueueOutcome.AlreadyQueued || result.outcome == QueueOutcome.AlreadyNext -> Unit
        result.previousIndex == null -> removeFromQueue(row.id)
        else -> moveInQueue(row.id, result.previousIndex)
    }
}

public suspend fun Library.removeFromQueue(item: PlayItem) {
    queue().first().find { it.matches(item) }?.let { removeFromQueue(it.id) }
}

public suspend fun Library.removeFromQueue(id: Long) {
    edit { q -> detach(q, q.find { it.id == id }) }
}

/** Puts a removed [entry] back at index [to] (clamped); a removed pointer row takes the pointer back. */
public suspend fun Library.restoreToQueue(entry: QueueEntry, to: Int) {
    edit { q ->
        if (q.any { it.source == entry.source && it.itemId == entry.itemId }) return@edit q
        val base = if (entry.current) q.map { it.copy(current = false) } else q
        base.toMutableList().apply { add(to.coerceIn(0, size), entry.copy(id = 0)) }
    }
}

/** Moves entry [id] to index [to] (clamped); the pointer stays on its own row, so crossing it changes played or up next. */
public suspend fun Library.moveInQueue(id: Long, to: Int) {
    edit { q ->
        val e = q.find { it.id == id } ?: return@edit q
        val rest = q - e
        rest.toMutableList().apply { add(to.coerceIn(0, rest.size), e) }
    }
}

public suspend fun Library.clearQueue() {
    db.useWriterConnection { tx -> tx.immediateTransaction { db.queue().deleteAll() } }
}

/** Drops everything above the pointer; the pointer row and up next stay. */
public suspend fun Library.clearPlayed() {
    edit { q -> q.drop(q.pointerIndex().coerceAtLeast(0)) }
}

/** Moves the pointer to the first row after it and returns that item, or null at the end (the pointer stays). */
public suspend fun Library.advanceQueue(): PlayItem? {
    val gate = contentGateNow()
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

/**
 * Previous for a queue-driven item: when [playing] is the pointer row, moves the pointer one row back and returns
 * that item. On the first row the pointer is cleared (the row is up next again) and null is returned.
 */
public suspend fun Library.retreatQueue(playing: PlayItem): PlayItem? {
    val gate = contentGateNow()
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

/** Moves the pointer to entry [id] (a tap) and returns its item. */
public suspend fun Library.playFromQueue(id: Long): PlayItem? = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val entry = db.queue().list().find { it.id == id } ?: return@immediateTransaction null
        db.queue().setCurrent(id)
        entry.toPlayItem()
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

/** Applies [change] to the queue in one transaction: new entries (id 0) are inserted, dropped ones deleted, the rest renumbered. */
private suspend fun Library.edit(change: (List<QueueEntry>) -> List<QueueEntry>) {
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
