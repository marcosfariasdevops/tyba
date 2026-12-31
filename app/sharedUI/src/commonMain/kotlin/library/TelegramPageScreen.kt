package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoListMatches
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SongRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.visibility
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.rowKey
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_downloaded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_off_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_off_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_unchosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_unchosen_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_unchosen_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_telegram_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_connect
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_search
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.JointChannelCard
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.mediaChannel
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.fontGrowth
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private val TelegramPart.label: StringResource get() = when (this) {
    TelegramPart.ALL -> CoreRes.string.feed_kind_all
    TelegramPart.CHANNELS -> Res.string.library_part_channels
    TelegramPart.VIDEOS -> CoreRes.string.feed_kind_videos
    TelegramPart.MUSIC -> CoreRes.string.feed_kind_music
    TelegramPart.COMICS -> CoreRes.string.feed_kind_comics
    TelegramPart.BOOKS -> CoreRes.string.feed_kind_books
    TelegramPart.DOWNLOADED -> Res.string.library_part_downloaded
}

/** What the shelf of this part is titled; null for one that has none. */
private val TelegramPart.shelf: StringResource? get() = when (this) {
    TelegramPart.VIDEOS -> Res.string.library_telegram_videos
    TelegramPart.MUSIC -> Res.string.library_telegram_music
    TelegramPart.COMICS -> Res.string.library_telegram_comics
    TelegramPart.BOOKS -> Res.string.library_telegram_books
    else -> null
}

/** What the parts of the page draw with: the [state] as the gate leaves it, its [channels], and what a tap does. */
private class TelegramPageBody(val state: TelegramPageUiState, val channels: List<CreatorRef>, val menu: ItemMenuEvents, val onPick: (TelegramPart) -> Unit, val width: Dp, val onPlay: (PlayItem) -> Unit) {
    fun of(part: TelegramPart): List<PlayItem> = state.shown.of(part)
}

/** The items that stand in [part]; a channel is not one. */
private fun KeptFrom.of(part: TelegramPart): List<PlayItem> = when (part) {
    TelegramPart.ALL -> items
    TelegramPart.DOWNLOADED -> downloaded
    else -> items.filter { part.holds(it.type) }
}

/**
 * Telegram's page in Library (docs/ui.md): the chosen channels, then what the user keeps from them by type. An item plays through [onPlay], and [onSfwOff] turns off the mode that hides
 * all of it.
 */
@Composable
internal fun TelegramPageScreen(title: String, onSfwOff: () -> Unit, width: Dp, onBack: (() -> Unit)?, onPlay: (PlayItem) -> Unit, viewModel: TelegramPageViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gate = LocalContentGate.current
    val body = remember(state, width, gate) {
        val words = state.query.words()
        val channels = state.shelf?.channels.orEmpty().filter { gate.shows(TELEGRAM_SOURCE, gate.creatorRating(TELEGRAM_SOURCE, it.id)) && words.allIn(it.name) }.let { found ->
            if (state.sort == MediaSort.RECENT) found else found.sortedBy { it.name.lowercase() }
        }
        TelegramPageBody(state.copy(shown = state.shown.filter { gate.visibility(it.source, it.contentRating, it.creatorId) != ContentVisibility.HIDE }), channels, viewModel.menu, viewModel::pick, width, onPlay)
    }
    val shelf = state.shelf
    val kept = state.kept
    val nothing = shelf != null && kept != null && shelf.channels.isEmpty() && kept.items.isEmpty()
    val search = rememberBarSearch(viewModel.query, viewModel::search)
    val searching = rememberSearchToggle(search)
    val scroll = rememberBarScroll(if (searching.open) BarKind.Search else BarKind.Small, LibraryRoute)
    val chips: @Composable () -> Unit = { PartChips(TelegramPart.entries.map { p -> PartChip(p.name, stringResource(p.label), p == state.part) { viewModel.pick(p) } }, "telegram") }
    // why: a narrow pane's bar keeps its room for the title, and the chips have a line of their own under it
    val beside = paneSizeClass(width).atLeastMedium
    Column(Modifier.fillMaxSize()) {
        AppBar(
            title,
            onBack,
            filters = chips.takeIf { !nothing && beside },
            search = if (nothing) null else search.spec(stringResource(Res.string.tracking_search, title), toggle = searching),
            scroll = scroll,
            under = chips.takeIf { !nothing && !beside },
        ) {
            if (!nothing) {
                MediaSortAction(state.sort, viewModel::sortBy)
                if (state.part.hasCards && body.of(state.part).isNotEmpty()) ViewAction(LayoutScreen.LIBRARY_VIDEOS, state.density, width, viewModel::setDensity)
            }
        }
        Box(Modifier.fillMaxSize().barScroll(scroll)) {
            when {
                shelf == null || kept == null -> Unit
                nothing -> NothingFrom(shelf.connected)
                else -> TelegramPartContent(body, shelf, gate.emptied(state.part, shelf, kept), onSfwOff) { viewModel.search("") }
            }
        }
    }
}

