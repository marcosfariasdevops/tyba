package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookmarkChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookmarkGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBookmarks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBookmarksByChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal val BookmarkGroup.key get() = item.source + "\n" + item.itemId

/**
 * What Library › Bookmarks draws (docs/ui.md). [groups] and [channels] are null until the first query answers, so the first frame is a skeleton and not "no bookmarks";
 * [channelKey] is the open channel, [itemKey] the open item inside it and [editing] the bookmark whose note is being edited.
 */
internal data class BookmarksUiState(
    val groups: List<BookmarkGroup>? = null,
    val channels: List<BookmarkChannel>? = null,
    val byChannel: Boolean = true,
    val channelKey: String? = null,
    val itemKey: String? = null,
    val editing: Bookmark? = null,
) {
    /** The open channel, or null when none is open or it has no bookmarks left. */
    val channel: BookmarkChannel? get() = channels?.firstOrNull { it.key == channelKey }
}

/**
 * The Bookmarks section's state over [bookmarks] (docs/ui.md): every bookmark grouped by item and by channel, the view picked, the open channel and item,
 * and the note being edited. The view, open channel, open item and edited bookmark live in the saved state, so they survive process death.
 */
internal class BookmarksViewModel(private val bookmarks: BookmarkRepository, handle: SavedStateHandle) : ViewModel() {
    private val byChannel = handle.getMutableStateFlow(BY_CHANNEL, true)
    private val channelKey = handle.getMutableStateFlow<String?>(CHANNEL, null)
    private val itemKey = handle.getMutableStateFlow<String?>(ITEM, null)
    private val editingId = handle.getMutableStateFlow(EDITING, NO_BOOKMARK)

    // why: no value until the first query answers, so uiState keeps its initial null groups until then
    private val loaded: Flow<Loaded> = bookmarks.all().map { Loaded(it, groupBookmarks(it), groupBookmarksByChannel(it)) }.onEach(::closeWhatIsGone)

    val uiState: StateFlow<BookmarksUiState> = combine(loaded, byChannel, channelKey, itemKey, editingId) { l, by, channel, item, editing ->
        BookmarksUiState(l.groups, l.channels, by, channel, item, l.all.firstOrNull { it.id == editing })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), BookmarksUiState())

    fun byChannel(on: Boolean) {
        byChannel.value = on
    }

    /** Opens the channel under [key], or goes back to the list with null. */
    fun openChannel(key: String?) {
        channelKey.value = key
        itemKey.value = null
    }

    /** Opens the item under [key] in the open channel, or closes its page with null. */
    fun openItem(key: String?) {
        itemKey.value = key
    }

    /** Starts editing the note of [bookmark], or stops with null. */
    fun edit(bookmark: Bookmark?) {
        editingId.value = bookmark?.id ?: NO_BOOKMARK
    }

    fun saveNote(bookmark: Bookmark, note: String) {
        viewModelScope.launch { bookmarks.setNote(bookmark.id, note) }
    }

    fun delete(bookmark: Bookmark) {
        viewModelScope.launch { bookmarks.delete(bookmark.id) }
    }

    // why: deleting the last bookmark of the open channel or item leaves nothing to show there, so its page closes; only once the first query has answered
    private fun closeWhatIsGone(l: Loaded) {
        val channel = l.channels.firstOrNull { it.key == channelKey.value }
        if (channelKey.value != null && channel == null) channelKey.value = null
        if (itemKey.value != null && channel?.items?.any { it.key == itemKey.value } != true) itemKey.value = null
        if (editingId.value != NO_BOOKMARK && l.all.none { it.id == editingId.value }) editingId.value = NO_BOOKMARK
    }

    private class Loaded(val all: List<Bookmark>, val groups: List<BookmarkGroup>, val channels: List<BookmarkChannel>)

    private companion object {
        const val BY_CHANNEL = "byChannel"
        const val CHANNEL = "channel"
        const val ITEM = "item"
        const val EDITING = "editing"
        const val NO_BOOKMARK = -1L

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
