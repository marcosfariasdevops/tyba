package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookmarkGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookmarks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deleteBookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBookmarks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBookmarksByChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setBookmarkNote
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_by_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_empty
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val BookmarkGroup.key get() = item.source + "\n" + item.itemId

/**
 * Library › Bookmarks. By channel (the default) shows one card per channel in the playlists grid; a card opens the channel's items with a timeline each,
 * and an item opens its own page with every bookmark, beside the items where the window has two panes. All lists every bookmark under its item, the item with the newest bookmark first.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BookmarksSection(library: Library, width: Dp, bar: SectionBar) {
    val player = LocalPlayerUi.current
    // why: null until the first query answers, so the first frame is a skeleton and not "no bookmarks"
    val all by remember(library) { library.bookmarks() }.collectAsState(null)
    val groups = remember(all) { all?.let(::groupBookmarks) }
    val channels = remember(all) { all?.let(::groupBookmarksByChannel) }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var byChannel by rememberSaveable { mutableStateOf(true) }
    var channelKey by rememberSaveable { mutableStateOf<String?>(null) }
    val channel = channels?.firstOrNull { it.key == channelKey }
    // why: deleting the last bookmark of the open channel leaves nothing to show there, so the page closes
    DisposableEffect(channel, all) {
        if (all != null && channelKey != null && channel == null) channelKey = null
        onDispose {}
    }
    val scroll = rememberBarScroll()
    val edit = { b: Bookmark -> editing = b }
    val delete = { b: Bookmark ->
        scope.launch { library.deleteBookmark(b.id) }
        Unit
    }

    when {
        channel != null -> {
            BackHandler { channelKey = null }
            BookmarkChannelPage(library, channel, { channelKey = null }, edit, delete)
        }

        else -> Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(bar.title, bar.onBack, scroll = scroll)
            if (!groups.isNullOrEmpty()) ViewSwitch(byChannel) { byChannel = it }
            val listLayout = gridLayout(FeedDensity.LIST, width, multiColumnList = false)
            when {
                groups == null || channels == null -> MediaGrid(listLayout) { loadingSkeletons(listLayout) }

                groups.isEmpty() -> GateOrEmpty(library, StoredList.Bookmarks) { EmptyState(Icons.Default.Flag, stringResource(Res.string.bookmarks_empty)) }

                byChannel -> {
                    val d = rememberDensity(library, LayoutScreen.PLAYLISTS)
                    val gridState = rememberLazyGridState()
                    ScrollToTopOnReselect(Routes.LIBRARY, gridState)
                    // why: the same grid and density as Library › Playlists, so a channel's card is a playlist card's size
                    PlaylistGrid(gridState, LayoutScreen.PLAYLISTS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)) {
                        items(channels, key = { it.key }) { c -> BookmarkChannelCard(c, d.list) { channelKey = c.key } }
                    }
                }

                else -> {
                    val gridState = rememberLazyGridState()
                    ScrollToTopOnReselect(Routes.LIBRARY, gridState)
                    MediaGrid(listLayout, gridState) {
                        groups.forEach { g ->
                            item(key = "item/${g.item.source}/${g.item.itemId}", span = { GridItemSpan(maxLineSpan) }, contentType = "item") {
                                MediaEntry(g.item, { player.open(g.item) }, listLayout)
                            }
                            items(g.bookmarks.size, key = { "b/${g.bookmarks[it].id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "bookmark" }) { i ->
                                val b = g.bookmarks[i]
                                BookmarkRow(b, { player.open(g.item, b.positionMillis) }, { edit(b) }, { delete(b) })
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { b ->
        BookmarkNoteDialog(stringResource(Res.string.bookmarks_edit), b.note.orEmpty(), { scope.launch { library.setBookmarkNote(b.id, it) } }, { editing = null })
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
