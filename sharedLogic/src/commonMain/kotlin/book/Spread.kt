package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen

/** Whether a paged book shows two columns side by side (docs/reader.md): [perScreen] decides, and on auto an expanded or landscape window does. */
public fun bookSpreads(flow: BookFlow, perScreen: PagesPerScreen, expanded: Boolean, landscape: Boolean): Boolean = when {
    flow != BookFlow.PAGED -> false
    perScreen == PagesPerScreen.ONE -> false
    perScreen == PagesPerScreen.TWO -> true
    else -> expanded || landscape
}

/**
 * One screen of a paged book: [left] and [right] are chapter page indices drawn left to right ([right] is null in single-page mode
 * or on a trailing odd page in LTR; [left] is null on a trailing odd page in RTL). [firstPage] and [lastPage] are in reading order.
 */
public data class BookScreen(
    val left: Int?,
    val right: Int?,
    val firstPage: Int,
    val lastPage: Int,
)

/** Pairs [pageCount] pages into screens (docs/reader.md); in right-to-left [rtl] spreads the earlier page sits on the right. */
public fun bookSpreadScreens(pageCount: Int, spread: Boolean, rtl: Boolean): List<BookScreen> {
    if (pageCount <= 0) return emptyList()
    if (!spread) return (0 until pageCount).map { BookScreen(left = it, right = null, firstPage = it, lastPage = it) }
    val screens = ArrayList<BookScreen>((pageCount + 1) / 2)
    var i = 0
    while (i < pageCount) {
        val next = (i + 1).takeIf { it < pageCount }
        val last = next ?: i
        screens += if (rtl) BookScreen(left = next, right = i, firstPage = i, lastPage = last) else BookScreen(left = i, right = next, firstPage = i, lastPage = last)
        i += 2
    }
    return screens
}

/** The screen index showing [page], clamped to the first and last screen. */
public fun List<BookScreen>.screenOfPage(page: Int): Int {
    if (isEmpty()) return 0
    if (page <= 0) return 0
    var lo = 0
    var hi = lastIndex
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        if (this[mid].firstPage <= page) lo = mid else hi = mid - 1
    }
    return lo
}

/** Cycles [PagesPerScreen] for the quick spread toggle shortcut (`d`). */
public fun cyclePagesPerScreen(current: PagesPerScreen): PagesPerScreen = when (current) {
    PagesPerScreen.AUTO -> PagesPerScreen.TWO
    PagesPerScreen.TWO -> PagesPerScreen.ONE
    PagesPerScreen.ONE -> PagesPerScreen.AUTO
}

/** Steps book font size by [delta] sp, clamped to [BOOK_TEXT_SIZE_MIN]..[BOOK_TEXT_SIZE_MAX]. */
public fun stepBookTextSize(current: Int, delta: Int): Int = (current + delta).coerceIn(BOOK_TEXT_SIZE_MIN, BOOK_TEXT_SIZE_MAX)
