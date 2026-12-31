package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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
