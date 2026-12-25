package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels_pictures
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_channels_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelMediaEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelMediaView
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.JointChannelCard
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.MediaTile
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PictureViewer
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.mediaChannel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.rememberMediaView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The channels chosen in the app's own sources as Browse shows them together (docs/ui.md): the [creators] of each source that has any, null until they load, and
 * the source [picked] in place of a type. [news] is what waits of every follow, read only while there is such a source.
 */
@Immutable
internal data class JointUi(val picked: String? = null, val creators: Map<String, List<CreatorRef>>? = null, val news: Map<SubKey, FollowNews>? = null) {
    /** What Browse is on; null for a source whose channels are gone, as after a sign-out. */
    val open: String? get() = picked?.takeIf { creators == null || it in creators }
}

/** The shelves of what is new in the channels chosen in [source], which stay while the user is elsewhere. */
@Stable
internal class JointShelves(scope: CoroutineScope, val source: String, channels: ChannelRepository) {
    val videos: ChannelMedia = channels.mediaOfAll(scope, source, MediaFilter.VIDEOS)
    val pictures: ChannelMedia = channels.mediaOfAll(scope, source, MediaFilter.PICTURES)

    init {
        videos.start()
        pictures.start()
        scope.launch {
            // why: a channel chosen or left changes what is new in all of them
            channels.mediaCreators().map { all -> all[source]?.map { it.id } }.distinctUntilChanged().drop(1).collect { reload() }
        }
    }

    fun reload() {
        videos.refresh()
        pictures.refresh()
    }
}

/** What the channels' cards and shelves do besides opening; [links] is not used by a tile. */
@Immutable
internal class JointEvents(val menu: ItemMenuEvents, val links: LinkEvents, val onPlay: (PlayItem) -> Unit, val onSfwOff: () -> Unit)

/** The page of the [joint] channels chosen in one source: their cards, then shelves of the newest videos and pictures of all of them. */
@Composable
internal fun JointChannels(joint: JointUi, shelves: JointShelves, env: ShelfEnv, events: JointEvents, grid: LazyGridState) {
    val nav = LocalShell.current.nav
    val source = shelves.source
    val videos by shelves.videos.state.collectAsStateWithLifecycle()
    val pictures by shelves.pictures.state.collectAsStateWithLifecycle()
    var picture by remember { mutableStateOf<MediaPiece?>(null) }
    var all by rememberSaveable(source) { mutableStateOf(false) }
    val gate = LocalContentGate.current
    val media = ChannelMediaEvents(events.menu, events.links, events.onPlay, { picture = it }, {}, {}, events.onSfwOff)
    val videoView = rememberMediaView(source, null, shelves.videos, MediaLayout.GRID, gate, null, media)
    val pictureView = rememberMediaView(source, null, shelves.pictures, MediaLayout.GRID, gate, null, media)
    val fillsVideos = fills(videoView)
    val fillsPictures = fills(pictureView)
    val margin = LocalGridMargin.current
    val columns = ((env.width - margin * 2) / CARD_WIDTH).toInt().coerceIn(1, 3)
    val channels = joint.creators?.get(source).orEmpty().filter { gate.shows(source, gate.creatorRating(source, it.id)) }
    val few = if (columns == 1) FEW_ROWS else columns * 2
    val shown = if (all) channels else channels.take(few)
    val follows = remember(env.subs) { env.subs.filter { it.source == source }.associateBy { it.creatorId } }
    LoadingBar(videos.loading || pictures.loading)
    RefreshBox(videos.loading && !videos.loadingMore && videos.posts != null, shelves::reload) {
        LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize().testTag("joint-channels"), grid, contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item(key = "channels-header") {
                ShelfHeader(stringResource(Res.string.browse_channels), null, null) { TextButton(nav::openTelegramChannels) { Text(stringResource(Res.string.browse_channels_choose)) } }
            }
            items(shown.chunked(columns), key = { row -> "channels/${row.first().id}" }, contentType = { "channels" }) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = margin).padding(bottom = shelfGap()), horizontalArrangement = Arrangement.spacedBy(shelfGap())) {
                    row.forEach { JointChannelCard(gate.mediaChannel(source, it), source, follows[it.id], joint.news, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (shown.size < channels.size) {
                item(key = "channels-all") { TextButton({ all = true }, Modifier.padding(horizontal = margin)) { Text(stringResource(Res.string.browse_channels_all, channels.size)) } }
            }
            shelf("videos", Res.string.browse_channels_videos, videoView, fillsVideos, { nav.openJointMedia(JointMediaRoute(source, MediaFilter.VIDEOS)) }) {
                val items = remember(videoView.days) { videoView.days.flatMap { it.second }.take(SHELF).flatMap { post -> post.pieces.mapNotNull { it.item } }.map { SourcedItem(source, it) } }
                ShelfRow(FeedState(items, loading = videos.posts == null || (items.isEmpty() && fillsVideos)), ContentType.VIDEO, env)
            }
            shelf("pictures", Res.string.browse_channels_pictures, pictureView, fillsPictures, { nav.openJointMedia(JointMediaRoute(source, MediaFilter.PICTURES)) }) { PictureRow(pictureView, fillsPictures, env.width) }
        }
    }
    picture?.let { shownPicture -> PictureViewer(shownPicture, source) { picture = null } }
}

