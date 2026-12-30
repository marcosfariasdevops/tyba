package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workMarks

// why: the item ids and entry keys go into one query, so a chunk stays well under SQLite's bound-parameter limit
private const val KEY_CHUNK: Int = 400

// why: rows also arrive by device sync, and acknowledged events are kept 365 days, so an old one cannot return
private const val SYNC_EVENT_WINDOW_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

/** One follow as it was before a store: an absent row is a pending baseline at generation 0, and a follow without feed rows may come from sync. */
internal class FollowSnapshot(val state: FollowState, val hadFeedRows: Boolean)

/** What the feed and follow tables held before a store, read once for stamping, writing and recording. */
internal class InboxStoreSnapshot(val stored: Map<ItemKey, FeedItem>, val follows: Map<SubKey, FollowSnapshot>)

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
        val stored = HashMap<ItemKey, FeedItem>()
        for ((source, rows) in unique.groupBy { it.source }) {
            for (ids in rows.map { it.itemId }.distinct().chunked(KEY_CHUNK)) {
                for (row in db.feed().rowsIn(source, ids)) stored[ItemKey(row.source, row.itemId)] = row
            }
        }
        val follows = HashMap<SubKey, FollowSnapshot>()
        // why: of every item, since two follows of a source can deliver one item in the same store
        for (key in items.mapTo(HashSet()) { SubKey(it.source, it.creatorId) } + checked) {
            val state = db.followStates().get(key.source, key.creatorId) ?: FollowState(key.source, key.creatorId)
            follows[key] = FollowSnapshot(state, hadFeedRows = db.feed().recent(key.source, key.creatorId, 1).isNotEmpty())
        }
        return InboxStoreSnapshot(stored, follows)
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
        // why: one read of a creator's entries per store, however many of its items are candidates
        val entriesByCreator = HashMap<SubKey, Map<Double?, List<FeedEntry>>>()
        for ((index, item) in unique.withIndex()) {
            val state = snapshot.follows[SubKey(item.source, item.creatorId)]?.state ?: continue
            val discovery = discoveryOf(index, unique, at, state, snapshot) ?: continue
            // why: most dated candidates of a refresh already have their own event, which needs no search for copies
            if (db.inbox().currentEventsByItemIds(item.source, listOf(item.itemId)).isNotEmpty()) continue
            val logical = logicalEntry(db, item.source, item.itemId, item.creatorId, item.entry) { source, creatorId, number ->
                entriesByCreator.getOrPut(SubKey(source, creatorId)) { db.feed().entriesOf(source, creatorId).groupBy { it.entry?.number } }[number].orEmpty()
            }
            val copies = currentEvents(db, logical)
            // why: each follow records its own event, so an entry stays in the Inbox while any follow that holds it is shown (#1486)
            if (copies.any { it.ackAtMillis != null || (it.subSource == state.source && it.subCreatorId == state.creatorId) } || isInHistory(logical) || isInHistoryOfWork(item)) continue
            // why: the first copy to arrive has only its own key until another joins it, and reads count an entry once by its key
            val oldKeys = copies.map { it.entryKey }.distinct() - logical.entryKey
            for (keys in oldKeys.chunked(KEY_CHUNK)) db.inbox().rekey(keys, logical.entryKey)
            // why: written at once, so the next item of this store finds it among its copies
            db.inbox().insertIgnore(listOf(eventOf(item, state, logical.entryKey, at, discovery)))
        }
        moveToShown(items) { snapshot.follows[it]?.state }
        for (key in checked) {
            val follow = snapshot.follows[key] ?: continue
            if (follow.state.baselineComplete) continue
            if (db.subscriptions().get(key.source, key.creatorId) == null) continue
            db.followStates().upsert(follow.state.copy(baselineComplete = true, baselineAtMillis = at))
        }
    }

    /** The Inbox hides the follow now: another one that delivered the same items gets its pending events. */
    suspend fun hidden(source: String, creatorId: String) = moveToShown(db.inbox().pendingDeliveredByOthers(source, creatorId)) { db.followStates().get(it.source, it.creatorId) }

    /**
     * Moves the pending event of each of [items] that a hidden follow has to the follow that delivered the item, when the Inbox shows that one and the item
     * is news to it. An item id has one event (docs/library.md), so it would else be hidden with the follow that recorded it first.
     */
    private suspend fun moveToShown(items: List<FeedItem>, stateOf: suspend (SubKey) -> FollowState?) {
        for ((source, delivered) in items.groupBy { it.source }) {
            val byId = delivered.groupBy { it.itemId }
            for (event in byId.keys.chunked(KEY_CHUNK).flatMap { db.inbox().pendingOfHidden(source, it) }) {
                for (item in byId.getValue(event.itemId)) {
                    val state = stateOf(SubKey(item.source, item.creatorId))
                    if (state != null && takes(state, event) && moveTo(state, item, event)) break
                }
            }
        }
    }

    private suspend fun takes(follow: FollowState, event: InboxEvent): Boolean {
        val baseline = follow.baselineAtMillis
        if (!follow.baselineComplete || baseline == null || (event.publishedAtMillis ?: event.firstSeenAtMillis) < baseline) return false
        return db.subscriptions().get(follow.source, follow.creatorId)?.showInInbox == true
    }

    /** Returns false when [follow] has another copy of the entry already. */
    private suspend fun moveTo(follow: FollowState, item: FeedItem, event: InboxEvent): Boolean {
        val logical = logicalEntry(db, item.source, item.itemId, item.creatorId, item.entry, db.feed()::entriesOfNumber)
        val copies = currentEvents(db, logical)
        if (copies.any { it.subSource == follow.source && it.subCreatorId == follow.creatorId }) return false
        // why: the item can be an entry of a series in one follow and a plain item in the other, which gives another key
        if (event.entryKey != logical.entryKey) db.inbox().rekey(listOf(event.entryKey), logical.entryKey)
        db.inbox().upsertAll(listOf(eventOf(item, follow, logical.entryKey, event.firstSeenAtMillis, event.discovery).copy(ackOrigin = event.ackOrigin)))
        return true
    }

    /** How the item at [index] of the fetched list [unique] counts as a new publication of the follow [state], or null when it does not. */
    private fun discoveryOf(index: Int, unique: List<FeedItem>, at: Long, state: FollowState, snapshot: InboxStoreSnapshot): InboxDiscovery? {
        val baseline = state.baselineAtMillis
        if (!state.baselineComplete || baseline == null) return null
        val item = unique[index]
        val stored = snapshot.stored[ItemKey(item.source, item.itemId)]?.firstSeenAtMillis
        val published = item.publishedAtMillis
        if (published == null) return if (stored == null && isOnNewSide(index, unique, snapshot)) InboxDiscovery.UNDATED else null
        // why: acknowledged events go after INBOX_ACK_KEEP_MILLIS, so an older item could be a resolved entry coming back
        if (published < maxOf(baseline, at - INBOX_ACK_KEEP_MILLIS)) return null
        // why: a row first seen no later than the baseline is part of the catalogue that set it, whatever future date it carries
        if (stored != null && (stored <= baseline || stored < at - SYNC_EVENT_WINDOW_MILLIS)) return null
        return InboxDiscovery.DATED
    }

    // why: without a date only the source's order tells a new item from an older one that a removal or the feed prune brought back, so an
    // item with no known neighbour is ambiguous and records nothing
    private fun isOnNewSide(index: Int, unique: List<FeedItem>, snapshot: InboxStoreSnapshot): Boolean {
        val item = unique[index]
        val known = unique.withIndex().filter { (_, other) -> other.source == item.source && ItemKey(other.source, other.itemId) in snapshot.stored }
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

    // why: an entry opened from its series page has a history row but may have no feed row, so its copies do not list it
    private suspend fun isInHistory(logical: LogicalEntry): Boolean = logical.items.any { db.history().get(it.source, it.itemId) != null } ||
        logical.numbers.any { n ->
            db.history().ofNumber(n.source, n.seriesId, n.number).any { inboxBaseKey(it.source, it.itemId, it.entry) in logical.baseKeys }
        }

    // why: read from history itself, since a source of the work that is not followed has nothing in the feed
    private suspend fun isInHistoryOfWork(item: FeedItem): Boolean = item.entry?.let { workMarks(db, item.source, it.seriesId)?.of(item.source, item.itemId, it) }.orEmpty().isNotEmpty()
}

