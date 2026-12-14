package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FolderSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SYNC_ON_OPEN_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.CreateFabMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.FabClearance
import io.gitlab.marcosfariasdev.tyba.sharedui.FabItem
import io.gitlab.marcosfariasdev.tyba.sharedui.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaCard
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.OriginChips
import io.gitlab.marcosfariasdev.tyba.sharedui.OriginKind
import io.gitlab.marcosfariasdev.tyba.sharedui.PlaylistHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.PlaylistOrigin
import io.gitlab.marcosfariasdev.tyba.sharedui.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.SkeletonCard
import io.gitlab.marcosfariasdev.tyba.sharedui.SkeletonRow
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.SyncedBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.origin
import io.gitlab.marcosfariasdev.tyba.sharedui.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.itemMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_options
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_pick_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.folders_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_clone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_clone_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_create
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_new_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_play_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_sync_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_sync_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_watch_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_unmatched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_unmatched_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_unmatched_remove
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.random.Random

@Composable
internal fun playlistLabel(p: Playlist): String = when (p.builtin) {
    BuiltinPlaylist.LIKED -> stringResource(Res.string.playlists_liked)
    BuiltinPlaylist.DISLIKED -> stringResource(Res.string.playlists_disliked)
    BuiltinPlaylist.WATCH_LATER -> stringResource(Res.string.playlists_watch_later)
    null -> p.name
}

