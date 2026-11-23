package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.HiddenCategoriesPref
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import io.gitlab.marcosfariasdev.tyba.core.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.core.library.RuleField
import io.gitlab.marcosfariasdev.tyba.core.library.channelCategories
import io.gitlab.marcosfariasdev.tyba.core.library.rule
import io.gitlab.marcosfariasdev.tyba.core.library.withRule
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.deleteGroup
import io.gitlab.marcosfariasdev.tyba.core.library.moveGroup
import io.gitlab.marcosfariasdev.tyba.core.library.updateGroup
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.selected
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
fun GroupsScreen(library: Library, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Group?>(null) }
    // why: ADR 0046, Material's list-detail layout: the groups are the list pane, the group being edited is the detail pane (its content key is the group id, [NEW_GROUP] for a new one); beside each other where the window has room for two panes, one at a time otherwise
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val panes = rememberListDetailPaneScaffoldNavigator<Long>(scaffoldDirective = directive)
    val selected = panes.currentDestination?.contentKey
    var dirty by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    // why: on two panes the history can hold several groups, and closing the editor means back to the list, not to the group opened before
    suspend fun closeEditor() { while (panes.currentDestination?.contentKey != null && panes.navigateBack(BackNavigationBehavior.PopLatest)) Unit }
    fun discardingDraft(go: () -> Unit) { if (dirty) pending = go else go() }
    fun edit(id: Long) { if (id != selected) discardingDraft { scope.launch { panes.navigateTo(ListDetailPaneScaffoldRole.Detail, id) } } }
    fun leaveEditor() = discardingDraft { scope.launch { closeEditor() } }
    BackHandler(enabled = selected != null) { leaveEditor() }

    ListDetailPaneScaffold(
        directive = directive,
        scaffoldState = panes.scaffoldState,
        listPane = {
            AnimatedPane(Modifier.testTag("groups-list-pane").preferredWidth(GROUPS_LIST_WIDTH)) {
                GroupsList(library, selected, onBack, onEdit = { edit(it ?: NEW_GROUP) }, onDelete = { deleting = it })
            }
        },
        detailPane = {
            AnimatedPane(Modifier.testTag("group-detail-pane")) {
                if (selected == null) EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.groups_pick), Modifier.testTag("group-detail-empty"))
                else key(selected) {
                    GroupEditorScreen(library, selected.takeIf { it != NEW_GROUP }, onDone = { scope.launch { closeEditor() } }, onLeave = if (directive.maxHorizontalPartitions > 1) null else ::leaveEditor, onDirty = { dirty = it })
                }
            }
        },
        paneExpansionState = rememberPaneExpansionState(keyProvider = panes.scaffoldValue, anchors = GroupsPaneAnchors),
        paneExpansionDragHandle = { state ->
            val interaction = remember { MutableInteractionSource() }
            VerticalDragHandle(
                Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("groups-pane-handle"),
                interactionSource = interaction,
            )
        },
    )

    deleting?.let { g ->
        ConfirmDialog(
            title = stringResource(Res.string.groups_delete_title),
            text = stringResource(Res.string.groups_delete_body, g.name),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = { scope.launch { library.deleteGroup(g.id); if (selected == g.id) { dirty = false; closeEditor() } } },
            onDismiss = { deleting = null },
        )
    }
    pending?.let { go ->
        ConfirmDialog(
            title = stringResource(Res.string.groups_discard_title),
            confirmLabel = stringResource(Res.string.groups_discard_confirm),
            destructive = true,
            onConfirm = { pending = null; dirty = false; go() },
            onDismiss = { pending = null },
        )
    }
}

private const val NEW_GROUP = -1L
private val GROUPS_LIST_WIDTH = 360.dp

// why: the list pane's width snaps to narrow, the usual list width, or wide
private val GroupsPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromStart(280.dp),
    PaneExpansionAnchor.Offset.fromStart(GROUPS_LIST_WIDTH),
    PaneExpansionAnchor.Offset.fromStart(520.dp),
)

