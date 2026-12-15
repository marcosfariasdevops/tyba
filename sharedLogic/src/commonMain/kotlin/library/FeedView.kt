package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription

/** What the Feed shows below its bars: skeletons, one of its empty states, or the items. */
public enum class FeedView { LOADING, NO_SUBSCRIPTIONS, FILTERED_EMPTY, ALL_WATCHED, NO_ITEMS, ITEMS }

/**
 * Which [FeedView] shows. [items] and [subscriptions] are null until loaded; [narrowed] is the library scope's,
 * [hideWatched] the Hide watched setting. An empty feed names the first reason that applies.
 */
public fun feedView(items: List<FeedItem>?, subscriptions: List<Subscription>?, narrowed: Boolean, hideWatched: Boolean): FeedView = when {
    items == null || subscriptions == null -> FeedView.LOADING
    items.isNotEmpty() -> FeedView.ITEMS
    subscriptions.isEmpty() -> FeedView.NO_SUBSCRIPTIONS
    narrowed -> FeedView.FILTERED_EMPTY
    hideWatched -> FeedView.ALL_WATCHED
    else -> FeedView.NO_ITEMS
}
