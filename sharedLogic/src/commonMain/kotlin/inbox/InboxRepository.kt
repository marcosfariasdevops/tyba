package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SharedRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxCopyRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxGroupRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractionsNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** The key of one pending Inbox group: a series work, or a followed publisher without entries. */
public sealed interface InboxGroupKey {
    public data class Series(val work: WorkKey) : InboxGroupKey

    public data class Publisher(val subSource: String, val subCreatorId: String) : InboxGroupKey
}

/**
 * One pending Inbox group: its key, title, pending entry count and event-time range. [follows] are the followed channels and series that
 * brought its entries, [contentTypes] the entries' types and [families] their media families. [visibility] is [ContentVisibility.BLUR] when the content gate blurs every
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
    val families: Set<FeedKind> = emptySet(),
)

/**
 * The rows one acknowledgement changed, with the acknowledgement time and origin it wrote, so [InboxRepository.undo] restores exactly them.
 * [entries] is how many entries they were: the copies of one entry count once.
 */
public class AckToken internal constructor(
    public val entries: Int,
    internal val rows: List<InboxAckRow>,
    internal val atMillis: Long,
    internal val origin: InboxAckOrigin,
)

internal data class InboxAckRow(val source: String, val itemId: String)

/** The order of InboxDao's series entries: the sections and numbers of the work, then the order they were seen in. */
private val readingOrder: Comparator<InboxEvent> = compareBy({ it.entry?.section ?: 0 }, { it.entry?.number ?: 0.0 }, { it.firstSeenAtMillis }, { it.source }, { it.itemId })

/** The order of InboxDao's publisher entries: the newest event first. */
private val newestEventFirst: Comparator<InboxEvent> = compareByDescending<InboxEvent> { it.eventAtMillis }.thenByDescending { it.firstSeenAtMillis }.thenBy { it.source }.thenBy { it.itemId }

// why: the row keys go into one query, so a chunk stays well under SQLite's bound-parameter limit
private const val KEY_CHUNK: Int = 400

/** How long an acknowledged Inbox event stays before the Updates cleanup deletes it; pending events never expire. */
internal const val INBOX_ACK_KEEP_MILLIS: Long = 365L * 24 * 60 * 60 * 1000

/**
 * The pending Inbox reads and acknowledgements (issue #1461, docs/library.md). Groups, entries, counts and the group acknowledgements leave
 * out the follows whose "Show in Inbox" is off, unless a shown follow holds the same entry, the entries the Feed's distraction rules (hidden
 * words, Shorts, lives, members-only) hide and those the content gate hides; an entry the gate blurs stays and counts. An acknowledgement
 * never writes the finished state.
 */
public interface InboxRepository {
    /** Pending events that pass [filter], grouped by series work or followed publisher, newest event first, then key. */
    public fun pendingGroups(filter: InboxFilter = InboxFilter()): Flow<List<InboxGroup>>

    /** The pending events of one group that pass [filter]: reading order for a series, newest first for a publisher. */
    public fun entries(key: InboxGroupKey, filter: InboxFilter = InboxFilter()): Flow<List<InboxEvent>>

    /** The number of pending groups, for the badge on Feed and the Inbox tab; counts groups, never events, and takes no filter. */
    public fun pendingGroupCount(): Flow<Int>

    /** The media families [pendingGroups] lists entries of, without a filter, for the media chips over the Inbox; none it leaves out counts. */
    public fun pendingFamilies(): Flow<Set<FeedKind>>

    /** Acknowledges the pending events of [entryKeys], including every equivalent copy sharing a key, in a hidden follow too. */
    public suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken

    /** Acknowledges the pending events of [key] that pass [filter], or only those older than [olderThanMillis] when given, with every copy sharing a key. */
    public suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long? = null, filter: InboxFilter = InboxFilter()): AckToken

    /** [acknowledgeGroup] for every one of [keys] at once, undone by one token. */
    public suspend fun acknowledgeAll(keys: Set<InboxGroupKey>, olderThanMillis: Long? = null, filter: InboxFilter = InboxFilter()): AckToken

    /** Clears the acknowledgement of exactly the rows [token] acknowledged while they still hold its time and origin. */
    public suspend fun undo(token: AckToken)
}

