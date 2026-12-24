package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SYNC_ON_OPEN_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoListMatches
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playlistLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playlistSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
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
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.rememberDetailPageState
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_local
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_clone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_download_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_sync_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_sync_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced_at
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_yours
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_unmatched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_unmatched_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_unmatched_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_fact_items
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_count
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** What a library playlist's page asks of its ViewModel; each is one of [PlaylistsViewModel]'s functions, and [menu] is its items' menu. */
internal class PlaylistPageEvents(
    val onClose: () -> Unit,
    val onSync: () -> Unit,
    val onDialog: (PlaylistDialog) -> Unit,
    val onEditRules: (Playlist) -> Unit,
    val onRemove: (PlaylistItem) -> Unit,
    val onRemoveUnmatched: () -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val menu: ItemMenuEvents,
)

/** The events of playlist [id]'s page. */
internal fun PlaylistsViewModel.pageEvents(id: Long): PlaylistPageEvents = PlaylistPageEvents(
    onClose = { open(null) },
    onSync = ::sync,
    onDialog = ::showDialog,
    onEditRules = { editSmart(SmartTarget.Edit(it)) },
    onRemove = { removeItem(id, it.entry.source, it.entry.itemId) },
    onRemoveUnmatched = { removeUnmatched(id) },
    onDensity = ::setContentsDensity,
    onSfwOff = ::turnSfwOff,
    menu = menu,
)

/** The page of a playlist in the library ([summary]) on the shared detail page (docs/ui.md), over the section's own [state]; an item, Play all and Continue play through [onPlay]. */
@Composable
internal fun LibraryPlaylistPage(summary: PlaylistSummary, state: PlaylistsUiState, events: PlaylistPageEvents, width: Dp, onPlay: (PlayItem) -> Unit) {
    val playlist = summary.playlist
    val scope = rememberCoroutineScope()
    val scroll = rememberBarScroll(place = LibraryRoute)
    val page = rememberDetailPageState()
    val tools = rememberPlaylistTools()
    val label = stringResource(CoreRes.string.detail_fact_items)
    val items = remember(state.items) { state.items?.map { it.entry.toPlayItem() } }
    val shown = remember(state.items, tools.view) { state.items?.viewed(tools.view) { it.entry.toPlayItem() } }
    val length = remember(items) { items?.let(::playlistLength) }
    val updated = remember(playlist, state.items) { playlist.syncedAtMillis?.takeIf { playlist.synced } ?: state.items?.maxOfOrNull { it.entry.addedAtMillis } }
    val beside = paneSizeClass(width).atLeastExpanded
    val lit = litKey(items.orEmpty(), state.resume, LocalPlayingNow.current)
    BackHandler(onBack = events.onClose)
    ScrollToTopOnReselect(LibraryRoute, page.contentsGrid)
    DisposableEffect(playlist.id, playlist.synced) {
        val at = playlist.syncedAtMillis
        if (playlist.synced && (at == null || Clock.System.now().toEpochMilliseconds() - at >= SYNC_ON_OPEN_MILLIS)) events.onSync()
        onDispose {}
    }
    val play: (List<PlayItem>) -> Unit = { list -> scope.launch { playAll(list, events.menu, onPlay) } }
    DetailPage(
        DetailModel(
            playlistIdentity(summary, state.sources, length),
            playlistActions(playlist, items, state, events, if (beside || items.isNullOrEmpty()) null else playlistToolsAction(tools, page), play),
            // why: Liked and Disliked collect what was reacted to, which is no list to get through
            if (playlist.builtin == BuiltinPlaylist.LIKED || playlist.builtin == BuiltinPlaylist.DISLIKED) null else items?.let { playlistProgress(it, state.itemUis.values.count { ui -> ui.status.watched }, state.resume) },
            playlistAbout(summary, length, updated),
        ),
        "playlist",
        events.onSfwOff,
        bar = { bar ->
            Column {
                AppBar(bar.title, onBack = events.onClose, scroll = scroll, container = bar.container) {
                    if (bar.beside && !items.isNullOrEmpty()) PlaylistBarTools(tools) { page.contentsGrid.requestScrollToItem(0) }
                    ViewAction(LayoutScreen.PLAYLIST, state.contentsDensity, width, events.onDensity)
                    bar.actions()
                }
                LoadingBar(state.syncing)
            }
        },
        barScroll = scroll,
        state = page,
        contents = DetailContents(label, { gridLayout(state.contentsDensity, it) }, loading = state.items == null, items = { layout, _ -> playlistRows(PlaylistRows(playlist, state, shown, lit, tools), events, layout, sort = !beside, onPlay) }),
        refreshing = state.syncing,
        onRefresh = if (playlist.synced) events.onSync else null,
    )
}