/**
 * Asks for more of [view] while the gate leaves its shelf short, true until that is over: a page is cut before the gate, so one busy channel that it hides
 * can take all of it. What it hides may have no end, so [FILL] posts are enough to look through.
 */
@Composable
private fun fills(view: ChannelMediaView): Boolean {
    val state = view.state
    val loaded = state.posts?.size ?: return false
    val short = view.days.sumOf { it.second.size } < SHELF && loaded < FILL && state.error == null && (view.more || state.loadingMore)
    SideEffect(short, loaded, state.loading) { if (short && !state.loading) view.list.loadMore() }
    return short
}

/** One shelf of what [view] shows, titled [title]; one with nothing in it is left out, and one that the gate emptied says so, once it no longer [fills]. */
private fun LazyGridScope.shelf(key: String, title: StringResource, view: ChannelMediaView, fills: Boolean, onAll: () -> Unit, row: @Composable () -> Unit) {
    val state = view.state
    val error = state.error
    val hiddenBy = view.hiddenBy
    if (error == null && state.posts?.isEmpty() == true) return
    item(key = key, contentType = "shelf") {
        Column(Modifier.fillMaxWidth()) {
            ShelfHeader(stringResource(title), null, null) { if (state.posts != null) TextButton(onAll) { Text(stringResource(Res.string.browse_see_all)) } }
            if (error != null) BrowseInlineError(error, onRetry = view.list::refresh)
            when {
                hiddenBy != null && !fills -> GateHidNote(hiddenBy)
                state.posts != null || error == null -> row()
            }
        }
    }
}

@Composable
private fun PictureRow(view: ChannelMediaView, fills: Boolean, width: Dp) {
    val margin = LocalGridMargin.current
    val tile = shelfCardWidth(CardShape.SQUARE, null, width - margin * 2, Spacing.sm, !LocalShell.current.window.atLeastMedium)
    val posts = view.days.flatMap { it.second }.take(SHELF)
    val row = rememberLazyListState()
    HorizontalScrollFrame(row) {
        LazyRow(state = row, contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (view.state.posts == null || (posts.isEmpty() && fills)) {
                items(TILES) { SkeletonBlock(Modifier.width(tile).aspectRatio(CardShape.SQUARE.aspect), MaterialTheme.shapes.medium) }
            } else {
                items(posts, key = { it.id }) { MediaTile(view, it, Modifier.width(tile)) }
            }
        }
    }
}

private val CARD_WIDTH = 300.dp

/** How many channels show on a phone before the button that shows them all. */
private const val FEW_ROWS = 4

/** How many posts a shelf has before "See all". */
private const val SHELF = 20

/** How many posts a shelf looks through for the ones it shows. */
private const val FILL = 600
private const val TILES = 8
