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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.FolderSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreateFabMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FabClearance
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FabItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistNameDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.nameMasked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playlistLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shownLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shownPreviews
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_download_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_download_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_new_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_create
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.random.Random

/**
 * Library › Playlists (docs/ui.md): the playlists grid with its folders, an open playlist, the dialogs over them and the smart playlist editor. Its state is [viewModel]'s;
 * an item, Play all and Continue play through [onPlay]. A page that opens its own playlists here names them with [key].
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlaylistsScreen(onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar, key: String? = null, viewModel: PlaylistsViewModel = koinViewModel(key = key)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // why: null until the first query answers, so the first frame is a skeleton
    val summaries = state.playlists
    val folders = state.folders
    val d = state.density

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
    val scroll = rememberBarScroll(place = LibraryRoute)
    if (id == null) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().barScroll(scroll)) {
                val gridState = rememberLazyGridState()
                ScrollToTopOnReselect(LibraryRoute, gridState)
                AppBar(bar.title, bar.onBack, scroll = scroll) {
                    ViewAction(LayoutScreen.PLAYLISTS, d, width, viewModel::setDensity)
                }
                val picked = folders.firstOrNull { it.folder.id == state.folder }
                if (folders.isNotEmpty()) {
                    FolderChips(folders, picked, viewModel::pickFolder, { viewModel.showDialog(PlaylistDialog.RenameFolder(it)) }, { viewModel.showDialog(PlaylistDialog.DeleteFolder(it)) })
                }
                val list = summaries?.let { all -> picked?.let { f -> all.filter { it.playlist.id in f.playlistIds } } ?: all }
                val skeletonShown = rememberSkeletonDelay()
                PlaylistGrid(gridState, LayoutScreen.PLAYLISTS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)) {
                    if (list == null) {
                        items(6, key = { "skeleton$it" }, contentType = { "skeleton" }) {
                            if (skeletonShown.value) {
                                if (d.list) CollectionRowSkeleton() else CollectionCardSkeleton()
                            }
                        }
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
                    FabItem(stringResource(CoreRes.string.playlists_new), Icons.AutoMirrored.Filled.PlaylistPlay) { viewModel.showDialog(PlaylistDialog.Create) },
                    FabItem(stringResource(Res.string.smart_new), Icons.Default.AutoAwesome) { viewModel.editSmart(SmartTarget.New) },
                    FabItem(stringResource(Res.string.folders_new), Icons.Default.Folder) { viewModel.showDialog(PlaylistDialog.CreateFolder) },
                    FabItem(stringResource(Res.string.playlists_import), Icons.Default.Link) { viewModel.showDialog(PlaylistDialog.Import) },
                ),
            )
        }
    } else {
        summaries?.firstOrNull { it.playlist.id == id }?.let { open ->
            // why: another playlist (a copy just made) is another page, with a tab and a scroll of its own
            key(id) { LibraryPlaylistPage(open, state, remember(viewModel, id) { viewModel.pageEvents(id) }, width, onPlay) }
        }
    }

    // why: the dialog PlaylistsUiState.dialog names, over either page
    val close = { viewModel.showDialog(null) }
    val masked = summaries.orEmpty().filter { it.nameMasked() }.mapTo(HashSet()) { it.playlist.id }
    when (val dialog = state.dialog) {
        null -> Unit

        is PlaylistDialog.Clone -> PlaylistNameDialog(
            stringResource(Res.string.playlists_clone),
            // why: the copy takes the name in the field, which dots would become
            if (dialog.playlist.id in masked) "" else stringResource(Res.string.playlists_clone_name, playlistLabel(dialog.playlist)),
            stringResource(CoreRes.string.playlists_create),
            Icons.Default.Add,
            { name -> viewModel.clone(dialog.playlist, name) },
            close,
        )

        PlaylistDialog.Import -> ImportPlaylistDialog(viewModel::importLink, onAdded = viewModel::open, onDismiss = close)

        PlaylistDialog.Create -> PlaylistNameDialog(
            stringResource(CoreRes.string.playlists_new),
            "",
            stringResource(CoreRes.string.playlists_create),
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

        is PlaylistDialog.Download -> ConfirmDialog(
            title = pluralStringResource(Res.plurals.playlists_download_title, state.toDownload.size, state.toDownload.size),
            text = stringResource(Res.string.playlists_download_body),
            confirmLabel = stringResource(CoreRes.string.dlmenu_download),
            onConfirm = viewModel::downloadAll,
            onDismiss = close,
        )

        is PlaylistDialog.PickFolders -> FoldersDialog(
            dialog.playlist,
            dialog.playlist.id in masked,
            state.folders,
            { f, on -> viewModel.setInFolder(f, dialog.playlist, on) },
            { name -> viewModel.createFolderFor(dialog.playlist, name) },
            close,
        )

        PlaylistDialog.CreateFolder -> PlaylistNameDialog(
            stringResource(Res.string.folders_new),
            "",
            stringResource(CoreRes.string.playlists_create),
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
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = { viewModel.deleteFolder(dialog.folder) },
            onDismiss = close,
        )

        is PlaylistDialog.Delete -> ConfirmDialog(
            title = stringResource(Res.string.playlists_delete_title, if (dialog.playlist.id in masked) dialog.playlist.name.masked() else dialog.playlist.name),
            text = stringResource(Res.string.playlists_delete_body),
            confirmLabel = stringResource(CoreRes.string.common_delete),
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
        s.shownLabel(),
        playlistLine(s),
        playlistDescription(s),
        onClick,
        right.testTag("playlist-card"),
        art = { PlaylistArt(s, sources, it) },
        trailing = { PlaylistMenu(s.playlist, menu, it) },
        blurred = s.nameMasked(),
    )
}

@Composable
private fun PlaylistRow(s: PlaylistSummary, sources: InstalledSources, onClick: () -> Unit, menu: PlaylistMenuActions) = ContextMenuBox({ PlaylistMenuItems(s.playlist, menu, it) }) { right ->
    CollectionRow(
        s.shownLabel(),
        playlistLine(s),
        playlistDescription(s),
        onClick,
        right.testTag("playlist-row"),
        art = { PlaylistArt(s, sources, it) },
        trailing = { PlaylistMenu(s.playlist, menu, it) },
        blurred = s.nameMasked(),
    )
}

/** A card of the playlists grid: [art] at 16:9, a title, one line and an optional [trailing] button; [description] is what a screen reader says. [blurred] blurs the title, which the caller has masked. */
@Composable
internal fun CollectionCard(
    title: String,
    line: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable (Modifier) -> Unit,
    trailing: (@Composable (Modifier) -> Unit)? = null,
    blurred: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
            .clickable(interaction, LocalIndication.current, onClick = onClick).collectionSemantics(description).padding(Spacing.sm),
    ) {
        art(Modifier.fillMaxWidth().clearAndSetSemantics {}.aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.large))
        Row(Modifier.padding(top = Spacing.sm)) {
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                Text(title, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** Measures like [CollectionCard]: its 16:9 art, title and line, and the trailing menu slot. */
@Composable
fun CollectionCardSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    Column(modifier.testTag("collection-card-skeleton").clearAndSetSemantics {}.padding(Spacing.sm)) {
        ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.fillMaxWidth(), CardShape.LANDSCAPE.aspect)
        Row(Modifier.padding(top = Spacing.sm)) {
            Column(Modifier.weight(1f)) {
                SkeletonLines(type.titleMedium, Modifier, 1f)
                SkeletonLines(type.bodySmall, Modifier, 0.6f)
            }
            Box(Modifier.padding(start = Spacing.xs).size(width = 24.dp, height = 24.dp), contentAlignment = Alignment.Center) {
                SkeletonBlock(Modifier.requiredSize(40.dp), CircleShape)
            }
        }
    }
}

