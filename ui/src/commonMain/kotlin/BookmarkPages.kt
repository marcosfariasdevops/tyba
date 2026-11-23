package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.core.library.BookmarkChannel
import io.gitlab.marcosfariasdev.tyba.core.library.BookmarkGroup
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.spanMillis
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.formatTime
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
private fun channelName(c: BookmarkChannel) = c.name ?: stringResource(Res.string.bookmarks_unknown_channel)

@Composable
private fun channelLine(c: BookmarkChannel) =
    pluralStringResource(Res.plurals.bookmarks_count, c.count, c.count) + " · " + pluralStringResource(Res.plurals.bookmarks_items, c.items.size, c.items.size)

/** A channel in Library › Bookmarks, as a playlist card or row: its latest items' mosaic with the bookmark count. */
@Composable
internal fun BookmarkChannelCard(c: BookmarkChannel, list: Boolean, onClick: () -> Unit) {
    val name = channelName(c)
    val line = channelLine(c)
    val art = @Composable { m: Modifier ->
        Box(m) {
            Mosaic(c.items.take(3).map { it.item.thumbnail }, Icons.Default.Flag, Modifier.fillMaxSize())
            Badge(Alignment.BottomEnd) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    BadgeIcon(Icons.Default.Flag, null)
                    Text("${c.count}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
                }
            }
        }
    }
    if (list) CollectionRow(name, line, "$name, $line", onClick, art = art)
    else CollectionCard(name, line, "$name, $line", onClick, art = art)
}

