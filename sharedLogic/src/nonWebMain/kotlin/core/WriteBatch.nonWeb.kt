package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// why: every write wakes every observer of the table, so refresh and categorize write in batches, not once per subscription or item
internal const val WRITE_BATCH: Int = 50

// why: a list write of a DAO opens a savepoint in the caller's transaction, and the bundled SQLite keeps the savepoint's undo pages in an in-memory
// linked list. A row that needs a statement journal (an update under a foreign key, any write that fires the sync triggers) can walk that list from its
// start as it ends, so its cost grows with the savepoint: rewriting 5,000 stored feed rows took about ten times as long in one call as in calls of 50 to 200
internal const val SAVEPOINT_ROWS: Int = 100

// why: a buffer of writes is due after [size] entries or [every] since the last flush, so a slow source still shows its results
internal class FlushRule(private val size: Int = WRITE_BATCH, private val every: Duration = 1.seconds, private val time: TimeSource = TimeSource.Monotonic) {
    private var last = time.markNow()
    fun due(pending: Int): Boolean = pending >= size || (pending > 0 && last.elapsedNow() >= every)
    fun flushed() {
        last = time.markNow()
    }
}

/**
 * Writes buffered in batches (refresh, categorize): rows wait until [rule] says the batch is due or [flush] is called, then [write] gets them in
 * one call. A row whose [subscriptionOf] no longer exists is dropped before the write (it would fail a foreign key); [write] is also called when
 * every row was dropped. Whatever the write does, the buffer is emptied and the timer restarts: a failed batch is never retried by a later flush,
 * and its exception reaches the caller. Safe to call from several coroutines at once.
 */
internal class WriteBatch<R>(
    private val db: TybaDatabase,
    private val rule: FlushRule = FlushRule(),
    /** The subscription a row needs to exist; null for a row that needs none. */
    private val subscriptionOf: (R) -> SubKey?,
    private val write: suspend (List<R>) -> Unit,
) {
    private val lock = Mutex()
    private val buffer = ArrayList<R>()

    suspend fun add(row: R) = lock.withLock {
        buffer += row
        if (rule.due(buffer.size)) writeBuffer()
    }

    /** The newest buffered row matching [match], for a value read back before it is written. */
    suspend fun lastPending(match: (R) -> Boolean): R? = lock.withLock { buffer.lastOrNull(match) }

    suspend fun flush() = lock.withLock { writeBuffer() }

    private suspend fun writeBuffer() {
        if (buffer.isEmpty()) return
        // why: a failed batch must not be retried by every later write, and a removed subscription would fail a foreign key
        try {
            val needed = buffer.any { subscriptionOf(it) != null }
            val existing = if (needed) db.subscriptions().list().mapTo(HashSet()) { it.key } else emptySet()
            val kept = buffer.filter { r -> subscriptionOf(r)?.let { it in existing } ?: true }
            write(kept)
        } finally {
            buffer.clear()
            rule.flushed()
        }
    }
}
