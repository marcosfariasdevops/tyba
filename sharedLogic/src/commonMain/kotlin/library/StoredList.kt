package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** A list of stored rows the content gate applies to (docs/library.md). */
public sealed interface StoredList {
    public data object History : StoredList

    public data object Updates : StoredList

    public data object Queue : StoredList

    public data object Bookmarks : StoredList

    public data object Downloads : StoredList

    public data class Playlist(val id: Long) : StoredList

    public data class ChannelItems(val source: String, val creatorId: String) : StoredList

    public data class Feed(val filter: FeedFilter, val limit: Int = FEED_PAGE, val text: String = "") : StoredList
}

/** Why the stored rows of [list] are all hidden by the current gate, live; null when nothing is stored or something shows. */
public fun Library.hiddenBy(list: StoredList): Flow<HiddenBy?> {
    val rows: Flow<List<ItemRow>> = when (list) {
        StoredList.History -> db.history().observe()
        StoredList.Updates -> db.updates().observe()
        StoredList.Queue -> db.queue().observe()
        StoredList.Bookmarks -> db.bookmarks().observeAll()
        StoredList.Downloads -> db.downloads().observe()
        is StoredList.Playlist -> db.playlists().observeEntries(list.id)
        is StoredList.ChannelItems -> db.feed().observeByCreator(list.source, list.creatorId)
        is StoredList.Feed -> feedReads.beforeGate(list.filter, list.limit, list.text)
    }
    return combine(rows, contentGate()) { r, gate -> gate.emptiedBy(r) }.distinctUntilChanged()
}
