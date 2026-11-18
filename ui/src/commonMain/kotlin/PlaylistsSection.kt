package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.Playlist
import io.gitlab.marcosfariasdev.tyba.core.library.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.core.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.deletePlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.playlistEntries
import io.gitlab.marcosfariasdev.tyba.core.library.playlists
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.renamePlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun playlistLabel(p: Playlist): String = when (p.builtin) {
    BuiltinPlaylist.LIKED -> stringResource(Res.string.playlists_liked)
    BuiltinPlaylist.DISLIKED -> stringResource(Res.string.playlists_disliked)
    BuiltinPlaylist.WATCH_LATER -> stringResource(Res.string.playlists_watch_later)
    null -> p.name
}

@Composable
internal fun PlaylistNameDialog(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.playlists_name)) }, singleLine = true)
        },
        confirmButton = { TextButton({ onDismiss(); onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(confirmLabel) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlaylistsSection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, tabs: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    // why: null until the first query answers, so the first frame is a skeleton
    val summaries by remember { library.playlists() }.collectAsState(null)
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Playlist?>(null) }
    var deleting by remember { mutableStateOf<Playlist?>(null) }
    val layout = GridLayout(FeedDensity.LIST, width)

    val id = open
    if (id == null) Column(Modifier.fillMaxSize()) {
        val gridState = rememberLazyGridState()
        ScrollToTopOnReselect(Routes.LIBRARY, gridState)
        AppBar(stringResource(Res.string.nav_library)) {
            BarAction(Icons.Default.Add, stringResource(Res.string.playlists_new), { creating = true }, primary = true)
        }
        tabs()
        val list = summaries
        if (list == null) MediaGrid(layout) { loadingSkeletons(layout) }
        else PlaylistsProtoBody(
            library, list, onPlay,
            ProtoActions({ open = it }, { renaming = it.playlist }, { deleting = it.playlist }, rememberPlayAll(library, onPlay)),
        ) {
            MediaGrid(layout, gridState) {
                items(list, key = { it.playlist.id }) { s ->
                    PlaylistRow(s, { open = s.playlist.id }, { renaming = s.playlist }, { deleting = s.playlist })
                }
            }
        }
    } else {
        val playlist = summaries?.firstOrNull { it.playlist.id == id }?.playlist
        LaunchedEffect(summaries, id) { if (summaries != null && playlist == null) open = null }
        BackHandler { open = null }
        val entries by remember(id) { library.playlistEntries(id) }.collectAsState(null)
        val gridState = rememberLazyGridState()
        ScrollToTopOnReselect(Routes.LIBRARY, gridState)
        Column(Modifier.fillMaxSize()) {
            AppBar(playlist?.let { playlistLabel(it) }.orEmpty(), onBack = { open = null }) {
                IconAction(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), {
                    val all = entries.orEmpty()
                    if (all.isNotEmpty()) scope.launch {
                        all.drop(1).asReversed().forEach { library.playNext(it.toPlayItem()) }
                        onPlay(all.first().toPlayItem())
                    }
                }, enabled = !entries.isNullOrEmpty())
                if (playlist != null && playlist.builtin == null) {
                    IconAction(Icons.Default.Edit, stringResource(Res.string.playlists_rename), { renaming = playlist })
                    IconAction(Icons.Default.Delete, stringResource(Res.string.playlists_delete), { deleting = playlist })
                }
            }
            val current = entries
            when {
                current == null -> MediaGrid(layout) { loadingSkeletons(layout) }
                current.isEmpty() -> EmptyState(Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(Res.string.playlists_empty))
                else -> MediaGrid(layout, gridState) {
                    items(current, key = { "${it.source}/${it.itemId}" }) { e ->
                        val item = remember(e) { e.toPlayItem() }
                        MediaRow(
                            item, { onPlay(item) }, Modifier.animateItem(),
                            actions = listOf(ItemAction(stringResource(Res.string.playlists_remove), Icons.Default.Close) {
                                scope.launch { library.removeFromPlaylist(id, e.source, e.itemId) }
                            }),
                        )
                    }
                }
            }
        }
    }

    if (creating) PlaylistNameDialog(
        stringResource(Res.string.playlists_new), "", stringResource(Res.string.playlists_create),
        { name -> scope.launch { library.createPlaylist(name) } }, { creating = false },
    )
    renaming?.let { p ->
        PlaylistNameDialog(
            stringResource(Res.string.playlists_rename), p.name, stringResource(Res.string.playlists_save),
            { name -> scope.launch { library.renamePlaylist(p.id, name) } }, { renaming = null },
        )
    }
    deleting?.let { p ->
        ConfirmDialog(
            title = stringResource(Res.string.playlists_delete_title, p.name),
            text = stringResource(Res.string.playlists_delete_body),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = { scope.launch { library.deletePlaylist(p.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun PlaylistRow(s: PlaylistSummary, onClick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumb = Modifier.width(Sizes.rowThumbnail)
        if (s.thumbnail != null) Thumbnail(s.thumbnail, ContentType.VIDEO, thumb, shape = MaterialTheme.shapes.medium)
        else Box(
            thumb.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            val icon = when (s.playlist.builtin) {
                BuiltinPlaylist.LIKED -> Icons.Default.ThumbUp
                BuiltinPlaylist.DISLIKED -> Icons.Default.ThumbDown
                BuiltinPlaylist.WATCH_LATER -> Icons.Default.WatchLater
                null -> Icons.AutoMirrored.Filled.PlaylistPlay
            }
            Icon(icon, null, Modifier.fillMaxHeight(0.4f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
        }
        Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xs)) {
            Text(playlistLabel(s.playlist), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(Res.string.playlists_count, s.count),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        if (s.playlist.builtin == null) Box {
            IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(stringResource(Res.string.playlists_rename)) }, { menu = false; onRename() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                DropdownMenuItem({ Text(stringResource(Res.string.playlists_delete)) }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null) })
            }
        }
    }
}