@Composable
internal fun PlaylistNameDialog(title: String, initial: String, confirmLabel: String, icon: ImageVector, onConfirm: (String) -> Unit, onDismiss: () -> Unit, label: String = stringResource(Res.string.playlists_name)) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
        },
        confirmButton = {
            ConfirmButton(confirmLabel, icon, {
                onDismiss()
                onConfirm(name.trim())
            }, enabled = name.isNotBlank())
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/**
 * Library › Playlists (docs/ui.md): the playlists grid with its folders, an open playlist, the dialogs over them and the smart playlist editor. Its state is [viewModel]'s;
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlaylistsScreen(onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar, viewModel: PlaylistsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsState()
    // why: null until the first query answers, so the first frame is a skeleton
    val summaries = state.playlists
    val folders = state.folders
    val scope = rememberCoroutineScope()
    val player = LocalPlayerUi.current
    val d = state.density
    val contentsDensity = state.contentsDensity
    val layout = gridLayout(contentsDensity, width)

    state.smart?.let { target ->
        val playlist = (target as? SmartTarget.Edit)?.playlist
        // why: Koin keeps a ViewModel under its key until the owner is cleared, so each opening of the editor takes a key of its own and starts from its
        // playlist and not from the last draft. The key is saved, so a restored editor finds its draft again
        val session = rememberSaveable { Random.nextLong() }
        val editor: SmartPlaylistEditorViewModel = koinViewModel(key = "smart-editor-$session", parameters = smartEditorParameters(playlist))
        SmartPlaylistEditor(playlist, onBack = { viewModel.editSmart(null) }, onDone = viewModel::smartDone, viewModel = editor)
        return
    }
    val id = state.open
    val scroll = rememberBarScroll()
    if (id == null) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().barScroll(scroll)) {
                val gridState = rememberLazyGridState()
                ScrollToTopOnReselect(Routes.LIBRARY, gridState)
                AppBar(bar.title, bar.onBack, scroll = scroll) {
                    ViewAction(LayoutScreen.PLAYLISTS, d, width, viewModel::setDensity)
                }
                val picked = folders.firstOrNull { it.folder.id == state.folder }
                if (folders.isNotEmpty()) {
                    FolderChips(folders, picked, viewModel::pickFolder, { viewModel.showDialog(PlaylistDialog.RenameFolder(it)) }, { viewModel.showDialog(PlaylistDialog.DeleteFolder(it)) })
                }
                val list = summaries?.let { all -> picked?.let { f -> all.filter { it.playlist.id in f.playlistIds } } ?: all }
                PlaylistGrid(gridState, LayoutScreen.PLAYLISTS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)) {
                    if (list == null) {
                        items(6, key = { "skeleton$it" }, contentType = { "skeleton" }) { if (d.list) SkeletonRow() else SkeletonCard() }
                    } else if (list.isEmpty() && picked != null) {
                        item(key = "empty-folder", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(Icons.Default.Folder, stringResource(Res.string.folders_empty), Modifier.heightIn(max = 320.dp))
                        }
                    } else {
                        items(list, key = { it.playlist.id }) { s ->
                            val menu = PlaylistMenuActions(
                                { viewModel.showDialog(PlaylistDialog.PickFolders(s.playlist)) },
                                { viewModel.showDialog(PlaylistDialog.Rename(s.playlist)) },
                                { viewModel.showDialog(PlaylistDialog.Delete(s.playlist)) },
                            )
                            if (d.list) {
                                PlaylistRow(s, state.sources, { viewModel.open(s.playlist.id) }, menu)
                            } else {
                                PlaylistCard(s, state.sources, { viewModel.open(s.playlist.id) }, menu)
                            }
                        }
                    }
                }
            }
            CreateFabMenu(
                stringResource(Res.string.playlists_new_menu),
                listOf(
                    FabItem(stringResource(Res.string.playlists_new), Icons.AutoMirrored.Filled.PlaylistPlay) { viewModel.showDialog(PlaylistDialog.Create) },
                    FabItem(stringResource(Res.string.smart_new), Icons.Default.AutoAwesome) { viewModel.editSmart(SmartTarget.New) },
                    FabItem(stringResource(Res.string.folders_new), Icons.Default.Folder) { viewModel.showDialog(PlaylistDialog.CreateFolder) },
                    FabItem(stringResource(Res.string.playlists_import), Icons.Default.Link) { viewModel.showDialog(PlaylistDialog.Import) },
                ),
            )
        }
    } else {
        val summary = summaries?.firstOrNull { it.playlist.id == id }
        val playlist = summary?.playlist
        BackHandler { viewModel.open(null) }
        val items = state.items
        val entries = remember(items) { items?.map { it.entry } }
        val gridState = rememberLazyGridState()
        ScrollToTopOnReselect(Routes.LIBRARY, gridState)
        val syncing = state.syncing
        val synced = playlist?.synced == true
        val unmatchedCount = remember(items) { items.orEmpty().count { it.unmatched } }
        DisposableEffect(id, synced) {
            val at = playlist?.syncedAtMillis
            if (synced && (at == null || System.currentTimeMillis() - at >= SYNC_ON_OPEN_MILLIS)) viewModel.sync()
            onDispose {}
        }
        val play: (Boolean) -> Unit = { shuffle ->
            val all = entries.orEmpty().map { it.toPlayItem() }
            if (all.isNotEmpty()) scope.launch { playAll(player, if (shuffle) all.shuffled() else all) }
        }
        Column(Modifier.fillMaxSize()) {
            AppBar(playlist?.let { playlistLabel(it) }.orEmpty(), onBack = { viewModel.open(null) }) {
                ViewAction(LayoutScreen.PLAYLIST, contentsDensity, width, viewModel::setContentsDensity)
            }
            if (syncing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val current = items
            RefreshBox(syncing, viewModel::sync, enabled = synced) {
                MediaGrid(layout, gridState) {
                    if (summary != null) {
                        item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                            val p = summary.playlist
                            val lines = listOf(stringResource(Res.string.playlists_count, summary.count))
                            val origin = PlaylistOrigin(
                                if (p.synced) OriginKind.SYNCED else OriginKind.LOCAL,
                                p.remoteSource,
                                p.syncedAtMillis,
                                p.remoteCreatorId?.let { cid -> p.remoteSource?.let { ChannelRoute(it, cid, p.remoteCreatorName, p.remoteCreatorAvatar) } },
                            )
                            PlaylistHeader(playlistLabel(p), summary.previews.map { it.thumbnail }, lines, layout.inset, width, playlistIcon(p.builtin), chips = { OriginChips(origin, state.sources) }) {
                                val any = !current.isNullOrEmpty()
                                HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY, any)
                                HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL, any)
                                if (p.synced) HeaderButton(Icons.Default.Sync, stringResource(Res.string.playlists_sync_now), viewModel::sync, enabled = !syncing)
                                if (p.smart) HeaderButton(Icons.Default.Tune, stringResource(Res.string.smart_edit), { viewModel.editSmart(SmartTarget.Edit(p)) })
                                HeaderButton(Icons.Default.ContentCopy, stringResource(Res.string.playlists_clone), { viewModel.showDialog(PlaylistDialog.Clone(p)) }, enabled = any)
                                HeaderButton(Icons.Default.Folder, stringResource(Res.string.folders_pick), { viewModel.showDialog(PlaylistDialog.PickFolders(p)) })
                                if (p.builtin == null) {
                                    if (!p.synced && !p.smart) HeaderButton(Icons.Default.Edit, stringResource(Res.string.playlists_rename), { viewModel.showDialog(PlaylistDialog.Rename(p)) })
                                    HeaderButton(Icons.Default.Delete, stringResource(Res.string.playlists_delete), { viewModel.showDialog(PlaylistDialog.Delete(p)) })
                                }
                            }
                        }
                    }
                    if (unmatchedCount > 0) {
                        item(key = "unmatched", span = { GridItemSpan(maxLineSpan) }) {
                            UnmatchedBanner(unmatchedCount, Modifier.padding(layout.inset)) { viewModel.removeUnmatched(id) }
                        }
                    }
                    state.syncError?.let { msg ->
                        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                            Text(stringResource(Res.string.playlists_sync_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    when {
                        current == null -> loadingSkeletons(layout)

                        current.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            GateOrEmpty(state.hiddenBy, viewModel::turnSfwOff) {
                                EmptyState(Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(Res.string.playlists_empty), Modifier.heightIn(max = 320.dp))
                            }
                        }

                        else -> items(current, key = { "${it.entry.source}/${it.entry.itemId}" }) { row ->
                            val e = row.entry
                            val ui = remember(e, state.itemUis) { state.itemUis["${e.source}/${e.itemId}"] ?: MediaItemUi(e.toPlayItem()) }
                            val item = ui.item
                            val stale = row.unmatched
                            val staleLabel = stringResource(Res.string.smart_unmatched_badge)
                            Box(Modifier.itemMotion(this).then(if (stale) Modifier.semantics { stateDescription = staleLabel } else Modifier)) {
                                Box(if (stale) Modifier.alpha(0.45f) else Modifier) {
                                    MediaEntry(
                                        ui,
                                        viewModel.menu,
                                        { onPlay(item) },
                                        layout,
                                        // why: a built-in playlist's own toggle in the item menu removes the item
                                        actions = if (synced || playlist?.builtin != null) {
                                            emptyList()
                                        } else {
                                            listOf(
                                                ItemAction(stringResource(Res.string.playlists_remove), Icons.Default.Close) { viewModel.removeItem(id, e.source, e.itemId) },
                                            )
                                        },
                                    )
                                }
                                if (stale) UnmatchedBadge(Modifier.align(Alignment.TopStart).padding(Spacing.sm))
                            }
                        }
                    }
                }
            }
        }
    }

    // why: the dialog PlaylistsUiState.dialog names, over either page
    val close = { viewModel.showDialog(null) }
    when (val dialog = state.dialog) {
        null -> Unit

        is PlaylistDialog.Clone -> PlaylistNameDialog(
            stringResource(Res.string.playlists_clone),
            stringResource(Res.string.playlists_clone_name, playlistLabel(dialog.playlist)),
            stringResource(Res.string.playlists_create),
            Icons.Default.Add,
            { name -> viewModel.clone(dialog.playlist, name) },
            close,
        )

        PlaylistDialog.Import -> ImportPlaylistDialog(viewModel::importLink, onAdded = viewModel::open, onDismiss = close)

        PlaylistDialog.Create -> PlaylistNameDialog(
            stringResource(Res.string.playlists_new),
            "",
            stringResource(Res.string.playlists_create),
            Icons.Default.Add,
            viewModel::create,
            close,
        )

        is PlaylistDialog.Rename -> PlaylistNameDialog(
            stringResource(Res.string.playlists_rename),
            dialog.playlist.name,
            stringResource(Res.string.playlists_save),
            Icons.Default.Check,
            { name -> viewModel.rename(dialog.playlist, name) },
            close,
        )

        is PlaylistDialog.PickFolders -> FoldersDialog(
            dialog.playlist,
            state.folders,
            { f, on -> viewModel.setInFolder(f, dialog.playlist, on) },
            { name -> viewModel.createFolderFor(dialog.playlist, name) },
            close,
        )

        PlaylistDialog.CreateFolder -> PlaylistNameDialog(
            stringResource(Res.string.folders_new),
            "",
            stringResource(Res.string.playlists_create),
            Icons.Default.Add,
            viewModel::createFolder,
            close,
        )

        is PlaylistDialog.RenameFolder -> PlaylistNameDialog(
            stringResource(Res.string.folders_rename),
            dialog.folder.name,
            stringResource(Res.string.playlists_save),
            Icons.Default.Check,
            { name -> viewModel.renameFolder(dialog.folder, name) },
            close,
        )

        is PlaylistDialog.DeleteFolder -> ConfirmDialog(
            title = stringResource(Res.string.folders_delete_title, dialog.folder.name),
            text = stringResource(Res.string.folders_delete_body),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = { viewModel.deleteFolder(dialog.folder) },
            onDismiss = close,
        )

        is PlaylistDialog.Delete -> ConfirmDialog(
            title = stringResource(Res.string.playlists_delete_title, dialog.playlist.name),
            text = stringResource(Res.string.playlists_delete_body),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = { viewModel.delete(dialog.playlist) },
            onDismiss = close,
        )
    }
}

// why: unlike media lists the grid is not capped, so on a wide window playlists fill the width instead of a centred strip
@Composable
internal fun PlaylistGrid(state: LazyGridState, columns: Int, content: LazyGridScope.() -> Unit) {
    val edge = maxOf(0.dp, LocalGridMargin.current - Spacing.sm)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize(),
            state,
            contentPadding = PaddingValues(start = edge, end = edge, bottom = FabClearance),
            content = content,
        )
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun PlaylistCard(s: PlaylistSummary, sources: InstalledSources, onClick: () -> Unit, menu: PlaylistMenuActions) = ContextMenuBox({ PlaylistMenuItems(s.playlist, menu, it) }) { right ->
    CollectionCard(
        playlistLabel(s.playlist),
        playlistLine(s),
        playlistDescription(s),
        onClick,
        right.testTag("playlist-card"),
        art = { PlaylistArt(s, sources, it) },
        trailing = { PlaylistMenu(s.playlist, menu, it) },
    )
}

@Composable
private fun PlaylistRow(s: PlaylistSummary, sources: InstalledSources, onClick: () -> Unit, menu: PlaylistMenuActions) = ContextMenuBox({ PlaylistMenuItems(s.playlist, menu, it) }) { right ->
    CollectionRow(
        playlistLabel(s.playlist),
        playlistLine(s),
        playlistDescription(s),
        onClick,
        right.testTag("playlist-row"),
        art = { PlaylistArt(s, sources, it) },
        trailing = { PlaylistMenu(s.playlist, menu, it) },
    )
}

/** A card of the playlists grid: [art] at 16:9, a title, one line and an optional [trailing] button; [description] is what a screen reader says. */
@Composable
internal fun CollectionCard(
    title: String,
    line: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable (Modifier) -> Unit,
    trailing: (@Composable (Modifier) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
            .clickable(interaction, LocalIndication.current, onClick = onClick).collectionSemantics(description).padding(Spacing.sm),
    ) {
        art(Modifier.fillMaxWidth().clearAndSetSemantics {}.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large))
        Row(Modifier.padding(top = Spacing.sm)) {
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // why: the slot is one title line tall so the 40dp button lines up with the title without stretching the card, as in MediaCard
            if (trailing != null) {
                Box(Modifier.padding(start = Spacing.xs).size(width = 24.dp, height = 24.dp), contentAlignment = Alignment.Center) {
                    trailing(Modifier.requiredSize(40.dp))
                }
            }
        }
    }
}

