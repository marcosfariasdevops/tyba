package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.columnsFor
import io.gitlab.marcosfariasdev.tyba.core.library.density
import androidx.compose.ui.platform.testTag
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
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
    val subs by remember { library.db.subscriptions().observe() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Group?>(null) }
    val rssLabel = stringResource(Res.string.source_rss)
    val density by remember { library.density(LayoutScreen.GROUPS) }.collectAsState(null)
    val d = density ?: LayoutScreen.GROUPS.default

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxWidth
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.groups_title), onBack) {
            LayoutAction(library, LayoutScreen.GROUPS, density, width)
            IconAction(Icons.Default.Add, stringResource(Res.string.groups_new), { onEdit(null) })
        }
        val groups = loaded
        when {
            groups == null -> {}
            groups.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.groups_empty), actionLabel = stringResource(Res.string.groups_new), onAction = { onEdit(null) })
            else -> LazyVerticalGrid(
                GridCells.Fixed(LayoutScreen.GROUPS.columnsFor(d, width.value.toInt())), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
            ) {
                itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                    val keys = members.filter { it.groupId == g.id }
                    val count = keys.size
                    val channels = when {
                        g.allChannels -> stringResource(Res.string.groups_all_channels)
                        count == 0 -> stringResource(Res.string.groups_no_channels)
                        count == 1 -> stringResource(Res.string.groups_one_channel)
                        else -> stringResource(Res.string.groups_n_channels, count)
                    }
                    val typeNames = g.types.map { stringResource(typeLabel(it)) }
                    val sourceNames = g.sources.map { s -> if (s == RSS_SOURCE) rssLabel else installed.firstOrNull { it.id == s }?.name ?: s }
                    val summary = listOfNotNull(
                        if (typeNames.isEmpty()) null else stringResource(Res.string.groups_types_summary, typeNames.joinToString()),
                        if (sourceNames.isEmpty()) null else stringResource(Res.string.groups_sources_summary, sourceNames.joinToString()),
                    ).joinToString(" · ")
                    val avatars = if (g.allChannels) subs else keys.mapNotNull { m -> subs.firstOrNull { it.source == m.source && it.creatorId == m.creatorId } }
                    if (d.list) GroupRow(
                        g, channels, summary, avatars, if (g.allChannels) subs.size else count,
                        canUp = i > 0, canDown = i < groups.lastIndex,
                        onUp = { scope.launch { library.moveGroup(g.id, i - 1) } },
                        onDown = { scope.launch { library.moveGroup(g.id, i + 1) } },
                        onEdit = { onEdit(g.id) }, onDelete = { deleting = g },
                    )
                    else GroupCard(
                        g, channels, summary, avatars, if (g.allChannels) subs.size else count,
                        canUp = i > 0, canDown = i < groups.lastIndex,
                        onUp = { scope.launch { library.moveGroup(g.id, i - 1) } },
                        onDown = { scope.launch { library.moveGroup(g.id, i + 1) } },
                        onEdit = { onEdit(g.id) }, onDelete = { deleting = g },
                    )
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

private const val SHOWN_AVATARS = 4

@Composable
private fun GroupCard(
    g: Group, channels: String, summary: String, avatars: List<Subscription>, total: Int,
    canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val ring = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        Modifier.testTag("group-card").clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
            .clickable(interaction, LocalIndication.current, onClickLabel = stringResource(Res.string.groups_edit), role = Role.Button, onClick = onEdit).padding(Spacing.sm),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).background(ring),
            contentAlignment = Alignment.Center,
        ) {
            if (avatars.isEmpty()) Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
            else {
                // why: the last slot becomes the "+n" circle when members overflow, so the row never exceeds SHOWN_AVATARS circles
                val shown = if (total > SHOWN_AVATARS) SHOWN_AVATARS - 1 else avatars.size.coerceAtMost(SHOWN_AVATARS)
                AvatarStack(avatars, total, Sizes.avatarLarge, ring, MaterialTheme.typography.titleMedium)
            }
        }
        Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(g.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(channels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ReorderButtons(canUp, canDown, onUp, onDown)
            GroupMenu(onEdit, onDelete)
        }
    }
}

