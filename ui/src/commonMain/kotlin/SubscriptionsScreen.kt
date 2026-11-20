package io.gitlab.marcosfariasdev.tyba.ui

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
import io.gitlab.marcosfariasdev.tyba.core.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.groups
import io.gitlab.marcosfariasdev.tyba.core.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.core.library.sourceName
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.filterCategoriesMostUsedFirst
import io.gitlab.marcosfariasdev.tyba.core.library.subscriptionCategories
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.addRssFeed
import io.gitlab.marcosfariasdev.tyba.core.library.groupsBySubscription
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.setGroupsOf
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubscriptionsScreen(library: Library, onManageGroups: () -> Unit, onBack: () -> Unit) {
    // why: null until loaded, so the first frame is not "no subscriptions"
    val loaded by remember { library.subscriptions.all() }.collectAsState(null)
    val groups by remember { library.groups() }.collectAsState(null)
    val memberships by remember { library.groupsBySubscription() }.collectAsState(emptyMap())
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val (categoryMode, categories) = remember { library.filterCategoriesMostUsedFirst() }.collectAsState(CategoryMode.OFF to emptyList()).value
    val categoriesOf by remember(categoryMode) { library.subscriptionCategories(categoryMode) }.collectAsState(emptyMap())
    var pickedCategories by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val scope = rememberCoroutineScope()
    val shell = LocalShell.current
    var groupId by rememberSaveable { mutableStateOf<Long?>(null) }
    var groupsFor by remember { mutableStateOf<Subscription?>(null) }
    var unsubFor by remember { mutableStateOf<Subscription?>(null) }
    var adding by remember { mutableStateOf(false) }
    val density by remember { library.density(LayoutScreen.SUBSCRIPTIONS) }.collectAsState(null)
    val d = density ?: LayoutScreen.SUBSCRIPTIONS.default
    val gridState = rememberLazyGridState()

    // why: only once the groups are loaded, or a restored selection would be dropped on the first frame
    groups?.let { g -> if (groupId != null && g.none { it.id == groupId }) groupId = null }
    val group = groups.orEmpty().firstOrNull { it.id == groupId }
    val subs = loaded.orEmpty()
    val inGroup = if (group == null) subs else {
        val shownKeys = grouped?.membersOf(group.id).orEmpty().map { it.key }.toSet()
        subs.filter { it.key in shownKeys }
    }
    val shown = if (pickedCategories.isEmpty()) inGroup else inGroup.filter { s -> categoriesOf[s.key].orEmpty().any { it in pickedCategories } }
    // why: under heavy load (after a big import) avatars come only for the channels on screen, once scrolling settles
    val latestShown by rememberUpdatedState(shown)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key } }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            val onScreen = keys.toSet()
            library.fetchAvatarsOnScreen(latestShown.filter { (it.source + "\u0000" + it.creatorId) in onScreen })
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = maxWidth
    Column(Modifier.fillMaxSize()) {
        AppBar(
            stringResource(Res.string.nav_subscriptions),
            onBack,
            filters = {
                if (!groups.isNullOrEmpty() || categories.isNotEmpty()) OverflowChipRow(
                    listOfNotNull(
                        if (groups.isNullOrEmpty()) null else groupSegment(groups.orEmpty(), groupId, stringResource(Res.string.groups_title)) { groupId = it },
                        categorySegment(categories, pickedCategories, stringResource(Res.string.groups_categories)) { pickedCategories = pickedCategories.toggle(it) },
                    ),
                )
            },
        ) {
            LayoutAction(library, LayoutScreen.SUBSCRIPTIONS, density, width)
            BarAction(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.subs_manage_groups), onManageGroups, text = stringResource(Res.string.subs_groups_short))
            BarAction(Icons.Default.Add, stringResource(Res.string.subs_add), { adding = true }, primary = true, text = stringResource(Res.string.subs_add_short))
        }
        when {
            loaded == null -> {}
            subs.isEmpty() -> EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.subs_empty), actionLabel = stringResource(Res.string.subs_add), onAction = { adding = true })
            shown.isEmpty() -> EmptyState(Icons.AutoMirrored.Outlined.Label, stringResource(Res.string.subs_group_empty), actionLabel = stringResource(Res.string.subs_manage_groups), onAction = onManageGroups)
            else -> LazyVerticalGrid(
                GridCells.Fixed(LayoutScreen.SUBSCRIPTIONS.columnsFor(d, width.value.toInt())),
                Modifier.fillMaxSize(),
                gridState,
                contentPadding = PaddingValues(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
            ) {
                items(shown, key = { it.source + "\u0000" + it.creatorId }) { sub ->
                    val label = sub.sourceLimitRetryAt()?.let { stringResource(Res.string.updates_retry, clockTime(it)) }
                        ?: sourceLabel(sub.source, extensions, stringResource(Res.string.subs_source_missing, sub.source)) +
                        sub.uploadGapMillis?.let { " · " + stringResource(Res.string.subs_upload_gap, span(it)) }.orEmpty()
                    var menu by remember { mutableStateOf(false) }
                    val open = { shell.openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar)) }
                    Box {
                        if (d.list) ChannelRow(sub, label, categoriesOf[sub.key], Modifier.menuGestures(sub, { menu = true }, open))
                        else ChannelCell(sub, label, categoriesOf[sub.key], Modifier.menuGestures(sub, { menu = true }, open))
                        ChannelMenu(menu, { menu = false }, sub, { groupsFor = sub }, { unsubFor = sub }, library)
                    }
                }
            }
        }
    }
    }

    if (categoryMode == CategoryMode.OFF && pickedCategories.isNotEmpty()) pickedCategories = emptySet()
    if (categoryMode == CategoryMode.CHANNEL && !categories.containsAll(pickedCategories)) pickedCategories = pickedCategories intersect categories.toSet()

    groupsFor?.let { sub ->
        var selected by remember(sub) { mutableStateOf(memberships[sub.key].orEmpty().map { it.id }.toSet()) }
        AlertDialog(
            onDismissRequest = { groupsFor = null },
            title = { Text(stringResource(Res.string.subs_groups_title), Modifier.semantics { heading() }) },
            text = {
                if (groups.isNullOrEmpty()) Text(stringResource(Res.string.subs_groups_none))
                else Column {
                    groups.orEmpty().forEach { g ->
                        val on = g.id in selected
                        Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { selected = if (it) selected + g.id else selected - g.id }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, null)
                            Text(g.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({ scope.launch { library.setGroupsOf(sub.key, selected) }; groupsFor = null }) {
                    Text(stringResource(Res.string.common_save))
                }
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

    if (adding) {
        var url by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!busy) adding = false },
            title = { Text(stringResource(Res.string.subs_add_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        url, { url = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.subs_add_url)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.md))
                    error?.let {
                        Text(
                            stringResource(Res.string.subs_add_error, it),
                            Modifier.padding(top = Spacing.sm),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    {
                        busy = true; error = null
                        scope.launch {
                            try {
                                library.addRssFeed(url.trim())
                                adding = false
                            } catch (e: Exception) {
                                error = e.errorText()
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = url.isNotBlank() && !busy,
                ) { Text(stringResource(Res.string.subs_add_button)) }
            },
            dismissButton = { TextButton({ adding = false }, enabled = !busy) { Text(stringResource(Res.string.common_cancel)) } },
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
private fun Modifier.menuGestures(sub: Subscription, onMenu: () -> Unit, onOpen: () -> Unit): Modifier = this
    .pointerInput(sub) {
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
private fun ChannelMenu(expanded: Boolean, dismiss: () -> Unit, sub: Subscription, onGroups: () -> Unit, onUnsub: () -> Unit, library: Library) {
    val scope = rememberCoroutineScope()
    DropdownMenu(expanded, dismiss) {
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_groups_menu)) },
            { dismiss(); onGroups() },
            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
        )
        DropdownMenuItem(
            { Text(stringResource(Res.string.subs_always_archive)) },
            { dismiss(); scope.launch { library.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) } },
            leadingIcon = { Icon(Icons.Default.DownloadForOffline, null) },
            trailingIcon = { Checkbox(sub.alwaysArchiveSinceMillis != null, null) },
        )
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
private fun ChannelRow(sub: Subscription, label: String, categories: Set<String>?, gestures: Modifier) {
    Row(
        Modifier.testTag("channel-row").fillMaxWidth().then(gestures).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelAvatar(sub, Sizes.avatar)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(sub.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        categories?.let { CategoryIcons(it) }
    }
}

@Composable
internal fun sourceLabel(source: String, extensions: List<InstalledExtension>, missing: String = source): String =
    sourceName(source, extensions, stringResource(Res.string.source_rss), missing)
