package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow

public fun Library.queue(): Flow<List<QueueEntry>> = db.queue().observe()

/** Appends; no-op if already queued. */
public suspend fun Library.enqueue(item: PlayItem) {
    edit { it + item.toQueueEntry(it.size) }
}

/** Puts [item] first, moving it if already queued. */
public suspend fun Library.playNext(item: PlayItem) {
    edit { q -> listOf(item.toQueueEntry(0)) + q.filterNot { it.matches(item) } }
}

public suspend fun Library.removeFromQueue(id: Long) {
    edit { q -> q.filterNot { it.id == id } }
}

/** Moves entry [id] to index [to] (clamped) and renumbers positions 0..n-1. */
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

/** Removes and returns the head, or null when empty. */
public suspend fun Library.takeNext(): PlayItem? = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val q = db.queue().list()
        val head = q.firstOrNull() ?: return@immediateTransaction null
        db.queue().delete(head.id)
        db.queue().update(q.drop(1).renumbered())
        head.toPlayItem()
    }
}

private fun QueueEntry.matches(i: PlayItem) = source == i.source && itemId == i.itemId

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