/** Whether this part is a grid or a list of cards, whose layout there is to pick. */
private val TelegramPart.hasCards: Boolean get() = this != TelegramPart.ALL && this != TelegramPart.CHANNELS && this != TelegramPart.MUSIC

/** What of the app's settings hides all that [part] has of the channels and of what is [kept], if that is why it shows nothing. */
private fun ContentGate.emptied(part: TelegramPart, shelf: TelegramShelf, kept: KeptFrom): HiddenBy? {
    val channels = if (part == TelegramPart.ALL || part == TelegramPart.CHANNELS) shelf.channels else emptyList()
    val rows = kept.of(part).map { it.contentRating to it.creatorId } + channels.map { creatorRating(TELEGRAM_SOURCE, it.id) to it.id }
    return emptiedBy(rows, { TELEGRAM_SOURCE }, { it.first }, { it.second })
}

/** The page before there is anything on it: how to connect an account, or to choose channels in the one there is. */
@Composable
private fun NothingFrom(connected: Boolean) {
    val nav = LocalShell.current.nav
    EmptyState(
        Icons.AutoMirrored.Outlined.Send,
        stringResource(if (connected) Res.string.library_telegram_unchosen_body else Res.string.library_telegram_off_body),
        title = stringResource(if (connected) Res.string.library_telegram_unchosen else Res.string.library_telegram_off),
        actionLabel = stringResource(if (connected) Res.string.telegram_choose else Res.string.telegram_connect),
        onAction = if (connected) nav::openTelegramChannels else nav::openTelegram,
    )
}

@Composable
private fun TelegramPartContent(body: TelegramPageBody, shelf: TelegramShelf, hiddenBy: HiddenBy?, onSfwOff: () -> Unit, onClearSearch: () -> Unit) {
    val part = body.state.part
    val items = body.of(part)
    val searches = body.state.query.isNotBlank()
    val empty = when (part) {
        // why: without a search, All has at least the way to connect or to choose
        TelegramPart.ALL -> if (searches || hiddenBy != null) items.isEmpty() && body.channels.isEmpty() else false

        TelegramPart.CHANNELS -> body.channels.isEmpty() && (searches || shelf.channels.isNotEmpty())

        else -> items.isEmpty()
    }
    when {
        empty && searches -> NoListMatches { onClearSearch() }
        empty -> GateOrEmpty(hiddenBy, onSfwOff) { EmptyState(Icons.AutoMirrored.Outlined.Send, stringResource(Res.string.library_part_empty)) }
        part == TelegramPart.ALL || part == TelegramPart.CHANNELS -> TelegramShelves(body, shelf)
        part == TelegramPart.MUSIC -> Songs(body, items)
        else -> Items(body, items)
    }
}