/**
 * Gives the events of [source]'s series [seriesId] the entry key their copies give now, after the sources of its work or the places of its entries
 * changed; an event of an entry finished on another source is consumed. An event with no feed row any more keeps its key.
 */
internal suspend fun rekeyInbox(db: TybaDatabase, source: String, seriesId: String) {
    val events = db.inbox().ofSeries(source, seriesId)
    if (events.isEmpty()) return
    val work = workMarks(db, source, seriesId)
    for (event in events) {
        if (db.feed().get(event.source, event.itemId) == null) continue
        val key = logicalEntry(db, event.source, event.itemId, event.creatorId, event.entry, db.feed()::entriesOfNumber).entryKey
        if (key != event.entryKey) db.inbox().setEntryKey(event.source, event.itemId, key)
        if (event.ackAtMillis != null || event.ackOrigin == InboxAckOrigin.UNDONE) continue
        val entry = event.entry ?: continue
        val read = work?.of(event.source, event.itemId, entry).orEmpty().filter { it.finished }.mapNotNull { db.history().get(it.source, it.itemId) }.minOfOrNull { it.lastWatchedAtMillis } ?: continue
        db.inbox().markAckByIds(event.source, listOf(event.itemId), read, InboxAckOrigin.CONSUMED)
    }
}

