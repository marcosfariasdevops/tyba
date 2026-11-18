package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import io.gitlab.marcosfariasdev.tyba.core.library.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.core.library.playlistThumbnails
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import io.gitlab.marcosfariasdev.tyba.core.library.TabPage
import io.gitlab.marcosfariasdev.tyba.core.library.cachedChannelInfo
import io.gitlab.marcosfariasdev.tyba.core.library.cachedTab
import io.gitlab.marcosfariasdev.tyba.core.library.channelTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.FilledTonalButton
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

private class TabState {
    var page by mutableStateOf<TabPage?>(null)
    var cursor by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var started = false
}

@Composable
private fun CreatorTab.label() = stringResource(
    when (this) {
        CreatorTab.VIDEOS -> Res.string.channel_tab_videos
        CreatorTab.SHORTS -> Res.string.channel_tab_shorts
        CreatorTab.LIVE -> Res.string.channel_tab_live
        CreatorTab.PLAYLISTS -> Res.string.channel_tab_playlists
        CreatorTab.COMMUNITY -> Res.string.channel_tab_community
    },
)

@Composable
private fun SkeletonBox(modifier: Modifier) = Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small))

@Composable
private fun lineDp(style: TextStyle) = with(LocalDensity.current) { style.lineHeight.toDp() }

/** Same outer padding and bar heights as the real header, so nothing moves when it arrives. */
@Composable
private fun ChannelHeaderSkeleton(layout: GridLayout, compact: Boolean) {
    val t = MaterialTheme.typography
    Column(Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkeletonBox(Modifier.size(Sizes.avatarLarge).clip(CircleShape))
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                SkeletonBox(Modifier.fillMaxWidth(0.5f).height(lineDp(t.headlineSmall)))
                SkeletonBox(Modifier.padding(top = 2.dp).fillMaxWidth(0.3f).height(lineDp(t.bodyMedium)))
                SkeletonBox(Modifier.padding(top = 2.dp).fillMaxWidth(0.2f).height(lineDp(t.bodySmall)))
            }
            if (!compact) SkeletonBox(Modifier.size(width = 112.dp, height = 40.dp).clip(CircleShape))
        }
        if (compact) SkeletonBox(Modifier.padding(top = Spacing.sm).size(width = 112.dp, height = 40.dp).clip(CircleShape))
    }
}

