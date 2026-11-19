package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow

/** Played entries kept above the pointer; the oldest are trimmed when advancing. */
public const val MAX_PLAYED: Int = 50

public fun Library.queue(): Flow<List<QueueEntry>> = db.queue().observe()

/** Index of the pointer row, or -1 when nothing has been played from the queue yet. */
public fun List<QueueEntry>.pointerIndex(): Int = indexOfFirst { it.current }

public fun List<QueueEntry>.played(): List<QueueEntry> = take(pointerIndex().coerceAtLeast(0))

public fun List<QueueEntry>.upNext(): List<QueueEntry> = drop(pointerIndex() + 1)

/** Appends [item] as up next; a played or current row is moved to the end, an already pending one stays. */
public suspend fun Library.enqueue(item: PlayItem) {
    edit { q ->
        val existing = q.find { it.matches(item) }
        val pending = existing != null && q.indexOf(existing) > q.pointerIndex()
        if (pending) q else detach(q, existing) + (existing?.copy(current = false) ?: item.toQueueEntry(0))
    }
}

/** Puts [item] right after the pointer, moving it if already queued. */
public suspend fun Library.playNext(item: PlayItem) {
    edit { q ->
        val rest = detach(q, q.find { it.matches(item) })
        val at = rest.pointerIndex() + 1
        val entry = q.find { it.matches(item) }?.copy(current = false) ?: item.toQueueEntry(0)
        rest.toMutableList().apply { add(at, entry) }
    }
}

public suspend fun Library.removeFromQueue(id: Long) {
    edit { q -> detach(q, q.find { it.id == id }) }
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
public suspend fun Library.advanceQueue(): PlayItem? = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val dao = db.queue()
        val q = dao.list()
        val next = q.getOrNull(q.pointerIndex() + 1) ?: return@immediateTransaction null
        dao.setCurrent(next.id)
        val surplus = q.indexOf(next) - MAX_PLAYED
        q.take(surplus.coerceAtLeast(0)).forEach { dao.delete(it.id) }
        next.toPlayItem()
    }
}

/**
 * Previous for a queue-driven item: when [playing] is the pointer row, moves the pointer one row back and returns
 * that item. On the first row the pointer is cleared (the row is up next again) and null is returned.
 */
public suspend fun Library.retreatQueue(playing: PlayItem): PlayItem? = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val dao = db.queue()
        val q = dao.list()
        val at = q.pointerIndex()
        if (at < 0 || !q[at].matches(playing)) return@immediateTransaction null
        val prev = q.getOrNull(at - 1)
        dao.setCurrent(prev?.id)
        prev?.toPlayItem()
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
            new.renumbered().filter { it.id == 0L }.forEach { dao.insert(it) }
        }
    }
}
