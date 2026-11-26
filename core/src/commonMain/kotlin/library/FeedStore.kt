package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal fun Item.toFeedItem(sub: Subscription, now: Long): FeedItem = FeedItem(
    sub.source, id, sub.creatorId, creator?.name ?: sub.name, type, title, url, thumbnail, durationSeconds, publishedAtMillis, now, membersOnly = membersOnly, short = short, entry = entry, thumbnails = thumbnails,
)

// why: every write wakes every observer of the table, so refresh and categorize write in batches, not once per subscription or item
internal const val WRITE_BATCH: Int = 50

// why: a buffer of writes is due after [size] entries or [every] since the last flush, so a slow source still shows its results
internal class FlushRule(private val size: Int = WRITE_BATCH, private val every: Duration = 1.seconds) {
    private var last = TimeSource.Monotonic.markNow()
    fun due(pending: Int): Boolean = pending >= size || (pending > 0 && last.elapsedNow() >= every)
    fun flushed() { last = TimeSource.Monotonic.markNow() }
}

/**
 * The one write path for fetched feed items. In a single transaction it has three effects, in order:
 * 1. upserts [items] into the feed;
 * 2. appends the matching ones to every smart playlist ([collectSmart], ADR 0023);
 * 3. stores the upload gap of every channel in [items] ([storeUploadGaps]);
 * 4. rebuilds the match groups of the media links in [items] ([rematchFor], ADR 0040).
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

private suspend fun Library.collectIntoSmartPlaylists(items: List<FeedItem>) = collectSmart(items)

private suspend fun Library.storeUploadGapsOf(items: List<FeedItem>) = storeUploadGaps(items.map { SubKey(it.source, it.creatorId) })
