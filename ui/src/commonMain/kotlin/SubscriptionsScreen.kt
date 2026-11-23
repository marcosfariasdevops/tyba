package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.key
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import io.gitlab.marcosfariasdev.tyba.core.library.failed
import io.gitlab.marcosfariasdev.tyba.core.library.fetchAvatarsOnScreen
import io.gitlab.marcosfariasdev.tyba.core.library.sourceLimitRetryAt
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.columnsFor
import io.gitlab.marcosfariasdev.tyba.core.library.density
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.download.setAlwaysArchive
import io.gitlab.marcosfariasdev.tyba.core.library.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.core.library.setNotify
import io.gitlab.marcosfariasdev.tyba.core.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.core.library.scopeChoices
import io.gitlab.marcosfariasdev.tyba.core.library.within
import io.gitlab.marcosfariasdev.tyba.core.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.core.library.sourceName
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.subscriptionCategories
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.groupsBySubscription
import io.gitlab.marcosfariasdev.tyba.core.library.includes
import io.gitlab.marcosfariasdev.tyba.core.library.Group
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.setGroupsOfAll
import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.library.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.core.library.CreatorView
import io.gitlab.marcosfariasdev.tyba.core.library.creatorLinks
import io.gitlab.marcosfariasdev.tyba.core.library.subscriptionRows
import io.gitlab.marcosfariasdev.tyba.core.library.linkSuggestions
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// why: ADR 0059, Material's list-detail layout: the subscriptions are the list pane, the channel or linked creator opened from it the detail pane; beside each other where the window has room for two panes, one at a time otherwise
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
fun SubscriptionsScreen(library: Library, onManageGroups: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val shell = LocalShell.current
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val panes = rememberListDetailPaneScaffoldNavigator<String>(scaffoldDirective = directive)
    val opened = panes.currentDestination?.contentKey
    val twoPanes = directive.maxHorizontalPartitions > 1
    // why: on two panes the history can hold several entries, and closing the detail means back to the list, not to the channel opened before
    suspend fun close() { while (panes.currentDestination?.contentKey != null && panes.navigateBack(BackNavigationBehavior.PopLatest)) Unit }
    val leave: () -> Unit = { scope.launch { close() } }
    BackHandler(enabled = opened != null) { leave() }

    ListDetailPaneScaffold(
        directive = directive,
        scaffoldState = panes.scaffoldState,
        listPane = {
            AnimatedPane(Modifier.testTag("subs-list-pane").preferredWidth(ListPaneWidth)) {
                SubscriptionsList(library, onManageGroups, onBack, opened) { key -> if (key != opened) scope.launch { panes.navigateTo(ListDetailPaneScaffoldRole.Detail, key) } }
            }
        },
        detailPane = {
            AnimatedPane(Modifier.testTag("subs-detail-pane")) {
                when (val route = opened?.let(::paneRoute)) {
                    is ChannelRoute -> key(opened) { ChannelScreen(library, route, onBack = leave, onOpenPlaylist = shell.nav::openPlaylist, showBack = !twoPanes) }
                    is CreatorRoute -> key(opened) { CreatorScreen(library, route, onBack = leave, showBack = !twoPanes) }
                    else -> EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.subs_pick), Modifier.testTag("subs-detail-empty"))
                }
            }
        },
        paneExpansionState = rememberPaneExpansionState(keyProvider = panes.scaffoldValue, anchors = ListPaneAnchors),
        paneExpansionDragHandle = { state ->
            val interaction = remember { MutableInteractionSource() }
            VerticalDragHandle(
                Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("subs-pane-handle"),
                interactionSource = interaction,
            )
        },
    )
}

private const val SEP = "\u0000"

