package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_always_archive
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_always_archive_on
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_failed_badge
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_menu
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_search
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_source_missing
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_upload_gap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.includes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.subscriptionsOnScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipChannelsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupTickRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InboxMenuItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NotifyMenuItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.onSecondaryClick
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilteredList
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.SuggestedLinksDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.SuggestedLinksEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.members
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_manage_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_retry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Subscriptions (docs/ui.md): the channels and media links, narrowed by the search and the filters. Its state is [viewModel]'s. */
@Composable
fun SubscriptionsScreen(onManageGroups: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SubscriptionsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val events = SubscriptionsEvents(
        viewModel::search, viewModel::openGroups, viewModel::closeGroups, viewModel::saveGroups, viewModel::pickLink,
        viewModel::showSuggestions, viewModel::askUnsubscribe, viewModel::unsubscribe, viewModel::toggleAlwaysArchive,
        viewModel::inspect, viewModel::setDensity, viewModel::refresh, viewModel::setNotify, viewModel::setShowInInbox,
        viewModel::dismissSuggestion, viewModel::onScreen,
    )
    SubscriptionsContent(state, viewModel.query, viewModel.filters, events, onManageGroups, onBack, modifier)
}

/** What Subscriptions asks of its ViewModel; each is one of [SubscriptionsViewModel]'s functions. */
class SubscriptionsEvents(
    val onQuery: (String) -> Unit,
    val onGroups: (List<SubKey>, Long?) -> Unit,
    val onCloseGroups: () -> Unit,
    val onSaveGroups: (List<SubKey>, Set<Long>, Long?) -> Unit,
    val onPickLink: (SubKey?) -> Unit,
    val onSuggestions: (Boolean) -> Unit,
    val onAskUnsubscribe: (Subscription?) -> Unit,
    val onUnsubscribe: (Subscription) -> Unit,
    val onAlwaysArchive: (Subscription) -> Unit,
    val onInspect: (ChipInspect?) -> Unit,
    val onSetDensity: (FeedDensity) -> Unit,
    val onRefresh: () -> Unit,
    val onNotify: (Subscription, NotifyMode) -> Unit,
    val onShowInInbox: (Subscription, Boolean) -> Unit,
    val onDismissSuggestion: (LinkSuggestion) -> Unit,
    val onScreen: (List<Subscription>) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionsContent(
    state: SubscriptionsUiState,
    query: String,
    filters: FacetFilters,
    events: SubscriptionsEvents,
    onManageGroups: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    // why: null until loaded, so the first frame is not "no subscriptions"
    val loaded = state.subscriptions
    val groups = state.choices?.groups
    val memberships = state.memberships
    val extensions = state.sources.installed.orEmpty()
    val grouped = state.grouped
    val categoriesOf = state.categoriesOf
    val shell = LocalShell.current
    val suggestions = state.suggestions
    val d = state.density
    val gridState = rememberLazyGridState()

    val subs = loaded.orEmpty()
    val rows = state.rows
    val facetLabel: @Composable (FacetValue) -> String = { subscriptionFacetName(it, groups.orEmpty(), extensions) }
    // why: under heavy load (after a big import) avatars come only for the channels on screen, once scrolling settles
    val latestRows by rememberUpdatedState(rows)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            val on = subscriptionsOnScreen(latestRows, keys.toSet())
            events.onScreen(on)
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val search = rememberBarSearch(query, events.onQuery)
        val scroll = rememberBarScroll(BarKind.Search)
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(CoreRes.string.nav_subscriptions), onBack, search = search.spec(stringResource(SubscriptionsRes.string.subs_search)), scroll = scroll) {
                ViewAction(LayoutScreen.SUBSCRIPTIONS, d, width, events.onSetDensity)
                BarAction(Icons.AutoMirrored.Outlined.Label, stringResource(CoreRes.string.subs_manage_groups), onManageGroups)
            }
            FacetFilteredList(
                filters,
                state.filter,
                width,
                "subs",
                name = facetLabel,
                chipModifier = { value -> Modifier.inspectable(value, groups.orEmpty(), events.onInspect) },
            ) { mainWidth ->
                // why: only the list moves the bar; the editor's pane scrolling it away would change the pane's own height under the scroll
                Column(Modifier.fillMaxSize().barScroll(scroll)) {
                    FacetFilterBar(filters, state.filter, "subs", name = facetLabel)
                    RefreshBox(state.refreshing, events.onRefresh) {
                        when {
                            loaded == null -> {}

                            rows.isEmpty() && !state.narrowed -> EmptyState(Icons.Outlined.Subscriptions, stringResource(SubscriptionsRes.string.subs_empty), actionLabel = stringResource(CoreRes.string.nav_settings), onAction = { shell.nav.openSettings(SettingsSection.TRANSFER) })

                            rows.isEmpty() -> NoMatchState(Icons.Outlined.Subscriptions, {
                                events.onQuery("")
                                filters.clear()
                            })

                            else -> {
                                // why: a row pads itself by the window margin; a cell insets by 8dp, so its grid pads by the rest
                                val edge = if (d.list) 0.dp else maxOf(0.dp, LocalGridMargin.current - Spacing.sm)
                                Box(Modifier.fillMaxSize()) {
                                    LazyVerticalGrid(
                                        GridCells.Fixed(LayoutScreen.SUBSCRIPTIONS.columnsFor(d, mainWidth.value.toInt(), LocalCompactWindow.current)),
                                        Modifier.fillMaxSize(),
                                        gridState,
                                        contentPadding = PaddingValues(start = edge, top = Spacing.sm, end = edge, bottom = Spacing.lg),
                                    ) {
                                        if (suggestions.isNotEmpty()) item(key = "suggested", span = { GridItemSpan(maxLineSpan) }) { SuggestedLinksEntry(suggestions.size) { events.onSuggestions(true) } }
                                        items(rows, key = { it.key }) { row ->
                                            var menu by remember { mutableStateOf(false) }
                                            when (row) {
                                                is SubscriptionRow.Single -> {
                                                    val sub = row.subscription
                                                    val status = sub.sourceLimitRetryAt()?.let { stringResource(CoreRes.string.updates_retry, clockTime(it)) }
                                                        ?: sourceLabel(sub.source, extensions, stringResource(SubscriptionsRes.string.subs_source_missing, sub.source)) +
                                                        sub.uploadGapMillis?.let { " · " + stringResource(SubscriptionsRes.string.subs_upload_gap, span(it)) }.orEmpty()
                                                    val label = if (sub.kind == SubscriptionKind.SERIES) stringResource(CoreRes.string.series_badge) + " · " + status else status
                                                    val open = { shell.nav.openSubscription(sub) }
                                                    val gestures = Modifier.menuGestures({ menu = true }, open)
                                                    Box {
                                                        if (d.list) {
                                                            ChannelRow(sub, label, categoriesOf[sub.key], gestures)
                                                        } else {
                                                            // why: the cell's ripple follows its rounded shape, so the clip comes before the gestures
                                                            ChannelCell(sub, label, categoriesOf[sub.key], Modifier.clip(MaterialTheme.shapes.large).then(gestures))
                                                        }
                                                        ChannelMenu(menu, { menu = false }, sub, { events.onGroups(listOf(sub.key), null) }, { events.onPickLink(sub.key) }, { events.onAskUnsubscribe(sub) }, { events.onAlwaysArchive(sub) }, state.newUploads, { mode -> events.onNotify(sub, mode) }) { on -> events.onShowInInbox(sub, on) }
                                                    }
                                                }

                                                is SubscriptionRow.Linked -> {
                                                    val c = row.link
                                                    val open = { shell.nav.openMediaLink(MediaLinkRoute(c.id, c.name)) }
                                                    Box {
                                                        MediaLinkEntry(state.sources, c, d.list, (if (d.list) Modifier else Modifier.clip(MaterialTheme.shapes.large)).menuGestures({ menu = true }, open))
                                                        DropdownMenu(menu, { menu = false }) {
                                                            DropdownMenuItem({ Text(stringResource(CoreRes.string.media_link_open)) }, {
                                                                menu = false
                                                                open()
                                                            }, leadingIcon = { Icon(Icons.Default.Person, null) })
                                                            DropdownMenuItem(
                                                                { Text(stringResource(SubscriptionsRes.string.subs_groups_menu)) },
                                                                {
                                                                    menu = false
                                                                    events.onGroups(emptyList(), c.id)
                                                                },
                                                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    ListScrollbar(gridState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.linkFor?.let { key -> subs.firstOrNull { it.key == key }?.let { sub -> AddToMediaLinkScreen(sub.asMember()) { events.onPickLink(null) } } }
    if (state.suggesting) SuggestedLinksDialog(suggestions, state.sources, events.onDismissSuggestion) { events.onSuggestions(false) }

    state.groupsFor?.let { keys ->
        val model = grouped
        fun matches(g: Group) = model != null && keys.any { k -> k in model.matchedOf(g.id) && g.includes(k.source, true) }
        val link = state.groupsLink
        var selected by remember(keys, link) {
            mutableStateOf(if (link != null) model?.groupsOfMediaLink(link).orEmpty().map { it.id }.toSet() else keys.flatMap { k -> memberships[k].orEmpty().map { it.id } }.toSet())
        }
        AlertDialog(
            onDismissRequest = events.onCloseGroups,
            title = { Text(stringResource(SubscriptionsRes.string.subs_groups_title), Modifier.semantics { heading() }) },
            text = {
                if (groups.isNullOrEmpty()) {
                    Text(stringResource(SubscriptionsRes.string.subs_groups_none))
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        groups.orEmpty().forEach { g ->
                            GroupTickRow(g, g.allChannels || g.id in selected, matches(g)) { selected = if (it) selected + g.id else selected - g.id }
                        }
                    }
                }
            },
            confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, { events.onSaveGroups(keys, selected, link) }) },
            dismissButton = { TextButton(events.onCloseGroups) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }

    state.unsubFor?.let { sub ->
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, sub.name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { events.onUnsubscribe(sub) },
            onDismiss = { events.onAskUnsubscribe(null) },
        )
    }

    state.inspecting?.let { target ->
        ChipChannelsDialog(
            grouped = grouped,
            categoriesOf = state.inspectCategories,
            target = target,
            onDismiss = { events.onInspect(null) },
            onManage = { shell.nav.openGroups(it) },
        )
    }
}

/** Opens the channels of the group or category [value] on a long press or a right click of its row in the filters; any other value has none to show. */
@Composable
private fun Modifier.inspectable(value: FacetValue, groups: List<Group>, onInspect: (ChipInspect?) -> Unit): Modifier {
    val target = when (value.kind) {
        FacetKind.GROUP -> groups.firstOrNull { groupFacet(it.id) == value }?.let { ChipInspect.UserGroup(it) }
        FacetKind.SOURCE_CATEGORY -> ChipInspect.AutoCategory(value.id)
        else -> null
    } ?: return this
    return chipInspectable(target, stringResource(CoreRes.string.groups_channels)) { onInspect(target) }
}

// why: a 120dp card fits about four icons; the names are in the filters, so the icons carry them as descriptions
@Composable
private fun CategoryIcons(categories: Set<String>) {
    Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        categories.take(4).forEach { c ->
            Icon(categoryIcon(c), categoryLabelOrSourceName(c), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

// why: right-click and long-press open the menu; a plain click opens the channel
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.menuGestures(onMenu: () -> Unit, onOpen: () -> Unit): Modifier = this
    .onSecondaryClick { onMenu() }
    .combinedClickable(onClickLabel = stringResource(CoreRes.string.channel_open), role = Role.Button, onLongClickLabel = stringResource(CoreRes.string.common_more), onLongClick = onMenu, onClick = onOpen)

@Composable
private fun ChannelMenu(expanded: Boolean, dismiss: () -> Unit, sub: Subscription, onGroups: () -> Unit, onLink: () -> Unit, onUnsub: () -> Unit, onArchive: () -> Unit, newUploads: Boolean, onNotify: (NotifyMode) -> Unit, onShowInInbox: (Boolean) -> Unit) {
    val archives = sub.alwaysArchiveSinceMillis != null
    DropdownMenu(expanded, dismiss) {
        DropdownMenuItem(
            { Text(stringResource(SubscriptionsRes.string.subs_groups_menu)) },
            {
                dismiss()
                onGroups()
            },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(CoreRes.string.media_link_menu)) },
            {
                dismiss()
                onLink()
            },
            leadingIcon = { Icon(Icons.Default.Link, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(SubscriptionsRes.string.subs_always_archive)) },
            onArchive,
            // why: a checkbox row like the Inbox's below: it says its state and leaves the menu open, so the change is seen
            Modifier.semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(archives)
            },
            leadingIcon = { Icon(Icons.Default.DownloadForOffline, null) },
            trailingIcon = { Checkbox(archives, null) },
        )
        if (newUploads) NotifyMenuItems(sub.notify, onNotify, dismiss)
        // why: the Inbox does not depend on notifications (docs/library.md), so its checkbox shows while New uploads is off too
        InboxMenuItem(sub.showInInbox, onShowInInbox)
        DropdownMenuItem(
            { Text(stringResource(CoreRes.string.subs_unsubscribe)) },
            {
                dismiss()
                onUnsub()
            },
            leadingIcon = { Icon(Icons.Default.Delete, null) },
        )
    }
}

@Composable
private fun ChannelAvatar(sub: Subscription, size: Dp) = Box {
    // why: the initial is a picture of the name the cell already reads
    Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar, size, source = sub.source) }
    if (sub.alwaysArchiveSinceMillis != null) {
        Icon(
            Icons.Default.DownloadForOffline,
            stringResource(SubscriptionsRes.string.subs_always_archive_on),
            Modifier.align(Alignment.BottomEnd).background(MaterialTheme.colorScheme.primary, CircleShape).padding(2.dp).size(Spacing.lg),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
    if (sub.failed) {
        Icon(
            Icons.Default.Warning,
            stringResource(SubscriptionsRes.string.subs_failed_badge),
            Modifier.testTag("failed-badge").align(Alignment.TopEnd).background(MaterialTheme.colorScheme.errorContainer, CircleShape).padding(2.dp).size(Spacing.lg),
            tint = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun ChannelCell(sub: Subscription, label: String, categories: Set<String>?, modifier: Modifier) {
    Column(
        modifier.testTag("channel-cell").fillMaxWidth().padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ChannelAvatar(sub, Sizes.avatarLarge)
        Text(sub.name, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        categories?.let { CategoryIcons(it) }
    }
}

@Composable
private fun ChannelRow(sub: Subscription, label: String, categories: Set<String>?, modifier: Modifier) = GridListItem(
    headline = { Text(sub.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    modifier = modifier.testTag("channel-row"),
    supporting = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leading = { ChannelAvatar(sub, Sizes.avatar) },
    trailing = categories?.let { { CategoryIcons(it) } },
)

/** A media link in the list: its avatar and name, and each member's source and type icons where a channel shows its source. */
@Composable
private fun MediaLinkEntry(sources: InstalledSources, c: MediaLinkView, list: Boolean, modifier: Modifier) {
    val line = @Composable {
        Box(Modifier.testTag("link-member-icons")) { MemberIcons(c.members.map { it.key to it.member.type }, sources) }
    }
    if (list) {
        GridListItem(
            headline = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = modifier.testTag("link-row"),
            supporting = line,
            leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatar, source = c.avatarMember?.source) } },
        )
    } else {
        Column(
            modifier.testTag("link-cell").fillMaxWidth().padding(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatarLarge, source = c.avatarMember?.source) }
            Text(c.name, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            line()
        }
    }
}
