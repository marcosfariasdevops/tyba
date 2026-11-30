package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.setAlwaysArchive
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.fetchAvatarsOnScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupsBySubscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.includes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.linkSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setGroupsOfAll
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setNotify
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.subscriptionCategories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.subscriptionRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.subscriptionsOnScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesOnScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_media_links
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.local_source_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_rss
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_always_archive
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_always_archive_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_failed_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_group_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_groups_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_groups_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_groups_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_manage_groups
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_source_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_upload_gap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_retry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubscriptionsScreen(library: Library, onManageGroups: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // why: null until loaded, so the first frame is not "no subscriptions"
    val loaded by remember { library.subscriptions.all() }.collectAsState(null)
    val scopeState = rememberLibraryScope(library)
    val filter = scopeState.scope
    val groups = filter.groups
    val categoryMode = scopeState.choices?.categoryMode ?: CategoryMode.OFF
    val memberships by remember { library.groupsBySubscription() }.collectAsState(emptyMap())
    val extensions = rememberInstalled(library).orEmpty()
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val categoriesOf by remember(categoryMode) { library.subscriptionCategories(categoryMode) }.collectAsState(emptyMap())
    val scope = rememberCoroutineScope()
    val shell = LocalShell.current
    var groupsFor by remember { mutableStateOf<List<SubKey>?>(null) }
    // why: a media link row ticks the media link itself in the groups (ADR 0071), not its members one by one
    var groupsLink by remember { mutableStateOf<Long?>(null) }
    var linkFor by remember { mutableStateOf<Subscription?>(null) }
    val links by remember { library.mediaLinks() }.collectAsState(null)
    val suggestions by remember { library.linkSuggestions() }.collectAsState(emptyList())
    var suggesting by remember { mutableStateOf(false) }
    var unsubFor by remember { mutableStateOf<Subscription?>(null) }
    val d = rememberDensity(library, LayoutScreen.SUBSCRIPTIONS)
    val gridState = rememberLazyGridState()
    var linksOnly by rememberSaveable { mutableStateOf(false) }

    val subs = loaded.orEmpty()
    val shown = filter.shown(subs, grouped, categoriesOf)
    val rows = remember(shown, links) { links?.let { subscriptionRows(shown, it, unfiltered = shown.size == subs.size) } }
    // why: under heavy load (after a big import) avatars come only for the channels on screen, once scrolling settles
    val hasLinks = !links?.links.isNullOrEmpty()
    // why: the chip is screen-local; with no media link left it must not keep hiding everything
    DisposableEffect(hasLinks, links) {
        if (links != null && !hasLinks) linksOnly = false
        onDispose {}
    }
    val visible = if (linksOnly) rows?.filterIsInstance<SubscriptionRow.Linked>() else rows
    val latestRows by rememberUpdatedState(visible.orEmpty())
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            val on = subscriptionsOnScreen(latestRows, keys.toSet())
            library.fetchAvatarsOnScreen(on)
            library.titlesOnScreen(on.map { it.key })
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll()
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(
                stringResource(Res.string.nav_subscriptions),
                onBack,
                scroll = scroll,
                filters = {
                    if (hasLinks || !groups.isNullOrEmpty() || filter.categories.isNotEmpty()) {
                        OverflowChipRow(
                            listOfNotNull(
                                if (!hasLinks) {
                                    null
                                } else {
                                    ChipSegment(
                                        listOf(
                                            RowChip("links", linksOnly, pinned = true) {
                                                FilterChip(linksOnly, { linksOnly = !linksOnly }, { Text(stringResource(Res.string.groups_media_links)) }, Modifier.testTag("subs-filter-links"))
                                            },
                                        ),
                                        divider = true,
                                    )
                                },
                                if (groups.isNullOrEmpty()) null else groupSegment(groups, filter.selection.groupId, stringResource(Res.string.groups_title)) { scopeState.set(filter.selectGroup(it)) },
                                categorySegment(filter.categories, filter.selection.categories, stringResource(Res.string.groups_categories)) { scopeState.set(filter.toggleCategory(it)) },
                            ),
                        )
                    }
                },
            ) {
                ViewAction(library, LayoutScreen.SUBSCRIPTIONS, d, width)
                BarAction(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.subs_manage_groups), onManageGroups)
            }
            RoundRefreshBox(library) {
                when {
                    loaded == null || rows == null || visible == null -> {}

                    subs.isEmpty() && rows.isEmpty() -> EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.subs_empty), actionLabel = stringResource(Res.string.nav_settings), onAction = { shell.nav.openSettings(SettingsCategory.DATA) })

                    visible.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.subs_group_empty), actionLabel = stringResource(Res.string.subs_manage_groups), onAction = onManageGroups)

                    else -> {
                        // why: a row pads itself by the window margin; a cell insets by 8dp, so its grid pads by the rest
                        val edge = if (d.list) 0.dp else maxOf(0.dp, LocalGridMargin.current - Spacing.sm)
                        Box(Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                GridCells.Fixed(LayoutScreen.SUBSCRIPTIONS.columnsFor(d, width.value.toInt(), LocalCompactWindow.current)),
                                Modifier.fillMaxSize(),
                                gridState,
                                contentPadding = PaddingValues(start = edge, top = Spacing.sm, end = edge, bottom = Spacing.lg),
                            ) {
                                if (suggestions.isNotEmpty()) item(key = "suggested", span = { GridItemSpan(maxLineSpan) }) { SuggestedLinksEntry(suggestions.size) { suggesting = true } }
                                items(visible, key = { it.key }) { row ->
                                    var menu by remember { mutableStateOf(false) }
                                    when (row) {
                                        is SubscriptionRow.Single -> {
                                            val sub = row.subscription
                                            val status = sub.sourceLimitRetryAt()?.let { stringResource(Res.string.updates_retry, clockTime(it)) }
                                                ?: sourceLabel(sub.source, extensions, stringResource(Res.string.subs_source_missing, sub.source)) +
                                                sub.uploadGapMillis?.let { " · " + stringResource(Res.string.subs_upload_gap, span(it)) }.orEmpty()
                                            val label = if (sub.kind == SubscriptionKind.SERIES) stringResource(Res.string.series_badge) + " · " + status else status
                                            val open = { shell.nav.openSubscription(sub) }
                                            val gestures = Modifier.menuGestures(row.key, { menu = true }, open)
                                            Box {
                                                if (d.list) {
                                                    ChannelRow(sub, label, categoriesOf[sub.key], gestures)
                                                } else {
                                                    // why: the cell's ripple follows its rounded shape, so the clip comes before the gestures
                                                    ChannelCell(sub, label, categoriesOf[sub.key], Modifier.clip(MaterialTheme.shapes.large).then(gestures))
                                                }
                                                ChannelMenu(menu, { menu = false }, sub, {
                                                    groupsLink = null
                                                    groupsFor = listOf(sub.key)
                                                }, { linkFor = sub }, { unsubFor = sub }, library)
                                            }
                                        }

                                        is SubscriptionRow.Linked -> {
                                            val c = row.link
                                            val open = { shell.nav.openMediaLink(MediaLinkRoute(c.id, c.name)) }
                                            Box {
                                                MediaLinkEntry(library, c, d.list, (if (d.list) Modifier else Modifier.clip(MaterialTheme.shapes.large)).menuGestures(row.key, { menu = true }, open))
                                                DropdownMenu(menu, { menu = false }) {
                                                    DropdownMenuItem({ Text(stringResource(Res.string.media_link_open)) }, {
                                                        menu = false
                                                        open()
                                                    }, leadingIcon = { Icon(Icons.Default.Person, null) })
                                                    DropdownMenuItem(
                                                        { Text(stringResource(Res.string.subs_groups_menu)) },
                                                        {
                                                            menu = false
                                                            groupsLink = c.id
                                                            groupsFor = emptyList()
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

    linkFor?.let { sub -> AddToMediaLinkPicker(library, sub.asMember()) { linkFor = null } }
    if (suggesting) SuggestedLinksDialog(library, suggestions) { suggesting = false }

    groupsFor?.let { keys ->
        val model = grouped
        fun matches(g: Group) = model != null && keys.any { k -> k in model.matchedOf(g.id) && g.includes(k.source, true) }
        val link = groupsLink
        var selected by remember(keys, link) {
            mutableStateOf(if (link != null) model?.groupsOfMediaLink(link).orEmpty().map { it.id }.toSet() else keys.flatMap { k -> memberships[k].orEmpty().map { it.id } }.toSet())
        }
        AlertDialog(
            onDismissRequest = { groupsFor = null },
            title = { Text(stringResource(Res.string.subs_groups_title), Modifier.semantics { heading() }) },
            text = {
                if (groups.isNullOrEmpty()) {
                    Text(stringResource(Res.string.subs_groups_none))
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        groups.orEmpty().forEach { g ->
                            GroupTickRow(g, g.allChannels || g.id in selected, matches(g)) { selected = if (it) selected + g.id else selected - g.id }
                        }
                    }
                }
            },
            confirmButton = {
                ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, {
                    scope.launch { library.setGroupsOfAll(keys, selected, listOfNotNull(link)) }
                    groupsFor = null
                })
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

// why: right-click and long-press open the menu; a plain click opens the channel
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.menuGestures(key: String, onMenu: () -> Unit, onOpen: () -> Unit): Modifier = this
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
            {
                dismiss()
                onGroups()
            },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(Res.string.media_link_menu)) },
            {
                dismiss()
                onLink()
            },
            leadingIcon = { Icon(Icons.Default.Link, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_always_archive)) },
            {
                dismiss()
                scope.launch { library.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) }
            },
            leadingIcon = { Icon(Icons.Default.DownloadForOffline, null) },
            trailingIcon = { Checkbox(sub.alwaysArchiveSinceMillis != null, null) },
        )
        if (rememberPref(library, NewUploadsPref).value) NotifyMenuItems(library, sub, dismiss)
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_unsubscribe)) },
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
    Box(Modifier.clearAndSetSemantics {}) { Avatar(sub.name, sub.avatar, size) }
    if (sub.alwaysArchiveSinceMillis != null) {
        Icon(
            Icons.Default.DownloadForOffline,
            stringResource(Res.string.subs_always_archive_on),
            Modifier.align(Alignment.BottomEnd).background(MaterialTheme.colorScheme.primary, CircleShape).padding(2.dp).size(Spacing.lg),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
    if (sub.failed) {
        Icon(
            Icons.Default.Warning,
            stringResource(Res.string.subs_failed_badge),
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
private fun MediaLinkEntry(library: Library, c: MediaLinkView, list: Boolean, modifier: Modifier) {
    val line = @Composable {
        Box(Modifier.testTag("link-member-icons")) { MemberIcons(library, c.members.map { it.key to it.member.type }) }
    }
    if (list) {
        GridListItem(
            headline = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = modifier.testTag("link-row"),
            supporting = line,
            leading = { Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatar) } },
        )
    } else {
        Column(
            modifier.testTag("link-cell").fillMaxWidth().padding(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.clearAndSetSemantics {}) { Avatar(c.name, c.avatar, Sizes.avatarLarge) }
            Text(c.name, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            line()
        }
    }
}

@Composable
internal fun sourceLabel(source: String, extensions: List<InstalledExtension>, missing: String = source): String = sourceName(source, extensions, stringResource(Res.string.source_rss), missing, stringResource(Res.string.local_source_name))
