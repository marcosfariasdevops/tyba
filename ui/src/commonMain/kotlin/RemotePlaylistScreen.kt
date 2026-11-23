package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.remotePlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Shuffle
import io.gitlab.marcosfariasdev.tyba.core.library.addSyncedPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.playlists
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

@Serializable
internal data class RemotePlaylistRoute(val source: String, val playlistId: String, val title: String, val thumbnail: String? = null, val itemCount: Long = -1L,
    val creatorId: String? = null, val creatorName: String? = null, val creatorAvatar: String? = null) : PushedRoute

@Composable
internal fun RemotePlaylistScreen(library: Library, route: RemotePlaylistRoute, onBack: () -> Unit) {
    val density by remember { library.density(LayoutScreen.REMOTE_PLAYLIST) }.collectAsState(null)
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var items by remember(route) { mutableStateOf<List<Item>?>(null) }
    var cursor by remember(route) { mutableStateOf<String?>(null) }
    var loading by remember(route) { mutableStateOf(false) }
    var error by remember(route) { mutableStateOf<String?>(null) }
    var saving by remember(route) { mutableStateOf(false) }
    val savedPlaylist by remember(route) { library.playlists().map { ps -> ps.firstOrNull { it.playlist.remoteSource == route.source && it.playlist.remoteId == route.playlistId }?.playlist } }.collectAsState(null)
    val saved = savedPlaylist != null

    fun load(more: Boolean) {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            try {
                val page = library.remotePlaylist(route.source, route.playlistId, if (more) cursor else null)
                items = if (more) (items.orEmpty() + page.items).distinctBy { it.id } else page.items
                cursor = page.nextCursor
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.errorText()
                if (items == null) items = emptyList()
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(route) { load(more = false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Medium)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(route.title, onBack = onBack, scroll = scroll, flexible = true) { ViewAction(library, LayoutScreen.REMOTE_PLAYLIST, density, width) }
            if (loading) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val d = density ?: return@Column
            val header: @Composable (Dp, Dp) -> Unit = { inset, headerWidth ->
                        val loaded = items.orEmpty()
                        val thumbs = if (loaded.isEmpty()) listOfNotNull(route.thumbnail) else loaded.take(PREVIEW_COUNT).map { it.thumbnail }
                        val count = if (route.itemCount >= 0) route.itemCount.toInt() else if (cursor == null && loaded.isNotEmpty()) loaded.size else null
                        val play: (Boolean) -> Unit = { shuffle ->
                            val all = loaded.map { it.toPlayItem(route.source) }
                            scope.launch { playAll(library, if (shuffle) all.shuffled() else all, player::open) }
                        }
                        PlaylistHeader(route.title, thumbs, listOfNotNull(count?.let { stringResource(Res.string.channel_playlist_count, it) }), inset, headerWidth, chips = {
                            OriginChips(library, PlaylistOrigin(if (saved) OriginKind.SYNCED else OriginKind.REMOTE, route.source, savedPlaylist?.syncedAtMillis, route.creatorId?.let { ChannelRoute(route.source, it, route.creatorName, route.creatorAvatar) }))
                        }) {
                            HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.playlists_play_all), { play(false) }, HeaderButtonStyle.PRIMARY, loaded.isNotEmpty())
                            HeaderButton(Icons.Default.Shuffle, stringResource(Res.string.playlists_shuffle), { play(true) }, HeaderButtonStyle.TONAL, loaded.isNotEmpty())
                            if (saved) HeaderButton(Icons.Default.Check, stringResource(Res.string.playlists_synced), {}, enabled = false)
                            else HeaderButton(Icons.Default.LibraryAdd, stringResource(Res.string.playlists_save_synced), {
                                if (!saving) scope.launch {
                                    saving = true
                                    try {
                                        library.addSyncedPlaylist(route.source, PlaylistRef(route.playlistId, route.title, "", creator = route.creatorId?.let { CreatorRef(it, route.creatorName ?: it, route.creatorAvatar) }))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        error = e.shortMessage()
                                    } finally {
                                        saving = false
                                    }
                                }
                            }, enabled = !saving)
                        }
            }
            HeaderBeside(width, "playlist", header) { mainWidth, beside ->
            val layout = gridLayout(d, mainWidth)
            RefreshBox(loading, { load(more = false) }) {
                MediaGrid(layout) {
                    if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset, mainWidth) }
                    error?.let { msg ->
                        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                            Text(stringResource(Res.string.channel_failed, msg), Modifier.padding(layout.inset), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    val list = items
                    when {
                        list == null -> loadingSkeletons(layout)
                        list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.playlist_remote_empty), Modifier.heightIn(max = 320.dp))
                        }
                        else -> items(list, key = { it.id }, contentType = { "item" }) {
                            val play = it.toPlayItem(route.source)
                            MediaEntry(play, { player.open(play) }, layout, meta = it.publishedAtMillis?.let { t -> relativeTime(t) } ?: creatorLine(play))
                        }
                    }
                    if (cursor != null && !loading) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        TextButton({ load(more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.channel_load_more)) }
                    }
                }
            }
            }
        }
    }
}
