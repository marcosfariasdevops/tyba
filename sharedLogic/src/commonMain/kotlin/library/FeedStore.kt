package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly, short = short, entry = entry, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating,
)

// why: every write wakes every observer of the table, so refresh and categorize write in batches, not once per subscription or item
internal const val WRITE_BATCH: Int = 50

/**
 * The one write path for fetched feed items. In a single transaction it has three effects, in order:
 * 1. upserts [items] into the feed;
 * 2. appends the matching ones to every smart playlist ([PlaylistRepository.collectSmart], docs/library.md);
 * 3. stores the upload gap of every channel in [items] ([storeUploadGaps]);
 * 4. rebuilds the match groups of the media links in [items] ([rematchFor], docs/library.md).
 * [alongside] runs last in the same transaction. Nothing is written when [items] is empty and there is no [alongside].
 */
internal suspend fun Library.storeFeed(items: List<FeedItem>, alongside: (suspend () -> Unit)? = null) {
    if (items.isEmpty() && alongside == null) return
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            upsert(items)
            collectIntoSmartPlaylists(items)
            storeUploadGapsOf(items)
            rematchFor(items)
            alongside?.invoke()
        }
    }
}

private suspend fun Library.upsert(items: List<FeedItem>) = db.feed().upsertAll(items)

private suspend fun Library.collectIntoSmartPlaylists(items: List<FeedItem>) = playlistRepository.collectSmart(items)

private suspend fun Library.storeUploadGapsOf(items: List<FeedItem>) = storeUploadGaps(items.map { SubKey(it.source, it.creatorId) })
