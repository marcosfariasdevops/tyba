package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey

// why: the item ids and entry keys go into one query, so a chunk stays well under SQLite's bound-parameter limit
private const val KEY_CHUNK: Int = 400

// why: rows also arrive by device sync, and acknowledged events are kept 365 days, so an old one cannot return
private const val SYNC_EVENT_WINDOW_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

/** One follow as it was before a store: an absent row is a pending baseline at generation 0, and a follow without feed rows may come from sync. */
internal class FollowSnapshot(val state: FollowState, val hadFeedRows: Boolean)

/** What the feed and follow tables held before a store, read once for both stamping and recording. */
internal class InboxStoreSnapshot(val storedFirstSeen: Map<ItemKey, Long>, val follows: Map<SubKey, FollowSnapshot>)

/**
 * The follow epoch and Inbox recorder (issue #1461, docs/library.md): keeps follow_states in step with subscriptions and records new
 * publications when a feed store writes its items. Recording ignores every notification setting.
 */
internal class InboxRecorder(private val db: TybaDatabase) {
    /** Starts a follow at generation 0, or starts a new generation after an earlier follow and clears its baseline. */
    suspend fun followed(source: String, creatorId: String) {
        db.inbox().deletePending(source, creatorId)
        val current = db.followStates().get(source, creatorId)
        val next = if (current == null) {
            FollowState(source, creatorId)
        } else {
            current.copy(generation = current.generation + 1, baselineComplete = false, baselineAtMillis = null)
        }
        db.followStates().upsert(next)
    }

    /** Ends a follow: increments its generation, clears its baseline, keeps the row, and drops its pending Inbox events. */
    suspend fun unfollowed(source: String, creatorId: String) {
        val current = db.followStates().get(source, creatorId) ?: FollowState(source, creatorId)
        db.followStates().upsert(current.copy(generation = current.generation + 1, baselineComplete = false, baselineAtMillis = null))
        db.inbox().deletePending(source, creatorId)
    }

    /** Reads the feed rows and follow states of one store before its write changes them. */
    suspend fun snapshot(items: List<FeedItem>, checked: Set<SubKey>): InboxStoreSnapshot {
        val unique = items.distinctBy { ItemKey(it.source, it.itemId) }
        val storedFirstSeen = HashMap<ItemKey, Long>()
        for ((source, rows) in unique.groupBy { it.source }) {
            for (ids in rows.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
                for (row in db.feed().firstSeenIn(source, ids)) storedFirstSeen[ItemKey(row.source, row.itemId)] = row.firstSeenAtMillis
            }
        }
        val follows = HashMap<SubKey, FollowSnapshot>()
        for (key in unique.mapTo(HashSet()) { SubKey(it.source, it.creatorId) } + checked) {
            val state = db.followStates().get(key.source, key.creatorId) ?: FollowState(key.source, key.creatorId)
            follows[key] = FollowSnapshot(state, hadFeedRows = db.feed().recent(key.source, key.creatorId, 1).isNotEmpty())
        }
        return InboxStoreSnapshot(storedFirstSeen, follows)
    }

    /** The first-seen time of a new row of [item]: [at], or the completed baseline when that is earlier and [snapshot] says the follow had no feed rows here, so its state came by sync. */
    fun firstSeenAt(item: FeedItem, at: Long, snapshot: InboxStoreSnapshot): Long {
        val follow = snapshot.follows[SubKey(item.source, item.creatorId)] ?: return at
        val baseline = follow.state.baselineAtMillis
        return if (follow.state.baselineComplete && baseline != null && !follow.hadFeedRows) minOf(at, baseline) else at
    }

    /**
     * Records the new items of a store and completes the baseline of every [checked] follow whose fetch succeeded in full, after the
     * feed rows are written and matched. Items of a follow whose baseline was pending before the store record nothing.
     */
    suspend fun record(items: List<FeedItem>, at: Long, checked: Set<SubKey>, snapshot: InboxStoreSnapshot) {
        val unique = items.distinctBy { ItemKey(it.source, it.itemId) }
        val seenItemKeys = HashSet<ItemKey>()
        val seenEntryKeys = HashSet<String>()
        val events = ArrayList<InboxEvent>()
        for ((index, item) in unique.withIndex()) {
            val state = snapshot.follows[SubKey(item.source, item.creatorId)]?.state ?: continue
            val discovery = discoveryOf(index, unique, at, state, snapshot) ?: continue
            val group = db.matches().groupOf(item.source, item.itemId)
            val copyKeys = (group.map { ItemKey(it.source, it.itemId) } + ItemKey(item.source, item.itemId)).distinct()
            val entryKey = entryKeyOf(item, group)
            if (copyKeys.any { it in seenItemKeys } || entryKey in seenEntryKeys) continue
            if (hasCurrentEvent(copyKeys, entryKey) || copyKeys.any { db.history().get(it.source, it.itemId) != null }) continue
            seenItemKeys += copyKeys
            seenEntryKeys += entryKey
            events += InboxEvent(
                source = item.source,
                itemId = item.itemId,
                creatorId = item.creatorId,
                creatorName = item.creatorName,
                type = item.type,
                title = item.title,
                url = item.url,
                thumbnail = item.thumbnail,
                durationSeconds = item.durationSeconds,
                publishedAtMillis = item.publishedAtMillis,
                entry = item.entry,
                thumbnails = item.thumbnails,
                contentRating = item.contentRating,
                kind = item.kind,
                entryKey = entryKey,
                subSource = state.source,
                subCreatorId = state.creatorId,
                generation = state.generation,
                firstSeenAtMillis = at,
                discovery = discovery,
            )
        }
        if (events.isNotEmpty()) db.inbox().insertIgnore(events)
        for (key in checked) {
            val follow = snapshot.follows[key] ?: continue
            if (follow.state.baselineComplete) continue
            if (db.subscriptions().get(key.source, key.creatorId) == null) continue
            db.followStates().upsert(follow.state.copy(baselineComplete = true, baselineAtMillis = at))
        }
    }

