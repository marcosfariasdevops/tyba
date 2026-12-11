package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.first

/** How many characters one visible page covers when a bookmark is toggled: a bookmark from the page's first character up to this many on counts as on it. */
// why: the reader reports only the offset where the page starts (paged mode lays pages out inside its own state and scroll mode has no pages), so the page's end is unknown here; a fixed span stands in and can reach into the next page on a narrow window or a large font
public const val BOOK_BOOKMARK_SPAN: Int = 1_000

/**
 * Bookmarks the book [item] at text [offset] when the page shown (from [offset] for [BOOK_BOOKMARK_SPAN] characters) has none, else drops the ones on it
 * and keeps the others; true when one was added. The bookmark keeps the book's [length] where a video keeps its duration, so the Library can show a percent.
 */
public suspend fun Library.toggleBookBookmark(item: PlayItem, offset: Int, length: Int): Boolean {
    val page = offset.toLong() until offset.toLong() + BOOK_BOOKMARK_SPAN
    val existing = db.bookmarks().observeFor(item.source, item.itemId).first().filter { it.positionMillis in page }
    if (existing.isNotEmpty()) {
        existing.forEach { db.bookmarks().delete(it.id) }
        return false
    }
    return addBookmark(item.copy(durationSeconds = length.toLong()), offset.toLong()) >= 0
}

/** How far into the book a bookmark lies, 0 to 100; 0 when the book's length was not kept. */
public val Bookmark.bookPercent: Int
    get() {
        val length = durationSeconds ?: return 0
        return if (length <= 0) 0 else (positionMillis.coerceIn(0, length) * 100 / length).toInt()
    }

/** A book's bookmark keeps its length in the duration field; the item shown in lists has none. */
internal fun PlayItem.forList(): PlayItem = if (type.opensIn == OpensIn.BOOK) copy(durationSeconds = null) else this
