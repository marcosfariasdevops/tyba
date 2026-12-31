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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.a11y_sr_playlist_open
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_audience_adult
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_audience_general
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_audience_mixed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_local_note
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_first
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_search
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_search_loaded
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_subscribers
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_community
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_live
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_playlists
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_shorts
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_tab_videos
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_uploads
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_part_of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelUploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.TabView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.uploads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.view
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PREVIEW_COUNT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdAtEnd
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdPlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorDetailsButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupsFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Mosaic
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NextReleaseLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchSpec
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SetUpNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewOptions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hoverTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadFailed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moreSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedFooter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.viewIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailBanner
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailBell
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailContents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFollow
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSection
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSections
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailTag
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_load_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_playlist_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_tab_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_no_match
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_unhide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.StringResource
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

/**
 * A channel's page (docs/ui.md, "Detail pages"): its identity, Follow with its bell, Hide, About, the search and dialogs are [viewModel]'s; its uploads are
 * [rememberChannelBody]'s, shared with a media link's channel tab, and their tabs are the page's own. An item's tap goes to [onPlay].
 */
@Composable
fun ChannelScreen(route: ChannelRoute, onPlay: (PlayItem) -> Unit, onView: (MediaViewing) -> Unit, onBack: () -> Unit, onOpenPlaylist: (RemotePlaylistRoute) -> Unit, viewModel: ChannelViewModel = koinViewModel(parameters = channelParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val info = state.info
    val sub = state.subscription
    // why: a page opened from a link knows no name until its header loads
    val name = info?.name ?: sub?.name ?: route.name ?: stringResource(CoreRes.string.a11y_sr_loading)
    val avatar = info?.avatar ?: sub?.avatar ?: route.avatar
    val density = state.density
    // why: DetailPage masks the page itself; a dialog opened over it has to mask the name too
    val gate = LocalContentGate.current
    val rating = gate.creatorRating(route.source, route.creatorId)
    val visibility = gate.visibility(route.source, rating)
    val blurred = visibility == ContentVisibility.BLUR
    val nav = LocalShell.current.nav
    val uri = LocalUriHandler.current
    val prefs = koinInject<PrefStore>()
    val query = viewModel.query
    val find = query?.takeIf { it.isNotBlank() }?.let { q -> remember(q) { ChannelSearch(q) { viewModel.search("") } } }
    // why: the section picked before the header came, or before the process died, still counts
    var section by rememberSaveable(route.source, route.creatorId) { mutableStateOf<String?>(null) }
    val showsMedia = info?.media != null && if (section == null) info.media == MediaPlace.FIRST else section == MEDIA_SECTION
    val works by viewModel.works.state.collectAsStateWithLifecycle()
    val showsWorks = section == WORKS_SECTION && works.works != null
    SideEffect(showsWorks) { if (showsWorks) viewModel.works.start() }
    val body = rememberChannelBody(viewModel.holder, state.local, route.source, route.creatorId, route.name, route.avatar, info, prefs, find, open = !showsMedia && !showsWorks)
    val remote = body.remote
    val media by viewModel.media.state.collectAsStateWithLifecycle()
    SideEffect(showsMedia) { if (showsMedia) viewModel.media.start() }
    val ads = remember(viewModel) { AdPlace(viewModel.ads, viewModel.links).takeIf { viewModel.ads.any } }
    // why: Telegram has an ad asked for when the page opens, and its end is where it shows
    viewModel.ads.ad.collectAsStateWithLifecycle()
    val mediaLayout = rememberPref(prefs, MediaLayoutPref)
    val items = remember(state.statuses, state.hiddenBy, onPlay) { ChannelItemsUi(state.statuses, viewModel.menu, viewModel.links, state.hiddenBy, { viewModel.setSfw(false) }, viewModel.playlistArt, onPlay) }

    val tabs = body.state
    val refreshing = when {
        showsWorks -> works.loading && !works.loadingOlder && works.works?.readBackToMillis != null
        showsMedia -> media.loading && !media.loadingMore && media.posts != null
        remote -> tabs?.loading == true && tabs.loadingMore.not()
        else -> state.refreshingLocal
    }
    // why: a channel with its own tabs refetches the open tab; one that shows the stored feed refreshes its subscription, which a channel not subscribed to has none of
    val refresh: () -> Unit = {
        if (showsWorks) {
            viewModel.works.refresh()
        } else if (showsMedia) {
            viewModel.media.refresh()
        } else if (remote) {
            body.holder.refresh()
        } else if (sub != null) {
            viewModel.refreshLocal()
        }
    }
    val retry: () -> Unit = {
        viewModel.reload()
        refresh()
    }

    val hide = when {
        info == null -> null
        state.canHide -> DetailAction(stringResource(CoreRes.string.hidden_channels_hide), Icons.Default.VisibilityOff) { viewModel.hide(info.name) }
        state.hidden -> DetailAction(stringResource(CoreRes.string.hidden_channels_unhide), Icons.Default.Visibility) { viewModel.unhide() }
        else -> null
    }
    val text = (info?.description ?: sub?.description)?.takeIf { it.isNotBlank() }
    // why: a followed feed's address is its file, so only a source's own channel has a page to open
    val url = if (info?.hasUploads == true) info.url?.takeIf { it.isNotBlank() } else null
    val openSource: (() -> Unit)? = if (url == null) null else ({ uri.openWeb(url) })
    // why: About waits for the header, as the uploads' tabs beside it do, so the tab row arrives once and whole
    val about = if (info == null || (text == null && url == null && info.tags.isEmpty() && state.memberOf.isEmpty() && info.media == null)) {
        null
    } else {
        DetailAbout(
            text?.let { DetailSynopsis(it, LinkContext(route.source), viewModel.links, viewModel.menu, onPlay = onPlay) },
            facts = chosenFacts(info, gate.creatorAudience(route.source, route.creatorId), nav::openTelegramChannels) +
                DetailFact(DetailFactKind.GROUPS, state.memberOf.map { g -> DetailTag(g.name) { nav.openGroups(GroupsFocus.UserGroup(g.id)) } }),
            tags = info.tags.map { DetailTag(it) },
            onOpenSource = openSource,
        )
    }
    val model = DetailModel(
        DetailIdentity(
            name,
            route.source,
            // why: whether there is a banner is known with the header, and its place has to be there before
            DetailArt.Portrait(avatar, banner = DetailBanner(info?.banner)),
            sourceName = sourceLabel(route.source, state.sources.installed.orEmpty()),
            summary = info?.subscribers?.let { stringResource(SubscriptionsRes.string.channel_subscribers, compactCount(it)) },
            rating = rating,
        ),
        DetailActions(
            follow = DetailFollow(
                sub != null,
                { follow -> if (follow) viewModel.showSubscribe(true) else viewModel.askUnsubscribe(true) },
                sub?.let { s -> DetailBell { ChannelBell(s, state.newUploads, state.notifyFor, { viewModel.setNotify(s, it) }, { viewModel.setShowInInbox(s, it) }, round = true) } },
                // why: until the header or the subscription is known, Follow would show the wrong half of its two states
                pending = info == null && sub == null,
            ),
            // why: a hidden channel says so on its page, with the way back; hiding one is a rare choice
            secondary = listOfNotNull(hide.takeIf { state.hidden }),
            overflow = listOfNotNull(
                // why: the dialog lists the channel by its name and avatar, which are what a masked page hides
                if (blurred) null else DetailAction(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link) { viewModel.showLinking(true) },
                hide.takeUnless { state.hidden },
            ),
        ),
        about = about,
        // why: the media says by itself that the channel is closed
        notice = channelNotice(if (showsMedia && media.closed) info.copy(error = null) else info, state.linkedIn, retry) { l -> nav.openMediaLink(MediaLinkRoute(l.id, l.name)) },
    )
    var viewing by remember { mutableStateOf(false) }
    var focusing by remember { mutableStateOf(false) }
    val searchLabel = stringResource(SubscriptionsRes.string.channel_search)
    val mediaView = rememberMediaView(
        route.source,
        MediaChannel(route.creatorId, name, avatar, blurred),
        viewModel.media,
        mediaLayout.value,
        gate,
        find,
        ChannelMediaEvents(viewModel.menu, viewModel.links, onPlay, { post, piece -> onView(MediaViewing(route.source, CreatorRef(route.creatorId, name, avatar), viewModel.media, post.id, piece.id, find?.text.orEmpty(), ads.takeIf { find == null })) }, mediaLayout::set, nav::openDownloads, { viewModel.setSfw(false) }),
    )
    val worksView = rememberWorksView(route.source, route.creatorId, works, gate, find, ChannelWorksEvents(viewModel.works::refresh, { viewModel.works.readOlder() }, { nav.openSeries(SeriesRoute(route.source, it.id, it.title, it.poster)) }) { viewModel.setSfw(false) })
    val uploads = DetailContents(
        stringResource(SubscriptionsRes.string.channel_uploads),
        { w ->
            when {
                showsWorks -> worksGridLayout(w)
                showsMedia -> mediaGridLayout(w)
                else -> channelLayout(density, w, body)
            }
        },
        { layout, _ ->
            // why: the media keeps its own order of days, which a line of another kind would push down
            state.next?.takeIf { find == null && !showsMedia && it.visibility == ContentVisibility.SHOW }?.let { expected ->
                item(key = "next-release", span = { GridItemSpan(maxLineSpan) }, contentType = "note") { NextReleaseLine(expected, Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) }
            }
            when {
                showsWorks -> channelWorks(worksView, layout)
                showsMedia -> channelMedia(mediaView, layout)
                else -> channelBody(body, layout, layout.width, items, onPlay, onOpenPlaylist, ownTabs = false)
            }
            val over = when {
                find != null -> false
                showsWorks -> !works.loading && works.error == null && worksView.shown.isNotEmpty()
                showsMedia -> mediaView.over
                else -> body.over
            }
            if (ads != null && over) channelAd(ads, layout, first = showsMedia && mediaView.reachesFirst)
        },
        channelSections(body, own = if (showsWorks) WORKS_SECTION else MEDIA_SECTION.takeIf { showsMedia }, works = works.works != null) { section = it },
        loading = when {
            showsWorks -> works.loading && works.works?.readBackToMillis == null
            showsMedia -> media.posts == null && media.error == null
            else -> body.loading
        },
        search = DetailSearch(
            query,
            DetailAction(searchLabel, Icons.Default.Search) {
                focusing = true
                viewModel.search("")
            },
        ),
        // why: the media has its own two layouts, in its own row, and the series are always covers
        overflow = if (showsMedia || showsWorks) emptyList() else listOf(DetailAction(stringResource(CoreRes.string.feed_view), viewIcon(density)) { viewing = true }),
    )
    val close: () -> Unit = { viewModel.search(null) }
    BackHandler(enabled = query != null, onBack = close)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll()
        DetailPage(
            model,
            "channel",
            onSfwOff = { viewModel.setSfw(false) },
            bar = { bar ->
                val view: @Composable () -> Unit = { if (bar.beside && !showsMedia && !showsWorks) ViewAction(LayoutScreen.CHANNEL, density, width, viewModel::setDensity) }
                if (query != null) {
                    AppBar(searchLabel, onBack = close, search = channelSearch(query, viewModel::search, searchLabel, focusing) { focusing = false }, container = bar.container) { view() }
                } else {
                    AppBar(bar.title, onBack = onBack, scroll = scroll, container = bar.container, overImage = bar.overImage) {
                        bar.search()
                        view()
                        Box {
                            bar.actions()
                            if (viewing) ViewOptions(LayoutScreen.CHANNEL, density, width, viewModel::setDensity, { viewing = false }, autoColumns = channelLayout(FeedDensity.AUTO, width, body).columns)
                        }
                    }
                }
                LoadingBar(
                    when {
                        showsWorks -> works.loading
                        showsMedia -> media.loading
                        else -> tabs?.loading == true
                    },
                )
            },
            // why: a bar that is a field stays, so nothing under it may take the scroll
            barScroll = scroll.takeIf { query == null },
            contents = uploads,
            refreshing = refreshing,
            onRefresh = refresh,
        )
    }

    // why: a channel the gate hides has nothing over it either, which would name it
    if (visibility == ContentVisibility.HIDE) return
    if (state.linking && !blurred) AddToMediaLinkScreen(sub?.asMember() ?: ChannelRoute(route.source, route.creatorId, info?.name ?: route.name, avatar).asMember()) { viewModel.showLinking(false) }
    if (state.subscribing) {
        val creator = CreatorRef(route.creatorId, info?.name ?: route.name.orEmpty(), info?.avatar ?: route.avatar)
        SubscribeDialog(state.grouped, route.source, creator, { viewModel.showSubscribe(false) }, masked = blurred) { ticked, pending -> viewModel.subscribe(creator, ticked, pending) }
    }
    if (state.confirmUnsub) {
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, if (blurred) name.masked() else name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = viewModel::unsubscribe,
            onDismiss = { viewModel.askUnsubscribe(false) },
        )
    }
}

