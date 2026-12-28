package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.spanMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookmarkRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GatedTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.bookmarkSpot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rowThumbnailWidth
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionCard
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_items
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_pick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_play_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_unknown_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_play_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
private fun channelName(c: BookmarkChannel) = c.name ?: stringResource(Res.string.bookmarks_unknown_channel)

@Composable
private fun channelLine(c: BookmarkChannel) = pluralStringResource(Res.plurals.bookmarks_count, c.count, c.count) + " · " + pluralStringResource(Res.plurals.bookmarks_items, c.items.size, c.items.size)

/** How the gate shows a channel: blurred as soon as one of its items is, as its creator is theirs. */
@Composable
private fun isBlurred(c: BookmarkChannel): Boolean {
    val gate = LocalContentGate.current
    return remember(c, gate) { c.items.any { gate.visibility(it.item) == ContentVisibility.BLUR } }
}

/** The items that stand for [c] in its mosaic; one the gate blurs is left out. */
@Composable
private fun mosaicItems(c: BookmarkChannel): List<PlayItem> {
    val gate = LocalContentGate.current
    return remember(c, gate) { c.items.map { it.item }.filter { gate.visibility(it) == ContentVisibility.SHOW }.take(3) }
}

/** A channel in Library › Bookmarks, as a playlist card or row: its latest items' mosaic with the bookmark count. */
@Composable
internal fun BookmarkChannelCard(c: BookmarkChannel, list: Boolean, onClick: () -> Unit) {
    val blurred = isBlurred(c)
    val name = channelName(c).let { if (blurred) it.masked() else it }
    val line = channelLine(c)
    val description = "${if (blurred) stringResource(CoreRes.string.sfw_blurred) else name}, $line"
    val shown = mosaicItems(c)
    val art = @Composable { m: Modifier ->
        Box(m) {
            Mosaic(shown.map { it.thumbnail }, Icons.Default.Flag, Modifier.fillMaxSize(), shown.map { it.source })
            Badge(Alignment.BottomEnd) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    BadgeIcon(Icons.Default.Flag, null)
                    Text("${c.count}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
                }
            }
        }
    }
    if (list) {
        CollectionRow(name, line, description, onClick, modifier = Modifier.testTag("bookmark-channel-card"), art = art, blurred = blurred)
    } else {
        CollectionCard(name, line, description, onClick, modifier = Modifier.testTag("bookmark-channel-card"), art = art, blurred = blurred)
    }
}

/**
 * One channel's bookmarked items, each a card with a timeline of its bookmarks, as Material's list-detail layout (docs/ui.md): the items are the list pane and
 * the picked item's own page, with every bookmark, is the detail pane. The pane being open is the [selected] item's key, which the ViewModel holds.
 * An item plays through [onPlay], from a bookmark through [onPlayFrom]; Play all queues the rest with [menu]'s Play next.
 */
@Composable
internal fun BookmarkChannelPage(
    c: BookmarkChannel,
    selected: String?,
    menu: ItemMenuEvents,
    onPlay: (PlayItem) -> Unit,
    onPlayFrom: (PlayItem, Long) -> Unit,
    onSelect: (String?) -> Unit,
    onBack: () -> Unit,
    onEdit: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
) {
    ListDetail(
        selected = selected,
        onSelect = onSelect,
        tag = "bookmark",
        listWidth = ItemsPaneWidth,
        anchors = ItemsPaneAnchors,
        // why: on two panes Back means the list with nothing picked, not the item opened before
        backOnTwoPanes = true,
        list = { pane -> BookmarkItemsList(c, pane.width, selected, menu, onPlay, onPlayFrom, onBack) { g -> onSelect(g.key) } },
        detail = { key, pane ->
            val shown = c.items.firstOrNull { it.key == key }
            if (shown == null) {
                EmptyState(Icons.Default.Flag, stringResource(Res.string.bookmarks_pick), Modifier.testTag("bookmark-item-empty"))
            } else {
                BookmarkItemPage(shown, pane.back, onPlay, onPlayFrom, onEdit, onDelete)
            }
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
private fun BookmarkItemsList(
    c: BookmarkChannel,
    width: Dp,
    selected: String?,
    menu: ItemMenuEvents,
    onPlay: (PlayItem) -> Unit,
    onPlayFrom: (PlayItem, Long) -> Unit,
    onBack: () -> Unit,
    onOpen: (BookmarkGroup) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val blurred = isBlurred(c)
    val name = channelName(c).let { if (blurred) it.masked() else it }
    val shown = mosaicItems(c)
    val layout = gridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, gridState)
    val play = { shuffle: Boolean ->
        val items = c.items.map { it.item }
        scope.launch { playAll(if (shuffle) items.shuffled() else items, menu, onPlay) }
        Unit
    }
    val scroll = rememberBarScroll(BarKind.Medium, LibraryRoute)
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(name, onBack = onBack, scroll = scroll, flexible = true)
        // why: the items take as many columns as the pane has room for, so the page stays short instead of one narrow column
        LazyVerticalGrid(
            GridCells.Adaptive(Sizes.bookmarkItemCard),
            Modifier.fillMaxSize(),
            gridState,
            contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                val link = c.items.first().item.let { creatorLink(it) }
                PlaylistHeader(name, shown.map { it.thumbnail }, listOf(channelLine(c)), layout.inset, width, Icons.Default.Flag, sources = shown.map { it.source }) {
                    HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY)
                    HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL)
                    if (link != null) HeaderButton(Icons.Default.AccountCircle, stringResource(CoreRes.string.channel_open), link)
                }
            }
            items(c.items, key = { "${it.item.source}/${it.item.itemId}" }, contentType = { "item" }) { g ->
                BookmarkItemCard(g, g.key == selected, { onOpen(g) }) { b -> onPlayFrom(g.item, b.positionMillis) }
            }
        }
    }
}

