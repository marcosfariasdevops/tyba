package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addSyncedPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playlists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.remotePlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_load_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_playlist_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlist_remote_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_play_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_save_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_synced
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

@Serializable
internal data class RemotePlaylistRoute(
    val source: String,
    val playlistId: String,
    val title: String,
    val thumbnail: String? = null,
    val itemCount: Long = -1L,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val creatorAvatar: String? = null,
) : PushedRoute

@Composable
internal fun RemotePlaylistScreen(library: Library, route: RemotePlaylistRoute, onBack: () -> Unit) {
    val density = rememberDensity(library, LayoutScreen.REMOTE_PLAYLIST)
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var items by remember(route) { mutableStateOf<List<Item>?>(null) }
    var cursor by remember(route) { mutableStateOf<String?>(null) }
    val loader = rememberActionRunner(route)
    val saver = rememberActionRunner(route)
    val savedPlaylist by remember(route) { library.playlists().map { ps -> ps.firstOrNull { it.playlist.remoteSource == route.source && it.playlist.remoteId == route.playlistId }?.playlist } }.collectAsState(null)
    val saved = savedPlaylist != null

    fun load(more: Boolean) {
        loader.runIfIdle {
            try {
                val page = library.remotePlaylist(route.source, route.playlistId, if (more) cursor else null)
                items = if (more) (items.orEmpty() + page.items).distinctBy { it.id } else page.items
                cursor = page.nextCursor
            } finally {
                if (items == null) items = emptyList()
            }
        }
    }
    DisposableEffect(route) {
        load(more = false)
        onDispose {}
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Medium)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(route.title, onBack = onBack, scroll = scroll, flexible = true) { ViewAction(library, LayoutScreen.REMOTE_PLAYLIST, density, width) }
            if (loader.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val d = density
            val header: @Composable (Dp, Dp) -> Unit = { inset, headerWidth ->
                val loaded = items.orEmpty()
                val thumbs = if (loaded.isEmpty()) listOfNotNull(route.thumbnail) else loaded.take(PREVIEW_COUNT).map { it.thumbnail }
                val count = if (route.itemCount >= 0) {
                    route.itemCount.toInt()
                } else if (cursor == null && loaded.isNotEmpty()) {
                    loaded.size
                } else {
                    null
                }
                val play: (Boolean) -> Unit = { shuffle ->
                    val all = loaded.map { it.toPlayItem(route.source) }
                    scope.launch { playAll(player, if (shuffle) all.shuffled() else all) }
                }
                PlaylistHeader(route.title, thumbs, listOfNotNull(count?.let { stringResource(Res.string.channel_playlist_count, it) }), inset, headerWidth, chips = {
                    OriginChips(library, PlaylistOrigin(if (saved) OriginKind.SYNCED else OriginKind.REMOTE, route.source, savedPlaylist?.syncedAtMillis, route.creatorId?.let { ChannelRoute(route.source, it, route.creatorName, route.creatorAvatar) }))
                }) {
                    HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY, loaded.isNotEmpty())
                    HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL, loaded.isNotEmpty())
                    if (saved) {
                        HeaderButton(Icons.Default.Check, stringResource(Res.string.playlists_synced), {}, enabled = false)
                    } else {
                        HeaderButton(Icons.Default.LibraryAdd, stringResource(Res.string.playlists_save_synced), {
                            saver.runIfIdle {
                                library.addSyncedPlaylist(route.source, PlaylistRef(route.playlistId, route.title, "", creator = route.creatorId?.let { CreatorRef(it, route.creatorName ?: it, route.creatorAvatar) }))
                            }
                        }, enabled = !saver.busy)
                    }
                }
            }
            HeaderBeside(width, "playlist", header) { mainWidth, beside ->
                val layout = gridLayout(d, mainWidth)
                val shownItems = items?.withoutHidden({ route.source }, { it.contentRating })
                RefreshBox(loader.busy, { load(more = false) }) {
                    MediaGrid(layout) {
                        if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset, mainWidth) }
                        (loader.error ?: saver.error)?.let { msg ->
                            item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                                Text(stringResource(Res.string.channel_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        val list = shownItems
                        when {
                            list == null -> loadingSkeletons(layout)

                            list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                GateOrEmpty(library, LocalContentGate.current.emptiedBy(items.orEmpty(), { route.source }, { it.contentRating })) {
                                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.playlist_remote_empty), Modifier.heightIn(max = 320.dp))
                                }
                            }

                            else -> items(list, key = { it.id }, contentType = { "item" }) {
                                val play = it.toPlayItem(route.source)
                                MediaEntry(play, { player.open(play) }, layout, meta = it.publishedAtMillis?.let { t -> relativeTime(t) } ?: creatorLine(play))
                            }
                        }
                        if (cursor != null && !loader.busy) {
                            item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                                TextButton({ load(more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.channel_load_more)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
