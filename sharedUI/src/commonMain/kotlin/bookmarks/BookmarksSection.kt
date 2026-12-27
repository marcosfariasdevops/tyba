package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkNoteDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionCardSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionRowSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_by_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_edit
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** What Library › Bookmarks asks of its ViewModel: each event is one function of it. */
internal class BookmarkEvents(
    val onByChannel: (Boolean) -> Unit,
    val onChannel: (String?) -> Unit,
    val onItem: (String?) -> Unit,
    val onEdit: (Bookmark?) -> Unit,
    val onSaveNote: (Bookmark, String) -> Unit,
    val onDelete: (Bookmark) -> Unit,
    val onSfwOff: () -> Unit,
)

/**
 * Library › Bookmarks. By channel (the default) shows one card per channel in the playlists grid; a card opens the channel's items with a timeline each,
 * and an item opens its own page with every bookmark, beside the items where the window has two panes. All lists every bookmark under its item, the item with the newest bookmark first.
 * Its state is [viewModel]'s; an item plays through [onPlay], and from a bookmark through [onPlayFrom].
 */
@Composable
internal fun BookmarksScreen(onPlay: (PlayItem) -> Unit, onPlayFrom: (PlayItem, Long) -> Unit, width: Dp, bar: SectionBar, viewModel: BookmarksViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val events = BookmarkEvents(viewModel::byChannel, viewModel::openChannel, viewModel::openItem, viewModel::edit, viewModel::saveNote, viewModel::delete, viewModel::turnSfwOff)
    BookmarksContent(state, viewModel.menu, events, onPlay, onPlayFrom, width, bar)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun BookmarksContent(state: BookmarksUiState, menu: ItemMenuEvents, events: BookmarkEvents, onPlay: (PlayItem) -> Unit, onPlayFrom: (PlayItem, Long) -> Unit, width: Dp, bar: SectionBar) {
    val groups = state.groups
    val channels = state.channels
    val channel = state.channel
    val scroll = rememberBarScroll(place = LibraryRoute)

    when {
        channel != null -> {
            BackHandler { events.onChannel(null) }
            BookmarkChannelPage(channel, state.itemKey, menu, onPlay, onPlayFrom, events.onItem, { events.onChannel(null) }, events.onEdit, events.onDelete)
        }

        else -> Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(bar.title, bar.onBack, scroll = scroll)
            if (!groups.isNullOrEmpty()) ViewSwitch(state.byChannel, events.onByChannel)
            val listLayout = gridLayout(FeedDensity.LIST, width, multiColumnList = false)
            when {
                groups == null || channels == null -> if (state.byChannel) {
                    val d = state.density
                    val gridState = rememberLazyGridState()
                    val skeletonShown = rememberSkeletonDelay()
                    PlaylistGrid(gridState, LayoutScreen.PLAYLISTS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)) {
                        items(6, key = { "skeleton$it" }, contentType = { "skeleton" }) {
                            if (skeletonShown.value) {
                                if (d.list) CollectionRowSkeleton() else CollectionCardSkeleton()
                            }
                        }
                    }
                } else {
                    MediaGrid(listLayout) { loadingSkeletons(listLayout, delayed = true) }
                }

                groups.isEmpty() -> GateOrEmpty(state.hiddenBy, events.onSfwOff) { EmptyState(Icons.Default.Flag, stringResource(Res.string.bookmarks_empty)) }

                state.byChannel -> {
                    val d = state.density
                    val gridState = rememberLazyGridState()
                    ScrollToTopOnReselect(LibraryRoute, gridState)
                    // why: the same grid and density as Library › Playlists, so a channel's card is a playlist card's size
                    PlaylistGrid(gridState, LayoutScreen.PLAYLISTS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)) {
                        items(channels, key = { it.key }) { c -> BookmarkChannelCard(c, d.list) { events.onChannel(c.key) } }
                    }
                }

                else -> {
                    val gridState = rememberLazyGridState()
                    ScrollToTopOnReselect(LibraryRoute, gridState)
                    MediaGrid(listLayout, gridState) {
                        groups.forEach { g ->
                            item(key = "item/${g.item.source}/${g.item.itemId}", span = { GridItemSpan(maxLineSpan) }, contentType = "item") {
                                MediaEntry(state.items[g.key] ?: MediaItemUi(g.item), menu, { onPlay(g.item) }, listLayout)
                            }
                            items(g.bookmarks.size, key = { "b/${g.bookmarks[it].id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "bookmark" }) { i ->
                                val b = g.bookmarks[i]
                                BookmarkRow(b, { onPlayFrom(g.item, b.positionMillis) }, { events.onEdit(b) }, { events.onDelete(b) })
                            }
                        }
                    }
                }
            }
        }
    }
    state.editing?.let { b ->
        BookmarkNoteDialog(stringResource(CoreRes.string.bookmarks_edit), b.note.orEmpty(), { events.onSaveNote(b, it) }, { events.onEdit(null) })
    }
}

@Composable
private fun ViewSwitch(byChannel: Boolean, onByChannel: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    val views = listOf(true to Res.string.bookmarks_by_channel, false to Res.string.bookmarks_all)
    SingleChoiceSegmentedButtonRow {
        views.forEachIndexed { i, (channel, name) ->
            SegmentedButton(byChannel == channel, { onByChannel(channel) }, SegmentedButtonDefaults.itemShape(i, views.size)) { Text(stringResource(name), maxLines = 1) }
        }
    }
}