@Composable
private fun GroupRow(
    g: Group, channels: String, summary: String, avatars: List<Subscription>, total: Int,
    canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.testTag("group-row").fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClickLabel = stringResource(Res.string.groups_edit), role = Role.Button, onClick = onEdit)
            .padding(start = Spacing.gutter, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (avatars.isEmpty()) Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(Sizes.avatar), tint = MaterialTheme.colorScheme.outline)
        else AvatarStack(avatars, total, Sizes.avatar, MaterialTheme.colorScheme.surface, MaterialTheme.typography.labelMedium, 3)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(g.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(channels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ReorderButtons(canUp, canDown, onUp, onDown)
        GroupMenu(onEdit, onDelete)
    }
}

// why: the last slot becomes the "+n" circle when members overflow, so the row never exceeds [max] circles
@Composable
private fun AvatarStack(avatars: List<Subscription>, total: Int, size: Dp, ring: Color, plusStyle: TextStyle, max: Int = SHOWN_AVATARS) {
    val shown = if (total > max) max - 1 else avatars.size.coerceAtMost(max)
    // why: initials and the "+n" are pictures; the card's channel count says it
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(-size / 4)) {
        avatars.take(shown).forEach { Box(Modifier.border(2.dp, ring, CircleShape)) { Avatar(it.name, it.avatar, size) } }
        if (total > max) Box(
            Modifier.size(size).border(2.dp, ring, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text("+${total - shown}", style = plusStyle, color = MaterialTheme.colorScheme.onSecondaryContainer) }
    }
}

@Composable
private fun GroupMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(stringResource(Res.string.groups_edit)) }, { menu = false; onEdit() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
            DropdownMenuItem({ Text(stringResource(Res.string.groups_delete)) }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null) })
        }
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
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= Sizes.twoPane
            val formItems: LazyListScope.() -> Unit = {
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
            }
            if (!wide) LazyColumn(Modifier.align(Alignment.TopCenter).widthIn(max = Sizes.formMax).fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                formItems()
                item {
                    SectionHeader(stringResource(Res.string.groups_channels))
                    SwitchRow(stringResource(Res.string.groups_all_channels), stringResource(Res.string.groups_all_channels_hint), all) { all = it }
                }
            if (!all) items(allSubs, key = { "${it.source}/${it.creatorId}" }) { sub ->
                val key = SubKey(sub.source, sub.creatorId)
                val also = alsoIn(key, groupId, allGroups, allMembers)
                val toggle = { picked = if (key in picked) picked - key else picked + key }
                Row(
                    Modifier.fillMaxWidth().toggleable(key in picked, role = Role.Checkbox) { toggle() }.padding(start = Spacing.xs, end = Spacing.gutter, top = Spacing.xs, bottom = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(key in picked, null)
                    Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar) }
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
            else Row(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.width(Sizes.formMax.coerceAtMost(this@BoxWithConstraints.maxWidth * 0.45f)).fillMaxHeight(), contentPadding = PaddingValues(bottom = Spacing.lg)) { formItems() }
                VerticalDivider()
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    SectionHeader(stringResource(Res.string.groups_channels))
                    SwitchRow(stringResource(Res.string.groups_all_channels), stringResource(Res.string.groups_all_channels_hint), all) { all = it }
                    if (!all) LazyVerticalGrid(
                        GridCells.Adaptive(Sizes.channelCell), Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
                    ) {
                        gridItems(allSubs, key = { "${it.source}/${it.creatorId}" }) { sub ->
                            val key = SubKey(sub.source, sub.creatorId)
                            ChannelPick(sub, key in picked, alsoIn(key, groupId, allGroups, allMembers)) { picked = if (key in picked) picked - key else picked + key }
                        }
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

@Composable
private fun ChannelPick(sub: Subscription, checked: Boolean, also: List<String>, toggle: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).toggleable(checked, role = Role.Checkbox, onValueChange = { toggle() }).padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(if (checked) Modifier.border(3.dp, primary, CircleShape) else Modifier) { Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar, Sizes.avatarLarge) } }
            if (checked) Icon(Icons.Default.Check, null, Modifier.align(Alignment.BottomEnd).background(primary, CircleShape).padding(2.dp).size(Spacing.lg), tint = MaterialTheme.colorScheme.onPrimary)
        }
        Text(sub.name, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (also.isNotEmpty()) Text(
            stringResource(Res.string.groups_also_in, also.joinToString()),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}
