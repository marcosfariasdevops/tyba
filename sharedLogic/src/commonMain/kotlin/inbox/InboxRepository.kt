package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SharedRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxCopyRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractionsNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.withoutSyncDeletes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext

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

// why: a delay stands still while the computer sleeps, so the clock is read again before a long one is over
private const val LIVE_CHECK_MILLIS: Long = 10L * 60 * 1000

// why: the row keys go into one query, so a chunk stays well under SQLite's bound-parameter limit
private const val KEY_CHUNK: Int = 400

/** How long an acknowledged Inbox event stays before [InboxRepository.settle] deletes it; pending events never expire. */
internal const val INBOX_ACK_KEEP_MILLIS: Long = 365L * 24 * 60 * 60 * 1000

/** The pending [groups] under [filter], the filter that listed them: the one picked or typed since may still be on its way. */
public data class InboxListing(val filter: InboxFilter, val groups: List<InboxGroup>)

/**
 * The Inbox as one screen narrows it: one result feeds the [groups] and the [entries] of every open group, so they always agree, and another filter
 * narrows the pending entries already read. It reads only while something collects it.
 */
public interface InboxView {
    /** The pending groups under the filter, as [InboxRepository.pendingGroups] lists them, with the filter that listed them. */
    public val listing: Flow<InboxListing>

    /** The filter of the last [listing], null before the first. It reads nothing by itself. */
    public val listed: StateFlow<InboxFilter?>

    /** The groups of [listing]. */
    public val groups: Flow<List<InboxGroup>> get() = listing.map { it.groups }.distinctUntilChanged()

    /** The pending events of one group under the filter, in the order of [InboxRepository.entries]. */
    public fun entries(key: InboxGroupKey): Flow<List<InboxEvent>>

    /** [InboxRepository.acknowledgeAll] under the filter of the last [listing], so it marks what the screen showed even when another filter is on its way. */
    public suspend fun acknowledge(keys: Set<InboxGroupKey>, olderThanMillis: Long? = null): AckToken
}

/**
 * The pending Inbox reads and acknowledgements (issue #1461, docs/library.md). Groups, entries, counts and the group acknowledgements leave
 * out the follows whose "Show in Inbox" is off, unless a shown follow holds the same entry, the entries the Feed's distraction rules (hidden
 * words, Shorts, lives, members-only) hide and those the content gate hides; an entry the gate blurs stays and counts. An acknowledgement
 * never writes the finished state.
 */
public interface InboxRepository {
    /**
     * The Inbox under [filter], which may change while a screen shows it. The view shares its reads, so it collects [filter] in the repository's own scope, not
     * the caller's, for as long as something reads the view: a filter that depends on the caller's scope must end with it.
     */
    public fun view(filter: Flow<InboxFilter>): InboxView

    /** Pending events that pass [filter], grouped by series work or followed publisher, newest event first, then key. */
    public fun pendingGroups(filter: InboxFilter = InboxFilter()): Flow<List<InboxGroup>>

    /** The pending events of one group that pass [filter]: reading order for a series, newest first for a publisher. */
    public fun entries(key: InboxGroupKey, filter: InboxFilter = InboxFilter()): Flow<List<InboxEvent>>

    /** The number of pending groups, for the badge on Feed and the Inbox tab; counts groups, never events, and takes no filter. */
    public fun pendingGroupCount(): Flow<Int>

    /** The media families [pendingGroups] lists entries of, without a filter, for the media chips over the Inbox; none it leaves out counts. */
    public fun pendingFamilies(): Flow<Set<FeedKind>>

    /**
     * What each follow has pending, without a filter, for the list of follows; a follow with nothing pending is left out, and an entry two follows hold
     * counts for the one [pendingGroups] lists it under. A stream stops being live on time while this is collected. It is worked out from the read of the groups, so it costs no query of its own.
     */
    public fun pendingByFollow(): Flow<Map<SubKey, FollowNews>>

    /** Acknowledges the pending events of [entryKeys], including every equivalent copy sharing a key, in a hidden follow too. */
    public suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken

    /** Acknowledges the pending events of [key] that pass [filter], or only those older than [olderThanMillis] when given, with every copy sharing a key. */
    public suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long? = null, filter: InboxFilter = InboxFilter()): AckToken

    /** [acknowledgeGroup] for every one of [keys] at once, undone by one token. */
    public suspend fun acknowledgeAll(keys: Set<InboxGroupKey>, olderThanMillis: Long? = null, filter: InboxFilter = InboxFilter()): AckToken

    /**
     * The groups the entry of [event] is pending in: its own, and that of each copy, also of one recorded under a key of its own before the two were
     * matched. Playing the entry, or the next refresh after it was acknowledged, resolves it in all of them.
     */
    public suspend fun groupsOf(event: InboxEvent): Set<InboxGroupKey>

    /** Clears the acknowledgement of exactly the rows [token] acknowledged while they still hold its time and origin. */
    public suspend fun undo(token: AckToken)

    /**
     * Ends a refresh round: gives the pending events the acknowledgement or the history of their copies, then drops the events acknowledged
     * over a year ago.
     */
    public suspend fun settle()
}