/** What the person set for a channel chosen in the app itself, which has a media list: what its page opens on and who it is for, each leading to where that is changed ([onChange]). */
@Composable
private fun chosenFacts(info: ChannelInfo, audience: Audience?, onChange: () -> Unit): List<DetailFact> {
    val place = info.media ?: return emptyList()
    val opensOn = stringResource(if (place == MediaPlace.FIRST) SubscriptionsRes.string.channel_media else SubscriptionsRes.string.channel_uploads)
    return listOfNotNull(DetailFact(DetailFactKind.OPENS_ON, opensOn, onChange), audience?.let { DetailFact(DetailFactKind.AUDIENCE, stringResource(it.label), onChange) })
}

private val Audience.label: StringResource get() = when (this) {
    Audience.GENERAL -> SubscriptionsRes.string.channel_audience_general
    Audience.MIXED -> SubscriptionsRes.string.channel_audience_mixed
    Audience.ADULT -> SubscriptionsRes.string.channel_audience_adult
}

/** The grid of [b]'s open tab, [width] wide. */
// why: a phone's Auto gives each of a channel's videos and playlists a row, as the approved frame does; shorts and covers leave a wide card half empty, so they keep Auto's columns
@Composable
@ReadOnlyComposable
private fun channelLayout(density: FeedDensity, width: Dp, b: ChannelBody): GridLayout {
    val compact = LocalCompactWindow.current
    val one = compact && density == FeedDensity.AUTO && b.tab != CreatorTab.SHORTS && b.shape == CardShape.LANDSCAPE
    return GridLayout(density, width, margin = LocalGridMargin.current, fixedColumns = if (one) 1 else null, compactWindow = compact)
}