/** The channels, all of them on their own part, and under All a shelf for each type that something is kept of. */
@Composable
private fun TelegramShelves(body: TelegramPageBody, shelf: TelegramShelf) {
    val state = rememberLazyListState()
    val margin = LocalGridMargin.current
    val gate = LocalContentGate.current
    ScrollToTopOnReselect(LibraryRoute, state)
    val whole = body.state.part == TelegramPart.CHANNELS
    val columns = ((body.width - margin * 2) / (CHANNEL_MIN * fontGrowth())).toInt().coerceIn(1, if (body.width >= CHANNELS_WIDE) CHANNEL_COLUMNS_WIDE else CHANNEL_COLUMNS)
    val shown = if (whole) body.channels else body.channels.take(columns * CHANNEL_ROWS)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("telegram-shelves"), state, contentPadding = PaddingValues(bottom = Spacing.lg)) {
            // why: a search that finds no channel leaves only what it did find
            if (whole || body.state.query.isBlank() || shown.isNotEmpty()) item("channels") { ChannelsHeader(shelf) }
            items(shown.chunked(columns), key = { row -> "channels/${row.first().id}" }, contentType = { "channels" }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = margin).padding(bottom = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    row.forEach { JointChannelCard(gate.mediaChannel(TELEGRAM_SOURCE, it), TELEGRAM_SOURCE, shelf.follows[it.id], shelf.news, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (shown.size < body.channels.size) {
                item("channels-all") { TextButton({ body.onPick(TelegramPart.CHANNELS) }, Modifier.padding(horizontal = margin)) { Text(stringResource(Res.string.browse_channels_all, body.channels.size)) } }
            }
            if (!whole) TelegramPart.entries.forEach { part -> part.shelf?.let { shelf(body, part, it) } }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** "Your channels" with the way to choose them, and why there are none where the page has something else to show. */
@Composable
private fun ChannelsHeader(shelf: TelegramShelf) = Column {
    val nav = LocalShell.current.nav
    val margin = LocalGridMargin.current
    val action = if (shelf.connected) Res.string.telegram_choose else Res.string.telegram_connect
    SectionHeader(
        stringResource(Res.string.browse_channels),
        inset = margin,
        trailing = { TextButton(if (shelf.connected) nav::openTelegramChannels else nav::openTelegram, Modifier.testTag("telegram-choose")) { Text(stringResource(action)) } },
    )
    if (shelf.channels.isEmpty()) {
        val note = if (shelf.connected) Res.string.library_telegram_unchosen_note else Res.string.library_telegram_off_note
        Text(stringResource(note), Modifier.padding(horizontal = margin, vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun LazyListScope.shelf(body: TelegramPageBody, part: TelegramPart, title: StringResource) {
    val items = body.of(part).ifEmpty { return }
    // why: a video is seen by its frame and a song by its cover, so each has the width of its own shape
    val width = (if (part == TelegramPart.VIDEOS) SHELF_VIDEO else ShelfCover) + Spacing.sm * 2
    item(part.name) {
        Shelf(stringResource(title), part.name, { body.onPick(part) }, cardInset = Spacing.sm) {
            items(items.take(SHELF_MAX), key = { it.rowKey }) { ItemCard(body, it, gridLayout(FeedDensity.AUTO, width), Modifier.width(width), typeBadge = false) }
        }
    }
}

@Composable
private fun ItemCard(body: TelegramPageBody, item: PlayItem, layout: GridLayout, modifier: Modifier = Modifier, typeBadge: Boolean = true) {
    val ui = remember(item, body.state.statuses) { body.state.statuses.of(item) }
    Box(modifier) { MediaEntry(ui, body.menu, { body.onPlay(item) }, layout, typeBadge = typeBadge) }
}

@Composable
private fun Items(body: TelegramPageBody, items: List<PlayItem>) {
    val state = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, state)
    val layout = gridLayout(body.state.density, body.width)
    MediaGrid(layout, state) { items(items, key = { it.rowKey }, contentType = { "item" }) { ItemCard(body, it, layout) } }
}

@Composable
private fun Songs(body: TelegramPageBody, songs: List<PlayItem>) {
    val state = rememberLazyListState()
    ScrollToTopOnReselect(LibraryRoute, state)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("telegram-songs"), state, contentPadding = PaddingValues(bottom = Spacing.lg)) {
            items(songs, key = { it.rowKey }) { song ->
                val ui = remember(song, body.state.statuses) { body.state.statuses.of(song) }
                SongRow(ui, body.menu, LocalGridMargin.current, paneSizeClass(body.width).atLeastMedium, liked = song.itemId in body.state.shown.liked, LocalPlayingNow.current.holds(song), { body.onPlay(song) })
            }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** The narrowest card of a channel, so a phone has two side by side. */
private val CHANNEL_MIN = 160.dp

/** From this width a third card stands in a row. */
private val CHANNELS_WIDE = 600.dp
private const val CHANNEL_COLUMNS = 2
private const val CHANNEL_COLUMNS_WIDE = 3

/** How many rows of channels All has before the button that shows them all. */
private const val CHANNEL_ROWS = 2
