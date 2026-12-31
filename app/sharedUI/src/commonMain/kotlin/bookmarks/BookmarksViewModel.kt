package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.groupBookmarks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.groupBookmarksByChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LayoutDensityUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal val BookmarkGroup.key get() = item.source + "\n" + item.itemId

/**
 * What Library › Bookmarks draws (docs/ui.md). [groups] and [channels] are null until the first query answers, so the first frame is a skeleton and not "no bookmarks";
 * [channelKey] is the open channel, [itemKey] the open item inside it and [editing] the bookmark whose note is being edited. [items] is each group's item state by its key,
 * [density] the layout of the by-channel grid and [hiddenBy] the setting that hides every bookmark, when one does.
 */
@Immutable
internal data class BookmarksUiState(
    val groups: List<BookmarkGroup>? = null,
    val channels: List<BookmarkChannel>? = null,
    val byChannel: Boolean = true,
    val channelKey: String? = null,
    val itemKey: String? = null,
    val editing: Bookmark? = null,
    val items: Map<String, MediaItemUi> = emptyMap(),
    val density: FeedDensity = LayoutScreen.PLAYLISTS.default,
    val hiddenBy: HiddenBy? = null,
) {
    /** The open channel, or null when none is open or it has no bookmarks left. */
    val channel: BookmarkChannel? get() = channels?.firstOrNull { it.key == channelKey }
}

/**
 * The Bookmarks section's state over [bookmarks] (docs/ui.md): every bookmark grouped by item and by channel, the view picked, the open channel and item,
 * and the note being edited. The view, open channel, open item and edited bookmark live in the saved state, so they survive process death.
 */
internal class BookmarksViewModel(
    private val bookmarks: BookmarkRepository,
    handle: SavedStateHandle,
    private val prefs: PrefStore,
    private val items: ItemStatusUseCase,
    layout: LayoutDensityUseCase,
    gate: ContentGateUseCase,
    actions: ItemActions,
) : ViewModel() {
    /** What an item's menu does on the item cards. */
    val menu: ItemMenuEvents = actions.menuEvents()

    // why: the by-channel grid is the playlists grid at the playlists' layout, so a channel's card is a playlist card's size
    private val density = layout.density(LayoutScreen.PLAYLISTS)

    private val byChannel = handle.getMutableStateFlow(BY_CHANNEL, true)
    private val channelKey = handle.getMutableStateFlow<String?>(CHANNEL, null)
    private val itemKey = handle.getMutableStateFlow<String?>(ITEM, null)
    private val editingId = handle.getMutableStateFlow(EDITING, NO_BOOKMARK)

    // why: no value until the first query answers, so uiState keeps its initial null groups until then
    private val loaded: Flow<Loaded> = combine(bookmarks.all(), items.statuses()) { all, statuses ->
        val groups = groupBookmarks(all)
        Loaded(all, groups, groupBookmarksByChannel(all), groups.associate { it.key to statuses.of(it.item) })
    }.onEach(::closeWhatIsGone)

    private val open: Flow<Open> = combine(byChannel, channelKey, itemKey, editingId, ::Open)

    val uiState: StateFlow<BookmarksUiState> = combine(loaded, open, density, gate.hiddenBy(StoredList.Bookmarks)) { l, o, d, hidden ->
        BookmarksUiState(l.groups, l.channels, o.byChannel, o.channelKey, o.itemKey, l.all.firstOrNull { it.id == o.editing }, l.items, d, hidden)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), BookmarksUiState(density = density.value))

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

    /** Turns SFW mode off, the way out of a list it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    private class Loaded(val all: List<Bookmark>, val groups: List<BookmarkGroup>, val channels: List<BookmarkChannel>, val items: Map<String, MediaItemUi>)

    private class Open(val byChannel: Boolean, val channelKey: String?, val itemKey: String?, val editing: Long)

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
