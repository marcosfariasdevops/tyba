package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.view
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.HeaderDescription
import io.gitlab.marcosfariasdev.tyba.sharedui.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.NotifyBellAction
import io.gitlab.marcosfariasdev.tyba.sharedui.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.PostCard
import io.gitlab.marcosfariasdev.tyba.sharedui.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.label
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.pagedFooter
import io.gitlab.marcosfariasdev.tyba.sharedui.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberInstalled
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_sr_playlist_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_load_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_local_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_playlist_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_subscribers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_tab_community
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_tab_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_tab_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_tab_playlists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_tab_shorts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_tab_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_uploads
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_unhide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_part_of
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.text
import io.gitlab.marcosfariasdev.tyba.sharedui.title
import io.gitlab.marcosfariasdev.tyba.sharedui.titlesChanges
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.count
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.span
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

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

internal class ChannelItem(val play: PlayItem, val publishedAtMillis: Long?)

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
@ReadOnlyComposable
private fun lineDp(style: TextStyle) = with(LocalDensity.current) { style.lineHeight.toDp() }

/** Same outer padding and bar heights as the real header, so nothing moves when it arrives. */
@Composable
private fun ChannelHeaderSkeleton(inset: Dp, compact: Boolean) {
    val t = MaterialTheme.typography
    Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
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

/** A channel's page (docs/ui.md): its header, subscription and dialogs are [viewModel]'s; its uploads tabs are [rememberChannelBody]'s, shared with a media link's channel tab. */
// why: library still feeds the parts the page shares with other screens (the View button and layout, installed sources, the notification bell, media link and subscribe dialogs, the content gate, the tabs);
// they leave it as those features get their own ViewModels (#716)
@Composable
internal fun ChannelScreen(library: Library, route: ChannelRoute, onBack: () -> Unit, onOpenPlaylist: (RemotePlaylistRoute) -> Unit, viewModel: ChannelViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsState()
    // why: the open channel loads again in a new titles language at once; the old text stays until the new arrives (docs/library.md)
    val titles = titlesChanges(library, route.source)
    DisposableEffect(titles) {
        if (titles > 0) viewModel.reload()
        onDispose {}
    }
    val info = state.info
    val sub = state.subscription
    val density = rememberDensity(library.prefs, LayoutScreen.CHANNEL)
    val extensions = rememberInstalled(library).orEmpty()
    val player = LocalPlayerUi.current
    val linkedIn = state.linkedIn
    val shell = LocalShell.current
    val body = rememberChannelBody(library, route.source, route.creatorId, route.name, route.avatar, info)
    val remote = body.remote
    DisposableEffect(titles) {
        if (titles > 0 && remote) body.holder.refresh()
        onDispose {}
    }

    val tabs = body.state
    val refreshing = if (remote) tabs?.loading == true && tabs.loadingMore.not() else state.refreshingLocal
    // why: a channel with its own tabs refetches the open tab; one that shows the stored feed refreshes its subscription, which a channel not subscribed to has none of
    val refresh: () -> Unit = {
        if (remote) {
            body.holder.refresh()
        } else if (sub != null) {
            viewModel.refreshLocal()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        // why: docs/ui.md, the page can be a detail pane, so the header's layout follows the page's own size class
        val compactPage = !paneSizeClass(width).atLeastMedium
        val scroll = rememberBarScroll(BarKind.Medium)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(info?.name ?: route.name.orEmpty(), onBack = onBack, scroll = scroll, flexible = true) {
                sub?.let { s -> NotifyBellAction(library, s) }
                ViewAction(library, LayoutScreen.CHANNEL, density, width)
                OverflowAction { close ->
                    OverflowItem(stringResource(Res.string.media_link_menu), Icons.Default.Link) {
                        close()
                        viewModel.showLinking(true)
                    }
                }
            }
            LoadingBar(tabs?.loading == true)
            val d = density
            val header: @Composable (Dp, Dp, Boolean, Boolean) -> Unit = header@{ inset, headerWidth, compact, beside ->
                val c = info
                if (c == null) return@header ChannelHeaderSkeleton(inset, compact)
                val name = c.name
                val sourceName = sourceLabel(route.source, extensions)
                val bannerHeight = ((headerWidth - inset * 2) / 6).coerceAtMost(120.dp)
                val subButton: @Composable () -> Unit = {
                    if (sub == null) {
                        FilledTonalButton({ viewModel.showSubscribe(true) }) {
                            Text(stringResource(Res.string.channel_subscribe))
                        }
                    } else {
                        OutlinedButton({ viewModel.askUnsubscribe(true) }) { Text(stringResource(Res.string.channel_unsubscribe)) }
                    }
                }
                val hideButton: @Composable () -> Unit = {
                    if (state.canHide) {
                        TextButton({ viewModel.hide(c.name) }) { Text(stringResource(Res.string.hidden_channels_hide)) }
                    } else if (state.hidden) {
                        TextButton({ viewModel.unhide() }) { Text(stringResource(Res.string.hidden_channels_unhide)) }
                    }
                }
                Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
                    c.banner?.let {
                        Box(Modifier.padding(bottom = Spacing.md).fillMaxWidth().height(bannerHeight).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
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
                            linkedIn?.let { l ->
                                Text(
                                    stringResource(Res.string.media_link_part_of, l.name),
                                    Modifier.clickable(onClickLabel = stringResource(Res.string.media_link_open), role = Role.Button) { shell.nav.openMediaLink(MediaLinkRoute(l.id, l.name)) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (!compact) {
                            subButton()
                            hideButton()
                        }
                    }
                    if (compact) {
                        Row(Modifier.padding(top = Spacing.sm)) {
                            subButton()
                            hideButton()
                        }
                    }
                    c.description?.takeIf { it.isNotBlank() }?.let { HeaderDescription(it, LinkContext(route.source), startExpanded = beside) }
                    c.error?.let { Text(stringResource(Res.string.channel_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                    if (!c.hasUploads) {
                        Text(
                            stringResource(Res.string.channel_local_note),
                            Modifier.padding(top = Spacing.sm),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HeaderBeside(width, "channel", { inset, w -> header(inset, w, true, true) }) { mainWidth, beside ->
                val layout = gridLayout(d, mainWidth)
                RefreshBox(refreshing, refresh) {
                    MediaGrid(layout) {
                        if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset, mainWidth, compactPage, false) }
                        channelBody(body, layout, mainWidth, library, { player.open(it) }, onOpenPlaylist)
                    }
                }
            }
        }
    }

    if (state.linking) AddToMediaLinkPicker(library, sub?.asMember() ?: ChannelRoute(route.source, route.creatorId, info?.name ?: route.name, info?.avatar ?: route.avatar).asMember()) { viewModel.showLinking(false) }
    if (state.subscribing) SubscribeDialog(library, route.source, CreatorRef(route.creatorId, info?.name ?: route.name.orEmpty(), info?.avatar ?: route.avatar), { viewModel.showSubscribe(false) })
    if (state.confirmUnsub) {
        val name = info?.name ?: route.name.orEmpty()
        ConfirmDialog(
            title = stringResource(Res.string.subs_unsub_title),
            text = stringResource(Res.string.subs_unsub_body, name),
            confirmLabel = stringResource(Res.string.subs_unsubscribe),
            destructive = true,
            onConfirm = viewModel::unsubscribe,
            onDismiss = { viewModel.askUnsubscribe(false) },
        )
    }
}

/** What a channel's uploads show: its own tabs from the source, or the stored feed for a channel whose source lists none. The channel page and a media link's channel tab both use it. */
internal class ChannelBody(
    val source: String,
    val creatorId: String,
    val name: String?,
    val avatar: String?,
    val info: ChannelInfo?,
    val holder: ChannelTabs,
    val tabs: List<CreatorTab>,
    val tab: CreatorTab?,
    val state: TabState?,
    internal val local: List<ChannelItem>?,
    val end: ListEnd,
    val more: Boolean,
    /** What [LocalContentGate] hides is dropped from the remote tabs before they reach the lazy grid. */
    val gate: ContentGate,
    val select: (CreatorTab) -> Unit,
) {
    val uploads: ChannelUploads get() = info.uploads
    val remote: Boolean get() = uploads == ChannelUploads.REMOTE
}

/** The [ChannelBody] of channel [creatorId] on [source] once [info] is known; the picked tab survives recreation. */
@Composable
internal fun rememberChannelBody(library: Library, source: String, creatorId: String, name: String?, avatar: String?, info: ChannelInfo?): ChannelBody {
    val scope = rememberCoroutineScope()
    val holder = remember(source, creatorId) { library.channels.tabs(scope, source, creatorId) }
    val uploads = info.uploads
    val local by remember(source, creatorId, info) { if (uploads != ChannelUploads.LOCAL) flowOf(null) else library.channels.channelItems(source, creatorId) }.collectAsState(null)
    return rememberChannelBody(holder, local, source, creatorId, name, avatar, info)
}

/**
 * A channel's stored feed items, as its page lists them when its source lists no uploads of its own: what a ViewModel holds while
 * `ChannelInfo.uploads` is LOCAL.
 */
internal fun ChannelRepository.channelItems(source: String, creatorId: String): Flow<List<ChannelItem>> = visibleLocalItems(source, creatorId).map { list -> list.map { ChannelItem(it.toPlayItem(), it.publishedAtMillis) } }

/**
 * The [ChannelBody] of channel [creatorId] on [source] once [info] is known, over a ViewModel's [holder] (`ChannelRepository.tabs` in its scope)
 * and [local] ([channelItems] while the uploads are LOCAL, else null); the picked tab survives recreation.
 */
@Composable
internal fun rememberChannelBody(holder: ChannelTabs, local: List<ChannelItem>?, source: String, creatorId: String, name: String?, avatar: String?, info: ChannelInfo?): ChannelBody {
    var savedTab by rememberSaveable(source, creatorId) { mutableStateOf<String?>(null) }
    val end by holder.end.collectAsState()
    val more by holder.more.collectAsState()
    val tabs by holder.tabs.collectAsState()
    val uploads = info.uploads
    DisposableEffect(holder, info) {
        info?.takeIf { it.uploads == ChannelUploads.REMOTE }?.let { holder.setTabs(it.tabs, CreatorTab.entries.firstOrNull { it.name == savedTab }) }
        onDispose {}
    }
    val tab = if (uploads != ChannelUploads.REMOTE) null else holder.selected.collectAsState().value
    val state = tab?.let { holder.state(it).collectAsState().value }
    return ChannelBody(source, creatorId, name, avatar, info, holder, tabs, tab, state, local, end, more, LocalContentGate.current) { t ->
        savedTab = t.name
        holder.select(t)
    }
}

/**
 * How a screen on a ViewModel draws a channel's items: each from [statuses] with its menu doing what [menu] says, the posts' links through
 * [links], the stored list's empty state by [hiddenBy] (`ContentGateUseCase.hiddenBy` of `StoredList.ChannelItems`) with [onSfwOff] as its way
 * out, the playlists' mosaics through [playlistArt], and [onPlay] playing a post's video.
 */
@Stable
internal class ChannelItemsUi(
    val statuses: ItemStatuses,
    val menu: ItemMenuEvents,
    val links: LinkEvents,
    val hiddenBy: HiddenBy?,
    val onSfwOff: () -> Unit,
    val playlistArt: PlaylistArt,
    val onPlay: (PlayItem) -> Unit,
)

/** A remote playlist's mosaic: [peek] the images cached this session, [load] them from the source (`PlaylistRepository`'s). */
@Stable
internal class PlaylistArt(val peek: (source: String, playlistId: String) -> List<String?>?, val load: suspend (source: String, ref: PlaylistRef) -> List<String?>)

/** The playlist mosaics over this repository. */
internal fun PlaylistRepository.playlistArt(): PlaylistArt = PlaylistArt(thumbnailCache::peek, ::playlistThumbnails)

/** What [channelBody] draws its items with: over the Library, or over a ViewModel's [ChannelItemsUi]. */
private interface ChannelSlots {
    @Composable
    fun Entry(play: PlayItem, onClick: () -> Unit, layout: GridLayout, meta: String?)

    @Composable
    fun LocalEmpty(source: String, creatorId: String, empty: @Composable () -> Unit)

    @Composable
    fun GateEmpty(hiddenBy: HiddenBy?)

    @Composable
    fun Playlist(source: String, ref: PlaylistRef, layout: GridLayout, onClick: () -> Unit)

    @Composable
    fun Post(post: Post, source: String, modifier: Modifier)
}

private class LibrarySlots(private val library: Library) : ChannelSlots {
    @Composable
    override fun Entry(play: PlayItem, onClick: () -> Unit, layout: GridLayout, meta: String?) = MediaEntry(play, onClick, layout, meta = meta, creatorLink = false)

    @Composable
    override fun LocalEmpty(source: String, creatorId: String, empty: @Composable () -> Unit) = GateOrEmpty(library, StoredList.ChannelItems(source, creatorId), empty)

    @Composable
    override fun GateEmpty(hiddenBy: HiddenBy?) = GateOrEmpty(library, hiddenBy) {}

    @Composable
    override fun Playlist(source: String, ref: PlaylistRef, layout: GridLayout, onClick: () -> Unit) = RemotePlaylistCard(remember(library) { library.playlistRepository.playlistArt() }, source, ref, layout, onClick)

    @Composable
    override fun Post(post: Post, source: String, modifier: Modifier) = PostCard(post, source, modifier)
}

private class StateSlots(private val ui: ChannelItemsUi) : ChannelSlots {
    @Composable
    override fun Entry(play: PlayItem, onClick: () -> Unit, layout: GridLayout, meta: String?) = MediaEntry(ui.statuses.of(play), ui.menu, onClick, layout, meta = meta, creatorLink = false)

    @Composable
    override fun LocalEmpty(source: String, creatorId: String, empty: @Composable () -> Unit) = GateOrEmpty(ui.hiddenBy, ui.onSfwOff, empty)

    @Composable
    override fun GateEmpty(hiddenBy: HiddenBy?) = GateOrEmpty(hiddenBy, ui.onSfwOff) {}

    @Composable
    override fun Playlist(source: String, ref: PlaylistRef, layout: GridLayout, onClick: () -> Unit) = RemotePlaylistCard(ui.playlistArt, source, ref, layout, onClick)

    @Composable
    override fun Post(post: Post, source: String, modifier: Modifier) = PostCard(post, source, ui.statuses, ui.menu, ui.links, ui.onPlay, modifier)
}

/** [b]'s tab row and items, as rows of a [MediaGrid] [mainWidth] wide, each item reading its own state from [library]. */
internal fun LazyGridScope.channelBody(
    b: ChannelBody,
    layout: GridLayout,
    mainWidth: Dp,
    library: Library,
    open: (PlayItem) -> Unit,
    onOpenPlaylist: (RemotePlaylistRoute) -> Unit,
) = channelBody(b, layout, mainWidth, LibrarySlots(library), open, onOpenPlaylist)

/** [b]'s tab row and items, as rows of a [MediaGrid] [mainWidth] wide, drawn from a ViewModel's [items]. */
internal fun LazyGridScope.channelBody(
    b: ChannelBody,
    layout: GridLayout,
    mainWidth: Dp,
    items: ChannelItemsUi,
    open: (PlayItem) -> Unit,
    onOpenPlaylist: (RemotePlaylistRoute) -> Unit,
) = channelBody(b, layout, mainWidth, StateSlots(items), open, onOpenPlaylist)

private fun LazyGridScope.channelBody(
    b: ChannelBody,
    layout: GridLayout,
    mainWidth: Dp,
    slots: ChannelSlots,
    open: (PlayItem) -> Unit,
    onOpenPlaylist: (RemotePlaylistRoute) -> Unit,
) {
    // why: a list is capped per column, a card grid only loses its edge padding
    val gridWidth = if (layout.list) minOf(mainWidth, Sizes.listMax * layout.columns) else mainWidth - Spacing.sm * 2
    val postColumns = ((gridWidth - layout.inset * 2) / Sizes.postColumn).toInt().coerceIn(1, 3)
    when {
        b.uploads == ChannelUploads.UNKNOWN -> item(key = "tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
            Row(Modifier.height(48.dp).padding(horizontal = layout.inset), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                repeat(3) { SkeletonBox(Modifier.size(width = 72.dp, height = 24.dp).clip(CircleShape)) }
            }
        }

        b.uploads == ChannelUploads.LOCAL -> sectionHeader("uploads", layout) { stringResource(Res.string.channel_uploads) }

        b.tabs.size > 1 -> item(key = "tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
            PrimaryScrollableTabRow(
                b.tabs.indexOf(b.tab).coerceAtLeast(0),
                minTabWidth = 0.dp,
                edgePadding = (layout.inset - Spacing.md).coerceAtLeast(0.dp),
            ) {
                b.tabs.forEach { t ->
                    Tab(t == b.tab, { b.select(t) }, Modifier.height(48.dp)) {
                        Text(
                            t.label(),
                            Modifier.padding(horizontal = Spacing.md),
                            maxLines = 1,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (t == b.tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        else -> b.tabs.firstOrNull()?.let { only -> sectionHeader("tab", layout) { only.label() } }
    }
    b.state?.error?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.channel_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    val tab = b.tab
    val state = b.state
    if (tab == null) {
        val list = b.local
        when {
            list == null -> if (b.info != null) loadingSkeletons(layout)

            list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                slots.LocalEmpty(b.source, b.creatorId) {
                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.channel_empty), Modifier.heightIn(max = 320.dp))
                }
            }

            else -> items(list, key = { it.play.source + "\u0000" + it.play.itemId }, contentType = { "item" }) { c ->
                slots.Entry(c.play, { open(c.play) }, layout, c.publishedAtMillis?.let { relativeTime(it) })
            }
        }
    } else if (state != null) {
        val raw = state.page ?: TabPage()
        val page = raw.copy(
            items = raw.items.filter { b.gate.shows(b.source, it.contentRating) },
            posts = raw.posts.filter { b.gate.shows(b.source, it.video?.contentRating) },
        )
        // why: a page of items or posts that the gate hides every one of is not an empty tab; say what hides it instead of an empty grid
        val view = state.view(tab)
        val hiddenBy = if (view == TabView.ITEMS || view == TabView.POSTS) {
            b.gate.emptiedBy(raw.items.map { it.contentRating } + raw.posts.map { it.video?.contentRating }, { b.source }, { it })
        } else {
            null
        }
        when (if (hiddenBy != null) null else view) {
            null -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                slots.GateEmpty(hiddenBy)
            }

            TabView.LOADING -> if (tab == CreatorTab.COMMUNITY) {
                items(3, key = { "skeleton$it" }, span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        repeat(postColumns) { SkeletonBox(Modifier.weight(1f).height(160.dp)) }
                    }
                }
            } else {
                loadingSkeletons(layout)
            }

            TabView.EMPTY -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    Icons.Outlined.VideoLibrary,
                    stringResource(if (tab == CreatorTab.VIDEOS) Res.string.channel_empty else Res.string.channel_tab_empty),
                    Modifier.heightIn(max = 320.dp),
                )
            }

            TabView.PLAYLISTS -> items(page.playlists, key = { "$tab/${it.id}" }, contentType = { "playlist" }) { ref ->
                slots.Playlist(b.source, ref, layout) { onOpenPlaylist(RemotePlaylistRoute(b.source, ref.id, ref.title, ref.thumbnail, ref.itemCount ?: -1L, creatorId = ref.creator?.id ?: b.creatorId, creatorName = ref.creator?.name ?: b.info?.name ?: b.name, creatorAvatar = ref.creator?.avatar ?: b.info?.avatar ?: b.avatar)) }
            }

            TabView.POSTS -> if (postColumns > 1) {
                items(page.posts.chunked(postColumns), key = { "$tab/${it.first().id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "posts" }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                        row.forEach { slots.Post(it, b.source, Modifier.weight(1f)) }
                        repeat(postColumns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(page.posts, key = { "$tab/${it.id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "post" }) { post ->
                    Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) {
                        slots.Post(post, b.source, Modifier.widthIn(max = Sizes.listMax))
                    }
                }
            }

            TabView.ITEMS -> items(page.items, key = { "$tab/${it.id}" }, contentType = { "item" }) {
                val play = it.toPlayItem(b.source)
                slots.Entry(play, { open(play) }, layout, it.publishedAtMillis?.let { t -> relativeTime(t) })
            }
        }
        if (state.view(tab) == TabView.ITEMS) {
            pagedTail(b.holder, b.more, b.end, page.items.size, layout, label = Res.string.channel_load_more)
        } else if (state.loadingMore && tab != CreatorTab.COMMUNITY) {
            moreSkeletons(layout)
        } else if (b.end != ListEnd.NONE) {
            pagedFooter(b.holder, Res.string.channel_load_more)
        }
    }
}

@Composable
private fun RemotePlaylistCard(art: PlaylistArt, source: String, ref: PlaylistRef, layout: GridLayout, onClick: () -> Unit) {
    val thumbs by produceState(art.peek(source, ref.id) ?: ref.thumbnails.ifEmpty { listOf(ref.thumbnail) }, source, ref.id) {
        value = art.load(source, ref).ifEmpty { listOf(ref.thumbnail) }
    }
    val count = ref.itemCount?.let { stringResource(Res.string.channel_playlist_count, it.toInt()) }
    val open = stringResource(Res.string.a11y_sr_playlist_open)
    val description = listOfNotNull(ref.title, count).joinToString(", ")
    val interaction = remember { MutableInteractionSource() }
    val art = @Composable { modifier: Modifier ->
        Box(modifier.clearAndSetSemantics {}) {
            Mosaic(if (thumbs.size >= PREVIEW_COUNT) thumbs else thumbs.take(1), Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.fillMaxSize())
            if (ref.itemCount != null) {
                Badge(Alignment.BottomEnd) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        BadgeIcon(Icons.AutoMirrored.Filled.PlaylistPlay, null)
                        Text("${ref.itemCount}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
                    }
                }
            }
        }
    }
    val semantics = Modifier.semantics(mergeDescendants = true) {
        contentDescription = description
        role = Role.Button
    }
    if (layout.list) {
        Row(
            Modifier.fillMaxWidth().background(hoverTone(interaction)).clickable(interaction, LocalIndication.current, onClickLabel = open, role = Role.Button, onClick = onClick).then(semantics)
                .padding(horizontal = LocalGridMargin.current, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            art(Modifier.width(Sizes.rowThumbnail).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium))
            Column(Modifier.weight(1f).padding(start = Spacing.md).clearAndSetSemantics {}) {
                Text(ref.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (count != null) Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        Column(
            Modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
                .clickable(interaction, LocalIndication.current, onClickLabel = open, role = Role.Button, onClick = onClick).then(semantics).padding(Spacing.sm),
        ) {
            art(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large))
            Text(ref.title, Modifier.padding(top = Spacing.sm).clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
