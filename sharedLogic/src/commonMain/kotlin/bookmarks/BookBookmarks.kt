package io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.OpensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.opensIn

// why: the reader reports only the offset where the page starts (paged mode lays pages out inside its own state and scroll mode has no pages), so the page's end is unknown here; a fixed span stands in and can reach into the next page on a narrow window or a large font
/** How many characters one visible page covers when a bookmark is toggled: a bookmark from the page's first character up to this many on counts as on it. */
public const val BOOK_BOOKMARK_SPAN: Int = 1_000

/** How far into the book a bookmark lies, 0 to 100; 0 when the book's length was not kept. */
public val Bookmark.bookPercent: Int
    get() {
        val length = durationSeconds ?: return 0
        return if (length <= 0) 0 else (positionMillis.coerceIn(0, length) * 100 / length).toInt()
    }

/** A book's bookmark keeps its length in the duration field; the item shown in lists has none. */
internal fun PlayItem.forList(): PlayItem = if (type.opensIn == OpensIn.BOOK) copy(durationSeconds = null) else this
