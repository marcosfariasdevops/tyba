package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_all_channels_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_also_in
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_categories_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_channels
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_channels_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_copied
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_copy
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_hidden
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_hide
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_remove
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_remove_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_show
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_channel_search
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_channels_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_delete
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_delete_body
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_delete_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_discard_confirm
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_discard_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_filter_added
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_filter_banned
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_filter_matched
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_left_out_in
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_media_links
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_media_links_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_mode_all
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_mode_chosen
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_n_channels
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_name
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_new
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_no_selection_any
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_one_channel
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_open_channel
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_exclude
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_field_categories
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_field_description
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_field_name
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_field_tags
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_invalid
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_matching
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_pattern
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_pattern_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_regex
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_summary
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_terms
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_terms_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_selected_count
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_sources
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_sources_summary
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_types_summary
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_unban
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_unban_a11y
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_view_channels
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_yours
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_yours_none
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.HiddenCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.rule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.withRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreateFab
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FabClearance
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupsFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReasonIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.slots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.toggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.visibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.members
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_all_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_no_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.lazy.grid.items as gridItems

/** Groups (docs/ui.md): the groups and categories, with the group editor as a page of its own. Its state is [viewModel]'s. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GroupsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    focus: GroupsFocus? = null,
    onFocusConsumed: () -> Unit = {},
    viewModel: GroupsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val selected = state.selected
    // why: onFocusConsumed is a lambda parameter; remembering it keeps the side effect from capturing a stale one
    val consumeFocus by rememberUpdatedState(onFocusConsumed)
    var appliedFocus by remember { mutableStateOf<Long?>(null) }
    SideEffect {
        val target = focus as? GroupsFocus.UserGroup
        // why: apply each incoming focus once, so a recomposition after the editor opens does not re-run it
        if (target == null) {
            appliedFocus = null
        } else if (appliedFocus != target.groupId) {
            appliedFocus = target.groupId
            viewModel.openEditor(target.groupId)
            consumeFocus()
        }
    }
    // why: docs/ui.md, the editor's draft is saved with the screen, keyed by the group it edits
    val draft = selected?.let { id -> key(id) { rememberSaveable(saver = GroupDraft.Saver) { GroupDraft(id.takeIf { it != NEW_GROUP }) } } }
    fun leaveEditor() = if (draft != null && draft.isDirty) viewModel.askDiscard(true) else viewModel.closeEditor()
    BackHandler(enabled = selected != null) { leaveEditor() }

    Box(modifier) {
        when (selected) {
            null -> GroupsList(
                state,
                onBack,
                onDensity = viewModel::setDensity,
                onEdit = viewModel::openEditor,
                onDelete = viewModel::askDelete,
                events = viewModel.listEvents,
                focusCategory = (focus as? GroupsFocus.AutoCategory)?.category,
                onFocusCategoryConsumed = onFocusConsumed,
            )

            else -> if (draft != null) GroupEditor(state.sources, state.grouped, state.channelCategories, draft, onSave = { viewModel.save(draft) }, onDone = viewModel::closeEditor, onLeave = ::leaveEditor)
        }
    }

    state.deleting?.let { g ->
        ConfirmDialog(
            title = stringResource(SubscriptionsRes.string.groups_delete_title),
            text = stringResource(SubscriptionsRes.string.groups_delete_body, g.name),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = { viewModel.delete(g) },
            onDismiss = { viewModel.askDelete(null) },
        )
    }
    if (state.confirmDiscard) {
        ConfirmDialog(
            title = stringResource(SubscriptionsRes.string.groups_discard_title),
            confirmLabel = stringResource(SubscriptionsRes.string.groups_discard_confirm),
            destructive = true,
            onConfirm = viewModel::closeEditor,
            onDismiss = { viewModel.askDiscard(false) },
        )
    }
}

@Composable
private fun GroupsList(
    state: GroupsUiState,
    onBack: () -> Unit,
    onDensity: (FeedDensity) -> Unit,
    onEdit: (Long?) -> Unit,
    onDelete: (Group) -> Unit,
    events: GroupsListEvents,
    focusCategory: String? = null,
    onFocusCategoryConsumed: () -> Unit = {},
) {
    // why: null until loaded, so the first frame is not the empty state
    val grouped = state.grouped
    val mode = state.mode
    val hidden = state.hidden
    val installed = grouped?.extensions.orEmpty()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val consumeCategoryFocus by rememberUpdatedState(onFocusCategoryConsumed)
    var appliedCategory by remember { mutableStateOf<String?>(null) }
    SideEffect {
        val target = focusCategory
        // why: apply each incoming category focus once, so closing the sheet is not undone by the next recomposition
        if (target == null) {
            appliedCategory = null
        } else if (appliedCategory != target) {
            val all = grouped
            if (all != null) {
                appliedCategory = target
                events.onShowChannels(all.categories.firstOrNull { it.autoCategory == target })
                consumeCategoryFocus()
            }
        }
    }
    val d = state.density
    val margin = LocalShell.current.window.windowMargin
    val gate = LocalContentGate.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll()
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(stringResource(CoreRes.string.groups_title), onBack, scroll = scroll) {
                ViewAction(LayoutScreen.GROUPS, d, width, onDensity)
            }
            val all = grouped
            val groups = all?.userGroups
            // why: by video no channel is filed, and with categorization off they are kept but out of sight
            val categories = if (mode == CategoryMode.CHANNEL) all?.categories.orEmpty() else emptyList()
            val columns = LayoutScreen.GROUPS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)
            val gridState = rememberLazyGridState()
            val reorder = rememberLazyReorder(gridState::slots) { from, onto ->
                val own = groups.orEmpty()
                val to = own.indexOfFirst { groupKey(it) == onto }
                val id = own.firstOrNull { groupKey(it) == from }?.id
                if (id != null && to >= 0) events.onMove(id, to)
            }
            when {
                groups == null || mode == null -> {}

                groups.isEmpty() && categories.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(SubscriptionsRes.string.groups_empty), actionLabel = stringResource(SubscriptionsRes.string.groups_new), onAction = { onEdit(null) })

                else -> LazyVerticalGrid(
                    GridCells.Fixed(columns),
                    Modifier.fillMaxSize(),
                    gridState,
                    contentPadding = PaddingValues(start = margin, top = Spacing.sm, end = margin, bottom = FabClearance),
                ) {
                    if (categories.isNotEmpty()) {
                        item(key = "h/groups", span = { GridItemSpan(maxLineSpan) }) { SectionHeader(stringResource(SubscriptionsRes.string.groups_yours), 0.dp) }
                        if (groups.isEmpty()) {
                            item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    stringResource(SubscriptionsRes.string.groups_yours_none),
                                    Modifier.padding(vertical = Spacing.xs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    itemsIndexed(groups, key = { _, g -> groupKey(g) }) { i, g ->
                        val members = remember(all, g.id, gate) { all.membersOf(g.id).filter { gate.visibility(it) != ContentVisibility.HIDE } }
                        val count = members.size
                        val typeNames = g.types.map { stringResource(typeLabel(it)) }
                        val sourceNames = g.sources.map { s -> sourceLabel(s, installed) }
                        val summary = listOfNotNull(
                            g.rule?.let { stringResource(SubscriptionsRes.string.groups_rule_summary, it.text) },
                            if (typeNames.isEmpty()) null else stringResource(SubscriptionsRes.string.groups_types_summary, typeNames.joinToString()),
                            if (sourceNames.isEmpty()) null else stringResource(SubscriptionsRes.string.groups_sources_summary, sourceNames.joinToString()),
                        ).joinToString(" · ")
                        val edit = { onEdit(g.id) }
                        val channels = { events.onShowChannels(g) }
                        val delete = { onDelete(g) }
                        val move: (Int) -> Unit = { by -> events.onMove(g.id, i + by) }
                        val trailing: @Composable () -> Unit = {
                            DragGrip(reorder.dragged == groupKey(g), Modifier.reorderHandle(reorder, groupKey(g), columns == 1))
                            GroupMenu(edit, channels, delete)
                        }
                        Box(Modifier.reorderShift(reorder, groupKey(g))) {
                            GroupEntry(
                                d.list, g.name, channelsLabel(g.allChannels, count), summary, members, count,
                                stringResource(CoreRes.string.groups_edit), edit, menu = { GroupMenuItems(edit, channels, delete, it) }, trailing = trailing,
                                modifier = Modifier.moveKeys(i > 0, i < groups.lastIndex, move),
                                moveActions = moveActions(i > 0, i < groups.lastIndex, move),
                            )
                        }
                    }
                    if (categories.isNotEmpty()) {
                        item(key = "h/categories", span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                SectionHeader(stringResource(CoreRes.string.groups_categories), 0.dp)
                                Text(
                                    stringResource(SubscriptionsRes.string.groups_categories_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        gridItems(categories, key = { it.id }) { c ->
                            val members = remember(all, c.id, gate) { all.membersOf(c.id).filter { gate.visibility(it) != ContentVisibility.HIDE } }
                            val count = members.size
                            val name = categoryLabelOrSourceName(c.name)
                            val isHidden = c.autoCategory in hidden
                            val hide = { events.onSetCategoryHidden(checkNotNull(c.autoCategory), !isHidden) }
                            val copy = {
                                events.onCopyCategory(c.id, name) { copied -> scope.launch { notices.show(getString(SubscriptionsRes.string.groups_category_copied, copied)) } }
                            }
                            val channels = { events.onShowChannels(c) }
                            GroupEntry(
                                d.list, name, channelsLabel(false, count), if (isHidden) stringResource(SubscriptionsRes.string.groups_category_hidden) else "",
                                members, count, stringResource(SubscriptionsRes.string.groups_category_channels), channels,
                                dimmed = isHidden,
                                icon = categoryIcon(c.name),
                                menu = { CategoryMenuItems(isHidden, hide, copy, channels, it) },
                                trailing = { CategoryMenu(isHidden, hide, copy, channels) },
                            )
                        }
                    }
                }
            }
        }
        CreateFab(stringResource(SubscriptionsRes.string.groups_new), { onEdit(null) })
    }

    state.channelsOf?.let { c ->
        CategoryChannelsDialog(
            if (c.autoCategory != null) categoryLabelOrSourceName(c.name) else c.name,
            grouped?.membersOf(c.id).orEmpty(),
            // why: a group of your own changes its channels in its editor; only a category takes a channel out here
            onRemove = if (c.autoCategory != null) { sub -> events.onRemoveFromCategory(c.id, sub.key) } else null,
            onDismiss = { events.onShowChannels(null) },
        )
    }
}

@Composable
private fun channelsLabel(allChannels: Boolean, count: Int): String = when {
    allChannels -> stringResource(CoreRes.string.groups_all_channels)
    count == 0 -> stringResource(CoreRes.string.groups_no_channels)
    count == 1 -> stringResource(SubscriptionsRes.string.groups_one_channel)
    else -> stringResource(SubscriptionsRes.string.groups_n_channels, count)
}

private const val SHOWN_AVATARS = 4

// why: a category's id is a row id of the same table as a group's, so the grid's keys tell the two apart
private fun groupKey(g: Group) = "group/${g.id}"

@Composable
private fun GroupEntry(
    list: Boolean,
    name: String,
    channels: String,
    summary: String,
    avatars: List<Subscription>,
    total: Int,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    icon: ImageVector = Icons.AutoMirrored.Outlined.Label,
    selected: Boolean = false,
    moveActions: List<CustomAccessibilityAction> = emptyList(),
    menu: @Composable ColumnScope.(close: () -> Unit) -> Unit,
    trailing: @Composable () -> Unit,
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
    ContextMenuBox(menu) { right ->
        if (list) {
            ListItem(
                headlineContent = { Text(name, fade, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = modifier.then(right).testTag("group-row").fillMaxWidth().semantics {
                    this.selected = selected
                    customActions = moveActions
                }.background(tone)
                    .clickable(interaction, LocalIndication.current, onClickLabel = clickLabel, role = Role.Button, onClick = onClick),
                supportingContent = {
                    Column(fade) {
                        Text(channels)
                        if (summary.isNotEmpty()) Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                leadingContent = {
                    Box(fade) {
                        if (avatars.isEmpty()) {
                            Icon(icon, null, Modifier.size(Sizes.avatar), tint = MaterialTheme.colorScheme.outline)
                        } else {
                            AvatarStack(avatars, total, Sizes.avatar, MaterialTheme.colorScheme.surface, MaterialTheme.typography.labelMedium, 3)
                        }
                    }
                },
                trailingContent = trailing,
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        } else {
            Column(
                modifier.then(right).testTag("group-card").semantics {
                    this.selected = selected
                    customActions = moveActions
                }.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(tone)
                    .clickable(interaction, LocalIndication.current, onClickLabel = clickLabel, role = Role.Button, onClick = onClick).padding(Spacing.sm),
            ) {
                val ring = MaterialTheme.colorScheme.surfaceContainerHigh
                Box(
                    Modifier.fillMaxWidth().aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.large).background(ring).then(fade),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatars.isEmpty()) {
                        Icon(icon, null, Modifier.fillMaxHeight(0.35f).aspectRatio(CardShape.SQUARE.aspect), tint = MaterialTheme.colorScheme.outline)
                    } else {
                        AvatarStack(avatars, total, Sizes.avatarLarge, ring, MaterialTheme.typography.titleMedium)
                    }
                }
                Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    text(Modifier.weight(1f).then(fade))
                    trailing()
                }
            }
        }
    }
}

private const val DIMMED = 0.5f

// why: the last slot becomes the "+n" circle when members overflow, so the row never exceeds [max] circles
@Composable
private fun AvatarStack(avatars: List<Subscription>, total: Int, size: Dp, ring: Color, plusStyle: TextStyle, max: Int = SHOWN_AVATARS) {
    val gate = LocalContentGate.current
    val shown = if (total > max) max - 1 else avatars.size.coerceAtMost(max)
    // why: initials and the "+n" are pictures; the card's channel count says it
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(-size / 4)) {
        avatars.take(shown).map(gate::drawn).forEach { Box(Modifier.border(2.dp, ring, CircleShape)) { Avatar(it.name, it.avatar, size, source = it.source) } }
        if (total > max) {
            Box(
                Modifier.size(size).border(2.dp, ring, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) { Text("+${total - shown}", style = plusStyle, color = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
    }
}

@Composable
private fun GroupMenu(onEdit: () -> Unit, onChannels: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(menu, { menu = false }) { GroupMenuItems(onEdit, onChannels, onDelete) { menu = false } }
    }
}

/** The group's actions, in the overflow menu and in the right-click menu. */
@Composable
private fun GroupMenuItems(onEdit: () -> Unit, onChannels: () -> Unit, onDelete: () -> Unit, close: () -> Unit) {
    DropdownMenuItem({ Text(stringResource(CoreRes.string.groups_edit)) }, {
        close()
        onEdit()
    }, leadingIcon = { Icon(Icons.Default.Edit, null) })
    DropdownMenuItem({ Text(stringResource(SubscriptionsRes.string.groups_view_channels)) }, {
        close()
        onChannels()
    }, leadingIcon = { Icon(Icons.Default.Groups, null) })
    DropdownMenuItem({ Text(stringResource(SubscriptionsRes.string.groups_delete)) }, {
        close()
        onDelete()
    }, leadingIcon = { Icon(Icons.Default.Delete, null) })
}

