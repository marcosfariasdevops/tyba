package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playlists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playlistsContaining
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setInPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_create
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_pick_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_pick_first
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_pick_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_pick_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_pick_unsaved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_save_to
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal const val PICKER_SEARCH_AFTER = 12

internal fun pickerPlaylists(all: List<PlaylistSummary>): List<PlaylistSummary> = all.filter { !it.playlist.synced && !it.playlist.smart && it.playlist.builtin == null }

internal fun pickerFilter(all: List<PlaylistSummary>, query: String): List<PlaylistSummary> = if (query.isBlank()) all else all.filter { it.playlist.name.contains(query.trim(), ignoreCase = true) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SaveToPlaylistDialog(item: PlayItem, wide: Boolean = LocalShell.current.window.atLeastMedium, onDismiss: () -> Unit) {
    if (wide) {
        // why: AlertDialog caps its width at 560dp with the title and buttons in fixed slots; the picker is a three-column grid with its own title, search and Done, so it takes Material's custom-content dialog
        BasicAlertDialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.width(560.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                PickerBody(item, columns = 3, onDismiss, Modifier.padding(Spacing.xl))
            }
        }
    } else {
        ModalBottomSheet(onDismiss) { PickerBody(item, columns = 2, onDismiss, Modifier.padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) }
    }
}

@Composable
private fun PickerBody(item: PlayItem, columns: Int, onDismiss: () -> Unit, modifier: Modifier) {
    val library = LocalPlayerUi.current.library
    val scope = rememberCoroutineScope()
    val all by remember(library) { library.playlists() }.collectAsState(null)
    val containing by remember(library, item) { library.playlistsContaining(item) }.collectAsState(emptySet())
    var query by remember { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }
    val mine = all?.let(::pickerPlaylists)
    val shown = mine?.let { pickerFilter(it, query) }
    Column(modifier) {
        Text(stringResource(Res.string.playlists_save_to), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        if (mine != null && mine.size > PICKER_SEARCH_AFTER) {
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth().padding(top = Spacing.md),
                label = { Text(stringResource(Res.string.playlists_pick_filter)) },
                singleLine = true,
            )
        }
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.testTag("picker-grid").weight(1f, fill = false).heightIn(max = 480.dp).padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "new") { NewPlaylistCard { naming = true } }
            if (shown == null) {
                items(columns, key = { "skeleton$it" }) { Box(Modifier.testTag("picker-skeleton").fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHighest)) }
            } else {
                items(shown, key = { it.playlist.id }) { s ->
                    val on = s.playlist.id in containing
                    PickerCard(s, on) { scope.launch { library.setInPlaylist(s.playlist.id, item, !on) } }
                }
                if (mine.isNullOrEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { PickerNote(stringResource(Res.string.playlists_pick_first)) }
                } else if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { PickerNote(stringResource(Res.string.playlists_pick_none, query.trim())) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.End) {
            TextButton(onDismiss) { Text(stringResource(Res.string.playlists_done)) }
        }
    }
    if (naming) {
        PlaylistNameDialog(stringResource(Res.string.playlists_new), query.trim(), stringResource(Res.string.playlists_create), Icons.Default.Add, onConfirm = { name ->
            scope.launch {
                val id = library.createPlaylist(name)
                library.addToPlaylist(id, item)
            }
            query = ""
        }, onDismiss = { naming = false })
    }
}

@Composable
private fun PickerNote(text: String) = Text(text, Modifier.padding(vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun NewPlaylistCard(onClick: () -> Unit) {
    val line = MaterialTheme.colorScheme.outline
    val radius = with(LocalDensity.current) { 16.dp.toPx() }
    Column(
        Modifier.testTag("picker-new").clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick).padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).drawBehind {
                drawRoundRect(line, cornerRadius = CornerRadius(radius), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f))))
            },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Add, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary) }
        Text(stringResource(Res.string.playlists_new), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PickerCard(s: PlaylistSummary, on: Boolean, onToggle: () -> Unit) {
    val count = stringResource(Res.string.playlists_count, s.count)
    val name = playlistLabel(s.playlist)
    val state = stringResource(if (on) Res.string.playlists_pick_saved else Res.string.playlists_pick_unsaved, name, count)
    val primary = MaterialTheme.colorScheme.primary
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier.testTag("picker-card").clip(shape)
            .border(if (on) 2.dp else 0.dp, if (on) primary else MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics(mergeDescendants = true) { contentDescription = state }.padding(Spacing.sm),
    ) {
        Box(Modifier.fillMaxWidth().clearAndSetSemantics {}.aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)) {
            Mosaic(s.previews.map { it.thumbnail }, Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.matchParentSize())
            val scale by animateFloatAsState(if (on) 1f else 0f, animationSpec = if (reduceMotion()) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring())
            if (scale > 0f) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(Spacing.xs).size(24.dp).scale(scale).background(primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
            }
        }
        Text(name, Modifier.padding(top = Spacing.sm).clearAndSetSemantics {}, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(count, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