/** The list form of [CollectionCard]. */
@Composable
internal fun CollectionRow(
    title: String,
    line: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable (Modifier) -> Unit,
    trailing: (@Composable (Modifier) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClick = onClick).collectionSemantics(description)) {
        ListItem(
            headlineContent = { Text(title, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.padding(horizontal = (LocalGridMargin.current - Spacing.lg).coerceAtLeast(0.dp)),
            supportingContent = { Text(line, Modifier.clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { art(Modifier.width(Sizes.rowThumbnail).clearAndSetSemantics {}.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)) },
            // why: the trailing button's own 12dp inset completes the end gutter, so it shifts out of the item's 16dp end padding
            trailingContent = trailing?.let { t -> { Box(Modifier.offset(x = Spacing.md)) { t(Modifier) } } },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

private fun Modifier.collectionSemantics(description: String): Modifier = semantics(mergeDescendants = true) {
    contentDescription = description
    role = Role.Button
}

@Composable
private fun playlistDescription(s: PlaylistSummary): String = "${playlistLabel(s.playlist)}, ${stringResource(Res.string.playlists_count, s.count)}"

@Composable
private fun playlistLine(s: PlaylistSummary): String {
    val creators = s.previews.mapNotNull { it.creatorName }.distinct()
    val line = if (creators.isEmpty()) stringResource(Res.string.playlists_count, s.count) else creators.joinToString(" · ")
    return when {
        s.playlist.synced -> stringResource(Res.string.playlists_synced) + " · " + line
        s.playlist.smart -> stringResource(Res.string.smart_badge) + " · " + line
        else -> line
    }
}

private class PlaylistMenuActions(val folders: () -> Unit, val rename: () -> Unit, val delete: () -> Unit)

@Composable
private fun PlaylistMenu(p: Playlist, actions: PlaylistMenuActions, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, modifier, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    DropdownMenu(menu, { menu = false }) { PlaylistMenuItems(p, actions) { menu = false } }
}

/** The playlist's actions, in the overflow menu and in the right-click menu. */
@Composable
private fun PlaylistMenuItems(p: Playlist, actions: PlaylistMenuActions, close: () -> Unit) {
    DropdownMenuItem({ Text(stringResource(Res.string.folders_pick)) }, {
        close()
        actions.folders()
    }, leadingIcon = { Icon(Icons.Default.Folder, null) })
    if (p.builtin == null) {
        if (!p.synced) {
            DropdownMenuItem({ Text(stringResource(Res.string.playlists_rename)) }, {
                close()
                actions.rename()
            }, leadingIcon = { Icon(Icons.Default.Edit, null) })
        }
        DropdownMenuItem({ Text(stringResource(Res.string.playlists_delete)) }, {
            close()
            actions.delete()
        }, leadingIcon = { Icon(Icons.Default.Delete, null) })
    }
}

/** "All" plus one chip per folder; the picked folder's chip has a menu to rename or delete it. */
@Composable
private fun FolderChips(folders: List<FolderSummary>, picked: FolderSummary?, onPick: (Long?) -> Unit, onRename: (PlaylistFolder) -> Unit, onDelete: (PlaylistFolder) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(picked == null, { onPick(null) }, { Text(stringResource(Res.string.folders_all)) })
        for (f in folders) {
            val on = f.folder.id == picked?.folder?.id
            FilterChip(on, { onPick(if (on) null else f.folder.id) }, { Text("${f.folder.name} · ${f.playlistIds.size}") }, leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(18.dp)) })
        }
        if (picked != null) {
            Box {
                var menu by remember { mutableStateOf(false) }
                IconAction(Icons.Default.MoreVert, stringResource(Res.string.folders_options), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(Res.string.folders_rename)) }, {
                        menu = false
                        onRename(picked.folder)
                    }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                    DropdownMenuItem({ Text(stringResource(Res.string.folders_delete)) }, {
                        menu = false
                        onDelete(picked.folder)
                    }, leadingIcon = { Icon(Icons.Default.Delete, null) })
                }
            }
        }
    }
}

