package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHidden
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailContents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailCreator
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSave
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistPrimary
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistSecondary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlist_remote_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_playlist_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_entries
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What a source playlist's page asks of its ViewModel; each is one of [RemotePlaylistViewModel]'s functions, and [menu] is its items' menu. */
private class RemotePlaylistEvents(
    val onRefresh: () -> Unit,
    val onMore: () -> Unit,
    val onSave: () -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val menu: ItemMenuEvents,
)

/** A source's playlist (docs/library.md): its items and Save are [viewModel]'s; an item's tap and Play all go to [onPlay]. */
@Composable
internal fun RemotePlaylistScreen(route: RemotePlaylistRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: RemotePlaylistViewModel = koinViewModel(parameters = remotePlaylistParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = koinInject<PrefStore>()
    val lastShape = rememberPref(prefs, lastCardShapePref("remoteplaylist/${route.source}"))
    val events = remember(viewModel) {
        RemotePlaylistEvents(viewModel::refresh, viewModel::loadMore, viewModel::save, viewModel::setDensity, viewModel::sfwOff, viewModel.menu)
    }
    RemotePlaylistContent(state, events, route, onPlay, onBack, lastShape)
}

@Composable
private fun RemotePlaylistContent(state: RemotePlaylistUiState, events: RemotePlaylistEvents, route: RemotePlaylistRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, lastShape: PrefState<CardShape>) {
    val items = state.items
    val shown = items?.withoutHidden({ it.ui.item.source }, { it.ui.item.contentRating })
    val hiddenBy = items?.let { all -> LocalContentGate.current.emptiedBy(all, { it.ui.item.source }, { it.ui.item.contentRating }) }
    val label = stringResource(CoreRes.string.detail_fact_entries)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll()
        DetailPage(
            remotePlaylistDetail(state, events, route, onPlay),
            "playlist",
            events.onSfwOff,
            bar = { title ->
                Column {
                    AppBar(title, onBack = onBack, scroll = scroll) { ViewAction(LayoutScreen.REMOTE_PLAYLIST, state.density, width, events.onDensity) }
                    LoadingBar(state.busy)
                }
            },
            modifier = Modifier.barScroll(scroll),
            contents = DetailContents(
                label,
                { gridLayout(state.density, it) },
                loading = items == null,
                items = { layout, _ -> remoteRows(shown, hiddenBy, state, events, layout, lastShape.value, onPlay) },
            ),
            refreshing = state.busy,
            onRefresh = events.onRefresh,
        )
    }
}

/** The playlist as its source and what is loaded of it say; its length is left out until one of them knows it. */
@Composable
private fun remotePlaylistDetail(state: RemotePlaylistUiState, events: RemotePlaylistEvents, route: RemotePlaylistRoute, onPlay: (PlayItem) -> Unit): DetailModel {
    val nav = LocalShell.current.nav
    val scope = rememberCoroutineScope()
    val rows = state.items
    val items = remember(rows) { rows?.map { it.ui.item } }
    val loaded = items.orEmpty()
    val count = if (route.itemCount >= 0) route.itemCount.toInt() else loaded.size.takeIf { it > 0 && state.cursor == null }
    val play: (List<PlayItem>) -> Unit = { list -> scope.launch { playAll(list, events.menu, onPlay) } }
    val creatorId = route.creatorId
    return DetailModel(
        DetailIdentity(
            route.title,
            route.source,
            art = DetailArt.Collage(if (loaded.isEmpty()) listOfNotNull(route.thumbnail) else loaded.take(PREVIEW_COUNT).map { it.thumbnail }),
            sourceName = sourceLabel(route.source, state.sources.installed.orEmpty()),
            creators = listOfNotNull(
                creatorId?.let { id -> DetailCreator(route.creatorName ?: id) { nav.openChannel(ChannelRoute(route.source, id, route.creatorName, route.creatorAvatar)) } },
            ),
            summary = count?.let { stringResource(CoreRes.string.channel_playlist_count, it) },
        ),
        DetailActions(
            primary = playlistPrimary(items, state.resume, count, play),
            // why: what it saves is a copy that stays in sync, so once it is in the library there is nothing more to do here
            save = DetailSave(state.saved?.let { stringResource(Res.string.playlists_synced) }, enabled = state.saved == null && !state.saving, events.onSave),
            secondary = playlistSecondary(items, state.resume != null, play),
        ),
    )
}

/** The rows of [shown], what the gate leaves of the loaded items, with paging; [hiddenBy] says what emptied it. */
private fun LazyGridScope.remoteRows(shown: List<RemoteEntry>?, hiddenBy: HiddenBy?, state: RemotePlaylistUiState, events: RemotePlaylistEvents, layout: GridLayout, shape: CardShape, onPlay: (PlayItem) -> Unit) {
    state.error?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(CoreRes.string.channel_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        shown == null -> if (!state.loadFailed) loadingSkeletons(layout, shape = shape)

        // why: only a failed load replaces the empty state and paging; a failed save shows its error above the list
        shown.isEmpty() -> if (!state.loadFailed) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                GateOrEmpty(hiddenBy, events.onSfwOff) {
                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.playlist_remote_empty), Modifier.heightIn(max = 320.dp))
                }
            }
        }

        else -> items(shown, key = { it.ui.item.itemId }, contentType = { "item" }) { e ->
            val play = e.ui.item
            MediaEntry(e.ui, events.menu, { onPlay(play) }, layout, meta = e.publishedAtMillis?.let { t -> relativeTime(t) } ?: creatorLine(play))
        }
    }
    state.cursor?.let { more ->
        if (state.items != null && !state.loadFailed) {
            // why: full width, so the trigger takes no grid cell and the first skeleton row starts in the first column
            item(key = "more-trigger", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                DisposableEffect(more) {
                    events.onMore()
                    onDispose {}
                }
            }
            moreSkeletons(layout, shape = shape)
        }
    }
}