// why: a pane's content key is saved with the screen's state, so the opened channel or creator travels as a string
internal fun ChannelRoute.paneKey(): String = listOf("c", source, creatorId, name.orEmpty(), avatar.orEmpty()).joinToString(SEP)
internal fun CreatorRoute.paneKey(): String = listOf("k", id.toString(), name.orEmpty()).joinToString(SEP)
internal fun paneRoute(key: String): Any? {
    val p = key.split(SEP)
    return when (p.first()) {
        "c" -> ChannelRoute(p[1], p[2], p[3].ifEmpty { null }, p[4].ifEmpty { null })
        "k" -> CreatorRoute(p[1].toLong(), p[2].ifEmpty { null })
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionsList(library: Library, onManageGroups: () -> Unit, onBack: () -> Unit, opened: String?, onOpen: (String) -> Unit) {
    // why: null until loaded, so the first frame is not "no subscriptions"
    val loaded by remember { library.subscriptions.all() }.collectAsState(null)
    var selection by rememberSaveable(stateSaver = FeedFilterSaver) { mutableStateOf(FeedFilter()) }
    val choices by remember { library.scopeChoices() }.collectAsState(null)
    val filter = selection.within(choices)
    if (filter.selection != selection) selection = filter.selection
    val groups = filter.groups
    val categoryMode = choices?.categoryMode ?: CategoryMode.OFF
    val memberships by remember { library.groupsBySubscription() }.collectAsState(emptyMap())
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val categoriesOf by remember(categoryMode) { library.subscriptionCategories(categoryMode) }.collectAsState(emptyMap())
    val scope = rememberCoroutineScope()
    val shell = LocalShell.current
    var groupsFor by remember { mutableStateOf<List<SubKey>?>(null) }
    var linkFor by remember { mutableStateOf<Subscription?>(null) }
    val links by remember { library.creatorLinks() }.collectAsState(null)
    val suggestions by remember { library.linkSuggestions() }.collectAsState(emptyList())
    var suggesting by remember { mutableStateOf(false) }
    var unsubFor by remember { mutableStateOf<Subscription?>(null) }
    val density by remember { library.density(LayoutScreen.SUBSCRIPTIONS) }.collectAsState(null)
    val d = density ?: LayoutScreen.SUBSCRIPTIONS.default
    val gridState = rememberLazyGridState()

    val subs = loaded.orEmpty()
    val shown = filter.shown(subs, grouped, categoriesOf)
    val rows = remember(shown, links) { links?.let { subscriptionRows(shown, it) } }
    // why: under heavy load (after a big import) avatars come only for the channels on screen, once scrolling settles
    val latestRows by rememberUpdatedState(rows.orEmpty())
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            val onScreen = keys.toSet()
            library.fetchAvatarsOnScreen(latestRows.filter { it.key in onScreen }.flatMap { r ->
                when (r) {
                    is SubscriptionRow.Single -> listOf(r.subscription)
                    is SubscriptionRow.Linked -> r.creator.members
                }
            })
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxWidth
    val scroll = rememberBarScroll()
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(
            stringResource(Res.string.nav_subscriptions),
            onBack,
            scroll = scroll,
            filters = {
                if (!groups.isNullOrEmpty() || filter.categories.isNotEmpty()) OverflowChipRow(
                    listOfNotNull(
                        if (groups.isNullOrEmpty()) null else groupSegment(groups, selection.groupId, stringResource(Res.string.groups_title)) { selection = filter.selectGroup(it) },
                        categorySegment(filter.categories, selection.categories, stringResource(Res.string.groups_categories)) { selection = filter.toggleCategory(it) },
                    ),
                )
            },
        ) {
            ViewAction(library, LayoutScreen.SUBSCRIPTIONS, density, width)
            BarAction(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.subs_manage_groups), onManageGroups)
        }
        RoundRefreshBox(library) {
            when {
                loaded == null || rows == null -> {}
                subs.isEmpty() -> EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.subs_empty), actionLabel = stringResource(Res.string.nav_settings), onAction = { shell.nav.openSettings(SettingsCategory.DATA) })
                shown.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.subs_group_empty), actionLabel = stringResource(Res.string.subs_manage_groups), onAction = onManageGroups)
                else -> {
                // why: a row pads itself by the window margin; a cell insets by 8dp, so its grid pads by the rest
                val edge = if (d.list) 0.dp else maxOf(0.dp, LocalGridMargin.current - Spacing.sm)
                LazyVerticalGrid(
                    GridCells.Fixed(LayoutScreen.SUBSCRIPTIONS.columnsFor(d, width.value.toInt())),
                    Modifier.fillMaxSize(),
                    gridState,
                    contentPadding = PaddingValues(start = edge, top = Spacing.sm, end = edge, bottom = Spacing.lg),
                ) {
                    if (suggestions.isNotEmpty()) item(key = "suggested", span = { GridItemSpan(maxLineSpan) }) { SuggestedLinksEntry(suggestions.size) { suggesting = true } }
                    items(rows, key = { it.key }) { row ->
                        var menu by remember { mutableStateOf(false) }
                        when (row) {
                            is SubscriptionRow.Single -> {
                                val sub = row.subscription
                                val label = sub.sourceLimitRetryAt()?.let { stringResource(Res.string.updates_retry, clockTime(it)) }
                                    ?: sourceLabel(sub.source, extensions, stringResource(Res.string.subs_source_missing, sub.source)) +
                                    sub.uploadGapMillis?.let { " · " + stringResource(Res.string.subs_upload_gap, span(it)) }.orEmpty()
                                val key = ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar).paneKey()
                                val open = { onOpen(key) }
                                val gestures = Modifier.picked(key == opened).menuGestures(row.key, { menu = true }, open)
                                Box {
                                    if (d.list) ChannelRow(sub, label, categoriesOf[sub.key], gestures)
                                    else ChannelCell(sub, label, categoriesOf[sub.key], gestures)
                                    ChannelMenu(menu, { menu = false }, sub, { groupsFor = listOf(sub.key) }, { linkFor = sub }, { unsubFor = sub }, library)
                                }
                            }
                            is SubscriptionRow.Linked -> {
                                val c = row.creator
                                val key = CreatorRoute(c.id, c.name).paneKey()
                                val open = { onOpen(key) }
                                Box {
                                    CreatorEntry(library, c, d.list, Modifier.picked(key == opened).menuGestures(row.key, { menu = true }, open))
                                    DropdownMenu(menu, { menu = false }) {
                                        DropdownMenuItem({ Text(stringResource(Res.string.creator_open)) }, { menu = false; open() }, leadingIcon = { Icon(Icons.Default.Person, null) })
                                        DropdownMenuItem(
                                            { Text(stringResource(Res.string.subs_groups_menu)) },
                                            { menu = false; groupsFor = c.keys },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
    }

    linkFor?.let { sub -> LinkCreatorDialog(library, sub) { linkFor = null } }
    if (suggesting) SuggestedLinksDialog(library, suggestions) { suggesting = false }

    groupsFor?.let { keys ->
        val model = grouped
        fun matches(g: Group) = model != null && keys.any { k -> k in model.matchedOf(g.id) && g.includes(k.source, true) }
        var selected by remember(keys) { mutableStateOf(keys.flatMap { k -> memberships[k].orEmpty().map { it.id } }.toSet()) }
        AlertDialog(
            onDismissRequest = { groupsFor = null },
            title = { Text(stringResource(Res.string.subs_groups_title), Modifier.semantics { heading() }) },
            text = {
                if (groups.isNullOrEmpty()) Text(stringResource(Res.string.subs_groups_none))
                else Column(Modifier.verticalScroll(rememberScrollState())) {
                    groups.orEmpty().forEach { g ->
                        GroupTickRow(g, g.allChannels || g.id in selected, matches(g)) { selected = if (it) selected + g.id else selected - g.id }
                    }
                }
            },
            confirmButton = {
                ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, { scope.launch { library.setGroupsOfAll(keys, selected) }; groupsFor = null })
            },
            dismissButton = { TextButton({ groupsFor = null }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }

    unsubFor?.let { sub ->
        ConfirmDialog(
            title = stringResource(Res.string.subs_unsub_title),
            text = stringResource(Res.string.subs_unsub_body, sub.name),
            confirmLabel = stringResource(Res.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { scope.launch { library.subscriptions.remove(sub.source, sub.creatorId) } },
            onDismiss = { unsubFor = null },
        )
    }

}

// why: a 120dp card fits about four icons; the names are in the chips above, so the icons carry them as descriptions
@Composable
private fun CategoryIcons(categories: Set<String>) {
    Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        categories.take(4).forEach { c ->
            Icon(categoryIcon(c), categoryLabelOrSourceName(c), Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

// why: beside the detail pane the list says which entry it shows
@Composable
private fun Modifier.picked(selected: Boolean): Modifier = semantics { this.selected = selected }
    .then(if (selected) Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)

// why: right-click and long-press open the menu; a plain click opens the channel
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.menuGestures(key: String, onMenu: () -> Unit, onOpen: () -> Unit): Modifier = this
    .pointerInput(key) {
        awaitEachGesture {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                e.changes.forEach { it.consume() }
                onMenu()
            }
        }
    }
    .combinedClickable(onClickLabel = stringResource(Res.string.channel_open), role = Role.Button, onLongClickLabel = stringResource(Res.string.common_more), onLongClick = onMenu, onClick = onOpen)

@Composable
private fun ChannelMenu(expanded: Boolean, dismiss: () -> Unit, sub: Subscription, onGroups: () -> Unit, onLink: () -> Unit, onUnsub: () -> Unit, library: Library) {
    val scope = rememberCoroutineScope()
    DropdownMenu(expanded, dismiss) {
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_groups_menu)) },
            { dismiss(); onGroups() },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(Res.string.creator_link_menu)) },
            { dismiss(); onLink() },
            leadingIcon = { Icon(Icons.Default.Link, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_always_archive)) },
            { dismiss(); scope.launch { library.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) } },
            leadingIcon = { Icon(Icons.Default.DownloadForOffline, null) },
            trailingIcon = { Checkbox(sub.alwaysArchiveSinceMillis != null, null) },
        )
        if (rememberPref(library, NewUploadsPref).value) NotifyMenuItems(library, sub, dismiss)
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_unsubscribe)) },
            { dismiss(); onUnsub() },
            leadingIcon = { Icon(Icons.Default.Delete, null) },
        )
    }
}

