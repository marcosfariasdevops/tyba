package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FEED_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter

/** A list of stored rows the content gate applies to (docs/library.md). */
public sealed interface StoredList {
    public data object History : StoredList

    public data object Updates : StoredList

    public data object Inbox : StoredList

    public data object Queue : StoredList

    public data object Bookmarks : StoredList

    public data object Downloads : StoredList

    public data class Playlist(val id: Long) : StoredList

    public data class ChannelItems(val source: String, val creatorId: String) : StoredList

    public data class Feed(val filter: FeedFilter, val limit: Int = FEED_PAGE, val text: String = "") : StoredList
}
