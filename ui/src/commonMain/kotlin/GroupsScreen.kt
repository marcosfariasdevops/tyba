package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.HiddenCategoriesPref
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.core.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.categoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.copyCategoryToGroup
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromCategory
import io.gitlab.marcosfariasdev.tyba.core.library.setCategoryHidden
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import org.jetbrains.compose.resources.StringResource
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
import io.gitlab.marcosfariasdev.tyba.core.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.library.matchesByName
import io.gitlab.marcosfariasdev.tyba.core.library.nameTermsOf
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.deleteGroup
import io.gitlab.marcosfariasdev.tyba.core.library.moveGroup
import io.gitlab.marcosfariasdev.tyba.core.library.updateGroup
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun GroupsScreen(library: Library, onEdit: (Long?) -> Unit, onBack: () -> Unit) {
    // why: null until loaded, so the first frame is not the empty state
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val mode by remember { library.categoryMode() }.collectAsState(null)
    val hidden = rememberPref(library, HiddenCategoriesPref).value
    val installed = grouped?.extensions.orEmpty()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    var deleting by remember { mutableStateOf<Group?>(null) }
    var channelsOf by remember { mutableStateOf<Group?>(null) }
    val density by remember { library.density(LayoutScreen.GROUPS) }.collectAsState(null)
    val d = density ?: LayoutScreen.GROUPS.default

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxWidth
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.groups_title), onBack) {
            LayoutAction(library, LayoutScreen.GROUPS, density, width)
            IconAction(Icons.Default.Add, stringResource(Res.string.groups_new), { onEdit(null) })
        }
        val all = grouped
        val groups = all?.userGroups
        // why: by video no channel is filed, and with categorization off they are kept but out of sight
        val categories = if (mode == CategoryMode.CHANNEL) all?.categories.orEmpty() else emptyList()
        when {
            groups == null || mode == null -> {}
            groups.isEmpty() && categories.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.groups_empty), actionLabel = stringResource(Res.string.groups_new), onAction = { onEdit(null) })
            else -> LazyVerticalGrid(
                GridCells.Fixed(LayoutScreen.GROUPS.columnsFor(d, width.value.toInt())), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
            ) {
                if (categories.isNotEmpty()) {
                    item(key = "h/groups", span = { GridItemSpan(maxLineSpan) }) { SectionHeader(stringResource(Res.string.groups_yours), Spacing.sm) }
                    if (groups.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(Res.string.groups_yours_none), Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                    val count = all.countOf(g.id)
                    val typeNames = g.types.map { stringResource(typeLabel(it)) }
                    val sourceNames = g.sources.map { s -> sourceLabel(s, installed) }
                    val summary = listOfNotNull(
                        if (g.matchesByName) stringResource(Res.string.groups_name_match_summary, g.nameTerms.joinToString()) else null,
                        if (typeNames.isEmpty()) null else stringResource(Res.string.groups_types_summary, typeNames.joinToString()),
                        if (sourceNames.isEmpty()) null else stringResource(Res.string.groups_sources_summary, sourceNames.joinToString()),
                    ).joinToString(" · ")
                    val trailing: @Composable () -> Unit = {
                        ReorderButtons(i > 0, i < groups.lastIndex, { scope.launch { library.moveGroup(g.id, i - 1) } }, { scope.launch { library.moveGroup(g.id, i + 1) } })
                        GroupMenu(onEdit = { onEdit(g.id) }, onDelete = { deleting = g })
                    }
                    GroupEntry(
                        d.list, g.name, channelsLabel(g.allChannels, count), summary, all.membersOf(g.id), count,
                        stringResource(Res.string.groups_edit), { onEdit(g.id) }, trailing = trailing,
                    )
                }
                if (categories.isNotEmpty()) {
                    item(key = "h/categories", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            SectionHeader(stringResource(Res.string.groups_categories), Spacing.sm)
                            Text(
                                stringResource(Res.string.groups_categories_hint), Modifier.padding(horizontal = Spacing.sm),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    gridItems(categories, key = { it.id }) { c ->
                        val count = all.countOf(c.id)
                        val name = categoryLabelOrSourceName(c.name)
                        val isHidden = c.autoCategory in hidden
                        GroupEntry(
                            d.list, name, channelsLabel(false, count), if (isHidden) stringResource(Res.string.groups_category_hidden) else "",
                            all.membersOf(c.id), count, stringResource(Res.string.groups_category_channels), { channelsOf = c },
                            dimmed = isHidden,
                            icon = categoryIcon(c.name),
                            trailing = {
                                CategoryMenu(
                                    isHidden,
                                    onHide = { scope.launch { library.setCategoryHidden(c.autoCategory!!, !isHidden) } },
                                    onCopy = {
                                        scope.launch {
                                            notices.show(getString(Res.string.groups_category_copied, library.copyCategoryToGroup(c.id, name).name))
                                        }
                                    },
                                    onChannels = { channelsOf = c },
                                )
                            },
                        )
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
    channelsOf?.let { c ->
        CategoryChannelsDialog(
            categoryLabelOrSourceName(c.name), grouped?.membersOf(c.id).orEmpty(),
            onRemove = { sub -> scope.launch { library.removeFromCategory(c.id, sub.key) } },
            onDismiss = { channelsOf = null },
        )
    }
}

@Composable
private fun channelsLabel(allChannels: Boolean, count: Int): String = when {
    allChannels -> stringResource(Res.string.groups_all_channels)
    count == 0 -> stringResource(Res.string.groups_no_channels)
    count == 1 -> stringResource(Res.string.groups_one_channel)
    else -> stringResource(Res.string.groups_n_channels, count)
}

private const val SHOWN_AVATARS = 4

@Composable
private fun GroupEntry(
    list: Boolean, name: String, channels: String, summary: String, avatars: List<Subscription>, total: Int,
    clickLabel: String, onClick: () -> Unit, dimmed: Boolean = false, icon: ImageVector = Icons.AutoMirrored.Outlined.Label,
    trailing: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val fade = if (dimmed) Modifier.alpha(DIMMED) else Modifier
    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(channels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (list) Row(
        Modifier.testTag("group-row").fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .padding(start = Spacing.gutter, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(fade) {
            if (avatars.isEmpty()) Icon(icon, null, Modifier.size(Sizes.avatar), tint = MaterialTheme.colorScheme.outline)
            else AvatarStack(avatars, total, Sizes.avatar, MaterialTheme.colorScheme.surface, MaterialTheme.typography.labelMedium, 3)
        }
        text(Modifier.weight(1f).padding(start = Spacing.md).then(fade))
        trailing()
    }
    else Column(
        Modifier.testTag("group-card").clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
            .clickable(interaction, LocalIndication.current, onClickLabel = clickLabel, role = Role.Button, onClick = onClick).padding(Spacing.sm),
    ) {
        val ring = MaterialTheme.colorScheme.surfaceContainerHigh
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).background(ring).then(fade),
            contentAlignment = Alignment.Center,
        ) {
            if (avatars.isEmpty()) Icon(icon, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
            else AvatarStack(avatars, total, Sizes.avatarLarge, ring, MaterialTheme.typography.titleMedium)
        }
        Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            text(Modifier.weight(1f).then(fade))
            trailing()
        }
    }
}

private const val DIMMED = 0.5f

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

@Composable
private fun CategoryMenu(hidden: Boolean, onHide: () -> Unit, onCopy: () -> Unit, onChannels: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                { Text(stringResource(if (hidden) Res.string.groups_category_show else Res.string.groups_category_hide)) }, { menu = false; onHide() },
                leadingIcon = { Icon(if (hidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) },
            )
            DropdownMenuItem({ Text(stringResource(Res.string.groups_category_copy)) }, { menu = false; onCopy() }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) })
            DropdownMenuItem({ Text(stringResource(Res.string.groups_category_channels)) }, { menu = false; onChannels() }, leadingIcon = { Icon(Icons.Default.PersonRemove, null) })
        }
    }
}

@Composable
private fun CategoryChannelsDialog(name: String, members: List<Subscription>, onRemove: (Subscription) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.groups_category_channels_title, name), Modifier.semantics { heading() }) },
        text = {
            LazyColumn {
                item {
                    Text(
                        stringResource(Res.string.groups_category_remove_hint), Modifier.padding(bottom = Spacing.sm),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(members, key = { "${it.source}/${it.creatorId}" }) { sub ->
                    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar) }
                        Text(sub.name, Modifier.weight(1f).padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconAction(Icons.Default.Close, stringResource(Res.string.groups_category_remove, sub.name), { onRemove(sub) })
                    }
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.common_done), Icons.Default.Check, onDismiss) },
    )
}