/** Ticks the folders [p] is in; a new folder typed at the bottom is created with [p] in it. */
@Composable
private fun FoldersDialog(p: Playlist, folders: List<FolderSummary>, onToggle: (Long, Boolean) -> Unit, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.folders_pick_title, playlistLabel(p))) },
        text = {
            Column {
                if (folders.isEmpty()) Text(stringResource(Res.string.folders_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (f in folders) {
                    val on = p.id in f.playlistIds
                    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { onToggle(f.folder.id, it) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, null)
                        Text(f.folder.name, Modifier.padding(start = Spacing.sm), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.folders_new)) }, singleLine = true)
                    IconAction(Icons.Default.Add, stringResource(Res.string.playlists_create), {
                        onCreate(name.trim())
                        name = ""
                    }, enabled = name.isNotBlank())
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.playlists_done), Icons.Default.Check, onDismiss) },
    )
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
        Text(stringResource(Res.string.smart_unmatched_badge), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/** The mosaic with its count badge. */
@Composable
private fun PlaylistArt(s: PlaylistSummary, sources: InstalledSources, modifier: Modifier) = Box(modifier) {
    PlaylistMosaic(s)
    if (s.playlist.synced) SyncedBadge(s.playlist.remoteSource, s.playlist.remoteSource?.let { sources.extensionIcons[it] }, Modifier.align(Alignment.TopStart))
    if (s.playlist.smart) Badge(Alignment.TopStart) { BadgeIcon(Icons.Default.AutoAwesome, stringResource(Res.string.smart_badge)) }
    Badge(Alignment.BottomEnd) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            BadgeIcon(Icons.AutoMirrored.Filled.PlaylistPlay, null)
            Text("${s.count}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
        }
    }
}