/** [InboxRepository] over the Room inbox table, filtering to each shown follow's current generation, computing groups in SQL and gating them through [gatekeeper]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RoomInboxRepository(
    private val db: TybaDatabase,
    private val gatekeeper: ContentGatekeeper,
    private val prefs: PrefStore,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val backgroundScope: CoroutineScope,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for narrowing the pending copies. */
    private val defaultDispatcher: CoroutineDispatcher,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** Reads every pending copy; a test counts the reads here. */
    private val readCopies: suspend (Distractions) -> List<InboxCopyRow> = { pendingCopiesNow(db, it) },
) : InboxRepository {
    /** Everything pending, in both ways it is listed: by group and by follow. */
    private data class Unfiltered(val groups: List<InboxGroup>, val follows: Map<SubKey, FollowPending>)

    // why: the badge, the families, the follows' counts and the open Inbox all read what is pending without a filter, which goes through every pending event
    private val unfiltered = SharedRead(
        backgroundScope,
        combine(db.pendingParts(prefs), gatekeeper.contentGate()) { parts, gate -> Unfiltered(inboxGroups(parts, gate), followsPending(parts, gate)) }.distinctUntilChanged(),
    )

    // why: every narrowed list picks from the same rows, so the open Inbox and the line over Recent never hold two sets of them
    private val copies = SharedRead(backgroundScope, db.pendingCopies(prefs, readCopies))

    override fun view(filter: Flow<InboxFilter>): InboxView = RoomInboxView(filter)

    override fun pendingGroups(filter: InboxFilter): Flow<List<InboxGroup>> = view(flowOf(filter)).groups

    override fun entries(key: InboxGroupKey, filter: InboxFilter): Flow<List<InboxEvent>> = view(flowOf(filter)).entries(key)

    /** What [filter] leaves of the pending copies of one [read]: the [groups] after the content gate, and the [copies] of each group before it. */
    private class Narrowed(val read: PendingCopies, val filter: InboxFilter, val groups: List<InboxGroup>, val copies: Map<InboxGroupKey, List<InboxCopyRow>>)

    private inner class RoomInboxView(filter: Flow<InboxFilter>) : InboxView {
        // why: the caller may wait for a pause in typing or work the filter out, which a group opened later must not do again
        private val filter = SharedRead(backgroundScope, filter.distinctUntilChanged())

        private val narrows = this.filter.flow.map { it.narrows }.distinctUntilChanged()

        // why: the filter the listed groups came from; the one picked or typed since may still be on its way to the screen
        private val lastListed = MutableStateFlow<InboxFilter?>(null)

        override val listed: StateFlow<InboxFilter?> = lastListed.asStateFlow()

        private val narrowed = SharedRead(
            backgroundScope,
            combine(copies.flow, this.filter.flow.filter { it.narrows }, gatekeeper.contentGate(), ::Triple).mapLatest { (read, by, gate) ->
                withContext(defaultDispatcher) {
                    val standing = read.rows.standing(by, read.rules)
                    Narrowed(read, by, inboxGroups(standing.map { it.part }, gate), standing.groupBy { it.part.groupKey() })
                }
            },
        )

        override val listing: Flow<InboxListing> = narrows.flatMapLatest { on ->
            if (on) narrowed.flow.map { InboxListing(it.filter, it.groups) } else unfiltered.flow.map { InboxListing(InboxFilter(), it.groups) }
        }.onEach { lastListed.value = it.filter }.distinctUntilChanged()

        override fun entries(key: InboxGroupKey): Flow<List<InboxEvent>> = narrows.flatMapLatest { on ->
            if (on) {
                // why: a filter that keeps the same copies of this group has nothing new to read, while another read may bring changed events
                val own = narrowed.flow.distinctUntilChanged { old, new -> old.read === new.read && old.copies[key] == new.copies[key] }
                gatekeeper.gated(own.map { eventsOf(key, it.copies[key].orEmpty()) })
            } else {
                gatekeeper.gated(allEntries(key))
            }
        }.distinctUntilChanged()

        override suspend fun acknowledge(keys: Set<InboxGroupKey>, olderThanMillis: Long?): AckToken = acknowledgeAll(keys, olderThanMillis, lastListed.value ?: filter.flow.first())
    }

    /** The pending events of one group that the distraction rules leave, without a filter. */
    private fun allEntries(key: InboxGroupKey): Flow<List<InboxEvent>> = prefs.distractions().flatMapLatest { rules ->
        val (shorts, lives, membersOnly) = Triple(!rules.hideShorts, !rules.hideLives, !rules.hideMembersOnly)
        when (key) {
            is InboxGroupKey.Series -> db.inbox().observeSeriesEntries(key.work.source, key.work.seriesId, shorts, lives, membersOnly)
            is InboxGroupKey.Publisher -> db.inbox().observePublisherEntries(key.subSource, key.subCreatorId, shorts, lives, membersOnly)
        }.map { events -> events.filter { it.passes(rules) } }
    }

    /** The events of [copies], all of the group [key], in the order its unfiltered query reads them in. */
    private suspend fun eventsOf(key: InboxGroupKey, copies: List<InboxCopyRow>): List<InboxEvent> = copies.groupBy { it.part.source }
        .flatMap { (source, ofSource) -> ofSource.map { it.itemId }.chunked(KEY_CHUNK).flatMap { db.inbox().currentEventsByItemIds(source, it) } }
        .sortedWith(if (key is InboxGroupKey.Series) readingOrder else newestEventFirst)

    override fun pendingGroupCount(): Flow<Int> = unfiltered.flow.map { it.groups.size }.distinctUntilChanged()

    override fun pendingFamilies(): Flow<Set<FeedKind>> = unfiltered.flow.map { read -> read.groups.flatMapTo(HashSet()) { it.families } }.distinctUntilChanged()

    override fun pendingByFollow(): Flow<Map<SubKey, FollowNews>> = unfiltered.flow.map { it.follows }.distinctUntilChanged().transformLatest { follows ->
        while (true) {
            val now = clock()
            emit(follows.mapValues { (_, own) -> own.at(now) })
            val next = follows.values.mapNotNull { it.changesAfter(now) }.minOrNull() ?: break
            delay((next - now).coerceAtMost(LIVE_CHECK_MILLIS))
        }
    }.distinctUntilChanged()

    override suspend fun acknowledge(entryKeys: Set<String>, origin: InboxAckOrigin): AckToken {
        if (entryKeys.isEmpty()) return AckToken(0, emptyList(), 0, origin)
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                acknowledgeKeys(entryKeys, origin)
            }
        }
    }

    override suspend fun acknowledgeGroup(key: InboxGroupKey, olderThanMillis: Long?, filter: InboxFilter): AckToken = acknowledgeAll(setOf(key), olderThanMillis, filter)

    override suspend fun acknowledgeAll(keys: Set<InboxGroupKey>, olderThanMillis: Long?, filter: InboxFilter): AckToken = withContext(defaultDispatcher) {
        if (keys.isEmpty()) return@withContext AckToken(0, emptyList(), 0, InboxAckOrigin.MARK_SEEN)
        val gate = gatekeeper.contentGateNow()
        val rules = prefs.distractionsNow()
        // why: a group acknowledgement covers what the group lists, so an entry a filter, a rule or the gate hides stays pending. Going through every
        // copy would hold the writer, so the filtered set is made first: what arrives meanwhile was not on screen and stays pending
        val narrowed = if (filter.narrows) {
            readCopies(rules).standing(filter, rules)
                .filter { it.part.groupKey() in keys && (olderThanMillis == null || it.part.newestAtMillis < olderThanMillis) }
                .filter { gate.visibility(it.part.source, it.part.contentRating, it.part.creatorId, stored = true) != ContentVisibility.HIDE }
                .mapTo(HashSet()) { it.entryKey }
        } else {
            null
        }
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val listed = narrowed ?: keys.flatMap { key -> gate.visible(pendingOf(key, olderThanMillis, rules)).filter { it.passes(rules) } }.mapTo(HashSet()) { it.entryKey }
                acknowledgeKeys(listed, InboxAckOrigin.MARK_SEEN)
            }
        }
    }

    override suspend fun groupsOf(event: InboxEvent): Set<InboxGroupKey> = (copiesOf(db, event).filter { it.ackAtMillis == null } + event).mapTo(LinkedHashSet()) { it.groupKey }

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

    override suspend fun settle() {
        val now = clock()
        // why: only the prune is local and leaves no sync tombstones; the settled acknowledgements sync like any other
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                withoutSyncDeletes {
                    // why: a peer's event can arrive after this device already watched the item, or the other way round
                    db.inbox().settleWatched(InboxAckOrigin.CONSUMED, InboxAckOrigin.UNDONE)
                    // why: first, so a pending row that shares a key with one settled here takes its acknowledgement below, before the prune
                    settleAcknowledgedCopies(db)
                    for (pending in db.inbox().pendingWithAcknowledgedTwin()) {
                        val twin = db.inbox().acknowledgedTwinOf(pending.entryKey) ?: continue
                        val ackAt = twin.ackAtMillis ?: continue
                        db.inbox().settleAckById(pending.source, pending.itemId, ackAt, twin.ackOrigin)
                    }
                    db.inbox().deleteAckedBefore(now - INBOX_ACK_KEEP_MILLIS)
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