/** Whose playlist it is and where it comes from. It has no source of its own: its items can come from many, so the gate goes by each item. */
@Composable
private fun playlistIdentity(summary: PlaylistSummary, sources: InstalledSources, length: Long?): DetailIdentity {
    val playlist = summary.playlist
    val nav = LocalShell.current.nav
    val gate = LocalContentGate.current
    // why: the page is not masked for one of its items, so a cover the gate blurs or hides on its row is left out here
    val previews = summary.previews.filter { gate.visibility(it.source, it.contentRating) == ContentVisibility.SHOW }
    val remote = playlist.remoteSource
    val creatorId = playlist.remoteCreatorId
    return DetailIdentity(
        playlistLabel(playlist),
        source = null,
        art = DetailArt.Collage(previews.map { it.thumbnail }, previews.map { it.source }, playlistIcon(playlist.builtin)),
        sourceName = when {
            remote != null -> sourceLabel(remote, sources.installed.orEmpty())
            playlist.smart -> stringResource(Res.string.smart_badge)
            else -> stringResource(Res.string.origin_local)
        },
        creators = if (remote == null) {
            listOf(DetailCreator(stringResource(Res.string.playlists_yours)))
        } else if (creatorId != null) {
            listOf(DetailCreator(playlist.remoteCreatorName ?: creatorId) { nav.openChannel(ChannelRoute(remote, creatorId, playlist.remoteCreatorName, playlist.remoteCreatorAvatar)) })
        } else {
            emptyList()
        },
        summary = listOfNotNull(
            stringResource(CoreRes.string.playlists_count, summary.count),
            length?.let { watchTime(it) },
            playlist.syncedAtMillis?.takeIf { playlist.synced }?.let { stringResource(Res.string.playlists_synced_at, relativeTime(it)) },
        ).joinToString(" · "),
    )
}

/** What the page knows of the playlist beyond its header: how much it holds, its [length] in milliseconds and when it last changed ([updated]). */
@Composable
private fun playlistAbout(summary: PlaylistSummary, length: Long?, updated: Long?): DetailAbout {
    val playlist = summary.playlist
    return DetailAbout(
        facts = listOf(
            // why: "Your playlist" in the header is no name to list as who made it; a fact without a value is not drawn
            DetailFact(DetailFactKind.CREATOR, playlist.remoteCreatorName.orEmpty()),
            DetailFact(DetailFactKind.ITEMS, summary.count.toString()),
            DetailFact(DetailFactKind.DURATION, length?.let { watchTime(it) }.orEmpty()),
            DetailFact(DetailFactKind.UPDATED, updated?.let { relativeTime(it) }.orEmpty()),
        ),
    )
}

@Composable
private fun playlistActions(playlist: Playlist, items: List<PlayItem>?, state: PlaylistsUiState, events: PlaylistPageEvents, tools: DetailAction?, play: (List<PlayItem>) -> Unit): DetailActions {
    val dialog = { d: PlaylistDialog -> { events.onDialog(d) } }
    return DetailActions(
        primary = playlistPrimary(items, state.resume, items?.size, play),
        secondary = playlistSecondary(items, state.resume != null, play) + listOfNotNull(
            DetailAction(stringResource(Res.string.playlists_download_all), Icons.Default.Download, state.toDownload.isNotEmpty(), dialog(PlaylistDialog.Download(playlist))),
            if (playlist.synced) DetailAction(stringResource(Res.string.playlists_sync_now), Icons.Default.Sync, !state.syncing, events.onSync) else null,
            if (playlist.smart) DetailAction(stringResource(Res.string.smart_edit), Icons.Default.Tune) { events.onEditRules(playlist) } else null,
        ),
        overflow = listOfNotNull(
            tools,
            DetailAction(stringResource(Res.string.playlists_clone), Icons.Default.ContentCopy, !items.isNullOrEmpty(), dialog(PlaylistDialog.Clone(playlist))),
            DetailAction(stringResource(Res.string.folders_pick), Icons.Default.Folder, onClick = dialog(PlaylistDialog.PickFolders(playlist))),
            if (playlist.builtin == null && !playlist.synced && !playlist.smart) DetailAction(stringResource(Res.string.playlists_rename), Icons.Default.Edit, onClick = dialog(PlaylistDialog.Rename(playlist))) else null,
            if (playlist.builtin == null) DetailAction(stringResource(Res.string.playlists_delete), Icons.Default.Delete, onClick = dialog(PlaylistDialog.Delete(playlist))) else null,
        ),
    )
}

