package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.BoxWithConstraints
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
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

@Serializable
internal data class RemotePlaylistRoute(val source: String, val playlistId: String, val title: String)

@Composable
internal fun RemotePlaylistScreen(library: Library, route: RemotePlaylistRoute, onBack: () -> Unit) {
    val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var items by remember(route) { mutableStateOf<List<Item>?>(null) }
    var cursor by remember(route) { mutableStateOf<String?>(null) }
    var loading by remember(route) { mutableStateOf(false) }
    var error by remember(route) { mutableStateOf<String?>(null) }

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
                error = e.message ?: e::class.simpleName
                if (items == null) items = emptyList()
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(route) { load(more = false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            AppBar(route.title, onBack = onBack) { LayoutAction(library, LayoutScreen.BROWSE, density, width) }
            if (loading) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val layout = density?.let { GridLayout(it, width) } ?: return@Column
            MediaGrid(layout) {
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
                        MediaEntry(play, { player.open(play) }, layout, meta = it.publishedAtMillis?.let { t -> relativeTime(t) } ?: play.creatorName)
                    }
                }
                if (cursor != null && !loading) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                    TextButton({ load(more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.channel_load_more)) }
                }
            }
        }
    }
}
