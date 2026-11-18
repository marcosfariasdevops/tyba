package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.core.library.Group
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.library.alsoIn
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.deleteGroup
import io.gitlab.marcosfariasdev.tyba.core.library.moveGroup
import io.gitlab.marcosfariasdev.tyba.core.library.updateGroup
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun GroupsScreen(library: Library, onEdit: (Long?) -> Unit, onBack: () -> Unit) {
    // why: null until loaded, so the first frame is not the empty state
    val loaded by remember { library.db.groups().observe() }.collectAsState(null)
    val members by remember { library.db.groups().observeMembers() }.collectAsState(emptyList())
    val installed by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Group?>(null) }
    val rssLabel = stringResource(Res.string.source_rss)

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.groups_title), onBack) {
            IconAction(Icons.Default.Add, stringResource(Res.string.groups_new), { onEdit(null) })
        }
        val groups = loaded
        when {
            groups == null -> {}
            groups.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.groups_empty), actionLabel = stringResource(Res.string.groups_new), onAction = { onEdit(null) })
            else -> LazyColumn(Modifier.align(Alignment.CenterHorizontally).widthIn(max = Sizes.listMax).fillMaxSize(), contentPadding = PaddingValues(vertical = Spacing.sm)) {
                itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                    val count = members.count { it.groupId == g.id }
                    val channels = when {
                        g.allChannels -> stringResource(Res.string.groups_all_channels)
                        count == 0 -> stringResource(Res.string.groups_no_channels)
                        count == 1 -> stringResource(Res.string.groups_one_channel)
                        else -> stringResource(Res.string.groups_n_channels, count)
                    }
                    val typeNames = g.types.map { stringResource(typeLabel(it)) }
                    val sourceNames = g.sources.map { s -> if (s == RSS_SOURCE) rssLabel else installed.firstOrNull { it.id == s }?.name ?: s }
                    val summary = listOfNotNull(
                        channels,
                        if (typeNames.isEmpty()) null else stringResource(Res.string.groups_types_summary, typeNames.joinToString()),
                        if (sourceNames.isEmpty()) null else stringResource(Res.string.groups_sources_summary, sourceNames.joinToString()),
                    ).joinToString(" · ")
                    var menu by remember { mutableStateOf(false) }
                    // why: the overflow button's own 12dp inset completes the end gutter
                    Row(
                        Modifier.fillMaxWidth().clickable { onEdit(g.id) }.padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = Spacing.sm)) {
                            Text(g.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        ReorderButtons(
                            canUp = i > 0, canDown = i < groups.lastIndex,
                            onUp = { scope.launch { library.moveGroup(g.id, i - 1) } },
                            onDown = { scope.launch { library.moveGroup(g.id, i + 1) } },
                        )
                        Box {
                            IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(Res.string.groups_edit)) }, { menu = false; onEdit(g.id) }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                                DropdownMenuItem({ Text(stringResource(Res.string.groups_delete)) }, { menu = false; deleting = g }, leadingIcon = { Icon(Icons.Default.Delete, null) })
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { g ->
        ConfirmDialog(
            title = stringResource(Res.string.groups_delete_title),
            text = stringResource(Res.string.groups_delete_body, g.name),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = { scope.launch { library.deleteGroup(g.id) } },
            onDismiss = { deleting = null },
        )
    }
}