/** What the page lists of [playlist]: the rows its tools leave ([shown], null until they load) and the key of the one to light. */
private class PlaylistRows(val playlist: Playlist, val state: PlaylistsUiState, val shown: List<PlaylistItem>?, val lit: String?, val tools: PlaylistTools)

/** The entries as the page's search and order leave them, after what a smart playlist's rules no longer match and a failed sync say. */
private fun LazyGridScope.playlistRows(list: PlaylistRows, events: PlaylistPageEvents, layout: GridLayout, sort: Boolean, onPlay: (PlayItem) -> Unit) {
    val state = list.state
    val rows = state.items
    val shown = list.shown.orEmpty()
    val unmatched = rows.orEmpty().count { it.unmatched }
    if (unmatched > 0) {
        item(key = "unmatched", span = { GridItemSpan(maxLineSpan) }) {
            UnmatchedBanner(unmatched, Modifier.padding(layout.inset), events.onRemoveUnmatched)
        }
    }
    state.syncError?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.playlists_sync_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        rows == null -> playlistSkeletons(layout, delayed = true)

        rows.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            GateOrEmpty(state.hiddenBy, events.onSfwOff) {
                EmptyState(Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(Res.string.playlists_empty), Modifier.heightIn(max = 320.dp))
            }
        }

        else -> {
            playlistTools(list.tools, layout, sort)
            if (shown.isEmpty()) item(key = "no-match", span = { GridItemSpan(maxLineSpan) }) { NoListMatches { list.tools.view = list.tools.view.copy(query = "") } }
            items(shown, key = { "${it.entry.source}/${it.entry.itemId}" }, contentType = { "item" }) { PlaylistItemRow(list, it, events, layout, onPlay) }
        }
    }
}

@Composable
private fun LazyGridItemScope.PlaylistItemRow(list: PlaylistRows, row: PlaylistItem, events: PlaylistPageEvents, layout: GridLayout, onPlay: (PlayItem) -> Unit) {
    val e = row.entry
    val playlist = list.playlist
    val itemUis = list.state.itemUis
    val ui = remember(e, itemUis) { itemUis["${e.source}/${e.itemId}"] ?: MediaItemUi(e.toPlayItem()) }
    val stale = row.unmatched
    val staleLabel = stringResource(Res.string.smart_unmatched_badge)
    Box(Modifier.itemMotion(this).then(if (stale) Modifier.semantics { stateDescription = staleLabel } else Modifier)) {
        Box(if (stale) Modifier.alpha(0.45f) else Modifier) {
            PlaylistEntryItem(
                ui,
                events.menu,
                layout,
                lit = ui.item.rowKey == list.lit,
                onPlay,
                // why: a built-in playlist's own toggle in the item menu removes the item
                actions = if (playlist.synced || playlist.builtin != null) {
                    emptyList()
                } else {
                    listOf(ItemAction(stringResource(Res.string.playlists_remove), Icons.Default.Close) { events.onRemove(row) })
                },
            )
        }
        if (stale) UnmatchedBadge(Modifier.align(Alignment.TopStart).padding(Spacing.sm))
    }
}

@Composable
private fun UnmatchedBanner(count: Int, modifier: Modifier, onRemove: () -> Unit) {
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.smart_unmatched, count), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onRemove) { Text(stringResource(Res.string.smart_unmatched_remove)) }
        }
    }
}

@Composable
private fun UnmatchedBadge(modifier: Modifier) {
    Surface(modifier.clearAndSetSemantics {}, MaterialTheme.shapes.small, MaterialTheme.colorScheme.errorContainer, shadowElevation = 1.dp) {
        Text(stringResource(Res.string.smart_unmatched_badge), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}
