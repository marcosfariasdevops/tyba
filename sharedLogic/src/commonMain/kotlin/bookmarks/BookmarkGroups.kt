package io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.OpensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.opensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem

/** Longest note kept; a longer one is cut. */
public const val BOOKMARK_NOTE_MAX: Int = 200

internal fun cleanNote(note: String?): String? = note?.trim()?.take(BOOKMARK_NOTE_MAX)?.takeIf { it.isNotEmpty() }

/** The bookmarks of one item; [bookmarks] holds at least one, by position. */
public data class BookmarkGroup(val item: PlayItem, val bookmarks: List<Bookmark>)

/** Groups [all] by item: the item with the newest bookmark first, each item's bookmarks by position. The item shown is the one of its newest bookmark. */
public fun groupBookmarks(all: List<Bookmark>): List<BookmarkGroup> = all.groupBy { it.source to it.itemId }.values
    .map { rows -> rows.sortedWith(compareByDescending<Bookmark> { it.createdAtMillis }.thenByDescending { it.id }) }
    .sortedWith(compareByDescending<List<Bookmark>> { it.first().createdAtMillis }.thenByDescending { it.first().id })
    .map { rows -> BookmarkGroup(rows.first().toPlayItem().forList(), rows.sortedWith(compareBy<Bookmark> { it.positionMillis }.thenBy { it.id })) }

/** The bookmarks of one channel: its source and creator id (the name stands in when an item had no id), its items as [groupBookmarks] orders them. */
public data class BookmarkChannel(val source: String, val creatorId: String?, val name: String?, val items: List<BookmarkGroup>) {
    val count: Int get() = items.sumOf { it.bookmarks.size }

    /** Names this channel among the others, for navigation state. */
    val key: String get() = listOf(source, creatorId.orEmpty(), if (creatorId == null) name.orEmpty() else "").joinToString("\n")
}

/** Groups [all] by the channel stored with each bookmark: the channel with the newest bookmark first; its name is the one of that bookmark. */
public fun groupBookmarksByChannel(all: List<Bookmark>): List<BookmarkChannel> = groupBookmarks(all).groupBy { g -> Triple(g.item.source, g.item.creatorId, if (g.item.creatorId == null) g.item.creatorName else null) }.values
    .map { items -> items.first().item.let { BookmarkChannel(it.source, it.creatorId, it.creatorName, items) } }

/**
 * How long the item's bookmark timeline runs: its duration, or a tenth past its last bookmark when the duration is unknown (live) or shorter.
 * A comic chapter's bookmarks hold page indexes, so its timeline runs to the last bookmarked page (at least 1).
 */
public val BookmarkGroup.spanMillis: Long
    get() {
        val last = bookmarks.maxOf { it.positionMillis }
        if (item.type.opensIn == OpensIn.BOOK) return maxOf(last, bookmarks.maxOf { it.durationSeconds ?: 0L }, 1L)
        if (item.type.readable) return maxOf(last, 1L)
        val duration = (item.durationSeconds ?: 0L) * 1000
        return if (duration > 0 && duration >= last) duration else maxOf(last + last / 10, 60_000L)
    }