    /** How the item at [index] of the fetched list [unique] counts as a new publication of the follow [state], or null when it does not. */
    private fun discoveryOf(index: Int, unique: List<FeedItem>, at: Long, state: FollowState, snapshot: InboxStoreSnapshot): InboxDiscovery? {
        val baseline = state.baselineAtMillis
        if (!state.baselineComplete || baseline == null) return null
        val item = unique[index]
        val stored = snapshot.storedFirstSeen[ItemKey(item.source, item.itemId)]
        val published = item.publishedAtMillis
        if (published == null) return if (stored == null && isOnNewSide(index, unique, snapshot)) InboxDiscovery.UNDATED else null
        if (published < baseline) return null
        // why: a row first seen no later than the baseline is part of the catalogue that set it, whatever future date it carries
        if (stored != null && (stored <= baseline || stored < at - SYNC_EVENT_WINDOW_MILLIS)) return null
        return InboxDiscovery.DATED
    }

    // why: without a date only the source's order tells a new item from an older one that a removal or the feed prune brought back, so an
    // item with no known neighbour is ambiguous and records nothing
    private fun isOnNewSide(index: Int, unique: List<FeedItem>, snapshot: InboxStoreSnapshot): Boolean {
        val item = unique[index]
        val known = unique.withIndex().filter { (_, other) -> other.source == item.source && ItemKey(other.source, other.itemId) in snapshot.storedFirstSeen }
        val entry = item.entry
        val number = entry?.number
        if (entry != null && number != null) {
            val highest = known.mapNotNull { (_, other) ->
                other.entry?.takeIf { it.seriesId == entry.seriesId && it.sectionId == entry.sectionId && it.section == entry.section }?.number
            }.maxOrNull()
            return highest != null && number > highest
        }
        val firstKnown = known.firstOrNull { (_, other) -> other.creatorId == item.creatorId }
        return firstKnown != null && index < firstKnown.index
    }

    /** The logical key of [item]: the base key of the preferred copy among its match rows in [group], else its own. */
    private suspend fun entryKeyOf(item: FeedItem, group: List<FeedMatch>): String {
        val rows = group.filter { it.source == item.source && it.itemId == item.itemId }
        val shown = rows.firstOrNull { it.preferred } ?: rows.minWithOrNull(compareBy<FeedMatch>({ it.linkId }, { it.groupKey }))
        if (shown == null || (shown.preferredSource == item.source && shown.preferredItemId == item.itemId)) {
            return inboxBaseKey(item.source, item.itemId, item.entry)
        }
        return inboxBaseKey(shown.preferredSource, shown.preferredItemId, db.feed().get(shown.preferredSource, shown.preferredItemId)?.entry)
    }

    private suspend fun hasCurrentEvent(copyKeys: Collection<ItemKey>, entryKey: String): Boolean {
        for ((source, keys) in copyKeys.groupBy { it.source }) {
            for (ids in keys.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
                if (db.inbox().currentEventsByItemIds(source, ids).isNotEmpty()) return true
            }
        }
        return db.inbox().currentEventsByEntryKeys(listOf(entryKey)).isNotEmpty()
    }
}

/** Marks the events of the logical entry of a history write as consumed, including copies and shared entry keys. */
internal suspend fun consumeInbox(db: TybaDatabase, source: String, itemId: String, entry: EntryRef?, atMillis: Long) {
    val group = db.matches().groupOf(source, itemId)
    val selfKey = ItemKey(source, itemId)
    val copyKeys = (group.map { ItemKey(it.source, it.itemId) } + selfKey).distinct()
    val entryKeys = LinkedHashSet<String>()
    for (key in copyKeys) {
        val ref = if (key == selfKey) entry else db.feed().get(key.source, key.itemId)?.entry
        entryKeys += inboxBaseKey(key.source, key.itemId, ref)
    }
    for ((copySource, keys) in copyKeys.groupBy { it.source }) {
        for (ids in keys.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
            db.inbox().markAckByIds(copySource, ids, atMillis, InboxAckOrigin.CONSUMED)
            entryKeys += db.inbox().entryKeysOf(copySource, ids)
        }
    }
    for (chunk in entryKeys.toList().chunked(KEY_CHUNK)) {
        db.inbox().markAck(chunk, atMillis, InboxAckOrigin.CONSUMED)
    }
}

/** The base logical key of an item: its section-aware series entry when it has a numbered entry, else its source and item id. */
internal fun inboxBaseKey(source: String, itemId: String, entry: EntryRef?): String {
    val work = WorkKey.of(source, entry)
    val number = entry?.number
    if (work == null || number == null) return "$source:$itemId"
    val section = listOfNotNull(entry.sectionId, entry.section?.toString()).joinToString("/")
    return "${work.source}:${work.seriesId}:$section:$number"
}
