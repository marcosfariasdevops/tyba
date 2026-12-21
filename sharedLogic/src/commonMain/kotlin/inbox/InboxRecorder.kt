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

// why: the entry keys go into one query, so a chunk stays well under SQLite's bound-parameter limit
private const val KEY_CHUNK: Int = 400

/**
 * The follow epoch and Inbox recorder (issue #1461, docs/library.md): keeps follow_states in step with subscriptions and records new
 * publications when a refresh writes its feed items. Recording ignores every notification setting.
 */
internal class InboxRecorder(private val db: TybaDatabase) {
    /** Starts a follow at generation 0, or starts a new generation after an earlier follow and clears its baseline. */
    suspend fun followed(source: String, creatorId: String) {
        val current = db.followStates().get(source, creatorId)
        val next = if (current == null) {
            FollowState(source, creatorId)
        } else {
            current.copy(generation = current.generation + 1, baselineComplete = false, baselineAtMillis = null)
        }
        db.followStates().upsert(next)
    }

    /** Ends a follow: increments its generation, keeps the row, and drops its pending Inbox events. */
    suspend fun unfollowed(source: String, creatorId: String) {
        val current = db.followStates().get(source, creatorId) ?: FollowState(source, creatorId)
        db.followStates().upsert(current.copy(generation = current.generation + 1))
        db.inbox().deletePending(source, creatorId)
    }

    /**
     * Records the new items of a refresh round, then completes the baseline of every [successful] follow that was still waiting for
     * it. Items of a follow whose baseline completes in this round record nothing.
     */
    suspend fun recordRound(successful: Collection<SubKey>, newItems: List<FeedItem>, roundAt: Long) {
        val states = db.followStates().list().associateBy { SubKey(it.source, it.creatorId) }
        if (newItems.isNotEmpty()) {
            val matches = db.matches().list().groupBy { ItemKey(it.source, it.itemId) }
            val seen = HashSet<Pair<Int, String>>()
            val candidates = newItems.distinctBy { it.source to it.itemId }.mapNotNull { item ->
                val state = states[SubKey(item.source, item.creatorId)] ?: return@mapNotNull null
                if (!state.baselineComplete) return@mapNotNull null
                val discovery = when {
                    item.publishedAtMillis == null -> InboxDiscovery.UNDATED
                    state.baselineAtMillis == null || item.publishedAtMillis >= state.baselineAtMillis -> InboxDiscovery.DATED
                    else -> return@mapNotNull null
                }
                val key = entryKey(item, matches)
                if (!seen.add(state.generation to key)) return@mapNotNull null
                InboxEvent(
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
                    entryKey = key,
                    subSource = state.source,
                    subCreatorId = state.creatorId,
                    generation = state.generation,
                    firstSeenAtMillis = roundAt,
                    discovery = discovery,
                )
            }
            val existing = HashSet<Pair<Int, String>>()
            for ((generation, events) in candidates.groupBy { it.generation }) {
                for (chunk in events.map { it.entryKey }.distinct().chunked(KEY_CHUNK)) {
                    db.inbox().entryKeysInGeneration(chunk, generation).forEach { existing += generation to it }
                }
            }
            val fresh = candidates.filter { (it.generation to it.entryKey) !in existing }
            if (fresh.isNotEmpty()) db.inbox().insertIgnore(fresh)
        }
        val completed = successful.asSequence()
            .distinct()
            .mapNotNull { states[it] }
            .filter { !it.baselineComplete }
            .map { it.copy(baselineComplete = true, baselineAtMillis = roundAt) }
            .toList()
        if (completed.isNotEmpty()) db.followStates().upsertAll(completed)
    }

    // why: equivalent copies (translations, release groups and media-link copies) share one logical key
    private suspend fun entryKey(item: FeedItem, matches: Map<ItemKey, List<FeedMatch>>): String {
        val rows = matches[ItemKey(item.source, item.itemId)]
        if (rows == null || rows.isEmpty()) return baseKey(item.source, item.itemId, item.entry)
        return preferredKey(db, item.source, item.itemId, item.entry, rows)
    }
}

/** Marks the pending events of the logical entry of a history write as consumed; equivalent copies share the key. */
internal suspend fun consumeInbox(db: TybaDatabase, source: String, itemId: String, entry: EntryRef?, atMillis: Long) {
    val rows = db.matches().list().filter { it.source == source && it.itemId == itemId }
    val key = if (rows.isEmpty()) baseKey(source, itemId, entry) else preferredKey(db, source, itemId, entry, rows)
    db.inbox().markAck(listOf(key), atMillis, InboxAckOrigin.CONSUMED)
    // why: events recorded before the section-aware key still match their older logical key
    val legacy = legacyBaseKey(source, itemId, entry)
    if (legacy != key) db.inbox().markAck(listOf(legacy), atMillis, InboxAckOrigin.CONSUMED)
}

private suspend fun preferredKey(db: TybaDatabase, source: String, itemId: String, entry: EntryRef?, rows: List<FeedMatch>): String {
    val preferred = rows.firstOrNull { it.preferred }
        ?: rows.minWithOrNull(compareBy<FeedMatch>({ it.linkId }, { it.groupKey }))
        ?: return baseKey(source, itemId, entry)
    if (preferred.preferredSource == source && preferred.preferredItemId == itemId) {
        return baseKey(source, itemId, entry)
    }
    val canonical = db.feed().get(preferred.preferredSource, preferred.preferredItemId)
    return baseKey(preferred.preferredSource, preferred.preferredItemId, canonical?.entry)
}

private fun baseKey(source: String, itemId: String, entry: EntryRef?): String {
    val work = WorkKey.of(source, entry)
    val number = entry?.number
    if (work == null || number == null) return "$source:$itemId"
    val section = listOfNotNull(entry.sectionId, entry.section?.toString()).joinToString("/")
    return "${work.source}:${work.seriesId}:$section:$number"
}

private fun legacyBaseKey(source: String, itemId: String, entry: EntryRef?): String {
    val work = WorkKey.of(source, entry)
    val number = entry?.number
    return if (work != null && number != null) "${work.source}:${work.seriesId}:$number" else "$source:$itemId"
}
