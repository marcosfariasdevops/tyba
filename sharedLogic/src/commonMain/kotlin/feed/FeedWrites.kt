package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractionsNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore

// why: the item ids go into the query twice, so a chunk stays well under SQLite's bound-parameter limit
private const val KNOWN_CHUNK: Int = 400

// why: one write path for the feed and the upload gaps it keeps, shared by the refresh and the channel, series, subscription and playlist repositories
internal class FeedWrites(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val copies: Copies,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) {
    /**
     * The one write path for fetched feed items. In a single transaction it has four effects, in order:
     * 1. upserts [items] into the feed;
     * 2. appends the matching ones to every smart playlist ([collectSmart], docs/library.md);
     * 3. stores the upload gap of every channel in [items] ([storeUploadGaps]);
     * 4. rebuilds the match groups of the media links in [items] ([Copies.rematchFor], docs/library.md).
     * [alongside] runs last in the same transaction and receives the items whose (source, itemId) was not in the feed before the upsert.
     * Nothing is written when [items] is empty and there is no [alongside].
     */
    suspend fun store(items: List<FeedItem>, alongside: (suspend (List<FeedItem>) -> Unit)? = null) {
        if (items.isEmpty() && alongside == null) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val newItems = if (alongside == null) emptyList() else newAmong(items)
                upsert(items)
                collectSmart(items)
                storeUploadGapsOf(items)
                copies.rematchFor(items)
                alongside?.invoke(newItems)
            }
        }
    }

    // why: an item already in the feed is not a new publication, and a second copy in the same batch is still one item
    private suspend fun newAmong(items: List<FeedItem>): List<FeedItem> {
        if (items.isEmpty()) return emptyList()
        val unique = items.distinctBy { it.source to it.itemId }
        val new = ArrayList<FeedItem>()
        for ((source, rows) in unique.groupBy { it.source }) {
            val known = rows.map { it.itemId }.distinct().chunked(KNOWN_CHUNK)
                .flatMap { db.feed().known(source, it) }
                .toSet()
            rows.filterTo(new) { it.itemId !in known }
        }
        return new
    }

    private suspend fun upsert(items: List<FeedItem>) {
        if (items.isEmpty()) return
        val seen = HashMap<Pair<String, String>, Long>()
        for ((source, rows) in items.groupBy { it.source }) {
            for (ids in rows.map { it.itemId }.distinct().chunked(KNOWN_CHUNK)) {
                for (row in db.feed().firstSeenIn(source, ids)) seen[row.source to row.itemId] = row.firstSeenAtMillis
            }
        }
        val now = clock()
        db.feed().upsertAll(
            items.map { item ->
                when (val stored = seen[item.source to item.itemId]) {
                    null -> if (item.firstSeenAtMillis != 0L) item else item.copy(firstSeenAtMillis = now)
                    else -> item.copy(firstSeenAtMillis = stored)
                }
            },
        )
    }

    /**
     * Call inside a transaction. Appends [allItems] that match to every smart playlist, or only to [only], when no hidden word or members-only switch
     * hides them (docs/library.md), oldest first, skipping ones already in or removed by hand.
     */
    suspend fun collectSmart(allItems: List<FeedItem>, only: Playlist? = null) {
        if (allItems.isEmpty()) return
        val d = prefs.distractionsNow()
        val items = if (d.filtersAfterSql(Surface.SMART_PLAYLIST) || d.hideMembersOnly) allItems.filterNot { d.hides(Surface.SMART_PLAYLIST, it.candidate()) } else allItems
        if (items.isEmpty()) return
        val smart = only?.let(::listOf) ?: db.playlists().listSmart()
        if (smart.isEmpty()) return
        val oldestFirst = items.sortedWith(compareBy(nullsLast()) { it.publishedAtMillis })
        val now = clock()
        for (p in smart) {
            val m = checkNotNull(p.rules).matcher()
            val matching = oldestFirst.filter(m::matches)
            if (matching.isEmpty()) continue
            val skip = HashSet<Pair<String, String>>()
            for (ids in matching.map { it.itemId }.distinct().chunked(KNOWN_CHUNK)) db.playlists().knownAmong(p.id, ids).mapTo(skip) { it.source to it.itemId }
            var position = (db.playlists().maxPosition(p.id) ?: -1) + 1
            val add = matching.filter { skip.add(it.source to it.itemId) }
                .map { it.toPlaylistEntry(p.id, position++, now) }
            db.playlists().insertEntries(add)
        }
    }

    private suspend fun storeUploadGapsOf(items: List<FeedItem>) = storeUploadGaps(items.map { SubKey(it.source, it.creatorId) })

    /** Stores the upload gap and family of each subscribed channel in [keys] from its known uploads; call after writing its feed items. */
    private suspend fun storeUploadGaps(keys: Collection<SubKey>) {
        for (k in keys.distinct()) {
            val family = dominantType(db.feed().typeCountsOf(k.source, k.creatorId))
            val times = uploadTimes(db.feed().publishedTimesOf(k.source, k.creatorId), family)
            db.subscriptions().setUploadGap(k.source, k.creatorId, uploadCadence(times)?.typicalGapMillis, family?.name)
        }
    }

    private class UploadUpdate(val key: SubKey, val gap: Long?, val family: String?)

    // why: after a round every gap is recomputed from the feed, which fills the columns after the upgrade and follows items the round pruned
    suspend fun storeAllUploadGaps() {
        val times = db.feed().publishedTimes().groupBy({ SubKey(it.source, it.creatorId) }, { it.publishedAtMillis })
        val families = db.feed().typeCounts().groupBy({ SubKey(it.source, it.creatorId) }, { it })
        val changed = db.subscriptions().list().mapNotNull { sub ->
            val family = families[sub.key]?.let(::dominantSubscriptionType)
            val gap = times[sub.key]?.let { uploadTimes(it, family) }?.let(::uploadCadence)?.typicalGapMillis
            val name = family?.name
            if (gap != sub.uploadGapMillis || name != sub.family) UploadUpdate(sub.key, gap, name) else null
        }
        if (changed.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction { for (u in changed) db.subscriptions().setUploadGap(u.key.source, u.key.creatorId, u.gap, u.family) }
        }
    }
}