/**
 * One channel's bookmarked items, each a card with a timeline of its bookmarks, as Material's list-detail layout (ADR 0047): the items are the list pane and
 * the picked item's own page, with every bookmark, is the detail pane. The pane being open is the navigator's content key, the item's [key].
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun BookmarkChannelPage(
    library: Library, c: BookmarkChannel, onBack: () -> Unit, onEdit: (Bookmark) -> Unit, onDelete: (Bookmark) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val panes = rememberListDetailPaneScaffoldNavigator<String>(scaffoldDirective = directive)
    val selected = panes.currentDestination?.contentKey
    val item = c.items.firstOrNull { it.key == selected }
    // why: on two panes the history can hold several items, and Back means the list with nothing picked, not the item opened before
    suspend fun closeItem() { while (panes.currentDestination?.contentKey != null && panes.navigateBack(BackNavigationBehavior.PopLatest)) Unit }
    // why: deleting the open item's last bookmark leaves nothing to show there, so its pane closes
    LaunchedEffect(selected, item) { if (selected != null && item == null) closeItem() }
    BackHandler(enabled = selected != null) { scope.launch { closeItem() } }
    ListDetailPaneScaffold(
        directive = directive,
        scaffoldState = panes.scaffoldState,
        listPane = {
            AnimatedPane(Modifier.testTag("bookmark-items-pane").preferredWidth(ItemsPaneWidth)) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    BookmarkItemsList(library, c, maxWidth, selected, onBack) { g -> scope.launch { panes.navigateTo(ListDetailPaneScaffoldRole.Detail, g.key) } }
                }
            }
        },
        detailPane = {
            AnimatedPane(Modifier.testTag("bookmark-item-pane")) {
                if (item == null) EmptyState(Icons.Default.Flag, stringResource(Res.string.bookmarks_pick), Modifier.testTag("bookmark-item-empty"))
                else BookmarkItemPage(item, if (directive.maxHorizontalPartitions > 1) null else ({ scope.launch { closeItem() }; Unit }), onEdit, onDelete)
            }
        },
        paneExpansionState = rememberPaneExpansionState(keyProvider = panes.scaffoldValue, anchors = ItemsPaneAnchors),
        paneExpansionDragHandle = { state ->
            val interaction = remember { MutableInteractionSource() }
            VerticalDragHandle(
                Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("bookmark-pane-handle"),
                interactionSource = interaction,
            )
        },
    )
}

private val ItemsPaneWidth = 420.dp

// why: the list pane's width snaps to a narrow list, the usual one, or a wide one
private val ItemsPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromStart(340.dp),
    PaneExpansionAnchor.Offset.fromStart(ItemsPaneWidth),
    PaneExpansionAnchor.Offset.fromStart(560.dp),
)

@Composable
private fun BookmarkItemsList(library: Library, c: BookmarkChannel, width: Dp, selected: String?, onBack: () -> Unit, onOpen: (BookmarkGroup) -> Unit) {
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    val name = channelName(c)
    val layout = gridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)
    val play = { shuffle: Boolean ->
        val items = c.items.map { it.item }
        scope.launch { playAll(library, if (shuffle) items.shuffled() else items, player::open) }
        Unit
    }
    val scroll = rememberBarScroll(BarKind.Medium)
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(name, onBack = onBack, scroll = scroll, flexible = true)
        // why: the items take as many columns as the pane has room for, so the page stays short instead of one narrow column
        LazyVerticalGrid(
            GridCells.Adaptive(Sizes.bookmarkItemCard), Modifier.fillMaxSize(), gridState,
            contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                val link = c.items.first().item.let { creatorLink(it) }
                PlaylistHeader(name, c.items.take(3).map { it.item.thumbnail }, listOf(channelLine(c)), layout, width, Icons.Default.Flag, wide = width >= 560.dp) {
                    HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY)
                    HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL)
                    if (link != null) HeaderButton(Icons.Default.AccountCircle, stringResource(Res.string.channel_open), link)
                }
            }
            items(c.items, key = { "${it.item.source}/${it.item.itemId}" }, contentType = { "item" }) { g ->
                BookmarkItemCard(g, g.key == selected, { onOpen(g) }) { b -> player.open(g.item, b.positionMillis) }
            }
        }
    }
}

@Composable
private fun BookmarkItemCard(g: BookmarkGroup, selected: Boolean, onOpen: () -> Unit, onGo: (Bookmark) -> Unit) {
    val count = pluralStringResource(Res.plurals.bookmarks_count, g.bookmarks.size, g.bookmarks.size)
    val notes = g.bookmarks.mapNotNull { it.note }.joinToString(" · ")
    Column(
        Modifier.padding(Spacing.xs).clip(MaterialTheme.shapes.large).background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics { this.selected = selected }
            .clickable(onClickLabel = stringResource(Res.string.bookmarks_show), role = Role.Button, onClick = onOpen).padding(Spacing.sm),
    ) {
        Row {
            Thumbnail(g.item.thumbnail, g.item.type, Modifier.width(Sizes.rowThumbnail), g.item.durationSeconds, shape = MaterialTheme.shapes.medium)
            Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                Text(g.item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (notes.isNotEmpty()) Text(notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        BookmarkTimeline(g, onGo, Modifier.fillMaxWidth().padding(top = Spacing.xs))
    }
}

/** A bar along the item's length with a mark per bookmark; tapping a mark plays the item from there. */
@Composable
internal fun BookmarkTimeline(g: BookmarkGroup, onGo: (Bookmark) -> Unit, modifier: Modifier = Modifier, large: Boolean = false) {
    val span = g.spanMillis.toFloat()
    val target = if (large) 40.dp else 32.dp
    val dot = if (large) 16.dp else 12.dp
    BoxWithConstraints(modifier.height(target)) {
        val room = maxWidth - target
        Box(
            Modifier.align(Alignment.CenterStart).padding(horizontal = target / 2).fillMaxWidth().height(if (large) 6.dp else 4.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        g.bookmarks.forEach { b ->
            val label = stringResource(Res.string.bookmarks_play_from, formatTime(b.positionMillis))
            Box(
                Modifier.offset(x = room * (b.positionMillis / span).coerceIn(0f, 1f)).size(target).clip(CircleShape)
                    .clickable(onClickLabel = label, role = Role.Button) { onGo(b) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(dot).clip(CircleShape).background(MaterialTheme.colorScheme.primary).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape))
            }
        }
    }
}

/** One item's bookmarks: its header, a large timeline and every bookmark with its note, edit and delete. [onBack] is null where the items list is beside it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookmarkItemPage(g: BookmarkGroup, onBack: (() -> Unit)?, onEdit: (Bookmark) -> Unit, onDelete: (Bookmark) -> Unit) {
    val player = LocalPlayerUi.current
    val go = { b: Bookmark -> player.open(g.item, b.positionMillis) }
    val link = creatorLink(g.item)
    val scroll = rememberBarScroll(BarKind.Medium)
    Column(Modifier.fillMaxSize().barScroll(scroll).testTag("bookmark-item-page")) {
        AppBar(g.item.title, onBack = onBack, scroll = scroll, flexible = true)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
            // why: the header scrolls with the bookmarks in every pane, and is capped so a wide pane does not stretch the thumbnail
            item(key = "header") {
                Column(Modifier.widthIn(max = 560.dp).padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) {
                    Thumbnail(
                        g.item.thumbnail, g.item.type, Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                            .clickable(onClickLabel = stringResource(Res.string.player_play), role = Role.Button) { player.open(g.item) },
                        g.item.durationSeconds,
                    )
                    Text(g.item.title, Modifier.padding(top = Spacing.md), style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(g.item.creatorName, pluralStringResource(Res.plurals.bookmarks_count, g.bookmarks.size, g.bookmarks.size)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.player_play), { player.open(g.item) }, HeaderButtonStyle.PRIMARY)
                        if (link != null) HeaderButton(Icons.Default.AccountCircle, stringResource(Res.string.channel_open), link)
                    }
                    BookmarkTimeline(g, go, Modifier.fillMaxWidth().padding(top = Spacing.lg), large = true)
                    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm)) {
                        Text(formatTime(0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(Modifier.weight(1f))
                        Text(formatTime(g.spanMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(g.bookmarks, key = { it.id }) { b -> BookmarkRow(b, { go(b) }, { onEdit(b) }, { onDelete(b) }) }
        }
    }
}
