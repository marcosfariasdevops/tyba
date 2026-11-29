package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitleCondition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitleOp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createSmartPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.renamePlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setSmartRules
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_name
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
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private class TitleRow(op: TitleOp, text: String, negate: Boolean) {
    var op by mutableStateOf(op)
    var text by mutableStateOf(text)
    var negate by mutableStateOf(negate)
}

private fun opLabel(op: TitleOp): StringResource = when (op) {
    TitleOp.CONTAINS -> Res.string.smart_op_contains
    TitleOp.STARTS_WITH -> Res.string.smart_op_starts_with
    TitleOp.ENDS_WITH -> Res.string.smart_op_ends_with
    TitleOp.REGEX -> Res.string.smart_op_regex
}

private fun minutes(seconds: Long?): String = seconds?.let { (it / 60).toString() }.orEmpty()

/** Creates a smart playlist when [playlist] is null, else edits its name and rules; [onDone] gets the playlist's id. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SmartPlaylistEditor(library: Library, playlist: Playlist?, onBack: () -> Unit, onDone: (Long) -> Unit) {
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val start = playlist?.rules ?: SmartRules()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(playlist?.name.orEmpty()) }
    var allChannels by remember { mutableStateOf(start.channels.isEmpty()) }
    var channels by remember { mutableStateOf(start.channels) }
    var types by remember { mutableStateOf(start.types) }
    val title = remember { start.title.map { TitleRow(it.op, it.text, it.negate) }.toMutableStateList() }
    var minMinutes by remember { mutableStateOf(minutes(start.minDurationSeconds)) }
    var maxMinutes by remember { mutableStateOf(minutes(start.maxDurationSeconds)) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }

    fun rules() = SmartRules(
        channels = if (allChannels) emptySet() else channels,
        types = types,
        title = title.map { TitleCondition(it.op, it.text.trim(), it.negate) },
        minDurationSeconds = minMinutes.trim().toLongOrNull()?.times(60),
        maxDurationSeconds = maxMinutes.trim().toLongOrNull()?.times(60),
    )
    val dirty = name != playlist?.name.orEmpty() || rules() != start
    val leave = { if (dirty) confirmDiscard = true else onBack() }
    BackHandler(enabled = dirty) { confirmDiscard = true }

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(if (playlist == null) Res.string.smart_new else Res.string.smart_edit), leave) {
            TextButton({
                scope.launch {
                    try {
                        val id = if (playlist == null) {
                            library.createSmartPlaylist(name, rules())
                        } else {
                            if (name.trim() != playlist.name) library.renamePlaylist(playlist.id, name)
                            library.setSmartRules(playlist.id, rules())
                            playlist.id
                        }
                        onDone(id)
                    } catch (e: IllegalArgumentException) {
                        error = e.errorText()
                    }
                }
            }, enabled = name.isNotBlank()) { Text(stringResource(Res.string.common_save)) }
        }
        LazyColumn(Modifier.align(Alignment.CenterHorizontally).widthIn(max = Sizes.formMax).fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
            item {
                OutlinedTextField(
                    name,
                    {
                        name = it
                        error = null
                    },
                    Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.lg),
                    label = { Text(stringResource(Res.string.playlists_name)) },
                    isError = error != null,
                    supportingText = { Text(error ?: stringResource(Res.string.smart_hint)) },
                    singleLine = true,
                )
            }
            item {
                SectionHeader(stringResource(Res.string.smart_title))
                Hint(stringResource(Res.string.smart_title_hint))
            }
            itemsIndexed(title) { i, row ->
                TitleConditionRow(row, onRemove = {
                    title.removeAt(i)
                    error = null
                })
            }
            item {
                OutlinedButton({ title += TitleRow(TitleOp.CONTAINS, "", false) }, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs)) {
                    Icon(Icons.Default.Add, null)
                    Text(stringResource(Res.string.smart_title_add), Modifier.padding(start = Spacing.xs))
                }
            }
            item {
                SectionHeader(stringResource(Res.string.smart_duration))
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(minMinutes, { v ->
                        minMinutes = v.filter(Char::isDigit)
                        error = null
                    }, Modifier.weight(1f), label = { Text(stringResource(Res.string.smart_duration_min)) }, singleLine = true, keyboardOptions = digits)
                    OutlinedTextField(maxMinutes, { v ->
                        maxMinutes = v.filter(Char::isDigit)
                        error = null
                    }, Modifier.weight(1f), label = { Text(stringResource(Res.string.smart_duration_max)) }, singleLine = true, keyboardOptions = digits)
                }
            }
            item {
                SectionHeader(stringResource(Res.string.smart_types))
                Chips {
                    ContentType.entries.forEach { t ->
                        FilterChip(t in types, { types = if (t in types) types - t else types + t }, { Text(stringResource(typeLabel(t))) })
                    }
                }
                Hint(stringResource(Res.string.smart_types_hint))
            }
            item {
                SectionHeader(stringResource(Res.string.smart_channels))
                SwitchRow(stringResource(Res.string.smart_all_channels), stringResource(Res.string.smart_all_channels_hint), allChannels) { allChannels = it }
            }
            if (!allChannels) {
                items(grouped?.subscriptions.orEmpty(), key = { "${it.source}/${it.creatorId}" }) { sub ->
                    val key = SmartChannel(sub.source, sub.creatorId)
                    Row(
                        Modifier.fillMaxWidth().toggleable(key in channels, role = Role.Checkbox) { channels = if (key in channels) channels - key else channels + key }
                            .padding(start = Spacing.xs, end = Spacing.gutter, top = Spacing.xs, bottom = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(key in channels, null)
                        Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar) }
                        Text(sub.name, Modifier.padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(Res.string.smart_discard_title),
            confirmLabel = stringResource(Res.string.smart_discard_confirm),
            destructive = true,
            onConfirm = onBack,
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun TitleConditionRow(row: TitleRow, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(row.negate, { row.negate = !row.negate }, { Text(stringResource(Res.string.smart_title_not)) })
            Box(Modifier.padding(start = Spacing.xs).weight(1f)) {
                TextButton({ menu = true }) {
                    Text(stringResource(opLabel(row.op)))
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(menu, { menu = false }) {
                    TitleOp.entries.forEach { op ->
                        DropdownMenuItem({ Text(stringResource(opLabel(op))) }, {
                            row.op = op
                            menu = false
                        })
                    }
                }
            }
            IconAction(Icons.Default.Close, stringResource(Res.string.smart_title_remove), onRemove)
        }
        OutlinedTextField(row.text, { row.text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.smart_title_text)) }, singleLine = true)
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