/** The channel's search as its bar's field, which takes the focus once when its button opened it ([focusing], over with [onFocused]). */
@Composable
private fun channelSearch(query: String, onQuery: (String) -> Unit, hint: String, focusing: Boolean, onFocused: () -> Unit): SearchSpec {
    val focus = remember { FocusRequester() }
    SideEffect(focusing) {
        if (!focusing) return@SideEffect
        focus.requestFocus()
        onFocused()
    }
    return rememberBarSearch(query, onQuery).spec(hint, fieldModifier = Modifier.focusRequester(focus))
}

private const val MEDIA_SECTION = "MEDIA"
private const val WORKS_SECTION = "WORKS"

/** [b]'s tabs from its source as the channel page's own, after its media and with its series among them where it has those lists; [own] is the one of these two that shows. Null while they are unknown and for the stored feed, which is one list. */
@Composable
private fun channelSections(b: ChannelBody, own: String?, works: Boolean, onSection: (String) -> Unit): DetailSections? {
    if (!b.remote) return null
    val media = b.info?.media != null
    // why: the uploads list is not open while the media shows, so its tabs are the header's
    val tabs = b.tabs.ifEmpty { b.info?.tabs.orEmpty() }
    val first = if (media) listOf(DetailSection(MEDIA_SECTION, stringResource(SubscriptionsRes.string.channel_media))) else emptyList()
    // why: such a source puts sounds and books in its one list too
    val uploads = tabs.map { DetailSection(it.name, if (media && it == CreatorTab.VIDEOS) stringResource(SubscriptionsRes.string.channel_uploads) else it.label()) }
    val series = if (works) listOf(DetailSection(WORKS_SECTION, stringResource(CoreRes.string.feed_kind_series))) else emptyList()
    return DetailSections(first + uploads.take(1) + series + uploads.drop(1), own ?: b.tab?.name ?: tabs.firstOrNull()?.name.orEmpty()) { key ->
        onSection(key)
        tabs.firstOrNull { it.name == key }?.let(b.select)
    }
}

