// why: throwaway prototype on branch proto/library-playlists (switch with the floating bar or TYBA_PROTO_VARIANT=A|B|C|O); never merge this file
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.core.library.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

object PlaylistsProto {
    val names = linkedMapOf("A" to "Mosaic grid", "B" to "Shelves", "C" to "Cards with track list", "O" to "Original")
    var variant by mutableStateOf("A")
}

internal class ProtoActions(val open: (Long) -> Unit, val rename: (PlaylistSummary) -> Unit, val delete: (PlaylistSummary) -> Unit, val playAll: (List<PlaylistEntry>) -> Unit)

@Composable
internal fun rememberPlayAll(library: Library, onPlay: (PlayItem) -> Unit): (List<PlaylistEntry>) -> Unit {
    val scope = rememberCoroutineScope()
    return { all ->
        if (all.isNotEmpty()) scope.launch {
            all.drop(1).asReversed().forEach { library.playNext(it.toPlayItem()) }
            onPlay(all.first().toPlayItem())
        }
    }
}

@Composable
internal fun PlaylistsProtoBody(library: Library, list: List<PlaylistSummary>, onPlay: (PlayItem) -> Unit, actions: ProtoActions, original: @Composable () -> Unit) {
    val all by remember { library.db.playlists().observeAllEntries() }.collectAsState(emptyList())
    val byList = remember(all) { all.groupBy { it.playlistId } }
    Box(Modifier.fillMaxSize()) {
        when (PlaylistsProto.variant) {
            "A" -> MosaicGrid(list, byList, actions)
            "B" -> Shelves(list, byList, onPlay, actions)
            "C" -> TrackCards(list, byList, onPlay, actions)
            else -> original()
        }
        ProtoSwitcher(Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.lg))
    }
}

@Composable
private fun ProtoSwitcher(modifier: Modifier) {
    val keys = PlaylistsProto.names.keys.toList()
    val i = keys.indexOf(PlaylistsProto.variant).coerceAtLeast(0)
    Surface(modifier.shadow(8.dp, CircleShape), shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ PlaylistsProto.variant = keys[(i - 1 + keys.size) % keys.size] }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("${keys[i]} · ${PlaylistsProto.names[keys[i]]}", style = MaterialTheme.typography.labelLarge)
            IconButton({ PlaylistsProto.variant = keys[(i + 1) % keys.size] }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}

@Composable
private fun PlaylistMenu(s: PlaylistSummary, actions: ProtoActions) {
    if (s.playlist.builtin != null) return
    var menu by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(stringResource(Res.string.playlists_rename)) }, { menu = false; actions.rename(s) }, leadingIcon = { Icon(Icons.Default.Edit, null) })
            DropdownMenuItem({ Text(stringResource(Res.string.playlists_delete)) }, { menu = false; actions.delete(s) }, leadingIcon = { Icon(Icons.Default.Delete, null) })
        }
    }
}

private fun builtinIcon(b: BuiltinPlaylist?) = when (b) {
    BuiltinPlaylist.LIKED -> Icons.Default.ThumbUp
    BuiltinPlaylist.DISLIKED -> Icons.Default.ThumbDown
    BuiltinPlaylist.WATCH_LATER -> Icons.Default.WatchLater
    null -> Icons.AutoMirrored.Filled.PlaylistPlay
}

@Composable
private fun Tile(url: String?, modifier: Modifier, icon: ImageVector? = null) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (icon != null) Icon(icon, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun MosaicGrid(list: List<PlaylistSummary>, byList: Map<Long, List<PlaylistEntry>>, actions: ProtoActions) {
    LazyVerticalGrid(
        GridCells.Adaptive(300.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = 96.dp),
    ) {
        items(list, key = { it.playlist.id }) { s ->
            val es = byList[s.playlist.id].orEmpty()
            Column(Modifier.clip(MaterialTheme.shapes.largeIncreased).clickable { actions.open(s.playlist.id) }.padding(Spacing.sm)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large)) {
                    val gap = 2.dp
                    when {
                        es.isEmpty() -> Tile(null, Modifier.fillMaxSize(), builtinIcon(s.playlist.builtin))
                        es.size < 3 -> Tile(es[0].thumbnail, Modifier.fillMaxSize())
                        else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            Tile(es[0].thumbnail, Modifier.weight(2f).fillMaxHeight())
                            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                                Tile(es[1].thumbnail, Modifier.weight(1f).fillMaxWidth())
                                Tile(es[2].thumbnail, Modifier.weight(1f).fillMaxWidth())
                            }
                        }
                    }
                    Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Scrim, MaterialTheme.shapes.small).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.size(16.dp), tint = OnScrim)
                            Text("${s.count}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
                        }
                    }
                }
                Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(playlistLabel(s.playlist), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            es.take(3).mapNotNull { it.creatorName }.distinct().joinToString(" · ").ifEmpty { stringResource(Res.string.playlists_count, s.count) },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PlaylistMenu(s, actions)
                }
            }
        }
    }
}

