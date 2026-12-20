package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playAll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHidden
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.OriginChips
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.OriginKind
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.PlaylistOrigin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlist_remote_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_play_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_save_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_playlist_count
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What a source playlist's page asks of its ViewModel; each is one of [RemotePlaylistViewModel]'s functions, and [menu] is its items' menu. */
private class RemotePlaylistEvents(
    val onRefresh: () -> Unit,
    val onMore: () -> Unit,
    val onSave: () -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val menu: ItemMenuEvents,
)

/** A source's playlist (docs/library.md): its items and Save are [viewModel]'s; an item's tap and Play all go to [onPlay]. */
@Composable
internal fun RemotePlaylistScreen(route: RemotePlaylistRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: RemotePlaylistViewModel = koinViewModel(parameters = remotePlaylistParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = koinInject<PrefStore>()
    val lastShape = rememberPref(prefs, lastCardShapePref("remoteplaylist/${route.source}"))
    val events = remember(viewModel) {
        RemotePlaylistEvents(viewModel::refresh, viewModel::loadMore, viewModel::save, viewModel::setDensity, viewModel::sfwOff, viewModel.menu)
    }
    RemotePlaylistContent(state, events, route, onPlay, onBack, lastShape)
}

@Composable
private fun RemotePlaylistContent(state: RemotePlaylistUiState, events: RemotePlaylistEvents, route: RemotePlaylistRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, lastShape: PrefState<CardShape>) {
    val density = state.density
    val scope = rememberCoroutineScope()
    val items = state.items
    val cursor = state.cursor
    val savedPlaylist = state.saved
    val saved = savedPlaylist != null
    val shape = lastShape.value

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Medium)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(route.title, onBack = onBack, scroll = scroll, flexible = true) { ViewAction(LayoutScreen.REMOTE_PLAYLIST, density, width, events.onDensity) }
            if (state.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val d = density
            val header: @Composable (Dp, Dp) -> Unit = { inset, headerWidth ->
                val loaded = items.orEmpty()
                val thumbs = if (loaded.isEmpty()) listOfNotNull(route.thumbnail) else loaded.take(PREVIEW_COUNT).map { it.ui.item.thumbnail }
                val count = if (route.itemCount >= 0) {
                    route.itemCount.toInt()
                } else if (cursor == null && loaded.isNotEmpty()) {
                    loaded.size
                } else {
                    null
                }
                val play: (Boolean) -> Unit = { shuffle ->
                    val all = loaded.map { it.ui.item }
                    scope.launch { playAll(if (shuffle) all.shuffled() else all, events.menu, onPlay) }
                }
                PlaylistHeader(route.title, thumbs, listOfNotNull(count?.let { stringResource(CoreRes.string.channel_playlist_count, it) }), inset, headerWidth, sources = thumbs.map { route.source }, chips = {
                    OriginChips(
                        PlaylistOrigin(if (saved) OriginKind.SYNCED else OriginKind.REMOTE, route.source, savedPlaylist?.syncedAtMillis, route.creatorId?.let { ChannelRoute(route.source, it, route.creatorName, route.creatorAvatar) }),
                        state.sources,
                    )
                }) {
                    HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY, loaded.isNotEmpty())
                    HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL, loaded.isNotEmpty())
                    if (saved) {
                        HeaderButton(Icons.Default.Check, stringResource(Res.string.playlists_synced), {}, enabled = false)
                    } else {
                        HeaderButton(Icons.Default.LibraryAdd, stringResource(Res.string.playlists_save_synced), events.onSave, enabled = !state.saving)
                    }
                }
            }
            HeaderBeside(width, "playlist", header) { mainWidth, beside ->
                val layout = gridLayout(d, mainWidth)
                val shownItems = items?.withoutHidden({ it.ui.item.source }, { it.ui.item.contentRating })
                RefreshBox(state.busy, events.onRefresh) {
                    MediaGrid(layout) {
                        if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset, mainWidth) }
                        state.error?.let { msg ->
                            item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                                Text(stringResource(CoreRes.string.channel_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        val list = shownItems
                        when {
                            list == null -> if (state.error == null) loadingSkeletons(layout, shape = shape)

                            list.isEmpty() -> if (state.error == null) {
                                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                    GateOrEmpty(LocalContentGate.current.emptiedBy(items.orEmpty(), { it.ui.item.source }, { it.ui.item.contentRating }), events.onSfwOff) {
                                        EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.playlist_remote_empty), Modifier.heightIn(max = 320.dp))
                                    }
                                }
                            }

                            else -> items(list, key = { it.ui.item.itemId }, contentType = { "item" }) { e ->
                                val play = e.ui.item
                                MediaEntry(e.ui, events.menu, { onPlay(play) }, layout, meta = e.publishedAtMillis?.let { t -> relativeTime(t) } ?: creatorLine(play))
                            }
                        }
                        cursor?.let { more ->
                            if (items != null && state.error == null) {
                                // why: full width, so the trigger takes no grid cell and the first skeleton row starts in the first column
                                item(key = "more-trigger", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                                    DisposableEffect(more) {
                                        events.onMore()
                                        onDispose {}
                                    }
                                    // why: a lazy item with no layout node misbehaves on the Android host; one pixel row keeps the trigger a real line
                                    Box(Modifier.fillMaxWidth().height(1.dp))
                                }
                                moreSkeletons(layout, shape = shape)
                            }
                        }
                    }
                }
            }
        }
    }
}
