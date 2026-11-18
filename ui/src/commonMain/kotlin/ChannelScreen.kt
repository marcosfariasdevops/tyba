package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.channelInfo
import io.gitlab.marcosfariasdev.tyba.core.library.channelUploads
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.localChannelItems
import io.gitlab.marcosfariasdev.tyba.core.library.subscription
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.unsubscribe
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

@Serializable
internal data class ChannelRoute(val source: String, val creatorId: String, val name: String? = null, val avatar: String? = null)

internal fun compactCount(n: Long): String {
    val (div, unit) = when {
        n >= 1_000_000_000 -> 1_000_000_000L to "B"
        n >= 1_000_000 -> 1_000_000L to "M"
        n >= 1_000 -> 1_000L to "K"
        else -> return n.toString()
    }
    val tenths = n / (div / 10)
    return if (tenths % 10 == 0L) "${tenths / 10}$unit" else "${tenths / 10}.${tenths % 10}$unit"
}

private class ChannelItem(val play: PlayItem, val publishedAtMillis: Long?)

@Composable
internal fun ChannelScreen(library: Library, route: ChannelRoute, onBack: () -> Unit) {
    val info by produceState<ChannelInfo?>(null, route) { value = library.channelInfo(route.source, route.creatorId, route.name) }
    val sub by remember(route) { library.subscription(route.source, route.creatorId) }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)
    val extensions by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var items by remember(route) { mutableStateOf<List<ChannelItem>?>(null) }
    var cursor by remember(route) { mutableStateOf<String?>(null) }
    var loading by remember(route) { mutableStateOf(false) }
    var error by remember(route) { mutableStateOf<String?>(null) }
    var confirmUnsub by remember { mutableStateOf(false) }
    var subscribing by remember { mutableStateOf(false) }
    var expanded by remember(route) { mutableStateOf(false) }

    fun load(more: Boolean) {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            try {
                val page = library.channelUploads(route.source, route.creatorId, if (more) cursor else null)
                val loaded = page.items.map { ChannelItem(it.toPlayItem(route.source), it.publishedAtMillis) }
                items = if (more) (items.orEmpty() + loaded).distinctBy { it.play.itemId } else loaded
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

    val remote = info?.hasUploads == true
    LaunchedEffect(remote) { if (remote) load(more = false) }
    val local by remember(route, info) {
        if (info == null || remote) flowOf(null)
        else library.localChannelItems(route.source, route.creatorId).map { list -> list.map { ChannelItem(it.toPlayItem(), it.publishedAtMillis) } }
    }.collectAsState(null)
    val shown = if (remote) items else local

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            AppBar(info?.name ?: route.name.orEmpty(), onBack = onBack) { LayoutAction(library, LayoutScreen.BROWSE, density, width) }
            if (loading) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            val layout = density?.let { GridLayout(it, width) } ?: return@Column
            MediaGrid(layout) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    val c = info
                    val name = c?.name ?: route.name.orEmpty()
                    val sourceName = if (route.source == RSS_SOURCE) stringResource(Res.string.source_rss)
                    else extensions.firstOrNull { it.id == route.source }?.name ?: route.source
                    Column(Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) {
                        c?.banner?.let {
                            AsyncImage(
                                it, null,
                                Modifier.padding(bottom = Spacing.md).fillMaxWidth().heightIn(max = 180.dp).clip(MaterialTheme.shapes.large),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(name, c?.avatar ?: route.avatar, Sizes.avatarLarge)
                            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                                Text(name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                c?.subscribers?.let {
                                    Text(stringResource(Res.string.channel_subscribers, compactCount(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(sourceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (sub == null) FilledTonalButton({ subscribing = true }) {
                                Text(stringResource(Res.string.channel_subscribe))
                            } else OutlinedButton({ confirmUnsub = true }) { Text(stringResource(Res.string.channel_unsubscribe)) }
                        }
                        c?.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, Modifier.padding(top = Spacing.md), style = MaterialTheme.typography.bodyMedium, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                            TextButton({ expanded = !expanded }) { Text(stringResource(if (expanded) Res.string.channel_show_less else Res.string.channel_show_more)) }
                        }
                        c?.error?.let { Text(stringResource(Res.string.channel_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                        error?.let { Text(stringResource(Res.string.channel_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                        if (c != null && !c.hasUploads) Text(
                            stringResource(Res.string.channel_local_note), Modifier.padding(top = Spacing.sm),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                sectionHeader("uploads", layout) { stringResource(Res.string.channel_uploads) }
                val list = shown
                when {
                    list == null -> loadingSkeletons(layout)
                    list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.channel_empty), Modifier.heightIn(max = 320.dp))
                    }
                    else -> items(list, key = { it.play.source + "\u0000" + it.play.itemId }, contentType = { "item" }) { c ->
                        MediaEntry(
                            c.play, { player.open(c.play) }, layout,
                            meta = c.publishedAtMillis?.let { relativeTime(it) },
                            creatorLink = false,
                        )
                    }
                }
                if (remote && cursor != null && !loading) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                    TextButton({ load(more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.channel_load_more)) }
                }
            }
        }
    }

    if (subscribing) SubscribeDialog(library, route.source, CreatorRef(route.creatorId, info?.name ?: route.name.orEmpty(), info?.avatar ?: route.avatar), { subscribing = false })
    if (confirmUnsub) {
        val name = info?.name ?: route.name.orEmpty()
        ConfirmDialog(
            title = stringResource(Res.string.subs_unsub_title),
            text = stringResource(Res.string.subs_unsub_body, name),
            confirmLabel = stringResource(Res.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { scope.launch { library.unsubscribe(route.source, route.creatorId) } },
            onDismiss = { confirmUnsub = false },
        )
    }
}