/** [InboxRepository] over the Room inbox table, filtering to each shown follow's current generation, computing groups in SQL and gating them through [gatekeeper]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RoomInboxRepository(
    private val db: TybaDatabase,
    private val gatekeeper: ContentGatekeeper,
    private val prefs: PrefStore,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    backgroundScope: CoroutineScope,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : InboxRepository {
    // why: the badge, the families and the open Inbox all read the groups without a filter, which go through every pending event
    private val unfiltered = SharedRead(backgroundScope, groupsOf(db.pendingParts(prefs)))

    override fun pendingGroups(filter: InboxFilter): Flow<List<InboxGroup>> = if (filter.narrows) {
        groupsOf(db.pendingCopies(prefs, filter).map { copies -> copies.map { it.part } })
    } else {
        unfiltered.flow
    }

    // why: these queries read subscriptions and feed_items, which a refresh round writes for every follow, so an unchanged result is not emitted again
    private fun groupsOf(parts: Flow<List<InboxGroupRow>>): Flow<List<InboxGroup>> = combine(parts, gatekeeper.contentGate(), ::inboxGroups).distinctUntilChanged()

    override fun entries(key: InboxGroupKey, filter: InboxFilter): Flow<List<InboxEvent>> = gatekeeper.gated(
        if (filter.narrows) {
            db.pendingCopies(prefs, filter).map { copies -> eventsOf(key, copies.filter { it.part.groupKey() == key }) }
        } else {
            prefs.distractions().flatMapLatest { rules ->
                val (shorts, lives, membersOnly) = Triple(!rules.hideShorts, !rules.hideLives, !rules.hideMembersOnly)
                when (key) {
                    is InboxGroupKey.Series -> db.inbox().observeSeriesEntries(key.work.source, key.work.seriesId, shorts, lives, membersOnly)
                    is InboxGroupKey.Publisher -> db.inbox().observePublisherEntries(key.subSource, key.subCreatorId, shorts, lives, membersOnly)
                }.map { events -> events.filter { it.passes(rules) } }
            }
        },
    ).distinctUntilChanged()

    /** The events of [copies], all of the group [key], in the order its unfiltered query reads them in. */
    private suspend fun eventsOf(key: InboxGroupKey, copies: List<InboxCopyRow>): List<InboxEvent> = copies.groupBy { it.part.source }
        .flatMap { (source, ofSource) -> ofSource.map { it.itemId }.chunked(KEY_CHUNK).flatMap { db.inbox().currentEventsByItemIds(source, it) } }
        .sortedWith(if (key is InboxGroupKey.Series) readingOrder else newestEventFirst)

    override fun pendingGroupCount(): Flow<Int> = unfiltered.flow.map { it.size }.distinctUntilChanged()

    override fun pendingFamilies(): Flow<Set<FeedKind>> = unfiltered.flow.map { groups -> groups.flatMapTo(HashSet()) { it.families } }.distinctUntilChanged()

    override suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken {
        if (entryKeys.isEmpty()) return AckToken(0, emptyList(), 0, origin)
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(entryKeys, origin)
            }
        }
    }

    override suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long?, filter: InboxFilter): AckToken = acknowledgeAll(setOf(key), olderThanMillis, filter)

    override suspend fun acknowledgeAll(keys: Set<InboxGroupKey>, olderThanMillis: Long?, filter: InboxFilter): AckToken {
        if (keys.isEmpty()) return AckToken(0, emptyList(), 0, InboxAckOrigin.MARK_SEEN)
        val gate = gatekeeper.contentGateNow()
        val rules = prefs.distractionsNow()
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                // why: a group acknowledgement covers what the group lists, so an entry a filter, a rule or the gate hides stays pending
                val listed = if (filter.narrows) {
                    db.pendingCopiesNow(rules).standing(filter, rules)
                        .filter { it.part.groupKey() in keys && (olderThanMillis == null || it.part.newestAtMillis < olderThanMillis) }
                        .filter { gate.visibility(it.part.source, it.part.contentRating) != ContentVisibility.HIDE }
                        .map { it.entryKey }
                } else {
                    keys.flatMap { key -> gate.visible(pendingOf(key, olderThanMillis, rules)).filter { it.passes(rules) } }.map { it.entryKey }
                }
                acknowledgeKeys(listed.toSet(), InboxAckOrigin.MARK_SEEN)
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

    private suspend fun pendingOf(key: InboxGroupKey, olderThanMillis: Long?, rules: Distractions): List<InboxEvent> = when (key) {
        is InboxGroupKey.Series ->
            db.inbox().pendingOfSeries(key.work.source, key.work.seriesId, olderThanMillis, !rules.hideShorts, !rules.hideLives, !rules.hideMembersOnly)

        is InboxGroupKey.Publisher ->
            db.inbox().pendingOfPublisher(key.subSource, key.subCreatorId, olderThanMillis, !rules.hideShorts, !rules.hideLives, !rules.hideMembersOnly)
    }

    // why: a copy in another group is acknowledged and kept in the token too; left pending, it would take this acknowledgement at the next
    // settling, and the undo could not bring the entry back
    private suspend fun acknowledgeKeys(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken {
        val rows = entryKeys.chunked(KEY_CHUNK).flatMap { db.inbox().pendingByEntryKeys(it) }
        if (rows.isEmpty()) return AckToken(0, emptyList(), 0, origin)
        val now = clock()
        for ((source, sameSource) in rows.groupBy { it.source }) {
            for (ids in sameSource.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
                db.inbox().markAckByIds(source, ids, now, origin)
            }
        }
        return AckToken(rows.distinctBy { it.entryKey }.size, rows.map { InboxAckRow(it.source, it.itemId) }, now, origin)
    }
}
