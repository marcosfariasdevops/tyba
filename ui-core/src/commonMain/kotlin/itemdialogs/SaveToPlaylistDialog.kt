package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistNameDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dialogFits
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playlistLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shownPreviews
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_create
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_pick_filter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_pick_first
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_pick_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_pick_saved
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_pick_unsaved
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_save_to
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

const val PICKER_SEARCH_AFTER = 12

fun pickerPlaylists(all: List<PlaylistSummary>): List<PlaylistSummary> = all.filter { !it.playlist.synced && !it.playlist.smart && it.playlist.builtin == null }

fun pickerFilter(all: List<PlaylistSummary>, query: String): List<PlaylistSummary> = if (query.isBlank()) all else all.filter { it.playlist.name.contains(query.trim(), ignoreCase = true) }

private fun pickerParameters(item: PlayItem): ParametersDefinition = { parametersOf(item) }

/**
 * The picker that saves [item] to playlists, a destination of its own over the dialog: a grid of the user's playlists to tick, a search past
 * [PICKER_SEARCH_AFTER] and a card to start a new one. Its state is its [SaveToPlaylistViewModel]'s.
 */
@Composable
fun SaveToPlaylistScreen(item: PlayItem, wide: Boolean = dialogFits(), onDismiss: () -> Unit) {
    // why: Koin keeps a ViewModel under its key until the owner is cleared, so each opening of the picker takes a key of its own and starts with no filter.
    // The key is saved, so a restored picker finds its state again
    val session = rememberSaveable { Random.nextLong() }
    val viewModel: SaveToPlaylistViewModel = koinViewModel(key = "save-to-playlist-$session", parameters = pickerParameters(item))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = PickerActions(viewModel::filter, viewModel::naming, viewModel::set, viewModel::create)
    // why: the picker is a grid with its own title, search and Done, so it takes the custom-content dialog
    AdaptiveDialog(onDismiss, wide, tag = "save-to-playlist-dialog") { padding ->
        PickerBody(state, viewModel.query, actions, columns = if (wide) 3 else 2, onDismiss, padding)
    }
}

/** What the picker's controls do: filter the list, open or close the name dialog, tick a playlist and save to a new one. */
private class PickerActions(
    val onFilter: (String) -> Unit,
    val onNaming: (Boolean) -> Unit,
    val onSet: (Long, Boolean) -> Unit,
    val onCreate: (String) -> Unit,
)

@Composable
private fun PickerBody(state: SaveToPlaylistUiState, query: String, actions: PickerActions, columns: Int, onDismiss: () -> Unit, modifier: Modifier) {
    val containing = state.containing
    val mine = state.playlists?.let(::pickerPlaylists)
    val shown = mine?.let { pickerFilter(it, query) }
    Column(modifier) {
        Text(stringResource(CoreRes.string.playlists_save_to), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        if (mine != null && mine.size > PICKER_SEARCH_AFTER) {
            VoiceTextField(
                query,
                actions.onFilter,
                Modifier.fillMaxWidth().padding(top = Spacing.md),
                label = { Text(stringResource(CoreRes.string.playlists_pick_filter)) },
                singleLine = true,
            )
        }
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.testTag("picker-grid").weight(1f, fill = false).padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "new") { NewPlaylistCard { actions.onNaming(true) } }
            if (shown == null) {
                items(columns, key = { "skeleton$it" }) { Box(Modifier.testTag("picker-skeleton").fillMaxWidth().aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHighest)) }
            } else {
                items(shown, key = { it.playlist.id }) { s ->
                    val on = s.playlist.id in containing
                    PickerCard(s, on) { actions.onSet(s.playlist.id, !on) }
                }
                if (mine.isNullOrEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { PickerNote(stringResource(CoreRes.string.playlists_pick_first)) }
                } else if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { PickerNote(stringResource(CoreRes.string.playlists_pick_none, query.trim())) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.End) {
            TextButton(onDismiss) { Text(stringResource(CoreRes.string.playlists_done)) }
        }
    }
    if (state.naming) {
        PlaylistNameDialog(stringResource(CoreRes.string.playlists_new), query.trim(), stringResource(CoreRes.string.playlists_create), Icons.Default.Add, onConfirm = actions.onCreate, onDismiss = { actions.onNaming(false) })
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
            Modifier.fillMaxWidth().aspectRatio(CardShape.LANDSCAPE.aspect).drawBehind {
                drawRoundRect(line, cornerRadius = CornerRadius(radius), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f))))
            },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Add, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary) }
        Text(stringResource(CoreRes.string.playlists_new), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PickerCard(s: PlaylistSummary, on: Boolean, onToggle: () -> Unit) {
    val count = stringResource(CoreRes.string.playlists_count, s.count)
    val name = playlistLabel(s.playlist)
    val previews = s.shownPreviews()
    val state = stringResource(if (on) CoreRes.string.playlists_pick_saved else CoreRes.string.playlists_pick_unsaved, name, count)
    val primary = MaterialTheme.colorScheme.primary
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier.testTag("picker-card").clip(shape)
            .border(if (on) 2.dp else 0.dp, if (on) primary else MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics(mergeDescendants = true) { contentDescription = state }.padding(Spacing.sm),
    ) {
        Box(Modifier.fillMaxWidth().clearAndSetSemantics {}.aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.medium)) {
            Mosaic(previews.map { it.thumbnail }, Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.matchParentSize(), previews.map { it.source })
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