@Composable
private fun GroupsList(library: Library, selected: Long?, onBack: () -> Unit, onEdit: (Long?) -> Unit, onDelete: (Group) -> Unit) {
    // why: null until loaded, so the first frame is not the empty state
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val mode by remember { library.categoryMode() }.collectAsState(null)
    val hidden = rememberPref(library, HiddenCategoriesPref).value
    val installed = grouped?.extensions.orEmpty()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    var channelsOf by remember { mutableStateOf<Group?>(null) }
    val density by remember { library.density(LayoutScreen.GROUPS) }.collectAsState(null)
    val d = density ?: LayoutScreen.GROUPS.default
    val margin = LocalShell.current.window.windowMargin

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // why: the grid's column count follows the list pane's own width, not the window's
    val width = maxWidth
    val scroll = rememberBarScroll()
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(stringResource(Res.string.groups_title), onBack, scroll = scroll) {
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
                contentPadding = PaddingValues(start = margin, top = Spacing.sm, end = margin, bottom = Spacing.lg),
            ) {
                if (categories.isNotEmpty()) {
                    item(key = "h/groups", span = { GridItemSpan(maxLineSpan) }) { SectionHeader(stringResource(Res.string.groups_yours), 0.dp) }
                    if (groups.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            stringResource(Res.string.groups_yours_none), Modifier.padding(vertical = Spacing.xs),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(groups, key = { _, g -> g.id }) { i, g ->
                    val count = all.countOf(g.id)
                    val typeNames = g.types.map { stringResource(typeLabel(it)) }
                    val sourceNames = g.sources.map { s -> sourceLabel(s, installed) }
                    val summary = listOfNotNull(
                        g.rule?.let { stringResource(Res.string.groups_rule_summary, it.text) },
                        if (typeNames.isEmpty()) null else stringResource(Res.string.groups_types_summary, typeNames.joinToString()),
                        if (sourceNames.isEmpty()) null else stringResource(Res.string.groups_sources_summary, sourceNames.joinToString()),
                    ).joinToString(" · ")
                    val trailing: @Composable () -> Unit = {
                        ReorderButtons(i > 0, i < groups.lastIndex, { scope.launch { library.moveGroup(g.id, i - 1) } }, { scope.launch { library.moveGroup(g.id, i + 1) } })
                        GroupMenu(onEdit = { onEdit(g.id) }, onDelete = { onDelete(g) })
                    }
                    GroupEntry(
                        d.list, g.name, channelsLabel(g.allChannels, count), summary, all.membersOf(g.id), count,
                        stringResource(Res.string.groups_edit), { onEdit(g.id) }, selected = g.id == selected, trailing = trailing,
                    )
                }
                if (categories.isNotEmpty()) {
                    item(key = "h/categories", span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            SectionHeader(stringResource(Res.string.groups_categories), 0.dp)
                            Text(
                                stringResource(Res.string.groups_categories_hint),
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
    selected: Boolean = false, trailing: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // why: beside the editor the list says which group it shows
    val tone = if (selected) MaterialTheme.colorScheme.secondaryContainer else hoverTone(interaction)
    val fade = if (dimmed) Modifier.alpha(DIMMED) else Modifier
    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(channels, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (list) ListItem(
        headlineContent = { Text(name, fade, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("group-row").fillMaxWidth().semantics { this.selected = selected }.background(tone)
            .clickable(interaction, LocalIndication.current, onClickLabel = clickLabel, role = Role.Button, onClick = onClick),
        supportingContent = {
            Column(fade) {
                Text(channels)
                if (summary.isNotEmpty()) Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingContent = {
            Box(fade) {
                if (avatars.isEmpty()) Icon(icon, null, Modifier.size(Sizes.avatar), tint = MaterialTheme.colorScheme.outline)
                else AvatarStack(avatars, total, Sizes.avatar, MaterialTheme.colorScheme.surface, MaterialTheme.typography.labelMedium, 3)
            }
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
    else Column(
        Modifier.testTag("group-card").semantics { this.selected = selected }.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(tone)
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
                    ListItem(
                        headlineContent = { Text(sub.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar) } },
                        trailingContent = { IconAction(Icons.Default.Close, stringResource(Res.string.groups_category_remove, sub.name), { onRemove(sub) }) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.common_done), Icons.Default.Check, onDismiss) },
    )
}

private val TypesSaver = listSaver<Set<ContentType>, String>({ it.map(ContentType::name) }, { it.map(ContentType::valueOf).toSet() })
private val StringsSaver = listSaver<Set<String>, String>({ it.toList() }, { it.toSet() })
private val KeysSaver = listSaver<Set<SubKey>, String>({ it.flatMap { k -> listOf(k.source, k.creatorId) } }, { it.chunked(2).map { (s, c) -> SubKey(s, c) }.toSet() })

private val FieldsSaver = listSaver<Set<RuleField>, String>({ it.map(RuleField::name) }, { it.map(RuleField::valueOf).toSet() })
private val IdsSaver = listSaver<Set<Long>, Long>({ it.toList() }, { it.toSet() })
private val FiltersSaver = listSaver<Set<ChannelFilter>, String>({ it.map(ChannelFilter::name) }, { it.map(ChannelFilter::valueOf).toSet() })

/** Which kinds of channel the editor's list shows, combined; channels in none of them (the ones to add from) always show. */
private enum class ChannelFilter(val label: StringResource) {
    MATCHED(Res.string.groups_filter_matched), ADDED(Res.string.groups_filter_added), BANNED(Res.string.groups_filter_banned),
}

/**
 * The detail pane of the Groups list-detail layout: edits the group [groupId] (a new one when null).
 * [onDone] is after saving, [onLeave] the back arrow (none when the list is beside it), and [onDirty] says whether there are unsaved changes, so the screen can ask before dropping them.
 */
@Composable
fun GroupEditorScreen(library: Library, groupId: Long?, onDone: () -> Unit, onLeave: (() -> Unit)? = onDone, onDirty: (Boolean) -> Unit = {}) {
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    // why: the preview needs item categories even before a saved rule asks for them
    val categories by remember { library.channelCategories() }.collectAsState(emptyMap())
    val title = stringResource(if (groupId == null) Res.string.groups_new else Res.string.groups_edit)
    val model = grouped
    if (model == null) {
        Column(Modifier.fillMaxSize()) { AppBar(title, onLeave) }
        return
    }
    val allSubs = model.subscriptions
    val installed = model.extensions
    val links = model.links

    // why: remembered, so "unsaved changes" compares against the group as it was opened
    val start = remember { model.groups.firstOrNull { it.id == groupId } ?: Group(name = "", position = model.groups.size) }
    val startAdded = remember { model.members.filter { groupId != null && it.groupId == groupId }.map { SubKey(it.source, it.creatorId) }.toSet() }
    val startBanned = remember { model.bans.filter { groupId != null && it.groupId == groupId }.map { SubKey(it.source, it.creatorId) }.toSet() }
    val startExcluded = remember { groupId?.let(model::excludesOf).orEmpty() }
    val startFields = start.ruleFields.ifEmpty { setOf(RuleField.NAME) }
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(start.name) }
    var types by rememberSaveable(stateSaver = TypesSaver) { mutableStateOf(start.types) }
    var sources by rememberSaveable(stateSaver = StringsSaver) { mutableStateOf(start.sources) }
    var all by rememberSaveable { mutableStateOf(start.allChannels) }
    var fields by rememberSaveable(stateSaver = FieldsSaver) { mutableStateOf(startFields) }
    var ruleText by rememberSaveable { mutableStateOf(start.ruleText) }
    var regex by rememberSaveable { mutableStateOf(start.ruleRegex) }
    var added by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(startAdded) }
    var banned by rememberSaveable(stateSaver = KeysSaver) { mutableStateOf(startBanned) }
    var excluded by rememberSaveable(stateSaver = IdsSaver) { mutableStateOf(startExcluded) }
    var filters by rememberSaveable(stateSaver = FiltersSaver) { mutableStateOf(setOf(ChannelFilter.MATCHED, ChannelFilter.ADDED)) }
    var query by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val rule = GroupRule(fields, ruleText, regex).takeIf { it.isActive }
    val dirty = name != start.name || types != start.types || sources != start.sources || all != start.allChannels ||
        rule != start.rule || added != startAdded || banned != startBanned || excluded != startExcluded
    LaunchedEffect(dirty) { onDirty(dirty) }
    DisposableEffect(Unit) { onDispose { onDirty(false) } }
    val withCategories = remember(model, categories) { model.copy(channelCategories = categories) }
    val ruleMatched = remember(withCategories, rule) { rule?.let(withCategories::matching).orEmpty() }
    fun siblings(key: SubKey) = links.siblings(key)
    // why: the groups a rule can leave out (ADR 0042); each left-out match names the groups that hold it
    val others = model.userGroups.filter { !it.allChannels && it.id != groupId }
    val leftOutIn = remember(model, excluded, rule != null) {
        if (rule == null) emptyMap()
        else others.filter { it.id in excluded }.flatMap { g -> model.baseOf(g.id).flatMap { links.siblings(it) }.distinct().map { it to g.name } }.groupBy({ it.first }, { it.second })
    }
    val matched = ruleMatched - leftOutIn.keys
    val addedAll = added.flatMap(::siblings).toSet()
    val bannedAll = banned.flatMap(::siblings).toSet()
    fun inSources(key: SubKey) = sources.isEmpty() || key.source in sources
    fun isMember(key: SubKey) = (key in matched || key in addedAll) && key !in bannedAll && inSources(key)
    // why: the same as ticking in the Groups dialog (ADR 0033), and a creator's subscriptions go together (ADR 0027)
    fun toggle(key: SubKey) {
        val sibs = siblings(key)
        if (isMember(key)) {
            added = added - sibs
            if (key in matched) banned = banned + key
        } else {
            banned = banned - sibs
            if (key !in matched) added = added + key
        }
    }
    val members = allSubs.filter { isMember(it.key) }
    fun leftOut(key: SubKey) = key in ruleMatched && key in leftOutIn && inSources(key)
    fun listed(key: SubKey) = when {
        key in bannedAll -> false
        isMember(key) -> (ChannelFilter.MATCHED in filters && key in matched) || (ChannelFilter.ADDED in filters && key in addedAll)
        leftOut(key) -> ChannelFilter.MATCHED in filters
        else -> true
    }
    val shown = allSubs.filter { listed(it.key) }
    val bannedSubs = if (ChannelFilter.BANNED in filters) allSubs.filter { it.key in bannedAll } else emptyList()
    // why: sorting 1000+ channels on every keystroke elsewhere in the form would stutter; only these inputs change the list
    val rows = remember(shown, members, query) { val picked = members.mapTo(HashSet()) { it.key }; pickerRows(shown, { it in picked }, query) }
    val bannedRows = remember(bannedSubs, query) { pickerRows(bannedSubs, { false }, query) }
    val shell = LocalShell.current
    val margin = shell.window.windowMargin
    val open = { sub: Subscription -> shell.nav.openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar)) }

    Column(Modifier.fillMaxSize()) {
        AppBar(title, onLeave) {
            ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, {
                scope.launch {
                    try {
                        if (groupId == null) library.createGroup(name, types, sources, all, added, if (all) null else rule, banned, excluded)
                        else library.updateGroup(start.copy(name = name, types = types, sources = sources, allChannels = all).withRule(if (all) null else rule), added, banned, excluded)
                        onDone()
                    } catch (e: IllegalArgumentException) {
                        error = e.errorText()
                    }
                }
            })
        }
        // why: the editor is one column on every window; the pane scaffold gives it its width, and the list pane its neighbour
        Box(Modifier.fillMaxSize()) {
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
                            FilterChip(s in sources, { sources = if (s in sources) sources - s else sources + s }, { Text(sourceLabel(s, installed)) })
                        }
                    }
                }
                item {
                    Text(
                        stringResource(Res.string.groups_no_selection_any), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { ModeRow(all) { all = it } }
                if (!all) item {
                    RuleSection(fields, { fields = it }, ruleText, { ruleText = it }, regex, { regex = it }, GroupRule(fields, ruleText, regex).error, matched.count { inSources(it) })
                    if (rule != null && others.isNotEmpty()) ExclusionChips(others, excluded) { excluded = it }
                }
            }
            val channelItems: LazyListScope.() -> Unit = {
                if (!all) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(end = Spacing.gutter), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { SectionHeader(stringResource(Res.string.groups_channels)) }
                            Text(
                                stringResource(Res.string.groups_selected_count, members.size), Modifier.testTag("selected-count"),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedTextField(
                            query, { query = it }, Modifier.testTag("channel-search").fillMaxWidth().padding(horizontal = Spacing.gutter),
                            placeholder = { Text(stringResource(Res.string.groups_channel_search)) },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = if (query.isEmpty()) null else { { IconButton({ query = "" }) { Icon(Icons.Default.Close, stringResource(Res.string.common_clear)) } } },
                            singleLine = true,
                        )
                        FormChips {
                            ChannelFilter.entries.forEach { f ->
                                FilterChip(
                                    f in filters, { filters = if (f in filters) filters - f else filters + f }, { Text(stringResource(f.label)) },
                                    Modifier.testTag("filter-${f.name.lowercase()}"), leadingIcon = { Icon(f.icon, null, Modifier.size(18.dp)) },
                                )
                            }
                        }
                    }
                    if (rows.isEmpty() && bannedRows.isEmpty()) item { Hint(stringResource(Res.string.groups_channels_none)) }
                    items(rows, key = { "${it.source}/${it.creatorId}" }) { sub ->
                        val key = sub.key
                        val member = isMember(key)
                        ChannelRow(
                            sub, sourceLabel(sub.source, installed), member, key in ruleMatched && (member || leftOut(key)), key in addedAll && member,
                            model.alsoIn(key, groupId) - leftOutIn[key].orEmpty().toSet(), if (member) emptyList() else leftOutIn[key].orEmpty(), { open(sub) },
                        ) { toggle(key) }
                    }
                    items(bannedRows, key = { "banned/${it.source}/${it.creatorId}" }) { sub ->
                        Row(
                            Modifier.testTag("banned-row").fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar) }
                            Text(sub.name, Modifier.weight(1f).padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val label = stringResource(Res.string.groups_unban_a11y, sub.name)
                            TextButton({ banned = banned - siblings(sub.key) }, Modifier.semantics { contentDescription = label }) { Text(stringResource(Res.string.groups_unban)) }
                            OpenChannelButton(sub) { open(sub) }
                        }
                    }
                } else item { Hint(stringResource(Res.string.groups_all_channels_hint)) }
            }
            LazyColumn(
                Modifier.testTag("group-editor-list").align(Alignment.TopCenter).widthIn(max = Sizes.formMax).fillMaxSize(),
                // why: the items keep the 16dp gutter; what the window margin adds beyond it goes here (16dp compact, 24dp from medium)
                contentPadding = PaddingValues(start = margin - Spacing.gutter, end = margin - Spacing.gutter, bottom = Spacing.lg),
            ) {
                formItems()
                channelItems()
            }
        }
    }
}

private val ChannelFilter.icon: ImageVector get() = when (this) {
    ChannelFilter.MATCHED -> Icons.Default.AutoAwesome
    ChannelFilter.ADDED -> Icons.Default.PushPin
    ChannelFilter.BANNED -> Icons.Default.Block
}

@Composable
private fun Hint(text: String) = Text(
    text, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun ModeRow(all: Boolean, onAll: (Boolean) -> Unit) {
    SectionHeader(stringResource(Res.string.groups_channels))
    val labels = listOf(Res.string.groups_mode_all, Res.string.groups_mode_chosen)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.xs)) {
        labels.forEachIndexed { i, l ->
            SegmentedButton(all == (i == 0), { onAll(i == 0) }, SegmentedButtonDefaults.itemShape(i, labels.size)) { Text(stringResource(l), maxLines = 1) }
        }
    }
}

private val RuleField.label: StringResource get() = when (this) {
    RuleField.NAME -> Res.string.groups_rule_field_name
    RuleField.DESCRIPTION -> Res.string.groups_rule_field_description
    RuleField.TAGS -> Res.string.groups_rule_field_tags
    RuleField.CATEGORIES -> Res.string.groups_rule_field_categories
}

@Composable
private fun RuleSection(
    fields: Set<RuleField>, onFields: (Set<RuleField>) -> Unit, text: String, onText: (String) -> Unit,
    regex: Boolean, onRegex: (Boolean) -> Unit, regexError: String?, matching: Int,
) {
    Column(Modifier.testTag("rule-section")) {
        SectionHeader(stringResource(Res.string.groups_rule))
        Hint(stringResource(Res.string.groups_rule_hint))
        FormChips {
            RuleField.entries.forEach { f ->
                Row(
                    Modifier.heightIn(min = 48.dp).toggleable(f in fields, role = Role.Checkbox) { onFields(if (it) fields + f else fields - f) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(f in fields, null)
                    Text(stringResource(f.label), Modifier.padding(end = Spacing.sm))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(regex, role = Role.Switch, onValueChange = onRegex).padding(horizontal = Spacing.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.groups_rule_regex), Modifier.weight(1f))
            Switch(regex, null)
        }
        OutlinedTextField(
            text, onText, Modifier.testTag("rule-text").fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.xs),
            label = { Text(stringResource(if (regex) Res.string.groups_rule_pattern else Res.string.groups_rule_terms)) },
            isError = regexError != null,
            supportingText = {
                Text(
                    regexError?.let { stringResource(Res.string.groups_rule_invalid, it) }
                        ?: stringResource(if (regex) Res.string.groups_rule_pattern_hint else Res.string.groups_rule_terms_hint),
                )
            },
            singleLine = true,
        )
        Text(
            stringResource(Res.string.groups_rule_matching, matching), Modifier.testTag("rule-matching").padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** The groups whose channels the rule leaves out (ADR 0042), one chip each. */
@Composable
private fun ExclusionChips(others: List<Group>, excluded: Set<Long>, onChange: (Set<Long>) -> Unit) {
    Column(Modifier.testTag("rule-exclude")) {
        Text(
            stringResource(Res.string.groups_rule_exclude), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
            style = MaterialTheme.typography.labelLarge,
        )
        FormChips {
            others.forEach { g -> FilterChip(g.id in excluded, { onChange(if (g.id in excluded) excluded - g.id else excluded + g.id) }, { Text(g.name) }) }
        }
    }
}

@Composable
private fun OpenChannelButton(sub: Subscription, onOpen: () -> Unit) =
    IconAction(Icons.AutoMirrored.Filled.OpenInNew, stringResource(Res.string.groups_open_channel, sub.name), onOpen, tint = MaterialTheme.colorScheme.onSurfaceVariant)

/**
 * A channel the user ticks in or out; [matched] shows a sparkle and [added] a pin (ADR 0033). A match the rule leaves out is dimmed and
 * names the groups that hold it ([leftOutIn], ADR 0042). [onOpen] opens the channel page.
 */
@Composable
private fun ChannelRow(
    sub: Subscription, sourceName: String, checked: Boolean, matched: Boolean, added: Boolean, also: List<String>, leftOutIn: List<String>,
    onOpen: () -> Unit, onToggle: () -> Unit,
) {
    val fade = if (leftOutIn.isEmpty()) Modifier else Modifier.alpha(DIMMED)
    ListItem(
        headlineContent = { Text(sub.name, Modifier.then(fade), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("channel-row").fillMaxWidth().toggleable(checked, role = Role.Checkbox) { onToggle() },
        supportingContent = {
            Column(fade) {
                Text(sourceName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (also.isNotEmpty()) Text(stringResource(Res.string.groups_also_in, also.joinToString()), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (leftOutIn.isNotEmpty()) Text(stringResource(Res.string.groups_left_out_in, leftOutIn.joinToString()), Modifier.testTag("left-out"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingContent = { Box(Modifier.clearAndSetSemantics {}.then(fade)) { Avatar(sub.name, sub.avatar) } },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(fade) { Row(verticalAlignment = Alignment.CenterVertically) { ReasonIcons(matched, added) } }
                OpenChannelButton(sub, onOpen)
                Checkbox(checked, null)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** Sparkle for matched by the rule, pin for added by hand; each says so to a screen reader. */
@Composable
internal fun ReasonIcons(matched: Boolean, added: Boolean) {
    val tint = MaterialTheme.colorScheme.primary
    if (matched) Icon(Icons.Default.AutoAwesome, stringResource(Res.string.groups_reason_matched), Modifier.size(18.dp), tint = tint)
    if (added) Icon(Icons.Default.PushPin, stringResource(Res.string.groups_reason_added), Modifier.size(18.dp), tint = tint)
}

@Composable
private fun FormChips(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) { content() }