/** One image fills the art; from three on, the first takes two thirds and the next two stack beside it. Empty: [emptyIcon] on a plain surface. */
@Composable
internal fun Mosaic(thumbnails: List<String?>, emptyIcon: ImageVector, modifier: Modifier = Modifier) {
    val p = thumbnails
    val gap = 2.dp
    Box(modifier) {
        when {
            p.isEmpty() -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                Icon(emptyIcon, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
            }

            p.size < PREVIEW_COUNT -> MosaicTile(p[0], Modifier.fillMaxSize())

            else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                MosaicTile(p[0], Modifier.weight(2f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    MosaicTile(p[1], Modifier.weight(1f).fillMaxWidth())
                    MosaicTile(p[2], Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

private fun playlistIcon(b: BuiltinPlaylist?): ImageVector = when (b) {
    BuiltinPlaylist.LIKED -> Icons.Default.ThumbUp
    BuiltinPlaylist.DISLIKED -> Icons.Default.ThumbDown
    BuiltinPlaylist.WATCH_LATER -> Icons.Default.WatchLater
    null -> Icons.AutoMirrored.Filled.PlaylistPlay
}

@Composable
private fun PlaylistMosaic(s: PlaylistSummary) = Mosaic(
    s.previews.map { it.thumbnail },
    playlistIcon(s.playlist.builtin),
    Modifier.fillMaxSize(),
)

@Composable
private fun MosaicTile(thumbnail: String?, modifier: Modifier) = Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
    if (thumbnail != null) {
        AsyncImage(thumbnail, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
    } else {
        Icon(Icons.Default.PlayArrow, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
    }
}