@Composable
private fun BookmarkItemCard(g: BookmarkGroup, selected: Boolean, onOpen: () -> Unit, onGo: (Bookmark) -> Unit) {
    val count = pluralStringResource(Res.plurals.bookmarks_count, g.bookmarks.size, g.bookmarks.size)
    val blurred = rememberVisibility(g.item) == ContentVisibility.BLUR
    val notes = g.bookmarks.mapNotNull { it.note }.joinToString(" · ")
    Column(
        Modifier.padding(Spacing.xs).clip(MaterialTheme.shapes.large).background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics { this.selected = selected }
            .clickable(onClickLabel = stringResource(Res.string.bookmarks_show), role = Role.Button, onClick = onOpen).padding(Spacing.sm),
    ) {
        Row {
            Thumbnail(
                rememberThumbnailCandidates(g.item),
                g.item.type,
                Modifier.width(rowThumbnailWidth(Sizes.rowThumbnail, g.item.cardShape)),
                g.item.durationSeconds,
                shape = MaterialTheme.shapes.medium,
                itemSource = g.item.source,
                aspect = g.item.cardShape.aspect,
                blurred = blurred,
            )
            Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                GatedTitle(g.item.title, blurred, MaterialTheme.typography.titleSmall)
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
            val label = if (b.type.readable) bookmarkSpot(b) else stringResource(Res.string.bookmarks_play_from, formatTime(b.positionMillis))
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

/**
 * One item's bookmarks: its header, a large timeline and every bookmark with its note, edit and delete. [onBack] is null where the items list is beside it.
 * Play goes to [onPlay], a bookmark's mark to [onPlayFrom].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookmarkItemPage(g: BookmarkGroup, onBack: (() -> Unit)?, onPlay: (PlayItem) -> Unit, onPlayFrom: (PlayItem, Long) -> Unit, onEdit: (Bookmark) -> Unit, onDelete: (Bookmark) -> Unit) {
    val go = { b: Bookmark -> onPlayFrom(g.item, b.positionMillis) }
    val link = creatorLink(g.item)
    val blurred = rememberVisibility(g.item) == ContentVisibility.BLUR
    val scroll = rememberBarScroll(BarKind.Medium)
    Column(Modifier.fillMaxSize().barScroll(scroll).testTag("bookmark-item-page")) {
        AppBar(if (blurred) g.item.title.masked() else g.item.title, onBack = onBack, scroll = scroll, flexible = true)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
            // why: the header scrolls with the bookmarks in every pane, and is capped so a wide pane does not stretch the thumbnail
            item(key = "header") {
                Column(Modifier.widthIn(max = 560.dp).padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) {
                    Thumbnail(
                        rememberThumbnailCandidates(g.item),
                        g.item.type,
                        // why: a cover (portrait or square) is capped narrower than a frame so it does not fill the pane's height
                        (if (g.item.cardShape == CardShape.LANDSCAPE) Modifier else Modifier.widthIn(max = 240.dp)).fillMaxWidth().clip(MaterialTheme.shapes.large)
                            .clickable(onClickLabel = stringResource(CoreRes.string.player_play), role = Role.Button) { onPlay(g.item) },
                        g.item.durationSeconds,
                        itemSource = g.item.source,
                        aspect = g.item.cardShape.aspect,
                        blurred = blurred,
                    )
                    GatedTitle(g.item.title, blurred, MaterialTheme.typography.titleLarge, Modifier.padding(top = Spacing.md), maxLines = 3)
                    Text(
                        listOfNotNull(g.item.creatorName.takeUnless { blurred }, pluralStringResource(Res.plurals.bookmarks_count, g.bookmarks.size, g.bookmarks.size)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(Modifier.padding(top = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        HeaderButton(Icons.Default.PlayArrow, stringResource(CoreRes.string.player_play), { onPlay(g.item) }, HeaderButtonStyle.PRIMARY)
                        if (link != null) HeaderButton(Icons.Default.AccountCircle, stringResource(CoreRes.string.channel_open), link)
                    }
                    BookmarkTimeline(g, go, Modifier.fillMaxWidth().padding(top = Spacing.lg), large = true)
                    // why: a comic's marks are pages, with no length to label the ends with
                    if (!g.item.type.readable) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm)) {
                            Text(formatTime(0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Box(Modifier.weight(1f))
                            Text(formatTime(g.spanMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            items(g.bookmarks, key = { it.id }) { b -> BookmarkRow(b, { go(b) }, { onEdit(b) }, { onDelete(b) }) }
        }
    }
}