@Composable
private fun ChannelAvatar(sub: Subscription, size: Dp) = Box {
    // why: the initial is a picture of the name the cell already reads
    Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar, size) }
    if (sub.alwaysArchiveSinceMillis != null) Icon(
        Icons.Default.DownloadForOffline,
        stringResource(Res.string.subs_always_archive_on),
        Modifier.align(Alignment.BottomEnd).background(MaterialTheme.colorScheme.primary, CircleShape).padding(2.dp).size(Spacing.lg),
        tint = MaterialTheme.colorScheme.onPrimary,
    )
    if (sub.failed) Icon(
        Icons.Default.Warning,
        stringResource(Res.string.subs_failed_badge),
        Modifier.testTag("failed-badge").align(Alignment.TopEnd).background(MaterialTheme.colorScheme.errorContainer, CircleShape).padding(2.dp).size(Spacing.lg),
        tint = MaterialTheme.colorScheme.onErrorContainer,
    )
}

@Composable
private fun ChannelCell(sub: Subscription, label: String, categories: Set<String>?, gestures: Modifier) {
    Column(
        Modifier.testTag("channel-cell").fillMaxWidth().clip(MaterialTheme.shapes.large).then(gestures).padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ChannelAvatar(sub, Sizes.avatarLarge)
        Text(sub.name, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        categories?.let { CategoryIcons(it) }
    }
}

@Composable
private fun ChannelRow(sub: Subscription, label: String, categories: Set<String>?, gestures: Modifier) = GridListItem(
    headline = { Text(sub.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    modifier = Modifier.testTag("channel-row").then(gestures),
    supporting = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leading = { ChannelAvatar(sub, Sizes.avatar) },
    trailing = categories?.let { { CategoryIcons(it) } },
)

/** A linked creator in the list: its avatar and name, and its members' source icons where a channel shows its source. */
@Composable
private fun CreatorEntry(library: Library, c: CreatorView, list: Boolean, gestures: Modifier) {
    val line = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SourceIcons(library, c.sources)
            Text(stringResource(Res.string.creator_sources, c.sources.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
    if (list) GridListItem(
        headline = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("creator-row").then(gestures),
        supporting = line,
        leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatar) } },
    ) else Column(
        Modifier.testTag("creator-cell").fillMaxWidth().clip(MaterialTheme.shapes.large).then(gestures).padding(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatarLarge) }
        Text(c.name, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        line()
    }
}

@Composable
internal fun sourceLabel(source: String, extensions: List<InstalledExtension>, missing: String = source): String =
    sourceName(source, extensions, stringResource(Res.string.source_rss), missing)