private val TypesSaver = listSaver<Set<ContentType>, String>({ it.map(ContentType::name) }, { it.map(ContentType::valueOf).toSet() })
private val StringsSaver = listSaver<Set<String>, String>({ it.toList() }, { it.toSet() })
private val KeysSaver = listSaver<Set<SubKey>, String>({ it.flatMap { k -> listOf(k.source, k.creatorId) } }, { it.chunked(2).map { (s, c) -> SubKey(s, c) }.toSet() })

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GroupEditorScreen(library: Library, groupId: Long?, onBack: () -> Unit) {
    val groups by remember { library.db.groups().observe() }.collectAsState(null)
    val members by remember { library.db.groups().observeMembers() }.collectAsState(null)
    val subs by remember { library.db.subscriptions().observe() }.collectAsState(null)
    val installed by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val title = stringResource(if (groupId == null) Res.string.groups_new else Res.string.groups_edit)
    val allGroups = groups
    val allMembers = members
    val allSubs = subs
    if (allGroups == null || allMembers == null || allSubs == null) {
        Column(Modifier.fillMaxSize()) { AppBar(title, onBack) }
        return
    }

    // why: remembered, so "unsaved changes" compares against the group as it was opened
    val start = remember { allGroups.firstOrNull { it.id == groupId } ?: Group(name = "", position = allGroups.size) }
    val startKeys = remember { allMembers.filter { groupId != null && it.groupId == groupId }.map { SubKey(it.source, it.creatorId) }.toSet() }
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(start.name) }
    var types by rememberSaveable(stateSaver = TypesSaver) { mutableStateOf(start.types) }
    var sources by rememberSaveable(stateSaver = StringsSaver) { mutableStateOf(start.sources) }
    var all by rememberSaveable { mutableStateOf(start.allChannels) }
    var picked by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(startKeys) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val rssLabel = stringResource(Res.string.source_rss)
    val dirty = name != start.name || types != start.types || sources != start.sources || all != start.allChannels || picked != startKeys
    val leave = { if (dirty) confirmDiscard = true else onBack() }
    BackHandler(enabled = dirty) { confirmDiscard = true }

    Column(Modifier.fillMaxSize()) {
        AppBar(title, leave) {
            TextButton({
                scope.launch {
                    try {
                        if (groupId == null) library.createGroup(name, types, sources, all, picked)
                        else library.updateGroup(start.copy(name = name, types = types, sources = sources, allChannels = all), picked)
                        onBack()
                    } catch (e: IllegalArgumentException) {
                        error = e.message
                    }
                }
            }) { Text(stringResource(Res.string.common_save)) }
        }
        LazyColumn(Modifier.align(Alignment.CenterHorizontally).widthIn(max = Sizes.formMax).fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
            item {
                OutlinedTextField(
                    name, { name = it; error = null }, Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.lg),
                    label = { Text(stringResource(Res.string.groups_name)) },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    singleLine = true,
                )
            }
            item {
                SectionHeader(stringResource(Res.string.groups_content_types))
                ChipRow {
                    ContentType.entries.forEach { t ->
                        FilterChip(t in types, { types = if (t in types) types - t else types + t }, { Text(stringResource(typeLabel(t))) })
                    }
                }
            }
            val available = allSubs.map { it.source }.distinct()
            if (available.isNotEmpty()) item {
                SectionHeader(stringResource(Res.string.groups_sources))
                ChipRow {
                    available.forEach { s ->
                        val label = if (s == RSS_SOURCE) rssLabel else installed.firstOrNull { it.id == s }?.name ?: s
                        FilterChip(s in sources, { sources = if (s in sources) sources - s else sources + s }, { Text(label) })
                    }
                }
            }
            item {
                Text(
                    stringResource(Res.string.groups_no_selection_any), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                SectionHeader(stringResource(Res.string.groups_channels))
                SwitchRow(stringResource(Res.string.groups_all_channels), stringResource(Res.string.groups_all_channels_hint), all) { all = it }
            }
            if (!all) items(allSubs, key = { "${it.source}/${it.creatorId}" }) { sub ->
                val key = SubKey(sub.source, sub.creatorId)
                val also = alsoIn(key, groupId, allGroups, allMembers)
                val toggle = { picked = if (key in picked) picked - key else picked + key }
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = toggle).padding(start = Spacing.xs, end = Spacing.gutter, top = Spacing.xs, bottom = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(key in picked, { toggle() })
                    Avatar(sub.name, sub.avatar)
                    Column(Modifier.padding(start = Spacing.md)) {
                        Text(sub.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (also.isNotEmpty()) Text(
                            stringResource(Res.string.groups_also_in, also.joinToString()),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (confirmDiscard) ConfirmDialog(
        title = stringResource(Res.string.groups_discard_title),
        confirmLabel = stringResource(Res.string.groups_discard_confirm),
        destructive = true,
        onConfirm = onBack,
        onDismiss = { confirmDiscard = false },
    )
}
