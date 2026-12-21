package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxGroupRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The key of one pending Inbox group: a series work, or a followed publisher without entries. */
public sealed interface InboxGroupKey {
    public data class Series(val work: WorkKey) : InboxGroupKey

    public data class Publisher(val subSource: String, val subCreatorId: String) : InboxGroupKey
}

/** One pending Inbox group: its key, title, pending entry count and event-time range. */
public data class InboxGroup(
    val key: InboxGroupKey,
    val title: String,
    val pendingCount: Int,
    val newestAtMillis: Long,
    val oldestPendingAtMillis: Long,
)

/** The rows one acknowledgement changed, with the acknowledgement time and origin it wrote, so [InboxRepository.undo] restores exactly them. */
public class AckToken internal constructor(
    internal val rows: List<InboxAckRow>,
    internal val atMillis: Long,
    internal val origin: InboxAckOrigin,
)

internal data class InboxAckRow(val source: String, val itemId: String)

// why: the row keys go into one query, so a chunk stays well under SQLite's bound-parameter limit
private const val KEY_CHUNK: Int = 400

/** How long an acknowledged Inbox event stays before the Updates cleanup deletes it; pending events never expire. */
internal const val INBOX_ACK_KEEP_MILLIS: Long = 365L * 24 * 60 * 60 * 1000

/**
 * The pending Inbox reads and acknowledgements (issue #1461, docs/library.md). Groups, entries, counts and the group acknowledgements leave
 * out the follows whose "Show in Inbox" is off, unless a shown follow holds the same entry.
 */
public interface InboxRepository {
    /** Pending events grouped by series work or followed publisher, newest event first, then key. */
    public fun pendingGroups(): Flow<List<InboxGroup>>

    /** The pending events of one group: reading order for a series, newest first for a publisher. */
    public fun entries(key: InboxGroupKey): Flow<List<InboxEvent>>

    /** The number of pending groups, for the badge on Feed and the Inbox tab; counts groups, never events. */
    public fun pendingGroupCount(): Flow<Int>

    /** Acknowledges the pending events of [entryKeys], including every equivalent copy sharing a key, in a hidden follow too. */
    public suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken

    /** Acknowledges the pending events of [key], or only those older than [olderThanMillis] when given, with every copy sharing a key. */
    public suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long? = null): AckToken

    /** Acknowledges every pending event of [keys]. */
    public suspend fun acknowledgeAll(keys: Set<InboxGroupKey>): AckToken

    /** Clears the acknowledgement of exactly the rows [token] acknowledged while they still hold its time and origin. */
    public suspend fun undo(token: AckToken)
}

/** [InboxRepository] over the Room inbox table, filtering to each shown follow's current generation and computing groups in SQL. */
internal class RoomInboxRepository(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : InboxRepository {
    // why: these queries read subscriptions, which a refresh round writes for every follow, so an unchanged result is not emitted again
    override fun pendingGroups(): Flow<List<InboxGroup>> = db.inbox().observePendingGroups().map { rows ->
        rows.sortedWith(
            compareByDescending<InboxGroupRow> { it.newestAtMillis }
                .thenBy { it.groupKey().orderKey() },
        ).map { row ->
            InboxGroup(
                key = row.groupKey(),
                title = row.title,
                pendingCount = row.pendingCount,
                newestAtMillis = row.newestAtMillis,
                oldestPendingAtMillis = row.oldestPendingAtMillis,
            )
        }
    }.distinctUntilChanged()

    override fun entries(key: InboxGroupKey): Flow<List<InboxEvent>> = when (key) {
        is InboxGroupKey.Series -> db.inbox().observeSeriesEntries(key.work.source, key.work.seriesId)
        is InboxGroupKey.Publisher -> db.inbox().observePublisherEntries(key.subSource, key.subCreatorId)
    }.distinctUntilChanged()

    override fun pendingGroupCount(): Flow<Int> = db.inbox().observePendingGroupCount().distinctUntilChanged()

    override suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken {
        if (entryKeys.isEmpty()) return AckToken(emptyList(), 0, origin)
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(entryKeys, origin)
            }
        }
    }

    override suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long?): AckToken = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            acknowledgeKeys(pendingGroupKeys(key, olderThanMillis), InboxAckOrigin.MARK_SEEN)
        }
    }

    override suspend fun acknowledgeAll(keys: Set<InboxGroupKey>): AckToken {
        if (keys.isEmpty()) return AckToken(emptyList(), 0, InboxAckOrigin.MARK_SEEN)
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(keys.flatMapTo(HashSet()) { pendingGroupKeys(it, null) }, InboxAckOrigin.MARK_SEEN)
            }
        }
    }

    override suspend fun undo(token: AckToken) {
        if (token.rows.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                for ((source, rows) in token.rows.groupBy { it.source }) {
                    for (ids in rows.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
                        db.inbox().clearAckByIds(source, ids, token.atMillis, token.origin, InboxAckOrigin.UNDONE)
                    }
                }
            }
        }
    }

    private suspend fun pendingGroupKeys(key: InboxGroupKey, olderThanMillis: Long?): Set<String> = when (key) {
        is InboxGroupKey.Series -> db.inbox().pendingOfSeries(key.work.source, key.work.seriesId, olderThanMillis)
        is InboxGroupKey.Publisher -> db.inbox().pendingOfPublisher(key.subSource, key.subCreatorId, olderThanMillis)
    }.mapTo(HashSet()) { it.entryKey }

    // why: a copy in another group is acknowledged and kept in the token too; left pending, it would take this acknowledgement at the next
    // settling, and the undo could not bring the entry back
    private suspend fun acknowledgeKeys(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken {
        val rows = entryKeys.chunked(KEY_CHUNK).flatMap { db.inbox().pendingByEntryKeys(it) }
        if (rows.isEmpty()) return AckToken(emptyList(), 0, origin)
        val now = clock()
        for ((source, sameSource) in rows.groupBy { it.source }) {
            for (ids in sameSource.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
                db.inbox().markAckByIds(source, ids, now, origin)
            }
        }
        return AckToken(rows.map { InboxAckRow(it.source, it.itemId) }, now, origin)
    }
}

private fun InboxGroupRow.groupKey(): InboxGroupKey = if (isSeries != 0) {
    InboxGroupKey.Series(WorkKey(groupSource, groupKeyId))
} else {
    InboxGroupKey.Publisher(groupSource, groupKeyId)
}

private fun InboxGroupKey.orderKey(): String = when (this) {
    is InboxGroupKey.Series -> "series:${work.source}:${work.seriesId}"
    is InboxGroupKey.Publisher -> "publisher:$subSource:$subCreatorId"
}
