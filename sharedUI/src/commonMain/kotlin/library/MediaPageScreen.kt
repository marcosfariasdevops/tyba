package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoListMatches
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SongRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shownLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shownPreviews
import io.gitlab.marcosfariasdev.tyba.sharedui.core.watchTime
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.bytes
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.ArtistCard
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistLength
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.rowKey
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_items
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_find_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_find_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_no_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_no_music_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_no_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_no_videos_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_albums
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_artists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_downloaded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_recent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_part_songs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_songs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_sort_creator
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_title
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionList
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackedCard
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackingUiState
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.WorkGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.fontGrowth
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
/** The Koin parameters of the page of [family]. */
internal fun mediaPageParameters(family: FeedKind): ParametersDefinition = { parametersOf(family) }

/** What a part of [family]'s page is called. */
@Composable
private fun MediaPart.label(family: FeedKind): String = stringResource(
    when (this) {
        MediaPart.ALL -> CoreRes.string.feed_kind_all
        MediaPart.ITEMS -> if (family == FeedKind.MUSIC) Res.string.library_part_songs else CoreRes.string.feed_kind_videos
        MediaPart.WATCH_LATER -> CoreRes.string.playlists_watch_later
        MediaPart.LIKED -> CoreRes.string.playlists_liked
        MediaPart.ALBUMS -> Res.string.library_part_albums
        MediaPart.CREATORS -> if (family == FeedKind.MUSIC) Res.string.library_part_artists else Res.string.library_part_channels
        MediaPart.PLAYLISTS -> CoreRes.string.playlists_title
        MediaPart.DOWNLOADED -> Res.string.library_part_downloaded
        MediaPart.RECENT -> Res.string.library_part_recent
    },
)

private val MediaPart.icon: ImageVector get() = when (this) {
    MediaPart.WATCH_LATER -> Icons.Outlined.WatchLater
    MediaPart.LIKED -> Icons.Outlined.FavoriteBorder
    MediaPart.DOWNLOADED -> Icons.Outlined.Download
    MediaPart.RECENT -> Icons.Outlined.History
    MediaPart.PLAYLISTS -> Icons.AutoMirrored.Filled.PlaylistPlay
    MediaPart.CREATORS -> Icons.Outlined.PersonOutline
    MediaPart.ALBUMS -> Icons.Outlined.Album
    else -> Icons.Outlined.MusicNote
}

/** "128 songs", or videos. */
@Composable
private fun itemCount(family: FeedKind, count: Int): String = pluralStringResource(if (family == FeedKind.MUSIC) Res.plurals.library_songs else Res.plurals.library_videos, count, count)

// why: Play next takes an item at a time, and a queue of thousands would be neither looked at nor heard to its end
private const val PLAY_MAX = 200

/** What the parts of a page draw with: the state and what a tap does. */
private class MediaPageBody(val family: FeedKind, val state: MediaPageUiState, val collection: TrackingUiState, val onStatus: (TrackedWork, TrackStatus) -> Unit, val onLists: (TrackedWork) -> Unit, val menu: ItemMenuEvents, val onPick: (MediaPart) -> Unit, val width: Dp, val onPlay: (PlayItem) -> Unit, val onPlaylist: (Long) -> Unit) {
    val shown: KeptMedia get() = state.shown

    /** The saved works of the type, its albums, as the search and the order leave them. */
    val albums: List<TrackedWork> = collection.rows.orEmpty().filter { it.family == family }.let { rows ->
        val words = state.query.words()
        val found = rows.filter { words.allIn(it.title) }
        if (state.sort == MediaSort.RECENT) found else found.sortedBy { it.title.lowercase() }
    }

    /** Whether [part] has nothing to draw. */
    fun isEmpty(part: MediaPart): Boolean = when (part) {
        // why: a search leaves out the quick cards, so what was only played has nowhere to show
        MediaPart.ALL -> albums.isEmpty() && if (state.query.isBlank()) shown.isEmpty else shown.all.isEmpty() && shown.creators.isEmpty() && shown.playlists.isEmpty()

        MediaPart.ALBUMS -> albums.isEmpty()

        MediaPart.CREATORS -> shown.creators.isEmpty()

        MediaPart.PLAYLISTS -> shown.playlists.isEmpty()

        else -> shown.of(part).isEmpty()
    }
}

private fun playlistsKey(family: FeedKind) = "media-playlists-$family"

