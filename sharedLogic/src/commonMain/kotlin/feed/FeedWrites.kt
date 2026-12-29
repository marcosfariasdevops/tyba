package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleaseDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractionsNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxStoreSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.composeStoredFeedTexts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.composeNfc
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Listed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ReleaseDates
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.releaseDate

// why: the item ids go into the query twice, so a chunk stays well under SQLite's bound-parameter limit
private const val KNOWN_CHUNK: Int = 400

/** Whether [FeedWrites.composeStoredOnce] ran on this device. */
internal val FeedTextsComposedPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}feed.textsComposed", PrefScope.DEVICE, false)

// why: one write path for the feed and the upload gaps it keeps, shared by the refresh and the channel, series, subscription and playlist repositories
internal class FeedWrites(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val copies: Copies,
    private val inbox: InboxRecorder,
    private val releaseDates: ReleaseDates,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) {
    /**
     * The one write path for [fetched] feed items, their texts composed first ([composed]). In a single transaction it has seven effects, in order:
     * 1. upserts them into the feed, stamping new rows with [at] (or a synced baseline's time);
     * 2. drops the announced ones that their source called off;
     * 3. appends the matching ones to every smart playlist ([collectSmart], docs/library.md);
     * 4. stores the upload gap of every channel in [fetched] ([storeUploadGaps]);
     * 5. keeps the release dates of [fetched] and [releases] ([ReleaseDates], docs/library.md);
     * 6. rebuilds the match groups of the media links in [fetched] ([Copies.rematchFor], docs/library.md);
     * 7. records the Inbox events and completes the baseline of each follow in [checked] ([InboxRecorder]).
     * [alongside] runs last in the same transaction.
     * [checked]: the follows whose source answered, each with what the answer says of the dates it lacks ([listed][Page.listed]), null when nothing.
     * [releases]: the dates the source listed beside [fetched], such as those of entries that cannot be opened.
     * Nothing is written when [fetched], [checked] and [releases] are empty and there is no [alongside].
     */
    suspend fun store(
        fetched: List<FeedItem>,
        at: Long = clock(),
        checked: Map<SubKey, Listed?> = emptyMap(),
        releases: List<ReleaseDate> = emptyList(),
        alongside: (suspend () -> Unit)? = null,
    ) {
        if (fetched.isEmpty() && checked.isEmpty() && releases.isEmpty() && alongside == null) return
        val items = fetched.map { it.composed() }
        val listed = checked.mapNotNull { (follow, said) -> said?.let { follow to it } }.toMap()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val snapshot = inbox.snapshot(items, checked.keys)
                upsert(items, at, snapshot)
                dropCalledOff(listed, items, releases)
                collectSmart(items)
                storeUploadGapsOf(items)
                releaseDates.record(releases + items.mapNotNull { it.releaseDate() }, clock(), listed)
                copies.rematchFor(items)
                inbox.record(items, at, checked.keys, snapshot)
                alongside?.invoke()
            }
        }
    }

    // why: the row of what will not come out would stay for as long as the feed keeps rows, announced at first and then as if it had come out
    private suspend fun dropCalledOff(listed: Map<SubKey, Listed>, items: List<FeedItem>, releases: List<ReleaseDate>) {
        if (listed.isEmpty()) return
        val there = items.mapTo(HashSet()) { ItemKey(it.source, it.itemId) }
        releases.mapTo(there) { ItemKey(it.source, it.itemId) }
        val gone = db.feed().announced(clock()).filter { row ->
            val said = listed[SubKey(row.source, row.creatorId)]
            said != null && ItemKey(row.source, row.itemId) !in there && said.has(row)
        }
        for (chunk in gone.chunked(SAVEPOINT_ROWS)) db.feed().deleteAll(chunk)
        for ((source, rows) in gone.groupBy { it.source }) {
            for (ids in rows.map { it.itemId }.chunked(SAVEPOINT_ROWS)) db.inbox().deletePendingItems(source, ids)
        }
    }

    private suspend fun upsert(items: List<FeedItem>, at: Long, snapshot: InboxStoreSnapshot) {
        val kept = keptStamps(items, snapshot)
        // why: an item listed twice is stored as its last copy, so only that one tells whether the row changes
        val rows = items.associateBy { ItemKey(it.source, it.itemId) }.mapNotNull { (key, item) ->
            val stored = snapshot.stored[key]
            val row = item.copy(
                fetchedAtMillis = kept[SubKey(item.source, item.creatorId)] ?: item.fetchedAtMillis,
                firstSeenAtMillis = stored?.firstSeenAtMillis ?: inbox.firstSeenAt(item, at, snapshot),
            )
            row.takeIf { it != stored }
        }
        for (chunk in rows.chunked(SAVEPOINT_ROWS)) db.feed().upsertAll(chunk)
    }

    /**
     * The fetch time each channel in [items] keeps: the newest one its stored rows carry, until that is [ROWS_AGE_MILLIS] old. Every row written
     * for the channel gets it, new ones too, so a row that did not change is not written and an edited one does not pass another of the same publish time.
     */
    private fun keptStamps(items: List<FeedItem>, snapshot: InboxStoreSnapshot): Map<SubKey, Long> {
        val now = clock()
        val kept = HashMap<SubKey, Long>()
        for ((channel, listed) in items.groupBy { SubKey(it.source, it.creatorId) }) {
            // why: the lists order items without a publish time by when they were fetched, so such a channel is stamped every time
            if (listed.any { it.publishedAtMillis == null }) continue
            val newest = listed.mapNotNull { snapshot.stored[ItemKey(it.source, it.itemId)]?.fetchedAtMillis }.maxOrNull() ?: continue
            if (isFresh(newest, now, ROWS_AGE_MILLIS)) kept[channel] = newest
        }
        return kept
    }

    /** Once per device: gives the rows stored before [store] composed their texts the same form. */
    suspend fun composeStoredOnce() {
        if (prefs.prefValue(FeedTextsComposedPref)) return
        composeStoredFeedTexts(db)
        prefs.set(FeedTextsComposedPref, true)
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
            for (chunk in add.chunked(SAVEPOINT_ROWS)) db.playlists().insertEntries(chunk)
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

    /** Keeps the release dates of everything in the feed; call before a prune, which would take them along. */
    suspend fun storeAllReleaseDates(): Unit = releaseDates.recordFeed(clock())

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

// why: SQL matches a search one stored char at a time, so an accented letter must be one char (docs/library.md)
private fun FeedItem.composed(): FeedItem = copy(
    creatorName = composeNfc(creatorName),
    title = composeNfc(title),
    entry = entry?.let { it.copy(seriesTitle = composeNfc(it.seriesTitle)) },
)
