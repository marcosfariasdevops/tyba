package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key

/**
 * A followed work of the Comics feed (docs/ui.md): [unread] chapters it has not been read to the end, the newest one from [newestMillis], drawn with
 * [cover] (the series' poster, else its newest chapter's thumbnail). [next] is the first unread chapter, what Continue opens.
 */
public data class ComicWork(
    val key: SubKey,
    val name: String,
    val cover: String?,
    val unread: Int,
    val newestMillis: Long,
    val next: FeedItem,
)

private fun FeedItem.at(): Long = publishedAtMillis ?: fetchedAtMillis

// why: the reading order of the chapters a source gave: by volume then number when it numbered them, else by when they came out; a chapter without a number sorts after the numbered ones
private val readingOrder: Comparator<FeedItem> = compareBy<FeedItem>({ it.entry?.section ?: Int.MAX_VALUE }, { it.entry?.number ?: Double.MAX_VALUE }, { it.at() }, { it.itemId })

/**
 * The works [items] hold new chapters of, for the Comics feed: one per subscription key (source and creator id), the chapters [watched] says were
 * read to the end set aside, a work with nothing left unread dropped, the newest update first. Names and posters come from [subscriptions], and from the
 * chapters when a work has no subscription row. The continue chapter is read off the feed's own rows, so no source is asked per work.
 */
public fun comicWorks(items: List<FeedItem>, subscriptions: List<Subscription>, watched: (FeedItem) -> Boolean): List<ComicWork> {
    val subs = subscriptions.associateBy { it.key }
    return items.filter { it.type == ContentType.COMIC && !watched(it) }
        .groupBy { SubKey(it.source, it.creatorId) }
        .map { (key, unread) ->
            val sub = subs[key]
            ComicWork(
                key = key,
                name = sub?.name?.takeIf { it.isNotBlank() } ?: unread.first().creatorName,
                cover = sub?.avatar ?: unread.filter { it.thumbnail != null }.maxByOrNull { it.at() }?.thumbnail,
                unread = unread.size,
                newestMillis = unread.maxOf { it.at() },
                next = unread.minWith(readingOrder),
            )
        }
        .sortedWith(compareByDescending<ComicWork> { it.newestMillis }.thenBy { it.name }.thenBy { it.key.source }.thenBy { it.key.creatorId })
}
