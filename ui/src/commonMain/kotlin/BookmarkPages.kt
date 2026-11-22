package io.gitlab.marcosfariasdev.tyba.ui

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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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

/** One channel's bookmarked items, each a card with a timeline of its bookmarks; a card opens the item's own page. */
@Composable
internal fun BookmarkChannelPage(library: Library, c: BookmarkChannel, width: Dp, onBack: () -> Unit, onOpen: (BookmarkGroup) -> Unit) {
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    val name = channelName(c)
    val layout = GridLayout(FeedDensity.LIST, width, multiColumnList = false)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)
    val play = { shuffle: Boolean ->
        val items = c.items.map { it.item }
        scope.launch { playAll(library, if (shuffle) items.shuffled() else items, player::open) }
        Unit
    }
    Column(Modifier.fillMaxSize()) {
        AppBar(name, onBack = onBack)
        // why: on a wide window the items take as many columns as fit, so the page stays short instead of one narrow column
        LazyVerticalGrid(
            GridCells.Adaptive(Sizes.bookmarkItemCard), Modifier.fillMaxSize(), gridState,
            contentPadding = PaddingValues(start = Spacing.sm, end = Spacing.sm, bottom = Spacing.lg),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                val link = c.items.first().item.let { creatorLink(it) }
                PlaylistHeader(name, c.items.take(3).map { it.item.thumbnail }, listOf(channelLine(c)), layout, width, Icons.Default.Flag) {
                    HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY)
                    HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL)
                    if (link != null) HeaderButton(Icons.Default.AccountCircle, stringResource(Res.string.channel_open), link)
                }
            }
            items(c.items, key = { "${it.item.source}/${it.item.itemId}" }, contentType = { "item" }) { g ->
                BookmarkItemCard(g, { onOpen(g) }) { b -> player.open(g.item, b.positionMillis) }
            }
        }
    }
}

@Composable
private fun BookmarkItemCard(g: BookmarkGroup, onOpen: () -> Unit, onGo: (Bookmark) -> Unit) {
    val count = pluralStringResource(Res.plurals.bookmarks_count, g.bookmarks.size, g.bookmarks.size)
    val notes = g.bookmarks.mapNotNull { it.note }.joinToString(" · ")
    Column(
        Modifier.padding(Spacing.xs).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow)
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

/** One item's bookmarks: its header, a large timeline and every bookmark with its note, edit and delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookmarkItemPage(g: BookmarkGroup, width: Dp, onBack: () -> Unit, onEdit: (Bookmark) -> Unit, onDelete: (Bookmark) -> Unit) {
    val player = LocalPlayerUi.current
    val go = { b: Bookmark -> player.open(g.item, b.positionMillis) }
    val wide = width >= Sizes.wideWindow
    val link = creatorLink(g.item)
    val header = @Composable { m: Modifier ->
        Column(m) {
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
    Column(Modifier.fillMaxSize()) {
        AppBar(g.item.creatorName ?: stringResource(Res.string.bookmarks_title), onBack = onBack)
        // why: on a wide window the header stays beside the list, so the timeline is in view while the notes scroll
        if (wide) Row(Modifier.fillMaxSize()) {
            header(Modifier.width(minOf(width * 0.45f, 560.dp)).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = Spacing.gutter, top = Spacing.sm, bottom = Spacing.lg))
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg, end = Spacing.sm)) {
                items(g.bookmarks, key = { it.id }) { b -> BookmarkRow(b, { go(b) }, { onEdit(b) }, { onDelete(b) }) }
            }
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.lg)) {
            item(key = "header") { header(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) }
            items(g.bookmarks, key = { it.id }) { b -> BookmarkRow(b, { go(b) }, { onEdit(b) }, { onDelete(b) }) }
        }
    }
}
