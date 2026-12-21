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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.a11y_sr_playlist_open
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_local_note
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_subscribers
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_community
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_live
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_playlists
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_shorts
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_videos
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_uploads
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_part_of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.view
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderDescription
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NotifyBellAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedFooter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_load_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_playlist_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_tab_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_unhide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

class ChannelItem(val play: PlayItem, val publishedAtMillis: Long?)

@Composable
private fun CreatorTab.label() = stringResource(
    when (this) {
        CreatorTab.VIDEOS -> SubscriptionsRes.string.channel_tab_videos
        CreatorTab.SHORTS -> SubscriptionsRes.string.channel_tab_shorts
        CreatorTab.LIVE -> SubscriptionsRes.string.channel_tab_live
        CreatorTab.PLAYLISTS -> SubscriptionsRes.string.channel_tab_playlists
        CreatorTab.COMMUNITY -> SubscriptionsRes.string.channel_tab_community
    },
)

/** The content type a tab's items are known to have; null where the shape depends on the items (playlists or a creator's mixed tab). */
private fun CreatorTab.declaredType(): ContentType? = when (this) {
    CreatorTab.VIDEOS, CreatorTab.SHORTS -> ContentType.VIDEO
    CreatorTab.LIVE -> ContentType.LIVE
    CreatorTab.PLAYLISTS, CreatorTab.COMMUNITY -> null
}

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

/**
 * A channel's page (docs/ui.md): its header, subscription and dialogs are [viewModel]'s; its uploads tabs are [rememberChannelBody]'s, shared with
 * a media link's channel tab. An item's tap goes to [onPlay].
 */