@Composable
private fun Shelves(list: List<PlaylistSummary>, byList: Map<Long, List<PlaylistEntry>>, onPlay: (PlayItem) -> Unit, actions: ProtoActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardW = if (maxWidth < 600.dp) 220.dp else 280.dp
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            items(list, key = { it.playlist.id }) { s ->
                val es = byList[s.playlist.id].orEmpty()
                Column(Modifier.padding(bottom = Spacing.md)) {
                    Row(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Icon(builtinIcon(s.playlist.builtin), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = Spacing.sm)) {
                            Text(playlistLabel(s.playlist), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(Res.string.playlists_count, s.count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (es.isNotEmpty()) {
                            TextButton({ actions.playAll(es) }) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(Spacing.xs)); Text(stringResource(Res.string.playlists_play_all))
                            }
                            TextButton({ actions.open(s.playlist.id) }) { Text("See all") }
                        }
                        PlaylistMenu(s, actions)
                    }
                    if (es.isEmpty()) Text(
                        stringResource(Res.string.playlists_empty), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.md),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) else LazyRow(contentPadding = PaddingValues(horizontal = Spacing.sm)) {
                        items(es.take(12), key = { "${it.source}/${it.itemId}" }) { e ->
                            val item = remember(e) { e.toPlayItem() }
                            MediaCard(item, { onPlay(item) }, Modifier.width(cardW))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackCards(list: List<PlaylistSummary>, byList: Map<Long, List<PlaylistEntry>>, onPlay: (PlayItem) -> Unit, actions: ProtoActions) {
    LazyVerticalGrid(
        GridCells.Adaptive(540.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        items(list, key = { it.playlist.id }) { s ->
            val es = byList[s.playlist.id].orEmpty()
            Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainer) {
                BoxWithConstraints {
                    val stacked = maxWidth < 480.dp
                    val cover = @Composable { m: Modifier ->
                        Box(m.clip(MaterialTheme.shapes.large).clickable { actions.open(s.playlist.id) }) {
                            Tile(es.firstOrNull()?.thumbnail, Modifier.fillMaxWidth().aspectRatio(16f / 9f), builtinIcon(s.playlist.builtin))
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Scrim).padding(horizontal = Spacing.sm, vertical = Spacing.xs)) {
                                Text(stringResource(Res.string.playlists_count, s.count), style = MaterialTheme.typography.labelMedium, color = OnScrim)
                            }
                        }
                    }
                    val body = @Composable { m: Modifier ->
                        Column(m) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    playlistLabel(s.playlist), Modifier.weight(1f).clickable { actions.open(s.playlist.id) },
                                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                PlaylistMenu(s, actions)
                            }
                            if (es.isEmpty()) Text(stringResource(Res.string.playlists_empty), Modifier.padding(vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            es.take(4).forEachIndexed { i, e ->
                                val item = remember(e) { e.toPlayItem() }
                                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onPlay(item) }.padding(vertical = 6.dp, horizontal = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${i + 1}", Modifier.width(20.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(e.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    e.durationSeconds?.let { Text(duration(it), Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                            if (es.size > 4) Text(
                                "+${es.size - 4} more", Modifier.padding(start = 24.dp + Spacing.xs, top = 2.dp),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (es.isNotEmpty()) FilledTonalButton({ actions.playAll(es) }, Modifier.padding(top = Spacing.sm)) {
                                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(Spacing.xs)); Text(stringResource(Res.string.playlists_play_all))
                            }
                        }
                    }
                    if (stacked) Column(Modifier.padding(Spacing.md)) { cover(Modifier.fillMaxWidth()); Spacer(Modifier.height(Spacing.md)); body(Modifier.fillMaxWidth()) }
                    else Row(Modifier.padding(Spacing.md)) { cover(Modifier.weight(0.45f)); body(Modifier.weight(0.55f).padding(start = Spacing.lg)) }
                }
            }
        }
    }
}
