package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly, short = short, entry = entry, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating,
)

// why: every write wakes every observer of the table, so refresh and categorize write in batches, not once per subscription or item
internal const val WRITE_BATCH: Int = 50

// why: one write path for the feed and the upload gaps it keeps, held by Library.feedWrites; it takes Library for what is not a feed row:
// the smart playlists, the media links' match groups and the subscriptions' gaps
internal class FeedWrites(private val library: Library) {
    private val db get() = library.db

    /**
     * The one write path for fetched feed items. In a single transaction it has three effects, in order:
     * 1. upserts [items] into the feed;
     * 2. appends the matching ones to every smart playlist ([PlaylistRepository.collectSmart], docs/library.md);
     * 3. stores the upload gap of every channel in [items] ([storeUploadGaps]);
     * 4. rebuilds the match groups of the media links in [items] ([rematchFor], docs/library.md).
     * [alongside] runs last in the same transaction. Nothing is written when [items] is empty and there is no [alongside].
     */
    suspend fun store(items: List<FeedItem>, alongside: (suspend () -> Unit)? = null) {
        if (items.isEmpty() && alongside == null) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                upsert(items)
                collectIntoSmartPlaylists(items)
                storeUploadGapsOf(items)
                library.rematchFor(items)
                alongside?.invoke()
            }
        }
    }

    private suspend fun upsert(items: List<FeedItem>) = db.feed().upsertAll(items)

    private suspend fun collectIntoSmartPlaylists(items: List<FeedItem>) = library.playlistRepository.collectSmart(items)

    private suspend fun storeUploadGapsOf(items: List<FeedItem>) = storeUploadGaps(items.map { SubKey(it.source, it.creatorId) })

    /** Stores the upload gap of each subscribed channel in [keys] from its known uploads; call after writing its feed items. */
    private suspend fun storeUploadGaps(keys: Collection<SubKey>) {
        for (k in keys.distinct()) {
            db.subscriptions().setUploadGap(k.source, k.creatorId, uploadCadence(db.feed().publishedTimesOf(k.source, k.creatorId))?.typicalGapMillis)
        }
    }

    // why: after a round every gap is recomputed from the feed, which fills the column after the upgrade and follows items the round pruned
    suspend fun storeAllUploadGaps() {
        val times = db.feed().publishedTimes().groupBy({ SubKey(it.source, it.creatorId) }, { it.publishedAtMillis })
        val changed = db.subscriptions().list().mapNotNull { sub ->
            val gap = times[sub.key]?.let(::uploadCadence)?.typicalGapMillis
            if (gap != sub.uploadGapMillis) sub.key to gap else null
        }
        if (changed.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction { for ((k, gap) in changed) db.subscriptions().setUploadGap(k.source, k.creatorId, gap) }
        }
    }
}
