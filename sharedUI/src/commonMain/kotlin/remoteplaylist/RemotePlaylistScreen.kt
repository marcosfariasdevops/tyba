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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoListMatches
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PartLoadedNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadFailed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playlistSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.watchTime
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailContents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailCreator
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSave
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.rememberDetailPageState
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistBarTools
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistEntryItem
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistTools
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.litKey
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistLength
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistPrimary
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistSecondary
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistTools
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistToolsAction
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.rememberPlaylistTools
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.rowKey
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.viewed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlist_remote_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_playlist_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_items
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_count
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What a source playlist's page asks of its ViewModel; each is one of [RemotePlaylistViewModel]'s functions, and [menu] is its items' menu. */
private class RemotePlaylistEvents(
    val onRefresh: () -> Unit,
    val onMore: () -> Unit,
    val onRetryMore: () -> Unit,
    val onAll: () -> Unit,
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
        RemotePlaylistEvents(viewModel::refresh, viewModel::loadMore, viewModel::retryMore, viewModel::loadAll, viewModel::save, viewModel::setDensity, viewModel::sfwOff, viewModel.menu)
    }
    RemotePlaylistContent(state, events, route, onPlay, onBack, lastShape)
}

@Composable
private fun RemotePlaylistContent(state: RemotePlaylistUiState, events: RemotePlaylistEvents, route: RemotePlaylistRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, lastShape: PrefState<CardShape>) {
    val items = state.items
    val label = stringResource(CoreRes.string.detail_fact_items)
    val page = rememberDetailPageState()
    val tools = rememberPlaylistTools()
    val shown = remember(items, tools.view) { items?.viewed(tools.view) { it.ui.item } }
    val lit = litKey(remember(items) { items.orEmpty().map { it.ui.item } }, state.resume, LocalPlayingNow.current)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll()
        val beside = paneSizeClass(width).atLeastExpanded
        DetailPage(
            remotePlaylistDetail(state, events, route, if (beside || items.isNullOrEmpty()) null else playlistToolsAction(tools, page), onPlay),
            "playlist",
            events.onSfwOff,
            bar = { bar ->
                Column {
                    AppBar(bar.title, onBack = onBack, scroll = scroll, container = bar.container) {
                        if (bar.beside && !items.isNullOrEmpty()) PlaylistBarTools(tools) { page.contentsGrid.requestScrollToItem(0) }
                        ViewAction(LayoutScreen.REMOTE_PLAYLIST, state.density, width, events.onDensity)
                        bar.actions()
                    }
                    LoadingBar(state.busy)
                }
            },
            barScroll = scroll,
            state = page,
            contents = DetailContents(
                label,
                { gridLayout(state.density, it) },
                loading = items == null,
                items = { layout, _ -> remoteRows(RemoteRows(state, shown, lit, tools, lastShape.value), events, layout, sort = !beside, onPlay) },
            ),
            refreshing = state.busy,
            onRefresh = events.onRefresh,
        )
    }
}

/** The playlist as its source and what is loaded of it say; its length is left out until one of them knows it. */
@Composable
private fun remotePlaylistDetail(state: RemotePlaylistUiState, events: RemotePlaylistEvents, route: RemotePlaylistRoute, tools: DetailAction?, onPlay: (PlayItem) -> Unit): DetailModel {
    val nav = LocalShell.current.nav
    val scope = rememberCoroutineScope()
    val rows = state.items
    val items = remember(rows) { rows?.map { it.ui.item } }
    val listed = items?.size?.takeIf { it > 0 && state.cursor == null }
    val count = if (route.itemCount >= 0) route.itemCount.toInt() else listed
    // why: the source counts the items the gate hides too, and the place is one among those listed
    val total = if (state.partial) listed else count
    val play: (List<PlayItem>) -> Unit = { list -> scope.launch { playAll(list, events.menu, onPlay) } }
    val creatorId = route.creatorId
    return DetailModel(
        DetailIdentity(
            route.title,
            route.source,
            art = DetailArt.Collage(if (items.isNullOrEmpty() && !state.partial) listOfNotNull(route.thumbnail) else state.covers),
            sourceName = sourceLabel(route.source, state.sources.installed.orEmpty()),
            creators = listOfNotNull(
                creatorId?.let { id -> DetailCreator(route.creatorName ?: id) { nav.openChannel(ChannelRoute(route.source, id, route.creatorName, route.creatorAvatar)) } },
            ),
            summary = count?.let { stringResource(CoreRes.string.channel_playlist_count, it) },
        ),
        DetailActions(
            primary = playlistPrimary(items, state.resume, total, play),
            // why: what it saves is a copy that stays in sync, so once it is in the library there is nothing more to do here
            save = DetailSave(state.saved?.let { stringResource(Res.string.playlists_synced) }, enabled = state.saved == null && !state.saving, events.onSave),
            secondary = playlistSecondary(items, state.resume != null, play),
            overflow = listOfNotNull(tools),
        ),
        // why: what is loaded of a longer playlist is not how far the user is in it
        progress = items?.takeIf { listed != null }?.let { playlistProgress(it, state.items.orEmpty().count { e -> e.ui.status.watched }, state.resume) },
        about = DetailAbout(
            facts = listOf(
                DetailFact(DetailFactKind.ITEMS, count?.toString().orEmpty()),
                DetailFact(DetailFactKind.DURATION, items?.takeIf { listed != null && !state.partial }?.let(::playlistLength)?.let { watchTime(it) }.orEmpty()),
            ),
        ),
    )
}