/**
 * The page of [family] in Library (docs/ui.md): chips for its parts, and under All its quick cards and a shelf for each part. [stored] has the saved works, its
 * albums, whose status goes to [onStatus], whose lists [onLists] picks and whose layout [onDensity] keeps; a playlist opens over the page. An item plays through [onPlay], and [onSfwOff] turns off the mode that hides every work.
 */
@Composable
internal fun MediaPageScreen(
    family: FeedKind,
    title: String,
    stored: TrackingUiState,
    onStatus: (TrackedWork, TrackStatus) -> Unit,
    onLists: (TrackedWork) -> Unit,
    onDensity: (FeedDensity) -> Unit,
    onSfwOff: () -> Unit,
    width: Dp,
    onBack: (() -> Unit)?,
    onPlay: (PlayItem) -> Unit,
    viewModel: MediaPageViewModel = koinViewModel(key = "media-$family", parameters = mediaPageParameters(family)),
    // why: a playlist opened here is this page's, so the Playlists section keeps the one it has
    playlists: PlaylistsViewModel = koinViewModel(key = playlistsKey(family)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val open by playlists.uiState.collectAsStateWithLifecycle()
    if (open.open != null || open.smart != null) return PlaylistsScreen(onPlay, width, SectionBar(title, onBack), playlistsKey(family))
    val gate = LocalContentGate.current
    // why: an album here is a work with entries, and a film has none
    val works = remember(stored) { stored.copy(rows = stored.rows?.filterNot { it.isFilm }) }
    val collection = remember(works, gate) { works.shown(gate) }
    val body = remember(state, collection, width, gate) {
        val shown = state.shown.copy(creators = state.shown.creators.filter { gate.visibility(it) != ContentVisibility.HIDE })
        MediaPageBody(family, state.copy(shown = shown), collection, onStatus, onLists, viewModel.menu, viewModel::pick, width, onPlay, playlists::open)
    }
    val kept = state.kept
    val nothing = kept != null && collection.rows != null && kept.isEmpty && collection.rows.none { it.family == family }
    val search = rememberBarSearch(viewModel.query, viewModel::search)
    val searching = rememberSearchToggle(search)
    val scroll = rememberBarScroll(if (searching.open) BarKind.Search else BarKind.Small, LibraryRoute)
    val chips: @Composable () -> Unit = { MediaPageChips(body, title) }
    // why: a narrow pane's bar keeps its room for the title, and the chips have a line of their own under it
    val beside = paneSizeClass(width).atLeastMedium
    Column(Modifier.fillMaxSize()) {
        AppBar(
            title,
            onBack,
            filters = chips.takeIf { !nothing && beside },
            search = if (nothing) null else search.spec(stringResource(Res.string.tracking_search, title.replaceFirstChar { it.lowercase() }), toggle = searching),
            scroll = scroll,
            under = chips.takeIf { !nothing && !beside },
        ) {
            if (!nothing) {
                MediaSortAction(state.sort, viewModel::sortBy)
                MediaViewAction(body, onDensity, viewModel::setDensity)
            }
        }
        Box(Modifier.fillMaxSize().barScroll(scroll)) {
            when {
                kept == null || collection.rows == null -> Unit
                nothing -> NothingKept(body, works.hiddenBy(gate, CollectionList(family = family)), onSfwOff, viewModel::browse)
                else -> MediaPartContent(body) { viewModel.search("") }
            }
        }
    }
}

/** The View button of the part shown: the albums have the layout of every saved work, which goes to [onAlbums], and a grid of videos one of its own, which goes to [onVideos]. No other part has a choice. */
@Composable
private fun MediaViewAction(body: MediaPageBody, onAlbums: (FeedDensity) -> Unit, onVideos: (FeedDensity) -> Unit) {
    val part = body.state.part
    if (body.isEmpty(part)) return
    if (part == MediaPart.ALBUMS) {
        ViewAction(LayoutScreen.LIBRARY, body.collection.density, body.width / fontGrowth(), onAlbums)
    } else if (body.family != FeedKind.MUSIC && part.holdsItems) {
        ViewAction(LayoutScreen.LIBRARY_VIDEOS, body.state.density, body.width, onVideos)
    }
}

/** Whether this part lists songs or videos, and not shelves of them, who made them or where they are kept. */
private val MediaPart.holdsItems: Boolean get() = this != MediaPart.ALL && this != MediaPart.ALBUMS && this != MediaPart.CREATORS && this != MediaPart.PLAYLISTS

@Composable
internal fun MediaSortAction(sort: MediaSort, onSort: (MediaSort) -> Unit) = SortAction(
    listOf(
        SortChoice(MediaSort.RECENT, stringResource(Res.string.tracking_sort_added), "media-sort-recent"),
        SortChoice(MediaSort.TITLE, stringResource(Res.string.tracking_sort_title), "media-sort-title"),
        SortChoice(MediaSort.CREATOR, stringResource(Res.string.library_sort_creator), "media-sort-creator"),
    ),
    sort,
    onSort,
)

/** The chips of the page's parts, with Shuffle at their end for music. */
@Composable
private fun MediaPageChips(body: MediaPageBody, title: String) {
    val family = body.family
    val picked = body.state.part
    // why: a quick card can open a part that has no chip of its own, which then shows one while it is open
    val quick = paneSizeClass(body.width).atLeastMedium || body.shown.of(MediaPart.RECENT).isEmpty()
    // why: a phone has room for two quick cards, so what was played last is reached by a chip there
    val offered = if (quick) family.chipParts else family.chipParts + MediaPart.RECENT
    val parts = if (picked in offered) offered else offered + picked
    val play = rememberPlayAll(body)
    // why: Shuffle plays what is listed, and everything where the part lists no songs
    val songs = if (body.isEmpty(picked)) emptyList() else body.shown.items[picked] ?: body.shown.all
    PartChips(
        parts.map { p -> PartChip(p.name, p.label(family), p == picked) { body.onPick(p) } },
        "media",
        action = if (family == FeedKind.MUSIC && songs.isNotEmpty()) ({ ShuffleButton(paneSizeClass(body.width).atLeastMedium, title) { play(songs.shuffled()) } }) else null,
    )
}

@Composable
private fun ShuffleButton(labelled: Boolean, title: String, onClick: () -> Unit) {
    val label = stringResource(Res.string.playlists_shuffle)
    if (labelled) {
        Button(onClick, Modifier.testTag("media-shuffle"), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(Icons.Default.Shuffle, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(label)
        }
    } else {
        Tip(label) { FilledIconButton(onClick, Modifier.testTag("media-shuffle")) { Icon(Icons.Default.Shuffle, "$label, $title") } }
    }
}

/** Plays a list in its order, the first at once and the rest up next. */
@Composable
private fun rememberPlayAll(body: MediaPageBody): (List<PlayItem>) -> Unit {
    val scope = rememberCoroutineScope()
    return { items -> scope.launch { playAll(items.take(PLAY_MAX), body.menu, body.onPlay) } }
}

/** The page of a type nothing is kept of: what would be here and the way to find some, or the setting that hides it ([hiddenBy]). [onFind] has Browse open on the type. */
@Composable
private fun NothingKept(body: MediaPageBody, hiddenBy: HiddenBy?, onSfwOff: () -> Unit, onFind: suspend (ContentType) -> Unit) {
    val music = body.family == FeedKind.MUSIC
    val nav = LocalShell.current.nav
    val scope = rememberCoroutineScope()
    GateOrEmpty(hiddenBy, onSfwOff) {
        EmptyState(
            if (music) Icons.Outlined.MusicNote else Icons.Outlined.Videocam,
            stringResource(if (music) Res.string.library_no_music_body else Res.string.library_no_videos_body),
            title = stringResource(if (music) Res.string.library_no_music else Res.string.library_no_videos),
            actionLabel = stringResource(if (music) Res.string.library_find_music else Res.string.library_find_videos),
            onAction = {
                scope.launch {
                    onFind(if (music) ContentType.MUSIC else ContentType.VIDEO)
                    nav.showSearch()
                }
            },
            actionIcon = Icons.Default.Search,
        )
    }
}

@Composable
private fun MediaPartContent(body: MediaPageBody, onClearSearch: () -> Unit) {
    val part = body.state.part
    val shown = body.shown
    when {
        body.isEmpty(part) -> if (body.state.query.isBlank()) EmptyState(part.icon, stringResource(Res.string.library_part_empty)) else NoListMatches { onClearSearch() }
        part == MediaPart.ALL -> MediaShelves(body)
        part == MediaPart.ALBUMS -> WorkGrid(body.collection.density, rememberLazyGridState()) { items(body.albums, key = { "${it.source}/${it.seriesId}" }) { AlbumCard(body, it, list = body.collection.density.list) } }
        part == MediaPart.CREATORS -> PartGrid(CREATOR_CELL) { items(shown.creators, key = { "${it.source}/${it.creatorId}" }) { CreatorCard(it) } }
        part == MediaPart.PLAYLISTS -> PartGrid(ShelfCover) { items(shown.playlists, key = { it.playlist.id }) { PlaylistCover(it, body) } }
        body.family == FeedKind.MUSIC -> SongList(body, shown.of(part))
        else -> VideoGrid(body, shown.of(part))
    }
}

/** The narrowest cell of the grid of artists or channels, whose card is 112 dp wide. */
private val CREATOR_CELL = 112.dp

/** The width of a video on a shelf. */
internal val SHELF_VIDEO = 248.dp

/** How many songs All lists before See all. */
private const val SONGS_ON_ALL = 5

/** The first page: the quick cards, then a shelf for each part that has something. */
@Composable
private fun MediaShelves(body: MediaPageBody) {
    val state = rememberLazyListState()
    val shown = body.shown
    ScrollToTopOnReselect(LibraryRoute, state)
    val liked = remember(body.state.kept) { body.state.kept?.of(MediaPart.LIKED).orEmpty().mapTo(HashSet()) { it.rowKey } }
    val songs = shown.all.take(SONGS_ON_ALL)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("media-shelves"), state, contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg)) {
            // why: a search looks for one thing, and a card of a whole part is not what it found
            if (body.state.query.isBlank() && body.family.quickParts.any { shown.of(it).isNotEmpty() }) item("quick") { MediaQuickPicks(body) }
            when (body.family) {
                FeedKind.MUSIC -> if (body.albums.isNotEmpty()) shelf(body, MediaPart.ALBUMS) { items(body.albums.take(SHELF_MAX), key = { "${it.source}/${it.seriesId}" }) { AlbumCard(body, it, Modifier.width(ShelfCover)) } }

                else -> if (shown.of(MediaPart.WATCH_LATER).isNotEmpty()) {
                    shelf(body, MediaPart.WATCH_LATER) { items(shown.of(MediaPart.WATCH_LATER).take(SHELF_MAX), key = { it.rowKey }) { VideoCard(body, it, gridLayout(FeedDensity.AUTO, SHELF_VIDEO), Modifier.width(SHELF_VIDEO)) } }
                }
            }
            if (shown.creators.isNotEmpty()) shelf(body, MediaPart.CREATORS) { items(shown.creators.take(SHELF_MAX), key = { "${it.source}/${it.creatorId}" }) { CreatorCard(it) } }
            if (shown.playlists.isNotEmpty()) shelf(body, MediaPart.PLAYLISTS) { items(shown.playlists.take(SHELF_MAX), key = { it.playlist.id }) { PlaylistCover(it, body, Modifier.width(ShelfCover)) } }
            if (body.family == FeedKind.VIDEOS && songs.isNotEmpty()) {
                shelf(body, MediaPart.ITEMS) { items(shown.all.take(SHELF_MAX), key = { it.rowKey }) { VideoCard(body, it, gridLayout(FeedDensity.AUTO, SHELF_VIDEO), Modifier.width(SHELF_VIDEO)) } }
            }
            if (body.family == FeedKind.MUSIC && songs.isNotEmpty()) {
                item("songs") { ShelfHeader(MediaPart.ITEMS.label(body.family), MediaPart.ITEMS.name) { body.onPick(MediaPart.ITEMS) } }
                items(songs, key = { "song/${it.rowKey}" }) { Song(body, it, it.rowKey in liked) }
            }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

private fun LazyListScope.shelf(body: MediaPageBody, part: MediaPart, content: LazyListScope.() -> Unit) = item(part.name) { Shelf(part.label(body.family), part.name, { body.onPick(part) }, content = content) }

@Composable
private fun MediaQuickPicks(body: MediaPageBody) {
    val family = body.family
    val play = rememberPlayAll(body)
    val picks = family.quickParts.mapNotNull { part ->
        val items = body.shown.of(part).ifEmpty { return@mapNotNull null }
        val line = when (part) {
            MediaPart.RECENT -> items.take(2).map { shownTitle(it) }.joinToString()
            MediaPart.DOWNLOADED -> listOfNotNull(itemCount(family, items.size), bytes(body.shown.downloadedBytes).takeIf { body.shown.downloadedBytes > 0 }).joinToString(" · ")
            else -> itemCount(family, items.size)
        }
        QuickPick(part.name, part.icon, part.label(family), line, { body.onPick(part) }) { play(items) }
    }
    QuickPicks(picks)
}

/** The title [item] has in a list: in the language the user reads titles in, and dots where the gate blurs it. */
@Composable
private fun shownTitle(item: PlayItem): String {
    val title = rememberCardText(item, rememberBranded(item).title).title
    return if (rememberVisibility(item) == ContentVisibility.BLUR) title.masked() else title
}

/** The songs of a part, under how many they are and how long. */
@Composable
private fun SongList(body: MediaPageBody, songs: List<PlayItem>) {
    val state = rememberLazyListState()
    ScrollToTopOnReselect(LibraryRoute, state)
    val liked = remember(body.state.kept) { body.state.kept?.of(MediaPart.LIKED).orEmpty().mapTo(HashSet()) { it.rowKey } }
    val length = remember(songs) { playlistLength(songs) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("media-songs"), state, contentPadding = PaddingValues(bottom = Spacing.lg)) {
            item("count") { SectionHeader(listOfNotNull(itemCount(body.family, songs.size), length?.let { watchTime(it) }).joinToString(" · "), inset = LocalGridMargin.current) }
            items(songs, key = { it.rowKey }) { Song(body, it, it.rowKey in liked) }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun Song(body: MediaPageBody, item: PlayItem, liked: Boolean) {
    val ui = remember(item, body.state.statuses) { body.state.statuses.of(item) }
    SongRow(ui, body.menu, LocalGridMargin.current, paneSizeClass(body.width).atLeastMedium, liked, LocalPlayingNow.current.holds(item), { body.onPlay(item) })
}

@Composable
private fun VideoGrid(body: MediaPageBody, videos: List<PlayItem>) {
    val state = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, state)
    val layout = gridLayout(body.state.density, body.width)
    MediaGrid(layout, state) {
        sectionHeader("count", layout) { itemCount(body.family, videos.size) }
        items(videos, key = { it.rowKey }, contentType = { "item" }) { VideoCard(body, it, layout) }
    }
}

@Composable
private fun VideoCard(body: MediaPageBody, item: PlayItem, layout: GridLayout, modifier: Modifier = Modifier) {
    val ui = remember(item, body.state.statuses) { body.state.statuses.of(item) }
    Box(modifier) { MediaEntry(ui, body.menu, { body.onPlay(item) }, layout) }
}

@Composable
private fun AlbumCard(body: MediaPageBody, work: TrackedWork, modifier: Modifier = Modifier, list: Boolean = false) {
    val collection = body.collection
    val gate = LocalContentGate.current
    Box(modifier) {
        TrackedCard(
            work,
            work.type,
            collection.reading[SubKey(work.source, work.seriesId)],
            collection.scaleOf(work.type),
            collection.covers[work.source to work.seriesId],
            collection.visibility(gate, work) == ContentVisibility.BLUR,
            { body.onLists(work) },
            CardShape.SQUARE,
            collection.sources[SubKey(work.source, work.seriesId)] ?: 1,
            list = list,
            info = collection.workInfo(gate, work),
        ) { body.onStatus(work, it) }
    }
}

@Composable
private fun CreatorCard(creator: Subscription) {
    val nav = LocalShell.current.nav
    val blurred = LocalContentGate.current.visibility(creator) == ContentVisibility.BLUR
    ArtistCard(creator.name, creator.avatar, creator.source, blurred, Modifier.testTag("media-creator")) { nav.openSubscription(creator) }
}

@Composable
private fun PlaylistCover(playlist: PlaylistSummary, body: MediaPageBody, modifier: Modifier = Modifier) {
    val previews = playlist.shownPreviews()
    CoverCard(playlist.shownLabel(), pluralStringResource(Res.plurals.bookmarks_items, playlist.count, playlist.count), { body.onPlaylist(playlist.playlist.id) }, modifier) { art ->
        Mosaic(previews.map { it.thumbnail }, Icons.AutoMirrored.Filled.PlaylistPlay, art, previews.map { it.source })
    }
}
