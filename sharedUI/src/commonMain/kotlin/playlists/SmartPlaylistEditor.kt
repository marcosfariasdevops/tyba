package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.TitleOp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_all_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_all_channels_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_discard_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_discard_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_duration
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_duration_max
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_duration_min
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_op_contains
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_op_ends_with
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_op_regex
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_op_starts_with
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_title_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_title_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_title_not
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_title_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_title_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_types
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.smart_types_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_name
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

private fun opLabel(op: TitleOp): StringResource = when (op) {
    TitleOp.CONTAINS -> Res.string.smart_op_contains
    TitleOp.STARTS_WITH -> Res.string.smart_op_starts_with
    TitleOp.ENDS_WITH -> Res.string.smart_op_ends_with
    TitleOp.REGEX -> Res.string.smart_op_regex
}

/** The Koin parameters of the editor's ViewModel for [playlist], which the destination opening the editor passes to koinViewModel. */
internal fun smartEditorParameters(playlist: Playlist?): ParametersDefinition = { parametersOf(SmartEditorStart(playlist)) }

/** Creates a smart playlist when [playlist] is null, else edits its name and rules; [onDone] gets the playlist's id. The draft is [viewModel]'s. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SmartPlaylistEditor(
    playlist: Playlist?,
    onBack: () -> Unit,
    onDone: (Long) -> Unit,
    viewModel: SmartPlaylistEditorViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gate = LocalContentGate.current
    val channels = remember(state.subscriptions, gate) { state.subscriptions.orEmpty().filter { gate.visibility(it) != ContentVisibility.HIDE } }
    val leftOut = state.subscriptions.orEmpty().size - channels.size
    val dirty = viewModel.dirty
    val leave = { if (dirty) viewModel.confirmDiscard(true) else onBack() }
    BackHandler(enabled = dirty) { viewModel.confirmDiscard(true) }

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(if (playlist == null) Res.string.smart_new else Res.string.smart_edit), leave) {
            TextButton({ viewModel.save(onDone) }, enabled = viewModel.name.isNotBlank()) { Text(stringResource(CoreRes.string.common_save)) }
        }
        LazyColumn(Modifier.align(Alignment.CenterHorizontally).widthIn(max = Sizes.formMax).fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
            item {
                VoiceTextField(
                    viewModel.name,
                    viewModel::rename,
                    Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.lg),
                    label = { Text(stringResource(CoreRes.string.playlists_name)) },
                    isError = state.error != null,
                    supportingText = { Text(state.error ?: stringResource(Res.string.smart_hint)) },
                    singleLine = true,
                )
            }
            item {
                SectionHeader(stringResource(Res.string.smart_title))
                Hint(stringResource(Res.string.smart_title_hint))
            }
            itemsIndexed(viewModel.title) { i, row ->
                TitleConditionRow(row, onChange = { change -> viewModel.editTitle(i, change) }, onRemove = { viewModel.removeTitle(i) })
            }
            item {
                OutlinedButton(viewModel::addTitle, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs)) {
                    Icon(Icons.Default.Add, null)
                    Text(stringResource(Res.string.smart_title_add), Modifier.padding(start = Spacing.xs))
                }
            }
            item {
                SectionHeader(stringResource(Res.string.smart_duration))
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(viewModel.minMinutes, viewModel::setMin, Modifier.weight(1f), label = { Text(stringResource(Res.string.smart_duration_min)) }, singleLine = true, keyboardOptions = digits)
                    OutlinedTextField(viewModel.maxMinutes, viewModel::setMax, Modifier.weight(1f), label = { Text(stringResource(Res.string.smart_duration_max)) }, singleLine = true, keyboardOptions = digits)
                }
            }
            item {
                SectionHeader(stringResource(Res.string.smart_types))
                Chips {
                    ContentType.entries.forEach { t ->
                        FilterChip(t in state.types, { viewModel.toggleType(t) }, { Text(stringResource(typeLabel(t))) })
                    }
                }
                Hint(stringResource(Res.string.smart_types_hint))
            }
            item {
                SectionHeader(stringResource(Res.string.smart_channels))
                SwitchRow(stringResource(Res.string.smart_all_channels), stringResource(Res.string.smart_all_channels_hint), state.allChannels) { viewModel.setAllChannels(it) }
            }
            if (!state.allChannels) {
                items(channels, key = { "${it.source}/${it.creatorId}" }) { sub ->
                    val key = SmartChannel(sub.source, sub.creatorId)
                    val shown = gate.drawn(sub)
                    Row(
                        Modifier.fillMaxWidth().toggleable(key in state.channels, role = Role.Checkbox) { viewModel.toggleChannel(key) }
                            .padding(start = Spacing.xs, end = Spacing.gutter, top = Spacing.xs, bottom = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(key in state.channels, null)
                        Box(Modifier.clearAndSetSemantics {}) { Avatar(shown.name, shown.avatar, source = sub.source) }
                        Text(shown.name, Modifier.padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (leftOut > 0) item(key = "left-out") { LeftOutNote(leftOut, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) }
            }
        }
    }

    if (state.confirmDiscard) {
        ConfirmDialog(
            title = stringResource(Res.string.smart_discard_title),
            confirmLabel = stringResource(Res.string.smart_discard_confirm),
            destructive = true,
            onConfirm = onBack,
            onDismiss = { viewModel.confirmDiscard(false) },
        )
    }
}

@Composable
private fun TitleConditionRow(row: TitleDraft, onChange: ((TitleDraft) -> TitleDraft) -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(row.negate, { onChange { it.copy(negate = !it.negate) } }, { Text(stringResource(Res.string.smart_title_not)) })
            Box(Modifier.padding(start = Spacing.xs).weight(1f)) {
                TextButton({ menu = true }) {
                    Text(stringResource(opLabel(row.op)))
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(menu, { menu = false }) {
                    TitleOp.entries.forEach { op ->
                        DropdownMenuItem({ Text(stringResource(opLabel(op))) }, {
                            onChange { it.copy(op = op) }
                            menu = false
                        })
                    }
                }
            }
            IconAction(Icons.Default.Close, stringResource(Res.string.smart_title_remove), onRemove)
        }
        VoiceTextField(row.text, { text -> onChange { it.copy(text = text) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.smart_title_text)) }, singleLine = true)
    }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) { content() }