/** What the page lists: the items its tools leave of the loaded ones ([shown]), the key of the one to light, and the [shape] its cards had last time, for the loading ones. */
private class RemoteRows(val state: RemotePlaylistUiState, val shown: List<RemoteEntry>?, val lit: String?, val tools: PlaylistTools, val shape: CardShape)

/** The rows of the items the gate and the page's search leave, with paging. */
private fun LazyGridScope.remoteRows(list: RemoteRows, events: RemotePlaylistEvents, layout: GridLayout, sort: Boolean, onPlay: (PlayItem) -> Unit) {
    val state = list.state
    val loaded = state.items
    val shown = list.shown.orEmpty()
    state.error?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(CoreRes.string.channel_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
        }
    }
    // why: a page that failed and pages that add nothing stop the paging, so what arrived says that it is not all and offers to go on
    val part = loaded != null && state.cursor != null && (list.tools.view.changes || state.loadFailed || state.stalled || state.loadingAll)
    val partNote = {
        if (part) {
            item(key = "part-loaded", span = { GridItemSpan(maxLineSpan) }, contentType = "note") {
                PartLoadedNote(stringResource(CoreRes.string.playlists_count, loaded.orEmpty().size), state.loadingAll, layout.inset, events.onAll)
            }
        }
    }
    when {
        loaded == null -> if (!state.loadFailed) playlistSkeletons(layout, list.shape)

        // why: only a failed load replaces the empty state and paging; a failed save shows its error above the list
        loaded.isEmpty() -> {
            partNote()
            // why: with pages left that nobody read, it is not known to be empty
            if (!state.loadFailed && (state.cursor == null || state.hiddenBy != null)) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    GateOrEmpty(state.hiddenBy, events.onSfwOff) {
                        EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.playlist_remote_empty), Modifier.heightIn(max = 320.dp))
                    }
                }
            }
        }

        else -> {
            playlistTools(list.tools, layout, sort)
            partNote()
            if (shown.isEmpty()) item(key = "no-match", span = { GridItemSpan(maxLineSpan) }) { NoListMatches { list.tools.view = list.tools.view.copy(query = "") } }
            items(shown, key = { it.ui.item.itemId }, contentType = { "item" }) { e ->
                PlaylistEntryItem(e.ui, events.menu, layout, e.ui.item.rowKey == list.lit, onPlay, meta = e.publishedAtMillis?.let { t -> relativeTime(t) } ?: creatorLine(e.ui.item))
            }
        }
    }
    state.cursor?.let { more ->
        // why: a search that leaves few rows keeps the end in view, which would load every page unasked; the note above the rows offers that instead
        if (loaded != null && !state.loadFailed && !state.stalled && !list.tools.view.changes) {
            // why: full width, so the trigger takes no grid cell and the first skeleton row starts in the first column
            item(key = "more-trigger", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                DisposableEffect(more) {
                    events.onMore()
                    onDispose {}
                }
            }
            if (layout.list) playlistSkeletons(layout, count = 3) else moreSkeletons(layout, shape = list.shape)
        }
    }
    state.moreError?.let { loadFailed("more-error", layout, it, events.onRetryMore) }
}