/** Measures like [CollectionRow]: the list item with its 16:9 art, title and line, and the trailing menu slot. */
@Composable
fun CollectionRowSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    ListItem(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.testTag("collection-row-skeleton").clearAndSetSemantics {}.padding(horizontal = (LocalGridMargin.current - Spacing.lg).coerceAtLeast(0.dp)),
        supportingContent = { SkeletonLines(type.bodySmall, Modifier, 0.6f) },
        leadingContent = { ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.width(Sizes.rowThumbnail), CardShape.LANDSCAPE.aspect) },
        trailingContent = { ListItemActions(Modifier.offset(x = Spacing.md)) { SkeletonBlock(Modifier.minimumInteractiveComponentSize().size(40.dp), CircleShape) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    ) { SkeletonLines(type.titleMedium, Modifier, 1f) }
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
    blurred: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClick = onClick).collectionSemantics(description)) {
        ListItem(
            // why: Material puts the words of a tall row at its top, and beside a cover they belong at its middle
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = (LocalGridMargin.current - Spacing.lg).coerceAtLeast(0.dp)),
            supportingContent = { Text(line, Modifier.clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { art(Modifier.width(Sizes.rowThumbnail).clearAndSetSemantics {}.aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.medium)) },
            // why: the trailing button's own 12dp inset completes the end gutter, so it shifts out of the item's 16dp end padding
            trailingContent = trailing?.let { t -> { ListItemActions(Modifier.offset(x = Spacing.md)) { t(Modifier) } } },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(title, Modifier.clearAndSetSemantics {}.sfwBlur(blurred), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

private fun Modifier.collectionSemantics(description: String): Modifier = semantics(mergeDescendants = true) {
    contentDescription = description
    role = Role.Button
}

@Composable
private fun playlistDescription(s: PlaylistSummary): String = "${if (s.nameMasked()) stringResource(CoreRes.string.sfw_blurred) else playlistLabel(s.playlist)}, ${stringResource(CoreRes.string.playlists_count, s.count)}"

@Composable
private fun playlistLine(s: PlaylistSummary): String {
    val creators = s.shownPreviews().mapNotNull { it.creatorName }.distinct()
    val line = if (creators.isEmpty()) stringResource(CoreRes.string.playlists_count, s.count) else creators.joinToString(" · ")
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
    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), { menu = true }, modifier, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun FoldersDialog(p: Playlist, masked: Boolean, folders: List<FolderSummary>, onToggle: (Long, Boolean) -> Unit, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.folders_pick_title, playlistLabel(p).let { if (masked) it.masked() else it })) },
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
                    VoiceTextField(name, { name = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.folders_new)) }, singleLine = true)
                    IconAction(Icons.Default.Add, stringResource(CoreRes.string.playlists_create), {
                        onCreate(name.trim())
                        name = ""
                    }, enabled = name.isNotBlank())
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.playlists_done), Icons.Default.Check, onDismiss) },
    )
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

internal fun playlistIcon(b: BuiltinPlaylist?): ImageVector = when (b) {
    BuiltinPlaylist.LIKED -> Icons.Default.ThumbUp
    BuiltinPlaylist.DISLIKED -> Icons.Default.ThumbDown
    BuiltinPlaylist.WATCH_LATER -> Icons.Default.WatchLater
    null -> Icons.AutoMirrored.Filled.PlaylistPlay
}

@Composable
private fun PlaylistMosaic(s: PlaylistSummary) {
    val previews = s.shownPreviews()
    Mosaic(previews.map { it.thumbnail }, playlistIcon(s.playlist.builtin), Modifier.fillMaxSize(), previews.map { it.source })
}
