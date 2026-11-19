package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.PREVIEW_COUNT
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.columnsFor
import io.gitlab.marcosfariasdev.tyba.core.library.density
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.LinearWavyProgressIndicator
import io.gitlab.marcosfariasdev.tyba.core.library.SYNC_ON_OPEN_MILLIS
import io.gitlab.marcosfariasdev.tyba.core.library.clonePlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.syncPlaylist
import kotlinx.coroutines.CancellationException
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
    var cloning by remember { mutableStateOf<Playlist?>(null) }
    var importing by remember { mutableStateOf(false) }
    val density by remember { library.density(LayoutScreen.PLAYLISTS) }.collectAsState(null)
    val d = density ?: LayoutScreen.PLAYLISTS.default
    val contentsDensity by remember { library.density(LayoutScreen.PLAYLIST) }.collectAsState(null)
    val layout = GridLayout(contentsDensity ?: LayoutScreen.PLAYLIST.default, width)

    val id = open
    if (id == null) Column(Modifier.fillMaxSize()) {
        val gridState = rememberLazyGridState()
        ScrollToTopOnReselect(Routes.LIBRARY, gridState)
        AppBar(stringResource(Res.string.nav_library)) {
            LayoutAction(library, LayoutScreen.PLAYLISTS, density, width)
            BarAction(Icons.Default.Link, stringResource(Res.string.playlists_import), { importing = true })
            BarAction(Icons.Default.Add, stringResource(Res.string.playlists_new), { creating = true }, primary = true)
        }
        tabs()
        val list = summaries
        PlaylistGrid(gridState, LayoutScreen.PLAYLISTS.columnsFor(d, width.value.toInt())) {
            if (list == null) items(6, key = { "skeleton$it" }, contentType = { "skeleton" }) { if (d.list) SkeletonRow() else SkeletonCard() }
            else items(list, key = { it.playlist.id }) { s ->
                if (d.list) PlaylistRow(library, s, { open = s.playlist.id }, { renaming = s.playlist }, { deleting = s.playlist })
                else PlaylistCard(library, s, { open = s.playlist.id }, { renaming = s.playlist }, { deleting = s.playlist })
            }
        }
    } else {
        val summary = summaries?.firstOrNull { it.playlist.id == id }
        val playlist = summary?.playlist
        LaunchedEffect(summaries, id) { if (summaries != null && playlist == null) open = null }
        BackHandler { open = null }
        val entries by remember(id) { library.playlistEntries(id) }.collectAsState(null)
        val gridState = rememberLazyGridState()
        ScrollToTopOnReselect(Routes.LIBRARY, gridState)
        var syncing by remember(id) { mutableStateOf(false) }
        var syncError by remember(id) { mutableStateOf<String?>(null) }
        val sync: () -> Unit = {
            if (!syncing) scope.launch {
                syncing = true
                syncError = null
                try {
                    library.syncPlaylist(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    syncError = e.shortMessage()
                } finally {
                    syncing = false
                }
            }
        }
        val synced = playlist?.synced == true
        LaunchedEffect(id, synced) {
            val at = playlist?.syncedAtMillis
            if (synced && (at == null || System.currentTimeMillis() - at >= SYNC_ON_OPEN_MILLIS)) sync()
        }
        val play: (Boolean) -> Unit = { shuffle ->
            val all = entries.orEmpty().map { it.toPlayItem() }
            if (all.isNotEmpty()) scope.launch { playAll(library, if (shuffle) all.shuffled() else all, onPlay) }
        }
        Column(Modifier.fillMaxSize()) {
            AppBar(playlist?.let { playlistLabel(it) }.orEmpty(), onBack = { open = null }) {
                LayoutAction(library, LayoutScreen.PLAYLIST, contentsDensity, width)
            }
            if (syncing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val current = entries
            MediaGrid(layout, gridState) {
                if (summary != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    val p = summary.playlist
                    val lines = listOf(stringResource(Res.string.playlists_count, summary.count))
                    val origin = PlaylistOrigin(
                        if (p.synced) OriginKind.SYNCED else OriginKind.LOCAL, p.remoteSource, p.syncedAtMillis,
                        p.remoteCreatorId?.let { cid -> p.remoteSource?.let { ChannelRoute(it, cid, p.remoteCreatorName, p.remoteCreatorAvatar) } },
                    )
                    PlaylistHeader(playlistLabel(p), summary.previews.map { it.thumbnail }, lines, layout, width, playlistIcon(p.builtin), chips = { OriginChips(library, origin) }) {
                        val any = !current.isNullOrEmpty()
                        HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY, any)
                        HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL, any)
                        if (p.synced) HeaderButton(Icons.Default.Sync, stringResource(Res.string.playlists_sync_now), sync, enabled = !syncing)
                        HeaderButton(Icons.Default.ContentCopy, stringResource(Res.string.playlists_clone), { cloning = p }, enabled = any)
                        if (p.builtin == null) {
                            if (!p.synced) HeaderButton(Icons.Default.Edit, stringResource(Res.string.playlists_rename), { renaming = p })
                            HeaderButton(Icons.Default.Delete, stringResource(Res.string.playlists_delete), { deleting = p })
                        }
                    }
                }
                syncError?.let { msg ->
                    item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(Res.string.playlists_sync_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                    }
                }
                when {
                    current == null -> loadingSkeletons(layout)
                    current.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(Icons.AutoMirrored.Filled.PlaylistPlay, stringResource(Res.string.playlists_empty), Modifier.heightIn(max = 320.dp))
                    }
                    else -> items(current, key = { "${it.source}/${it.itemId}" }) { e ->
                        val item = remember(e) { e.toPlayItem() }
                        Box(itemMotion()) {
                            MediaEntry(
                                item, { onPlay(item) }, layout,
                                // why: a built-in playlist's own toggle in the item menu removes the item
                                actions = if (synced || playlist?.builtin != null) emptyList() else listOf(ItemAction(stringResource(Res.string.playlists_remove), Icons.Default.Close) {
                                    scope.launch { library.removeFromPlaylist(id, e.source, e.itemId) }
                                }),
                            )
                        }
                    }
                }
            }
        }
    }

    cloning?.let { p ->
        PlaylistNameDialog(
            stringResource(Res.string.playlists_clone), stringResource(Res.string.playlists_clone_name, playlistLabel(p)), stringResource(Res.string.playlists_create),
            { name -> scope.launch { open = library.clonePlaylist(p.id, name) } }, { cloning = null },
        )
    }
    if (importing) ImportPlaylistDialog(library, onAdded = { open = it }, onDismiss = { importing = false })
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