/** The end of the channel's list: that it holds the [first] message, and the ad. */
private fun LazyGridScope.channelAd(place: AdPlace, layout: GridLayout, first: Boolean) = item(key = "ad", span = { GridItemSpan(maxLineSpan) }, contentType = "ad") {
    Column(Modifier.fillMaxWidth().padding(horizontal = layout.inset), horizontalAlignment = Alignment.CenterHorizontally) {
        if (first) Text(stringResource(SubscriptionsRes.string.channel_media_first), Modifier.padding(vertical = Spacing.xl), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        AdAtEnd(place, Modifier.padding(top = if (first) 0.dp else Spacing.xl, bottom = Spacing.lg))
    }
}

/** What went wrong with the header ([onRetry]), what this device lacks to open the channel, that the source has no page for it, and the media link it is in ([onOpenLink]); null when there is none of these. */
private fun channelNotice(info: ChannelInfo?, linkedIn: MediaLinkView?, onRetry: () -> Unit, onOpenLink: (MediaLinkView) -> Unit): (@Composable () -> Unit)? {
    val error = info?.error
    val lacks = info?.lacks
    // why: what this device lacks says why only the stored items show
    val local = info?.hasUploads == false && lacks == null
    if (error == null && lacks == null && !local && linkedIn == null) return null
    return { ChannelNotice(error, lacks, local, linkedIn, onRetry, onOpenLink) }
}

@Composable
private fun ChannelNotice(error: String?, lacks: SourceErrorKind?, local: Boolean, linkedIn: MediaLinkView?, onRetry: () -> Unit, onOpenLink: (MediaLinkView) -> Unit) = Column(Modifier.testTag("channel-notice")) {
    error?.let {
        Text(
            stringResource(CoreRes.string.channel_failed, errorSummary(it)),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Row {
            TextButton(onRetry) { Text(stringResource(CoreRes.string.error_try_again)) }
            ErrorDetailsButton(it, "channel-notice")
        }
    }
    lacks?.let { SetUpNotice(it) }
    if (local) Text(stringResource(SubscriptionsRes.string.channel_local_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    linkedIn?.let { l ->
        val open = stringResource(CoreRes.string.media_link_open)
        TextButton({ onOpenLink(l) }, Modifier.semantics { onClick(open, null) }) {
            Icon(Icons.Default.Link, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(SubscriptionsRes.string.media_link_part_of, l.name))
        }
    }
}

/** A search of the loaded rows for [text], which is not blank; [clear] shows them all again. */
@Stable
class ChannelSearch(val text: String, val clear: () -> Unit) {
    private val words = TextSearch(text)

    fun finds(vararg texts: String?): Boolean = words.matches(*texts)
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
    /** The shape of most of the open tab's first rows; until they are in, the last one it showed (its source and tab), landscape on the first visit. */
    val shape: CardShape = CardShape.LANDSCAPE,
    /** Leaves only the loaded rows it finds; null to show them all. */
    val search: ChannelSearch? = null,
) {
    val uploads: ChannelUploads get() = info.uploads
    val remote: Boolean get() = uploads == ChannelUploads.REMOTE

    /** Where the uploads come from, the open tab's first page or the stored list is still to come, so there are only loading rows. */
    val loading: Boolean get() = if (uploads == ChannelUploads.LOCAL) local == null else state?.page == null

    /** All that its source lists in the open tab is there and shown, and there is something. */
    val over: Boolean get() = remote && !more && state != null && !state.loading && state.error == null && state.page?.let(::showsAny) == true

    private fun showsAny(page: TabPage) = page.playlists.any { gate.shows(source, null, it.creator?.id ?: creatorId) } || page.items.any { gate.shows(source, it.contentRating, creatorId) } || page.posts.any { gate.shows(source, it.video?.contentRating, creatorId) }
}

/**
 * A channel's stored feed items, as its page lists them when its source lists no uploads of its own: what a ViewModel holds while
 * `ChannelInfo.uploads` is LOCAL.
 */
fun ChannelRepository.channelItems(source: String, creatorId: String): Flow<List<ChannelItem>> = visibleLocalItems(source, creatorId).map { list -> list.map { ChannelItem(it.toPlayItem().copy(origin = ItemOrigin.SOURCE), it.publishedAtMillis) } }

/**
 * The [ChannelBody] of channel [creatorId] on [source] once [info] is known, over a ViewModel's [holder] (`ChannelRepository.tabs` in its scope)
 * and [local] ([channelItems] while the uploads are LOCAL, else null); the picked tab survives recreation. Nothing is asked of the source while it is not [open].
 */
@Composable
fun rememberChannelBody(holder: ChannelTabs, local: List<ChannelItem>?, source: String, creatorId: String, name: String?, avatar: String?, info: ChannelInfo?, prefs: PrefStore? = null, search: ChannelSearch? = null, open: Boolean = true): ChannelBody {
    var savedTab by rememberSaveable(source, creatorId) { mutableStateOf<String?>(null) }
    val end by holder.end.collectAsStateWithLifecycle()
    val more by holder.more.collectAsStateWithLifecycle()
    val tabs by holder.tabs.collectAsStateWithLifecycle()
    val uploads = info.uploads
    DisposableEffect(holder, info, open) {
        info?.takeIf { open && it.uploads == ChannelUploads.REMOTE }?.let { holder.setTabs(it.tabs, CreatorTab.entries.firstOrNull { it.name == savedTab }) }
        onDispose {}
    }
    val tab = if (uploads != ChannelUploads.REMOTE) null else holder.selected.collectAsStateWithLifecycle().value
    // why: collected under the tab's key, or the first frame after a switch would still draw the tab before it, and lose the row of a longer one
    val state = tab?.let { t -> key(t) { remember(holder) { holder.state(t) }.collectAsStateWithLifecycle().value } }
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
    // why: kept from the first rows on, so a further page of another shape does not lay out again the ones on screen
    val rows = if (uploads == ChannelUploads.LOCAL) local?.map { it.play.cardShape } else state?.page?.items?.map { it.cardShape }
    val shown = remember(shapeKey, rows.isNullOrEmpty()) { rows?.let(::majorityCardShape) }
    return ChannelBody(source, creatorId, name, avatar, info, holder, tabs, tab, state, local, end, more, LocalContentGate.current, { t ->
        savedTab = t.name
        holder.select(t)
    }, shown ?: lastShape?.value ?: declared, search)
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

/**
 * [b]'s tab row and items, as rows of a [MediaGrid] [mainWidth] wide, drawn from a ViewModel's [items]. The channel page has the tabs in its own
 * row, so it passes no [ownTabs]; under a media link's member tabs they are secondary ones.
 */
fun LazyGridScope.channelBody(
    b: ChannelBody,
    layout: GridLayout,
    mainWidth: Dp,
    items: ChannelItemsUi,
    open: (PlayItem) -> Unit,
    onOpenPlaylist: (RemotePlaylistRoute) -> Unit,
    ownTabs: Boolean = true,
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

        !ownTabs -> Unit

        b.uploads == ChannelUploads.LOCAL -> sectionHeader("uploads", layout) { stringResource(SubscriptionsRes.string.channel_uploads) }

        b.tabs.size > 1 -> item(key = "tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
            SecondaryScrollableTabRow(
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
                            color = if (t == b.tab) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        else -> b.tabs.firstOrNull()?.let { only -> sectionHeader("tab", layout) { only.label() } }
    }
    val tab = b.tab
    val state = b.state
    val shape = b.shape
    if (tab == null) {
        val list = b.local
        when {
            list == null -> if (b.info != null) loadingSkeletons(layout, shape = shape, delayed = true)

            list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyRoom { GateOrEmpty(items.hiddenBy, items.onSfwOff) { EmptyState(Icons.Outlined.VideoLibrary, stringResource(SubscriptionsRes.string.channel_empty), Modifier.heightIn(max = 320.dp)) } }
            }

            else -> {
                val found = list.filter { b.search.finds(it.play.title) }
                if (found.isEmpty()) b.search?.let { noneFound(it) }
                items(found, key = { it.play.source + "\u0000" + it.play.itemId }, contentType = { "item" }) { c ->
                    MediaEntry(items.statuses.of(c.play), items.menu, { open(c.play) }, layout, meta = c.publishedAtMillis?.let { relativeTime(it) }, creatorLink = false)
                }
            }
        }
    } else if (state != null) {
        val raw = state.page ?: TabPage()
        val page = raw.copy(
            items = raw.items.filter { b.gate.shows(b.source, it.contentRating, b.creatorId) && b.search.finds(it.title) },
            playlists = raw.playlists.filter { b.gate.shows(b.source, null, it.creator?.id ?: b.creatorId) && b.search.finds(it.title) },
            posts = raw.posts.filter { b.gate.shows(b.source, it.video?.contentRating, b.creatorId) && b.search.finds(it.text, it.video?.title) },
        )
        // why: a page of items or posts that the gate hides every one of is not an empty tab; say what hides it instead of an empty grid
        val view = state.view(tab)
        val hiddenBy = when (view) {
            TabView.ITEMS, TabView.POSTS -> b.gate.emptiedBy(raw.items.map { it.contentRating } + raw.posts.map { it.video?.contentRating }, { b.source }, { it }, { b.creatorId })
            TabView.PLAYLISTS -> b.gate.emptiedBy(raw.playlists, { b.source }, { null }, { it.creator?.id ?: b.creatorId })
            else -> null
        }
        val failed = state.error
        if (failed != null && view != TabView.EMPTY && !state.moreFailed) loadFailed("error", layout, failed, b.holder::refresh)
        val rows = if (view == TabView.PLAYLISTS) page.playlists.size else page.items.size + page.posts.size
        if (b.search != null && hiddenBy == null && rows == 0 && view != TabView.LOADING && view != TabView.EMPTY) noneFound(b.search)
        when (if (hiddenBy != null) null else view) {
            null -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyRoom { GateOrEmpty(hiddenBy, items.onSfwOff) {} }
            }

            TabView.LOADING -> if (tab == CreatorTab.COMMUNITY) {
                items(3, key = { "skeleton$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) { PostCardSkeletons(layout, postColumns) }
            } else {
                loadingSkeletons(layout, shape = shape)
            }

            // why: a tab that could not be read is not an empty one; larger text gets the room that keeps Try again in view
            TabView.EMPTY -> if (failed != null) {
                item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            Icons.Default.CloudOff,
                            stringResource(CoreRes.string.channel_failed, errorSummary(failed)),
                            Modifier.heightIn(max = 320.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
                            actionLabel = stringResource(CoreRes.string.error_try_again),
                            onAction = b.holder::refresh,
                            actionIcon = Icons.Default.Refresh,
                        )
                        ErrorDetailsButton(failed, "channel-tab")
                    }
                }
            } else {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        Icons.Outlined.VideoLibrary,
                        stringResource(if (tab == CreatorTab.VIDEOS) SubscriptionsRes.string.channel_empty else CoreRes.string.channel_tab_empty),
                        Modifier.heightIn(max = 320.dp),
                    )
                }
            }

            TabView.PLAYLISTS -> items(page.playlists, key = { "$tab/${it.id}" }, contentType = { "playlist" }) { ref ->
                val blurred = b.gate.visibility(b.source, null, ref.creator?.id ?: b.creatorId) == ContentVisibility.BLUR
                RemotePlaylistCard(items.playlistArt, b.source, ref, layout, blurred) { onOpenPlaylist(RemotePlaylistRoute(b.source, ref.id, ref.title, ref.thumbnail, ref.itemCount ?: -1L, creatorId = ref.creator?.id ?: b.creatorId, creatorName = ref.creator?.name ?: b.info?.name ?: b.name, creatorAvatar = ref.creator?.avatar ?: b.info?.avatar ?: b.avatar)) }
            }

            TabView.POSTS -> if (postColumns > 1) {
                items(page.posts.chunked(postColumns), key = { "$tab/${it.first().id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "posts" }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                        row.forEach { PostCard(it, b.source, items.menu, items.links, items.onPlay, Modifier.weight(1f), b.creatorId) }
                        repeat(postColumns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items(page.posts, key = { "$tab/${it.id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "post" }) { post ->
                    Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) {
                        PostCard(post, b.source, items.menu, items.links, items.onPlay, Modifier.widthIn(max = Sizes.listMax), b.creatorId)
                    }
                }
            }

            TabView.ITEMS -> items(page.items, key = { "$tab/${it.id}" }, contentType = { "item" }) {
                val play = it.toPlayItem(b.source)
                MediaEntry(items.statuses.of(play), items.menu, { open(play) }, layout, meta = it.publishedAtMillis?.let { t -> relativeTime(t) }, creatorLink = false)
            }
        }
        if (state.moreFailed && failed != null) {
            // why: the end coming into view again would ask a source that has just failed, over and over
            loadFailed("more-error", layout, failed, b.holder::loadMore)
        } else if (b.search != null && b.more && !state.loadingMore) {
            searchMore(b.holder)
        } else if (b.search == null && view == TabView.ITEMS) {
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

/** Whether this search, if there is one, leaves a row with these [texts]. */
private fun ChannelSearch?.finds(vararg texts: String?): Boolean = this == null || finds(*texts)

/** An empty state's room in a grid, which gives it none of its own to scroll in; larger text gets more. */
@Composable
internal fun EmptyRoom(content: @Composable () -> Unit) = Box(Modifier.heightIn(max = 420.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))) { content() }

internal fun LazyGridScope.noneFound(search: ChannelSearch) = item(key = "none-found", span = { GridItemSpan(maxLineSpan) }) {
    EmptyState(
        Icons.Default.Search,
        stringResource(CoreRes.string.filter_no_match),
        Modifier.heightIn(max = 320.dp),
        actionLabel = stringResource(CoreRes.string.search_clear),
        onAction = search.clear,
        actionIcon = Icons.Default.Clear,
    )
}

/** The end of the rows a search found while the tab has more to load: only the user asks for them, as a search that finds little would ask for page after page. */
internal fun LazyGridScope.searchMore(list: PagedList) = item(key = "search-more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
    Column(Modifier.fillMaxWidth().padding(Spacing.lg), Arrangement.spacedBy(Spacing.sm), Alignment.CenterHorizontally) {
        Text(stringResource(SubscriptionsRes.string.channel_search_loaded), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        FilledTonalButton(list::loadMore) { Text(stringResource(CoreRes.string.channel_load_more)) }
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
private fun RemotePlaylistCard(art: PlaylistArt, source: String, ref: PlaylistRef, layout: GridLayout, blurred: Boolean, onClick: () -> Unit) {
    val thumbs by produceState(art.peek(source, ref.id) ?: ref.thumbnails.ifEmpty { listOf(ref.thumbnail) }, source, ref.id) {
        value = art.load(source, ref).ifEmpty { listOf(ref.thumbnail) }
    }
    val count = ref.itemCount?.let { stringResource(CoreRes.string.channel_playlist_count, it.toInt()) }
    val open = stringResource(SubscriptionsRes.string.a11y_sr_playlist_open)
    val description = listOfNotNull(if (blurred) stringResource(CoreRes.string.sfw_blurred) else ref.title, count).joinToString(", ")
    val title = if (blurred) ref.title.masked() else ref.title
    val interaction = remember { MutableInteractionSource() }
    val art = @Composable { modifier: Modifier ->
        Box(modifier.clearAndSetSemantics {}) {
            // why: a mosaic shows its covers, so a blurred one draws none, as a blurred page's collage
            val shown = if (blurred) emptyList() else thumbs
            Mosaic(if (shown.size >= PREVIEW_COUNT) shown else shown.take(1), Icons.AutoMirrored.Filled.PlaylistPlay, Modifier.fillMaxSize(), thumbs.map { source })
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
                Text(title, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (count != null) Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else {
        Column(
            Modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction))
                .clickable(interaction, LocalIndication.current, onClickLabel = open, role = Role.Button, onClick = onClick).then(semantics).padding(Spacing.sm),
        ) {
            art(Modifier.fillMaxWidth().aspectRatio(CardShape.LANDSCAPE.aspect).clip(MaterialTheme.shapes.large))
            Text(title, Modifier.padding(top = Spacing.sm).clearAndSetSemantics {}.sfwBlur(blurred), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