/** The events of the copies of [logical] in the current generation of their follows; two follows of one source can share only its key. */
private suspend fun currentEvents(db: TybaDatabase, logical: LogicalEntry): List<InboxEvent> {
    val byItem = logical.items.groupBy({ it.source }, { it.itemId }).flatMap { (source, ids) ->
        ids.chunked(KEY_CHUNK).flatMap { db.inbox().currentEventsByItemIds(source, it) }
    }
    return byItem + logical.baseKeys.chunked(KEY_CHUNK).flatMap { db.inbox().currentEventsByEntryKeys(it) }
}

/** The events of every copy of the entry of [event], itself included, whatever keys they were recorded under. */
internal suspend fun copiesOf(db: TybaDatabase, event: InboxEvent): List<InboxEvent> {
    val logical = logicalEntry(db, event.source, event.itemId, event.creatorId, event.entry, db.feed()::entriesOfNumber)
    // why: the row's own key can be one its copies no longer give (an undone copy recorded before a rematch), and an undo under it counts too
    return (currentEvents(db, logical) + db.inbox().currentEventsByEntryKeys(listOf(event.entryKey))).filterNot { ItemKey(it.source, it.itemId) !in logical.items && inDifferentSections(it.entry, event.entry) }
}

/**
 * Gives each pending event the earliest acknowledgement among its copies, whatever their entry keys: an acknowledgement synced from
 * another device, or merged from a backup, brings its whole row with the key that device had. An entry with an undone copy stays pending,
 * and so does one whose only acknowledged copy is in another section.
 */
internal suspend fun settleAcknowledgedCopies(db: TybaDatabase) {
    for (pending in db.inbox().pendingWithAcknowledgedCandidate(InboxAckOrigin.UNDONE)) {
        val copies = copiesOf(db, pending)
        if (copies.any { it.ackAtMillis == null && it.ackOrigin == InboxAckOrigin.UNDONE }) continue
        val twin = copies.filter { it.ackAtMillis != null }.minWithOrNull(compareBy<InboxEvent>({ it.ackAtMillis }, { it.source }, { it.itemId })) ?: continue
        val ackAt = twin.ackAtMillis ?: continue
        db.inbox().settleAckById(pending.source, pending.itemId, ackAt, twin.ackOrigin)
    }
}

private fun eventOf(item: FeedItem, follow: FollowState, entryKey: String, at: Long, discovery: InboxDiscovery) = InboxEvent(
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
    subSource = follow.source,
    subCreatorId = follow.creatorId,
    generation = follow.generation,
    firstSeenAtMillis = at,
    discovery = discovery,
)

/** Marks the events of the logical entry of a history write as consumed: every copy ([logicalEntry]) and every row sharing a key with one. */
internal suspend fun consumeInbox(db: TybaDatabase, source: String, itemId: String, entry: EntryRef?, atMillis: Long) {
    // why: an entry opened from its series page may have no feed row, and a followed series is its own creator
    val creatorId = db.feed().get(source, itemId)?.creatorId ?: entry?.seriesId
    val logical = logicalEntry(db, source, itemId, creatorId, entry, db.feed()::entriesOfNumber)
    val eventKeys = LinkedHashSet(logical.baseKeys)
    for ((copySource, keys) in logical.items.groupBy { it.source }) {
        for (ids in keys.map { it.itemId }.chunked(KEY_CHUNK)) {
            db.inbox().markAckByIds(copySource, ids, atMillis, InboxAckOrigin.CONSUMED)
            eventKeys += db.inbox().entryKeysOf(copySource, ids)
        }
    }
    for (chunk in eventKeys.toList().chunked(KEY_CHUNK)) {
        db.inbox().markAck(chunk, atMillis, InboxAckOrigin.CONSUMED)
    }
}
