package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The key of one pending Inbox group: a series work, or a followed publisher without entries. */
public sealed interface InboxGroupKey {
    public data class Series(val work: WorkKey) : InboxGroupKey

    public data class Publisher(val subSource: String, val subCreatorId: String) : InboxGroupKey
}

/**
 * One pending Inbox group: its key, title, pending entry count and event-time range. [follows] are the followed channels and series that
 * brought its entries and [contentTypes] the entries' types. [visibility] is [ContentVisibility.BLUR] when the content gate blurs every
 * entry, so the title and artwork are masked too; a group the gate hides is not listed.
 */
public data class InboxGroup(
    val key: InboxGroupKey,
    val title: String,
    val pendingCount: Int,
    val newestAtMillis: Long,
    val oldestPendingAtMillis: Long,
    val follows: Set<SubKey> = emptySet(),
    val contentTypes: Set<ContentType> = emptySet(),
    val visibility: ContentVisibility = ContentVisibility.SHOW,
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
 * out the follows whose "Show in Inbox" is off, unless a shown follow holds the same entry, and the entries the content gate hides; an entry
 * the gate blurs stays and counts.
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

/** [InboxRepository] over the Room inbox table, filtering to each shown follow's current generation, computing groups in SQL and gating them through [gatekeeper]. */
internal class RoomInboxRepository(
    private val db: TybaDatabase,
    private val gatekeeper: ContentGatekeeper,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : InboxRepository {
    // why: these queries read subscriptions, which a refresh round writes for every follow, so an unchanged result is not emitted again
    override fun pendingGroups(): Flow<List<InboxGroup>> = combine(db.inbox().observePendingGroups(), gatekeeper.contentGate(), ::inboxGroups).distinctUntilChanged()

    override fun entries(key: InboxGroupKey): Flow<List<InboxEvent>> = gatekeeper.gated(
        when (key) {
            is InboxGroupKey.Series -> db.inbox().observeSeriesEntries(key.work.source, key.work.seriesId)
            is InboxGroupKey.Publisher -> db.inbox().observePublisherEntries(key.subSource, key.subCreatorId)
        },
    ).distinctUntilChanged()

    override fun pendingGroupCount(): Flow<Int> = pendingGroups().map { it.size }.distinctUntilChanged()

    override suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken {
        if (entryKeys.isEmpty()) return AckToken(emptyList(), 0, origin)
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(entryKeys, origin)
            }
        }
    }

    override suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long?): AckToken {
        val gate = gatekeeper.contentGateNow()
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(pendingGroupKeys(key, olderThanMillis, gate), InboxAckOrigin.MARK_SEEN)
            }
        }
    }

    override suspend fun acknowledgeAll(keys: Set<InboxGroupKey>): AckToken {
        if (keys.isEmpty()) return AckToken(emptyList(), 0, InboxAckOrigin.MARK_SEEN)
        val gate = gatekeeper.contentGateNow()
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(keys.flatMapTo(HashSet()) { pendingGroupKeys(it, null, gate) }, InboxAckOrigin.MARK_SEEN)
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

    // why: a group acknowledgement covers what the group lists, so an entry the gate hides stays pending
    private suspend fun pendingGroupKeys(key: InboxGroupKey, olderThanMillis: Long?, gate: ContentGate): Set<String> = when (key) {
        is InboxGroupKey.Series -> db.inbox().pendingOfSeries(key.work.source, key.work.seriesId, olderThanMillis)
        is InboxGroupKey.Publisher -> db.inbox().pendingOfPublisher(key.subSource, key.subCreatorId, olderThanMillis)
    }.let { gate.visible(it) }.mapTo(HashSet()) { it.entryKey }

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