@Composable
private fun CategoryMenu(hidden: Boolean, onHide: () -> Unit, onCopy: () -> Unit, onChannels: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), { menu = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(menu, { menu = false }) {
            CategoryMenuItems(hidden, onHide, onCopy, onChannels) { menu = false }
        }
    }
}

/** The category's actions, in the overflow menu and in the right-click menu. */
@Composable
private fun CategoryMenuItems(hidden: Boolean, onHide: () -> Unit, onCopy: () -> Unit, onChannels: () -> Unit, close: () -> Unit) {
    DropdownMenuItem(
        { Text(stringResource(if (hidden) SubscriptionsRes.string.groups_category_show else SubscriptionsRes.string.groups_category_hide)) },
        {
            close()
            onHide()
        },
        leadingIcon = { Icon(if (hidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, null) },
    )
    DropdownMenuItem({ Text(stringResource(SubscriptionsRes.string.groups_category_copy)) }, {
        close()
        onCopy()
    }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) })
    DropdownMenuItem({ Text(stringResource(SubscriptionsRes.string.groups_category_channels)) }, {
        close()
        onChannels()
    }, leadingIcon = { Icon(Icons.Default.PersonRemove, null) })
}

@Composable
private fun CategoryChannelsDialog(name: String, members: List<Subscription>, onRemove: ((Subscription) -> Unit)?, onDismiss: () -> Unit) {
    val gate = LocalContentGate.current
    val left = remember(members, gate) { members.filter { gate.visibility(it) != ContentVisibility.HIDE } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SubscriptionsRes.string.groups_category_channels_title, name), Modifier.semantics { heading() }) },
        text = {
            LazyColumn {
                if (onRemove != null) {
                    item {
                        Text(
                            stringResource(SubscriptionsRes.string.groups_category_remove_hint),
                            Modifier.padding(bottom = Spacing.sm),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(left, key = { "${it.source}/${it.creatorId}" }) { sub ->
                    val shown = gate.drawn(sub)
                    ListItem(
                        headlineContent = { Text(shown.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Box(Modifier.clearAndSetSemantics {}) { Avatar(shown.name, shown.avatar, source = sub.source) } },
                        trailingContent = onRemove?.let { remove -> { IconAction(Icons.Default.Close, stringResource(SubscriptionsRes.string.groups_category_remove, shown.name), { remove(sub) }) } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                if (left.size < members.size) item(key = "left-out") { LeftOutNote(members.size - left.size, Modifier.padding(vertical = Spacing.sm)) }
            }
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_done), Icons.Default.Check, onDismiss) },
    )
}

/**
 * The editor of [draft] over [model] and [categories] (the group editor's own reads, null until loaded); [onSave] saves it and returns whether it did, then [onDone] runs.
 * [GroupsScreen] keeps the draft so it can ask before dropping unsaved changes.
 */
@Composable
fun GroupEditor(
    sources: InstalledSources,
    model: GroupedSubscriptions?,
    categories: Map<SubKey, Set<String>>,
    draft: GroupDraft,
    onSave: suspend () -> Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onLeave: (() -> Unit)? = onDone,
) {
    val title = stringResource(if (draft.groupId == null) SubscriptionsRes.string.groups_new else CoreRes.string.groups_edit)
    DisposableEffect(model, categories) {
        if (model != null) draft.load(model.copy(channelCategories = categories))
        onDispose {}
    }
    if (model == null || !draft.ready) {
        Column(Modifier.fillMaxSize()) { AppBar(title, onLeave) }
        return
    }
    val allSubs = model.subscriptions
    val installed = model.extensions
    val scope = rememberCoroutineScope()
    val groupId = draft.groupId
    val members = draft.members
    // why: sorting 1000+ channels on every keystroke elsewhere in the form would stutter; only these inputs change the list
    val listed = remember(draft.listed, members, draft.query) {
        val picked = members.mapTo(HashSet()) { it.key }
        pickerRows(draft.listed, { it in picked }, draft.query)
    }
    val bannedListed = remember(draft.bannedListed, draft.query) { pickerRows(draft.bannedListed, { false }, draft.query) }
    // why: the gate only changes what is drawn and counted; the draft keeps every member, so saving takes none out
    val gate = LocalContentGate.current
    val hidden = remember(allSubs, gate) { allSubs.filter { gate.visibility(it) == ContentVisibility.HIDE }.mapTo(HashSet()) { it.key } }
    val rows = remember(listed, hidden) { listed.filter { it.key !in hidden } }
    val bannedRows = remember(bannedListed, hidden) { bannedListed.filter { it.key !in hidden } }
    val shell = LocalShell.current
    val margin = shell.window.windowMargin
    val open = { sub: Subscription -> shell.nav.openSubscription(sub) }
    Column(modifier.fillMaxSize()) {
        AppBar(title, onLeave) {
            ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, {
                scope.launch { if (onSave()) onDone() }
            })
        }
        // why: the editor is one column on every window; the pane scaffold gives it its width, and the list pane its neighbour
        Box(Modifier.fillMaxSize()) {
            val formItems: LazyListScope.() -> Unit = {
                item {
                    VoiceTextField(
                        draft.name,
                        { draft.name = it },
                        Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.lg),
                        label = { Text(stringResource(SubscriptionsRes.string.groups_name)) },
                        isError = draft.error != null,
                        supportingText = draft.error?.let { { Text(it) } },
                        singleLine = true,
                    )
                }
                item {
                    SectionHeader(stringResource(CoreRes.string.groups_content_types))
                    FormChips {
                        ContentType.entries.forEach { t ->
                            FilterChip(t in draft.types, { draft.types = if (t in draft.types) draft.types - t else draft.types + t }, { Text(stringResource(typeLabel(t))) })
                        }
                    }
                }
                val available = allSubs.map { it.source }.distinct()
                if (available.isNotEmpty()) {
                    item {
                        SectionHeader(stringResource(SubscriptionsRes.string.groups_sources))
                        FormChips {
                            available.forEach { s ->
                                FilterChip(s in draft.sources, { draft.sources = if (s in draft.sources) draft.sources - s else draft.sources + s }, { Text(sourceLabel(s, installed)) })
                            }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(SubscriptionsRes.string.groups_no_selection_any),
                        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { ModeRow(draft.allChannels) { draft.allChannels = it } }
                if (!draft.allChannels) {
                    item {
                        RuleSection(draft.fields, { draft.fields = it }, draft.ruleText, { draft.ruleText = it }, draft.regex, { draft.regex = it }, GroupRule(draft.fields, draft.ruleText, draft.regex).error, draft.matchedInSources(hidden))
                        if (draft.rule != null && draft.others.isNotEmpty()) ExclusionChips(draft.others, draft.excluded) { draft.excluded = it }
                    }
                }
            }
            val channelItems: LazyListScope.() -> Unit = {
                if (!draft.allChannels) {
                    item {
                        val selected = members.count { it.key !in hidden }
                        Row(Modifier.fillMaxWidth().padding(end = Spacing.gutter), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { SectionHeader(stringResource(CoreRes.string.groups_channels)) }
                            Text(
                                pluralStringResource(SubscriptionsRes.plurals.groups_selected_count, selected, selected),
                                Modifier.testTag("selected-count"),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        VoiceTextField(
                            draft.query,
                            { draft.query = it },
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter),
                            fieldModifier = Modifier.testTag("channel-search"),
                            placeholder = { Text(stringResource(SubscriptionsRes.string.groups_channel_search)) },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = if (draft.query.isEmpty()) {
                                null
                            } else {
                                { Tip(stringResource(CoreRes.string.common_clear)) { IconButton({ draft.query = "" }) { Icon(Icons.Default.Close, stringResource(CoreRes.string.common_clear)) } } }
                            },
                            singleLine = true,
                        )
                        FormChips {
                            ChannelFilter.entries.forEach { f ->
                                FilterChip(
                                    f in draft.filters,
                                    { draft.filters = if (f in draft.filters) draft.filters - f else draft.filters + f },
                                    { Text(stringResource(f.label)) },
                                    Modifier.testTag("filter-${f.name.lowercase()}"),
                                    leadingIcon = { Icon(f.icon, null, Modifier.size(18.dp)) },
                                )
                            }
                        }
                    }
                    val linkRows = draft.listedMediaLinks.filter { gate.visibility(it) != ContentVisibility.HIDE }
                    val leftOut = listed.size - rows.size + bannedListed.size - bannedRows.size + draft.listedMediaLinks.size - linkRows.size
                    if (linkRows.isNotEmpty()) {
                        item("media-links") {
                            SectionHeader(stringResource(SubscriptionsRes.string.groups_media_links))
                            Hint(stringResource(SubscriptionsRes.string.groups_media_links_hint))
                        }
                    }
                    items(linkRows, key = { "link/${it.id}" }) { l -> MediaLinkTickRow(sources, l, l.id in draft.mediaLinks) { draft.toggleMediaLink(l.id) } }
                    if (listed.isEmpty() && bannedListed.isEmpty()) item { Hint(stringResource(SubscriptionsRes.string.groups_channels_none)) }
                    items(rows, key = { "${it.source}/${it.creatorId}" }) { sub ->
                        val key = sub.key
                        val member = draft.isMember(key)
                        ChannelRow(
                            sub,
                            sourceLabel(sub.source, installed),
                            member,
                            key in draft.ruleMatched && (member || draft.leftOut(key)),
                            draft.isAdded(key) && member,
                            model.alsoIn(key, groupId) - draft.leftOutIn[key].orEmpty().toSet(),
                            if (member) emptyList() else draft.leftOutIn[key].orEmpty(),
                            { open(sub) },
                        ) { draft.toggle(key) }
                    }
                    items(bannedRows, key = { "banned/${it.source}/${it.creatorId}" }) { sub ->
                        val shown = gate.drawn(sub)
                        Row(
                            Modifier.testTag("banned-row").fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.clearAndSetSemantics {}) { Avatar(shown.name, shown.avatar, source = sub.source) }
                            Text(shown.name, Modifier.weight(1f).padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val label = stringResource(SubscriptionsRes.string.groups_unban_a11y, shown.name)
                            TextButton({ draft.unban(sub.key) }, Modifier.semantics { contentDescription = label }) { Text(stringResource(SubscriptionsRes.string.groups_unban)) }
                            OpenChannelButton(shown.name) { open(sub) }
                        }
                    }
                    if (leftOut > 0) item("left-out") { LeftOutNote(leftOut, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs)) }
                } else {
                    item { Hint(stringResource(SubscriptionsRes.string.groups_all_channels_hint)) }
                }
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

private val ChannelFilter.label: StringResource get() = when (this) {
    ChannelFilter.MATCHED -> SubscriptionsRes.string.groups_filter_matched
    ChannelFilter.ADDED -> SubscriptionsRes.string.groups_filter_added
    ChannelFilter.BANNED -> SubscriptionsRes.string.groups_filter_banned
}

private val ChannelFilter.icon: ImageVector get() = when (this) {
    ChannelFilter.MATCHED -> Icons.Default.AutoAwesome
    ChannelFilter.ADDED -> Icons.Default.PushPin
    ChannelFilter.BANNED -> Icons.Default.Block
}

@Composable
private fun Hint(text: String) = Text(
    text,
    Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun ModeRow(all: Boolean, onAll: (Boolean) -> Unit) {
    SectionHeader(stringResource(CoreRes.string.groups_channels))
    val labels = listOf(SubscriptionsRes.string.groups_mode_all, SubscriptionsRes.string.groups_mode_chosen)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.xs)) {
        labels.forEachIndexed { i, l ->
            SegmentedButton(all == (i == 0), { onAll(i == 0) }, SegmentedButtonDefaults.itemShape(i, labels.size)) { Text(stringResource(l), maxLines = 1) }
        }
    }
}

private val RuleField.label: StringResource get() = when (this) {
    RuleField.NAME -> SubscriptionsRes.string.groups_rule_field_name
    RuleField.DESCRIPTION -> SubscriptionsRes.string.groups_rule_field_description
    RuleField.TAGS -> SubscriptionsRes.string.groups_rule_field_tags
    RuleField.CATEGORIES -> SubscriptionsRes.string.groups_rule_field_categories
}

@Composable
private fun RuleSection(
    fields: Set<RuleField>,
    onFields: (Set<RuleField>) -> Unit,
    text: String,
    onText: (String) -> Unit,
    regex: Boolean,
    onRegex: (Boolean) -> Unit,
    regexError: String?,
    matching: Int,
) {
    Column(Modifier.testTag("rule-section")) {
        SectionHeader(stringResource(SubscriptionsRes.string.groups_rule))
        Hint(stringResource(SubscriptionsRes.string.groups_rule_hint))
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
            Text(stringResource(SubscriptionsRes.string.groups_rule_regex), Modifier.weight(1f))
            Switch(regex, null)
        }
        VoiceTextField(
            text,
            onText,
            Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.xs),
            fieldModifier = Modifier.testTag("rule-text"),
            dictates = !regex,
            label = { Text(stringResource(if (regex) SubscriptionsRes.string.groups_rule_pattern else SubscriptionsRes.string.groups_rule_terms)) },
            isError = regexError != null,
            supportingText = {
                Text(
                    regexError?.let { stringResource(SubscriptionsRes.string.groups_rule_invalid, it) }
                        ?: stringResource(if (regex) SubscriptionsRes.string.groups_rule_pattern_hint else SubscriptionsRes.string.groups_rule_terms_hint),
                )
            },
            singleLine = true,
        )
        Text(
            stringResource(SubscriptionsRes.string.groups_rule_matching, matching),
            Modifier.testTag("rule-matching").padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** The groups whose channels the rule leaves out (docs/library.md), one chip each. */
@Composable
private fun ExclusionChips(others: List<Group>, excluded: Set<Long>, onChange: (Set<Long>) -> Unit) {
    Column(Modifier.testTag("rule-exclude")) {
        Text(
            stringResource(SubscriptionsRes.string.groups_rule_exclude),
            Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
            style = MaterialTheme.typography.labelLarge,
        )
        FormChips {
            others.forEach { g -> FilterChip(g.id in excluded, { onChange(if (g.id in excluded) excluded - g.id else excluded + g.id) }, { Text(g.name) }) }
        }
    }
}

@Composable
private fun OpenChannelButton(name: String, onOpen: () -> Unit) = IconAction(Icons.AutoMirrored.Filled.OpenInNew, stringResource(SubscriptionsRes.string.groups_open_channel, name), onOpen, tint = MaterialTheme.colorScheme.onSurfaceVariant)

/**
 * A channel the user ticks in or out; [matched] shows a sparkle and [added] a pin (docs/library.md). A match the rule leaves out is dimmed and
 * names the groups that hold it ([leftOutIn], docs/library.md). [onOpen] opens the channel page.
 */
@Composable
private fun ChannelRow(
    sub: Subscription,
    sourceName: String,
    checked: Boolean,
    matched: Boolean,
    added: Boolean,
    also: List<String>,
    leftOutIn: List<String>,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    val fade = if (leftOutIn.isEmpty()) Modifier else Modifier.alpha(DIMMED)
    val shown = LocalContentGate.current.drawn(sub)
    ListItem(
        headlineContent = { Text(shown.name, Modifier.then(fade), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("channel-row").fillMaxWidth().toggleable(checked, role = Role.Checkbox) { onToggle() },
        supportingContent = {
            Column(fade) {
                Text(sourceName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (also.isNotEmpty()) Text(stringResource(SubscriptionsRes.string.groups_also_in, also.joinToString()), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (leftOutIn.isNotEmpty()) Text(stringResource(SubscriptionsRes.string.groups_left_out_in, leftOutIn.joinToString()), Modifier.testTag("left-out"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingContent = { Box(Modifier.clearAndSetSemantics {}.then(fade)) { Avatar(shown.name, shown.avatar, source = sub.source) } },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(fade) { Row(verticalAlignment = Alignment.CenterVertically) { ReasonIcons(matched, added) } }
                OpenChannelButton(shown.name, onOpen)
                Checkbox(checked, null)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** A media link the group can tick (ADR 0006): its avatar, name and each member's source and type icons. Ticking it ticks none of its members. */
@Composable
private fun MediaLinkTickRow(sources: InstalledSources, link: MediaLinkView, checked: Boolean, onToggle: () -> Unit) {
    val shown = LocalContentGate.current.drawn(link)
    ListItem(
        headlineContent = { Text(shown.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("media-link-row").fillMaxWidth().toggleable(checked, role = Role.Checkbox) { onToggle() },
        supportingContent = { MemberIcons(shown.members.map { it.key to it.member.type }, sources, 14.dp) },
        leadingContent = { Box(Modifier.clearAndSetSemantics {}) { Avatar(shown.name, shown.avatar, source = shown.avatarMember?.source) } },
        trailingContent = { Checkbox(checked, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun FormChips(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) { content() }