@Composable
fun ChannelScreen(route: ChannelRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, onOpenPlaylist: (RemotePlaylistRoute) -> Unit, viewModel: ChannelViewModel = koinViewModel(parameters = channelParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val info = state.info
    val sub = state.subscription
    val density = state.density
    val extensions = state.sources.installed.orEmpty()
    val linkedIn = state.linkedIn
    val prefs = koinInject<PrefStore>()
    val shell = LocalShell.current
    val body = rememberChannelBody(viewModel.holder, state.local, route.source, route.creatorId, route.name, route.avatar, info, prefs)
    val remote = body.remote
    val items = remember(state.statuses, state.hiddenBy, onPlay) { ChannelItemsUi(state.statuses, viewModel.menu, viewModel.links, state.hiddenBy, { viewModel.setSfw(false) }, viewModel.playlistArt, onPlay) }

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
                sub?.let { s -> NotifyBellAction(s.notify, { mode -> viewModel.setNotify(s, mode) }, s.showInInbox) { on -> viewModel.setShowInInbox(s, on) } }
                ViewAction(LayoutScreen.CHANNEL, density, width, viewModel::setDensity)
                OverflowAction { close ->
                    OverflowItem(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link) {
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
                            Text(stringResource(CoreRes.string.channel_subscribe))
                        }
                    } else {
                        OutlinedButton({ viewModel.askUnsubscribe(true) }) { Text(stringResource(CoreRes.string.channel_unsubscribe)) }
                    }
                }
                val hideButton: @Composable () -> Unit = {
                    if (state.canHide) {
                        TextButton({ viewModel.hide(c.name) }) { Text(stringResource(CoreRes.string.hidden_channels_hide)) }
                    } else if (state.hidden) {
                        TextButton({ viewModel.unhide() }) { Text(stringResource(CoreRes.string.hidden_channels_unhide)) }
                    }
                }
                Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
                    c.banner?.let {
                        Box(Modifier.padding(bottom = Spacing.md).fillMaxWidth().height(bannerHeight).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            AsyncImage(sourceImageModel(LocalPlatformContext.current, it, route.source), null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(name, c.avatar ?: route.avatar, Sizes.avatarLarge, source = route.source)
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                            Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            c.subscribers?.let {
                                Text(stringResource(SubscriptionsRes.string.channel_subscribers, compactCount(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(sourceName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            linkedIn?.let { l ->
                                Text(
                                    stringResource(SubscriptionsRes.string.media_link_part_of, l.name),
                                    Modifier.clickable(onClickLabel = stringResource(CoreRes.string.media_link_open), role = Role.Button) { shell.nav.openMediaLink(MediaLinkRoute(l.id, l.name)) },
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
                    c.description?.takeIf { it.isNotBlank() }?.let { HeaderDescription(it, LinkContext(route.source), viewModel.links, viewModel.menu, onPlay, startExpanded = beside) }
                    c.error?.let { Text(stringResource(CoreRes.string.channel_failed, it), Modifier.padding(top = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                    if (!c.hasUploads) {
                        Text(
                            stringResource(SubscriptionsRes.string.channel_local_note),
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
                        channelBody(body, layout, mainWidth, items, onPlay, onOpenPlaylist)
                    }
                }
            }
        }
    }

    if (state.linking) AddToMediaLinkScreen(sub?.asMember() ?: ChannelRoute(route.source, route.creatorId, info?.name ?: route.name, info?.avatar ?: route.avatar).asMember()) { viewModel.showLinking(false) }
    if (state.subscribing) {
        val creator = CreatorRef(route.creatorId, info?.name ?: route.name.orEmpty(), info?.avatar ?: route.avatar)
        SubscribeDialog(state.grouped, route.source, creator, { viewModel.showSubscribe(false) }) { ticked, pending -> viewModel.subscribe(creator, ticked, pending) }
    }
    if (state.confirmUnsub) {
        val name = info?.name ?: route.name.orEmpty()
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = viewModel::unsubscribe,
            onDismiss = { viewModel.askUnsubscribe(false) },
        )
    }
}

/** What a channel's uploads show: its own tabs from the source, or the stored feed for a channel whose source lists none. The channel page and a media link's channel tab both use it. */
class ChannelBody(
    val source: String,
    val creatorId: String,
    val name: String?,
    val avatar: String?,
    val info: ChannelInfo?,
    val holder: ChannelTabs,
    val tabs: List<CreatorTab>,
    val tab: CreatorTab?,
    val state: TabState?,
    val local: List<ChannelItem>?,
    val end: ListEnd,
    val more: Boolean,
    /** What [LocalContentGate] hides is dropped from the remote tabs before they reach the lazy grid. */
    val gate: ContentGate,
    val select: (CreatorTab) -> Unit,
    /** The last shape shown for the open tab (its source and tab), landscape on the first visit. */
    val lastShape: CardShape = CardShape.LANDSCAPE,
) {
    val uploads: ChannelUploads get() = info.uploads
    val remote: Boolean get() = uploads == ChannelUploads.REMOTE
}

/**
 * A channel's stored feed items, as its page lists them when its source lists no uploads of its own: what a ViewModel holds while
 * `ChannelInfo.uploads` is LOCAL.
 */
fun ChannelRepository.channelItems(source: String, creatorId: String): Flow<List<ChannelItem>> = visibleLocalItems(source, creatorId).map { list -> list.map { ChannelItem(it.toPlayItem(), it.publishedAtMillis) } }

/**
 * The [ChannelBody] of channel [creatorId] on [source] once [info] is known, over a ViewModel's [holder] (`ChannelRepository.tabs` in its scope)
 * and [local] ([channelItems] while the uploads are LOCAL, else null); the picked tab survives recreation.
 */
@Composable
fun rememberChannelBody(holder: ChannelTabs, local: List<ChannelItem>?, source: String, creatorId: String, name: String?, avatar: String?, info: ChannelInfo?, prefs: PrefStore? = null): ChannelBody {
    var savedTab by rememberSaveable(source, creatorId) { mutableStateOf<String?>(null) }
    val end by holder.end.collectAsStateWithLifecycle()
    val more by holder.more.collectAsStateWithLifecycle()
    val tabs by holder.tabs.collectAsStateWithLifecycle()
    val uploads = info.uploads
    DisposableEffect(holder, info) {
        info?.takeIf { it.uploads == ChannelUploads.REMOTE }?.let { holder.setTabs(it.tabs, CreatorTab.entries.firstOrNull { it.name == savedTab }) }
        onDispose {}
    }
    val tab = if (uploads != ChannelUploads.REMOTE) null else holder.selected.collectAsStateWithLifecycle().value
    val state = tab?.let { holder.state(it).collectAsStateWithLifecycle().value }
    val shapeKey = tab?.let { "channel/$source/${it.name.lowercase()}" }
    // why: a tab's declared type is only a first-visit default; a music artist's Videos tab is square once its first page was seen
    val declared = tab?.declaredType()?.let { cardShape(it) } ?: CardShape.LANDSCAPE
    val lastShape = if (prefs != null && shapeKey != null) rememberPref(prefs, lastCardShapePref(shapeKey, declared)) else null
    val written = remember(shapeKey) { mutableStateOf(false) }
    LaunchedEffect(shapeKey, state?.page, state?.loading) {
        val page = state?.page
        if (lastShape == null || state == null || state.loading || page == null || written.value) return@LaunchedEffect
        val shapes = page.items.map { it.cardShape }
        if (shapes.isEmpty()) return@LaunchedEffect
        val majority = majorityCardShape(shapes) ?: return@LaunchedEffect
        written.value = true
        if (lastShape.value != majority && prefs != null && shapeKey != null) prefs.set(lastCardShapePref(shapeKey, declared), majority)
    }
    return ChannelBody(source, creatorId, name, avatar, info, holder, tabs, tab, state, local, end, more, LocalContentGate.current, { t ->
        savedTab = t.name
        holder.select(t)
    }, lastShape?.value ?: declared)
}

/**
 * How a screen on a ViewModel draws a channel's items: each from [statuses] with its menu doing what [menu] says, the posts' links through
 * [links], the stored list's empty state by [hiddenBy] (`ContentGateUseCase.hiddenBy` of `StoredList.ChannelItems`) with [onSfwOff] as its way
 * out, the playlists' mosaics through [playlistArt], and [onPlay] playing a post's video.
 */
@Stable
class ChannelItemsUi(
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
class PlaylistArt(val peek: (source: String, playlistId: String) -> List<String?>?, val load: suspend (source: String, ref: PlaylistRef) -> List<String?>)

/** The playlist mosaics over this repository. */
fun PlaylistRepository.playlistArt(): PlaylistArt = PlaylistArt(thumbnailCache::peek, ::playlistThumbnails)

/** [b]'s tab row and items, as rows of a [MediaGrid] [mainWidth] wide, drawn from a ViewModel's [items]. */
fun LazyGridScope.channelBody(
    b: ChannelBody,
    layout: GridLayout,
    mainWidth: Dp,
    items: ChannelItemsUi,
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

        b.uploads == ChannelUploads.LOCAL -> sectionHeader("uploads", layout) { stringResource(SubscriptionsRes.string.channel_uploads) }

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
            Text(stringResource(CoreRes.string.channel_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    val tab = b.tab
    val state = b.state
    val shape = b.lastShape
    if (tab == null) {
        val list = b.local
        when {
            list == null -> if (b.info != null) loadingSkeletons(layout, shape = shape, delayed = true)

            list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                GateOrEmpty(items.hiddenBy, items.onSfwOff) {
                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(SubscriptionsRes.string.channel_empty), Modifier.heightIn(max = 320.dp))
                }
            }

            else -> items(list, key = { it.play.source + "\u0000" + it.play.itemId }, contentType = { "item" }) { c ->
                MediaEntry(items.statuses.of(c.play), items.menu, { open(c.play) }, layout, meta = c.publishedAtMillis?.let { relativeTime(it) }, creatorLink = false)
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
                GateOrEmpty(hiddenBy, items.onSfwOff) {}
            }

            TabView.LOADING -> if (tab == CreatorTab.COMMUNITY) {
                items(3, key = { "skeleton$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) { PostCardSkeletons(layout, postColumns) }
            } else {
                loadingSkeletons(layout, shape = shape)
            }

            TabView.EMPTY -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    Icons.Outlined.VideoLibrary,
                    stringResource(if (tab == CreatorTab.VIDEOS) SubscriptionsRes.string.channel_empty else CoreRes.string.channel_tab_empty),
                    Modifier.heightIn(max = 320.dp),
                )
            }

            TabView.PLAYLISTS -> items(page.playlists, key = { "$tab/${it.id}" }, contentType = { "playlist" }) { ref ->
                RemotePlaylistCard(items.playlistArt, b.source, ref, layout) { onOpenPlaylist(RemotePlaylistRoute(b.source, ref.id, ref.title, ref.thumbnail, ref.itemCount ?: -1L, creatorId = ref.creator?.id ?: b.creatorId, creatorName = ref.creator?.name ?: b.info?.name ?: b.name, creatorAvatar = ref.creator?.avatar ?: b.info?.avatar ?: b.avatar)) }
            }

            TabView.POSTS -> if (postColumns > 1) {
                items(page.posts.chunked(postColumns), key = { "$tab/${it.first().id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "posts" }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                        row.forEach { PostCard(it, b.source, items.menu, items.links, items.onPlay, Modifier.weight(1f)) }
                        repeat(postColumns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(page.posts, key = { "$tab/${it.id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "post" }) { post ->
                    Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) {
                        PostCard(post, b.source, items.menu, items.links, items.onPlay, Modifier.widthIn(max = Sizes.listMax))
                    }
                }
            }

            TabView.ITEMS -> items(page.items, key = { "$tab/${it.id}" }, contentType = { "item" }) {
                val play = it.toPlayItem(b.source)
                MediaEntry(items.statuses.of(play), items.menu, { open(play) }, layout, meta = it.publishedAtMillis?.let { t -> relativeTime(t) }, creatorLink = false)
            }
        }
        if (state.view(tab) == TabView.ITEMS) {
            pagedTail(b.holder, b.more, b.end, page.items.size, layout, shape = shape, label = CoreRes.string.channel_load_more)
        } else if (state.loadingMore) {
            if (tab == CreatorTab.COMMUNITY) {
                items(2, key = { "more-skeleton$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) { PostCardSkeletons(layout, postColumns) }
            } else {
                moreSkeletons(layout, shape = shape)
            }
        } else if (b.end != ListEnd.NONE) {
            pagedFooter(b.holder, CoreRes.string.channel_load_more)
        }
    }
}

/** Community-post card skeletons in the same columns as [PostCard] rows. */
@Composable
private fun PostCardSkeletons(layout: GridLayout, postColumns: Int) {
    if (postColumns > 1) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            repeat(postColumns) { PostCardSkeleton(Modifier.weight(1f)) }
        }
    } else {
        Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) {
            PostCardSkeleton(Modifier.widthIn(max = Sizes.listMax))
        }
    }
}

@Composable
private fun RemotePlaylistCard(art: PlaylistArt, source: String, ref: PlaylistRef, layout: GridLayout, onClick: () -> Unit) {
    val thumbs by produceState(art.peek(source, ref.id) ?: ref.thumbnails.ifEmpty { listOf(ref.thumbnail) }, source, ref.id) {
        value = art.load(source, ref).ifEmpty { listOf(ref.thumbnail) }
    }
    val count = ref.itemCount?.let { stringResource(CoreRes.string.channel_playlist_count, it.toInt()) }
    val open = stringResource(SubscriptionsRes.string.a11y_sr_playlist_open)
    val description = listOfNotNull(ref.title, count).joinToString(", ")
    val interaction = remember { MutableInteractionSource() }
    val art = @Composable { modifier: Modifier ->
        Box(modifier.clearAndSetSemantics {}) {
            Mosaic(if (thumbs.size >= PREVIEW_COUNT) thumbs else thumbs.take(1), Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.fillMaxSize(), thumbs.map { source })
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
            art(Modifier.width(Sizes.rowThumbnail).aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.medium))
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
            art(Modifier.fillMaxWidth().aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.large))
            Text(ref.title, Modifier.padding(top = Spacing.sm).clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