private val TypesSaver = listSaver<Set<ContentType>, String>({ it.map(ContentType::name) }, { it.map(ContentType::valueOf).toSet() })
private val StringsSaver = listSaver<Set<String>, String>({ it.toList() }, { it.toSet() })
private val KeysSaver = listSaver<Set<SubKey>, String>({ it.flatMap { k -> listOf(k.source, k.creatorId) } }, { it.chunked(2).map { (s, c) -> SubKey(s, c) }.toSet() })

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GroupEditorScreen(library: Library, groupId: Long?, onBack: () -> Unit) {
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val groups = grouped?.groups
    val members = grouped?.members
    val subs = grouped?.subscriptions
    val installed = grouped?.extensions.orEmpty()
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
    var mode by rememberSaveable { mutableStateOf(start.pickMode) }
    var termsText by rememberSaveable { mutableStateOf(start.nameTerms.joinToString(", ")) }
    var termsMissing by remember { mutableStateOf(false) }
    val terms = nameTermsOf(termsText)
    var picked by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(startKeys) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val dirty = name != start.name || types != start.types || sources != start.sources || mode != start.pickMode || picked != startKeys ||
        (mode == ChannelPickMode.NAME && terms != start.nameTerms)
    val leave = { if (dirty) confirmDiscard = true else onBack() }
    val links = grouped?.links
    val matched = remember(grouped, terms, sources, mode) {
        if (mode != ChannelPickMode.NAME) emptyList()
        else grouped?.copy(groups = listOf(Group(id = PREVIEW_GROUP_ID, name = "", position = 0, sources = sources, nameTerms = terms)))?.membersOf(PREVIEW_GROUP_ID).orEmpty()
    }
    fun alsoIn(key: SubKey) = grouped?.alsoIn(key, groupId).orEmpty()
    // why: a group holds a creator when it holds any of its subscriptions (ADR 0027), so its subscriptions tick and untick together
    fun isPicked(key: SubKey) = links?.siblings(key).orEmpty().ifEmpty { setOf(key) }.any { it in picked }
    fun togglePick(key: SubKey) {
        val all = links?.siblings(key) ?: setOf(key)
        picked = if (isPicked(key)) picked - all else picked + key
    }
    BackHandler(enabled = dirty) { confirmDiscard = true }

    Column(Modifier.fillMaxSize()) {
        AppBar(title, leave) {
            ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, {
                if (mode == ChannelPickMode.NAME && terms.isEmpty()) termsMissing = true
                else scope.launch {
                    try {
                        val all = mode == ChannelPickMode.ALL
                        val nameTerms = if (mode == ChannelPickMode.NAME) terms else emptySet()
                        if (groupId == null) library.createGroup(name, types, sources, all, picked, nameTerms)
                        else library.updateGroup(start.copy(name = name, types = types, sources = sources, allChannels = all, nameTerms = nameTerms), picked)
                        onBack()
                    } catch (e: IllegalArgumentException) {
                        error = e.errorText()
                    }
                }
            })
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
                FormChips {
                    ContentType.entries.forEach { t ->
                        FilterChip(t in types, { types = if (t in types) types - t else types + t }, { Text(stringResource(typeLabel(t))) })
                    }
                }
            }
            val available = allSubs.map { it.source }.distinct()
            if (available.isNotEmpty()) item {
                SectionHeader(stringResource(Res.string.groups_sources))
                FormChips {
                    available.forEach { s ->
                        val label = sourceLabel(s, installed)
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
            val channelsHeader: @Composable () -> Unit = {
                ChannelsHeader(mode, { mode = it }, termsText, { termsText = it; termsMissing = false }, termsMissing, matched.size)
            }
            val shown = if (mode == ChannelPickMode.NAME) matched else allSubs
            if (!wide) LazyColumn(Modifier.align(Alignment.TopCenter).widthIn(max = Sizes.formMax).fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
                formItems()
                item { channelsHeader() }
            if (mode != ChannelPickMode.ALL) items(shown, key = { "${it.source}/${it.creatorId}" }) { sub ->
                val key = SubKey(sub.source, sub.creatorId)
                val also = alsoIn(key)
                val checked = mode == ChannelPickMode.NAME || isPicked(key)
                val toggle = if (mode == ChannelPickMode.CHOSEN) Modifier.toggleable(checked, role = Role.Checkbox) { togglePick(key) } else Modifier
                Row(
                    Modifier.fillMaxWidth().then(toggle).padding(start = Spacing.xs, end = Spacing.gutter, top = Spacing.xs, bottom = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (mode == ChannelPickMode.CHOSEN) Checkbox(checked, null)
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
                    channelsHeader()
                    if (mode != ChannelPickMode.ALL) LazyVerticalGrid(
                        GridCells.Adaptive(Sizes.channelCell), Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
                    ) {
                        gridItems(shown, key = { "${it.source}/${it.creatorId}" }) { sub ->
                            val key = SubKey(sub.source, sub.creatorId)
                            if (mode == ChannelPickMode.NAME) ChannelPick(sub, true, alsoIn(key), null)
                            else ChannelPick(sub, isPicked(key), alsoIn(key)) { togglePick(key) }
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
private fun ChannelPick(sub: Subscription, checked: Boolean, also: List<String>, toggle: (() -> Unit)?) {
    val primary = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .then(if (toggle != null) Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = { toggle() }) else Modifier).padding(Spacing.sm),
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

// why: in a form every option stays in sight, so the chips wrap instead of collapsing
@OptIn(ExperimentalLayoutApi::class)
/** How the editor chooses a group's channels (ADR 0029). */
private enum class ChannelPickMode(val label: StringResource) {
    ALL(Res.string.groups_mode_all), CHOSEN(Res.string.groups_mode_chosen), NAME(Res.string.groups_mode_name),
}

private val Group.pickMode: ChannelPickMode get() = when {
    allChannels -> ChannelPickMode.ALL
    matchesByName -> ChannelPickMode.NAME
    else -> ChannelPickMode.CHOSEN
}

/** The id the editor gives the group it previews, so the read model computes the channels its name terms take. */
private const val PREVIEW_GROUP_ID = Long.MIN_VALUE

@Composable
private fun ChannelsHeader(
    mode: ChannelPickMode, onMode: (ChannelPickMode) -> Unit, terms: String, onTerms: (String) -> Unit, termsMissing: Boolean, matching: Int,
) {
    Column {
        SectionHeader(stringResource(Res.string.groups_channels))
        val modes = ChannelPickMode.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.xs)) {
            modes.forEachIndexed { i, m ->
                SegmentedButton(mode == m, { onMode(m) }, SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(stringResource(m.label), maxLines = 1) }
            }
        }
        val hint: @Composable (String) -> Unit = { text ->
            Text(text, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when (mode) {
            ChannelPickMode.ALL -> hint(stringResource(Res.string.groups_all_channels_hint))
            ChannelPickMode.CHOSEN -> Unit
            ChannelPickMode.NAME -> {
                OutlinedTextField(
                    terms, onTerms, Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.xs),
                    label = { Text(stringResource(Res.string.groups_name_terms)) },
                    isError = termsMissing,
                    supportingText = { Text(stringResource(if (termsMissing) Res.string.groups_name_terms_missing else Res.string.groups_name_terms_hint)) },
                    singleLine = true,
                )
                SectionHeader(stringResource(Res.string.groups_name_matching, matching))
            }
        }
    }
}

@Composable
private fun FormChips(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) { content() }
