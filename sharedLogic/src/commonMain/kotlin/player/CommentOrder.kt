package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope

/** The order of the comments below the video. */
public enum class CommentOrder { LIKED, RECENT, HEARTED }

/** Stored as the lowercase name; unset or unknown reads LIKED. */
public val CommentOrderPref: Pref<CommentOrder> =
    Pref("player.commentOrder", PrefScope.SYNCED, CommentOrder.LIKED, { it.name.lowercase() }) { v -> CommentOrder.entries.firstOrNull { it.name.lowercase() == v } }

/** The source order to ask for to show [order]: the matching one when [offered], else the first offered, null when none. */
public fun sourceSortFor(order: CommentOrder, offered: List<CommentSort>): CommentSort? {
    val want = if (order == CommentOrder.RECENT) CommentSort.NEWEST else CommentSort.TOP
    return want.takeIf { it in offered } ?: offered.firstOrNull()
}

/**
 * What the UI shows for [order]: hearted-only for HEARTED, a local sort when the source cannot give the order
 * (stable, missing values last), pinned threads first. A source that gives the order is kept as is.
 */
public fun orderThreads(threads: List<CommentThread>, order: CommentOrder, offered: List<CommentSort>): List<CommentThread> {
    // why: pages arrive in the source's order; re-sorting what it already ordered would make the list jump
    val sorted = when (order) {
        CommentOrder.HEARTED -> threads.filter { it.comment.hearted }

        CommentOrder.LIKED ->
            if (CommentSort.TOP in offered) {
                threads
            } else {
                threads.sortedWith(compareByDescending<CommentThread> { it.comment.likes != null }.thenByDescending { it.comment.likes ?: 0L })
            }

        CommentOrder.RECENT ->
            if (CommentSort.NEWEST in offered) {
                threads
            } else {
                threads.sortedWith(compareByDescending<CommentThread> { it.comment.publishedAtMillis != null }.thenByDescending { it.comment.publishedAtMillis ?: 0L })
            }
    }
    return sorted.filter { it.comment.pinned } + sorted.filterNot { it.comment.pinned }
}