// why: unlike media lists the grid is not capped, so on a wide window playlists fill the width instead of a centred strip
@Composable
private fun PlaylistGrid(state: LazyGridState, columns: Int, content: LazyGridScope.() -> Unit) = LazyVerticalGrid(
    GridCells.Fixed(columns), Modifier.fillMaxSize(), state,
    contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg), content = content,
)

@Composable
private fun PlaylistCard(library: Library, s: PlaylistSummary, onClick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier.testTag("playlist-card").clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
            .clickable(interaction, LocalIndication.current, onClick = onClick).playlistSemantics(s).padding(Spacing.sm),
    ) {
        PlaylistArt(library, s, Modifier.fillMaxWidth().clearAndSetSemantics {}.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large))
        Row(Modifier.padding(top = Spacing.sm)) {
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                Text(playlistLabel(s.playlist), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    PlaylistLine(s),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            // why: the slot is one title line tall so the 40dp button lines up with the title without stretching the card, as in MediaCard
            if (s.playlist.builtin == null) Box(Modifier.padding(start = Spacing.xs).size(width = 24.dp, height = 24.dp), contentAlignment = Alignment.Center) {
                PlaylistMenu(s.playlist.synced, onRename, onDelete, Modifier.requiredSize(40.dp))
            }
        }
    }
}

@Composable
private fun PlaylistRow(library: Library, s: PlaylistSummary, onClick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.testTag("playlist-row").fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClick = onClick).playlistSemantics(s)
            .padding(start = Spacing.gutter, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistArt(library, s, Modifier.width(Sizes.rowThumbnail).clearAndSetSemantics {}.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium))
        Column(Modifier.weight(1f).padding(start = Spacing.md).clearAndSetSemantics {}) {
            Text(playlistLabel(s.playlist), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(PlaylistLine(s), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.playlist.builtin == null) PlaylistMenu(s.playlist.synced, onRename, onDelete) else Spacer(Modifier.width(Spacing.gutter))
    }
}

@Composable
private fun Modifier.playlistSemantics(s: PlaylistSummary): Modifier {
    val description = "${playlistLabel(s.playlist)}, ${stringResource(Res.string.playlists_count, s.count)}"
    return semantics(mergeDescendants = true) { contentDescription = description; role = Role.Button }
}

@Composable
private fun PlaylistLine(s: PlaylistSummary): String {
    val creators = s.previews.mapNotNull { it.creatorName }.distinct()
    val line = if (creators.isEmpty()) stringResource(Res.string.playlists_count, s.count) else creators.joinToString(" · ")
    return if (s.playlist.synced) stringResource(Res.string.playlists_synced) + " · " + line else line
}

@Composable
private fun PlaylistMenu(synced: Boolean, onRename: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, modifier, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    DropdownMenu(menu, { menu = false }) {
        if (!synced) DropdownMenuItem({ Text(stringResource(Res.string.playlists_rename)) }, { menu = false; onRename() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
        DropdownMenuItem({ Text(stringResource(Res.string.playlists_delete)) }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null) })
    }
}

/** The mosaic with its count badge. */
@Composable
private fun PlaylistArt(library: Library, s: PlaylistSummary, modifier: Modifier) = Box(modifier) {
    PlaylistMosaic(s)
    if (s.playlist.synced) SyncedBadge(library, s.playlist.remoteSource, Modifier.align(Alignment.TopStart))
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
private fun MosaicTile(thumbnail: String?, modifier: Modifier) =
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (thumbnail != null) AsyncImage(thumbnail, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
        else Icon(Icons.Default.PlayArrow, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
    }