@Composable
internal fun ChannelScreen(library: Library, route: ChannelRoute, onBack: () -> Unit, onOpenPlaylist: (RemotePlaylistRoute) -> Unit) {
    val info by produceState<ChannelInfo?>(null, route) {
        value = library.cachedChannelInfo(route.source, route.creatorId)
        value = library.channelInfo(route.source, route.creatorId, route.name)
    }
    val sub by remember(route) { library.subscription(route.source, route.creatorId) }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.CHANNEL) }.collectAsState(null)
    val extensions by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val player = LocalPlayerUi.current
    val scope = rememberCoroutineScope()
    var confirmUnsub by remember { mutableStateOf(false) }
    var subscribing by remember { mutableStateOf(false) }
    var expanded by remember(route) { mutableStateOf(false) }
    var savedTab by rememberSaveable(route) { mutableStateOf<String?>(null) }
    val states = remember(route) { CreatorTab.entries.associateWith { TabState() } }

    val remote = info?.hasUploads == true
    val tabs = info?.tabs.orEmpty()
    val tab = if (!remote) null else CreatorTab.entries.firstOrNull { it.name == savedTab && it in tabs } ?: tabs.firstOrNull { it == CreatorTab.VIDEOS } ?: tabs.firstOrNull()
    val state = tab?.let { states.getValue(it) }

    fun load(t: CreatorTab, more: Boolean) {
        val st = states.getValue(t)
        if (st.loading) return
        scope.launch {
            st.loading = true
            st.loadingMore = more
            st.error = null
            try {
                val next = library.channelTab(route.source, route.creatorId, t, if (more) st.cursor else null)
                val old = st.page
                st.page = if (more && old != null) TabPage(
                    (old.items + next.items).distinctBy { it.id }, (old.playlists + next.playlists).distinctBy { it.id },
                    (old.posts + next.posts).distinctBy { it.id }, next.nextCursor,
                ) else next
                st.cursor = next.nextCursor
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                st.error = e.message ?: e::class.simpleName
                if (st.page == null) st.page = TabPage()
            } finally {
                st.loading = false
                st.loadingMore = false
            }
        }
    }

    // why: the cached first page is drawn at once, then replaced in place by the fetch
    LaunchedEffect(route, tab) {
        val t = tab ?: return@LaunchedEffect
        val st = states.getValue(t)
        if (st.started) return@LaunchedEffect
        st.started = true
        st.page = library.cachedTab(route.source, route.creatorId, t)
        load(t, more = false)
    }
    val local by remember(route, info) {
        if (info == null || remote) flowOf(null)
        else library.localChannelItems(route.source, route.creatorId).map { list -> list.map { ChannelItem(it.toPlayItem(), it.publishedAtMillis) } }
    }.collectAsState(null)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val compact = width < Sizes.railWindow
        Column(Modifier.fillMaxSize()) {
            AppBar(info?.name ?: route.name.orEmpty(), onBack = onBack) { LayoutAction(library, LayoutScreen.CHANNEL, density, width) }
            LoadingBar(state?.loading == true)
            val layout = density?.let { GridLayout(it, width) } ?: return@Column
            // why: a list is capped per column, a card grid only loses its edge padding
            val gridWidth = if (layout.list) minOf(width, Sizes.listMax * layout.columns) else width - Spacing.sm * 2
            val postColumns = ((gridWidth - layout.inset * 2) / Sizes.postColumn).toInt().coerceIn(1, 3)
            MediaGrid(layout) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    val c = info
                    if (c == null) return@item ChannelHeaderSkeleton(layout, compact)
                    val name = c.name
                    val sourceName = if (route.source == RSS_SOURCE) stringResource(Res.string.source_rss)
                    else extensions.firstOrNull { it.id == route.source }?.name ?: route.source
                    val bannerHeight = ((width - layout.inset * 2) / 6).coerceAtMost(120.dp)
                    val subButton: @Composable () -> Unit = {
                        if (sub == null) FilledTonalButton({ subscribing = true }) {
                            Text(stringResource(Res.string.channel_subscribe))
                        } else OutlinedButton({ confirmUnsub = true }) { Text(stringResource(Res.string.channel_unsubscribe)) }
                    }
                    Column(Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) {
                        c.banner?.let {
                            Box(Modifier.padding(bottom = Spacing.md).fillMaxWidth().height(bannerHeight).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                                AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(name, c.avatar ?: route.avatar, Sizes.avatarLarge)
                            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                                Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                c.subscribers?.let {
                                    Text(stringResource(Res.string.channel_subscribers, compactCount(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(sourceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!compact) subButton()
                        }
                        if (compact) Box(Modifier.padding(top = Spacing.sm)) { subButton() }
                        c.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, Modifier.padding(top = Spacing.md), style = MaterialTheme.typography.bodyMedium, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                            TextButton({ expanded = !expanded }) { Text(stringResource(if (expanded) Res.string.channel_show_less else Res.string.channel_show_more)) }
                        }
                        c.error?.let { Text(stringResource(Res.string.channel_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                        if (!c.hasUploads) Text(
                            stringResource(Res.string.channel_local_note), Modifier.padding(top = Spacing.sm),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when {
                    info == null -> item(key = "tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
                        Row(Modifier.height(48.dp).padding(horizontal = layout.inset), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                            repeat(3) { SkeletonBox(Modifier.size(width = 72.dp, height = 24.dp).clip(CircleShape)) }
                        }
                    }
                    !remote -> sectionHeader("uploads", layout) { stringResource(Res.string.channel_uploads) }
                    tabs.size > 1 -> item(key = "tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
                        PrimaryScrollableTabRow(
                            tabs.indexOf(tab).coerceAtLeast(0), minTabWidth = 0.dp,
                            edgePadding = (layout.inset - Spacing.md).coerceAtLeast(0.dp),
                        ) {
                            tabs.forEach { t ->
                                Tab(t == tab, { savedTab = t.name }, Modifier.height(48.dp)) {
                                    Text(t.label(), Modifier.padding(horizontal = Spacing.md), maxLines = 1, style = MaterialTheme.typography.titleSmall,
                                        color = if (t == tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    else -> sectionHeader("tab", layout) { tabs.first().label() }
                }
                state?.error?.let { msg ->
                    item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(Res.string.channel_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
                    }
                }
                if (tab == null) {
                    val list = local
                    when {
                        list == null -> if (info != null) loadingSkeletons(layout)
                        list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.channel_empty), Modifier.heightIn(max = 320.dp))
                        }
                        else -> items(list, key = { it.play.source + "\u0000" + it.play.itemId }, contentType = { "item" }) { c ->
                            MediaEntry(c.play, { player.open(c.play) }, layout, meta = c.publishedAtMillis?.let { relativeTime(it) }, creatorLink = false)
                        }
                    }
                } else if (state != null) {
                    val page = state.page
                    val empty = page != null && when (tab) {
                        CreatorTab.PLAYLISTS -> page.playlists.isEmpty()
                        CreatorTab.COMMUNITY -> page.posts.isEmpty()
                        else -> page.items.isEmpty()
                    }
                    when {
                        page == null && tab == CreatorTab.COMMUNITY -> items(3, key = { "skeleton$it" }, span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                repeat(postColumns) { SkeletonBox(Modifier.weight(1f).height(160.dp)) }
                            }
                        }
                        page == null -> loadingSkeletons(layout)
                        empty -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                Icons.Outlined.VideoLibrary,
                                stringResource(if (tab == CreatorTab.VIDEOS) Res.string.channel_empty else Res.string.channel_tab_empty),
                                Modifier.heightIn(max = 320.dp),
                            )
                        }
                        tab == CreatorTab.PLAYLISTS -> items(page.playlists, key = { "$tab/${it.id}" }, contentType = { "playlist" }) { ref ->
                            RemotePlaylistCard(library, route.source, ref, layout) { onOpenPlaylist(RemotePlaylistRoute(route.source, ref.id, ref.title, ref.thumbnail, ref.itemCount ?: -1L, creatorId = ref.creator?.id ?: route.creatorId, creatorName = ref.creator?.name ?: info?.name ?: route.name, creatorAvatar = ref.creator?.avatar ?: info?.avatar ?: route.avatar)) }
                        }
                        tab == CreatorTab.COMMUNITY && postColumns > 1 -> items(page.posts.chunked(postColumns), key = { "$tab/${it.first().id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "posts" }) { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                                row.forEach { PostCard(it, route.source, Modifier.weight(1f)) }
                                repeat(postColumns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        tab == CreatorTab.COMMUNITY -> items(page.posts, key = { "$tab/${it.id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "post" }) { post ->
                            Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) {
                                PostCard(post, route.source, Modifier.widthIn(max = Sizes.listMax))
                            }
                        }
                        else -> items(page.items, key = { "$tab/${it.id}" }, contentType = { "item" }) {
                            val play = it.toPlayItem(route.source)
                            MediaEntry(play, { player.open(play) }, layout, meta = it.publishedAtMillis?.let { t -> relativeTime(t) }, creatorLink = false)
                        }
                    }
                    if (state.loadingMore && tab != CreatorTab.COMMUNITY) moreSkeletons(layout)
                    else if (state.cursor != null && !state.loading) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        TextButton({ load(tab, more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.channel_load_more)) }
                    }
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

@Composable
private fun RemotePlaylistCard(library: Library, source: String, ref: PlaylistRef, layout: GridLayout, onClick: () -> Unit) {
    val thumbs by produceState(library.playlistThumbs.peek(source, ref.id) ?: ref.thumbnails.ifEmpty { listOf(ref.thumbnail) }, source, ref.id) {
        value = library.playlistThumbnails(source, ref).ifEmpty { listOf(ref.thumbnail) }
    }
    val count = ref.itemCount?.let { stringResource(Res.string.channel_playlist_count, it.toInt()) }
    val open = stringResource(Res.string.a11y_sr_playlist_open)
    val description = listOfNotNull(ref.title, count).joinToString(", ")
    val interaction = remember { MutableInteractionSource() }
    val art = @Composable { modifier: Modifier ->
        Box(modifier.clearAndSetSemantics {}) {
            Mosaic(if (thumbs.size >= PREVIEW_COUNT) thumbs else thumbs.take(1), Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.fillMaxSize())
            if (ref.itemCount != null) Badge(Alignment.BottomEnd) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    BadgeIcon(Icons.AutoMirrored.Filled.PlaylistPlay, null)
                    Text("${ref.itemCount}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
                }
            }
        }
    }
    val semantics = Modifier.semantics(mergeDescendants = true) { contentDescription = description; role = Role.Button }
    if (layout.list) Row(
        Modifier.fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClickLabel = open, role = Role.Button, onClick = onClick).then(semantics)
            .padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        art(Modifier.width(Sizes.rowThumbnail).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium))
        Column(Modifier.weight(1f).padding(start = Spacing.md).clearAndSetSemantics {}) {
            Text(ref.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (count != null) Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else Column(
        Modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
            .clickable(interaction, LocalIndication.current, onClickLabel = open, role = Role.Button, onClick = onClick).then(semantics).padding(Spacing.sm),
    ) {
        art(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large))
        Text(ref.title, Modifier.padding(top = Spacing.sm).clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
