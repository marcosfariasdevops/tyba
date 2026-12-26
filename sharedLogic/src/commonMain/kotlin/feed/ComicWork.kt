package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key

/**
 * A followed work of the Comics feed (docs/ui.md): its chapters the Feed lists, the [newest] one from [newestMillis], with [unread] of them not read to
 * the end, drawn with [cover] (the series' poster, else its newest chapter's thumbnail). [next] is the first unread chapter, what Continue opens; null
 * once every one of them is read.
 */
public data class ComicWork(
    val key: SubKey,
    val name: String,
    val cover: String?,
    val unread: Int,
    val newestMillis: Long,
    val next: FeedItem?,
    val newest: FeedItem,
)

// why: the reading order of the chapters a source gave: by volume then number when it numbered them, else by when they came out; a chapter without a number sorts after the numbered ones
private fun readingOrder(nowMillis: Long): Comparator<FeedItem> = compareBy<FeedItem>({ it.entry?.section ?: Int.MAX_VALUE }, { it.entry?.number ?: Double.MAX_VALUE }, { it.recentAtMillis(nowMillis) }, { it.itemId })

/**
 * The works [items] hold chapters of, for the Comics feed: one per subscription key (source and creator id), the newest update first by when Recent
 * counts a chapter from at [nowMillis]. A chapter [watched] says was read to the end leaves only the unread count, so the cards stand for every
 * chapter the grid would show. Names and posters come from [subscriptions], and from the chapters when a work has no subscription row. The continue
 * chapter is read off the feed's own rows, so no source is asked per work.
 */
public fun comicWorks(items: List<FeedItem>, subscriptions: List<Subscription>, nowMillis: Long, watched: (FeedItem) -> Boolean): List<ComicWork> {
    val subs = subscriptions.associateBy { it.key }
    return items.filter { it.type == ContentType.COMIC }
        .sortedWith(recentFirst(nowMillis))
        .groupBy { SubKey(it.source, it.creatorId) }
        .map { (key, chapters) ->
            val sub = subs[key]
            val unread = chapters.filterNot(watched)
            ComicWork(
                key = key,
                name = sub?.name?.takeIf { it.isNotBlank() } ?: chapters.first().creatorName,
                cover = sub?.avatar ?: chapters.firstNotNullOfOrNull { it.thumbnail },
                unread = unread.size,
                newestMillis = chapters.first().recentAtMillis(nowMillis),
                next = unread.minWithOrNull(readingOrder(nowMillis)),
                newest = chapters.first(),
            )
        }
        .sortedWith(compareByDescending<ComicWork> { it.newestMillis }.thenBy { it.name }.thenBy { it.key.source }.thenBy { it.key.creatorId })
}
