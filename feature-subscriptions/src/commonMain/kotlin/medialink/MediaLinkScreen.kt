package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_play_on
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_add_member
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_avatar
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_continue
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_edit_members
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_follow
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_gone
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_failed_badge
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_label
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_on
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_name
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_not_followed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_recent
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_recent_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_reference_note
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_rename
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unfollow
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unlink
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unlink_body
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unlink_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_watched
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_down
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_up
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RecentItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.canFollow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReorderableItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionsFactory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingEntries
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.memberTypeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.seriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.watchTime
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAbout
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailActions
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailContents
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFact
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFactKind
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailFollow
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailIdentity
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailModel
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPage
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPart
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSection
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSections
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailSynopsis
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRows
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.EmptyRoom
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PlaylistArt
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.channelBody
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.rememberChannelBody
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_reference
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What the media link page asks of its ViewModel; each is one of [MediaLinkViewModel]'s functions or values. */
class MediaLinkEvents(
    val onTab: (String) -> Unit,
    val onRenaming: (Boolean) -> Unit,
    val onEditing: (Boolean) -> Unit,
    val onAddingMember: (Boolean) -> Unit,
    val onRefresh: () -> Unit,
    val onRename: (String) -> Unit,
    val onAvatar: (MemberKey) -> Unit,
    val onPreferred: (String?) -> Unit,
    val onReorder: (List<MemberKey>) -> Unit,
    val onFollow: (MemberKey) -> Unit,
    val onUnfollow: (MemberKey) -> Unit,
    val onUnlink: (MemberKey) -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val setOwnCover: suspend (source: String, refId: String, image: ByteArray) -> Unit,
    val menu: ItemMenuEvents,
    val links: LinkEvents,
    val playlistArt: PlaylistArt,
    val tabs: (CoroutineScope, String, String) -> ChannelTabs,
    val sections: SectionsFactory,
    /** What a member's Continue opens where the page does not know it; null when nothing follows, or the source fails. */
    val entryToContinue: suspend (MemberKey) -> PlayItem?,
)

/**
 * A media link's page (ADR 0006 "The page", docs/ui.md "Detail pages"): the detail page of an object with no source of its own. Recent and one tab
 * per member are the page's tabs; every entry, Continue and description says whose it is and which source gave it, and each member keeps its own
 * Follow and page. Its state is [viewModel]'s; an item plays through [onPlay].
 */
@Composable
fun MediaLinkScreen(route: MediaLinkRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: MediaLinkViewModel = koinViewModel(parameters = mediaLinkParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val prefs = koinInject<PrefStore>()
    val events = remember(viewModel) {
        MediaLinkEvents(
            viewModel::selectTab,
            viewModel::showRename,
            viewModel::showEditMembers,
            viewModel::showAddMember,
            viewModel::refresh,
            viewModel::rename,
            viewModel::setAvatar,
            viewModel::setPreferredSource,
            viewModel::reorder,
            viewModel::follow,
            viewModel::unfollow,
            viewModel::unlink,
            viewModel::setDensity,
            viewModel::sfwOff,
            viewModel::setOwnCover,
            viewModel.menu,
            viewModel.links,
            viewModel.playlistArt,
            viewModel.tabs,
            viewModel.sections,
            viewModel::entryToContinue,
        )
    }
    val gate = LocalContentGate.current
    // why: the page is fetched from its members' sources, and the stored uploads among its rows go as the rest of it does
    CompositionLocalProvider(LocalContentGate provides remember(gate) { gate.livePage() }) {
        MediaLinkContent(state, items, viewModel.filters, events, route, onPlay, onBack, prefs)
    }
}

/** The strictest of what [members] count as, each its own rating or else its source's default; null with no members. */
private fun ContentGate.strictest(members: List<MemberState>): ContentRating? = members.maxOfOrNull { effective(it.view.key.source, ratingOf(it)) }

/** The rating of [member]'s own page, or of its channel where that is a source of its own; null while neither says. */
private fun ContentGate.ratingOf(member: MemberState): ContentRating? = member.rating ?: member.view.key.let { creatorRating(it.source, it.refId) }

@Composable
private fun MediaLinkContent(state: MediaLinkUiState, items: MediaLinkItems, filters: FacetFilters, events: MediaLinkEvents, route: MediaLinkRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, prefs: PrefStore? = null) {
    val page = state.page
    val link = page?.link
    val gate = LocalContentGate.current
    // why: the page passes its strictest member's rating, so a member the gate hides is left out rather than hiding the others with it
    val members = remember(page, gate) { page?.members.orEmpty().filter { gate.shows(it.view.key.source, gate.ratingOf(it)) } }
    // why: while the open series' own rating loads, its source's default would pass for it and show what the header then masks
    val ratingPending = page == null || (state.ratingPending && members.any { it.view.tabKey == state.tabKey })
    val rating = if (ratingPending) null else gate.strictest(members.ifEmpty { page.members })
    val visibility = if (ratingPending && gate.sfwMode) ContentVisibility.BLUR else gate.visibility("", rating)
    val blurred = visibility == ContentVisibility.BLUR
    val masked = visibility != ContentVisibility.SHOW && !ratingPending
    // why: a row says who made it, so while the page masks its members' names an unrated row of a general member goes by the page's rating too
    val rowGate = remember(gate, members, blurred) { if (blurred) gate.copy(adultSources = gate.adultSources + members.map { it.view.key.source }) else gate }
    val density = items.density
    val sources = items.sources
    val extensions = sources.installed.orEmpty()
    val nav = LocalShell.current.nav
    val selected = members.firstOrNull { it.view.tabKey == state.tabKey }
    // why: only the open member's body is composed, so each member's own page is fetched when its tab is first opened
    val memberKey = selected?.view?.key
    val content = items.member?.takeIf { it.key == memberKey }
    val channel = if (selected != null && memberKey != null && memberKey.kind == SubscriptionKind.CHANNEL && !memberKey.isReference) {
        key(memberKey) {
            val scope = rememberCoroutineScope()
            val holder = remember(memberKey) { events.tabs(scope, memberKey.source, memberKey.refId) }
            rememberChannelBody(holder, content?.local, memberKey.source, memberKey.refId, selected.view.name, selected.view.avatar, content?.channel, prefs)
        }
    } else {
        null
    }
    val hiddenBy = content?.hiddenBy
    val channelItems = remember(items.statuses, hiddenBy, events, onPlay) { ChannelItemsUi(items.statuses, events.menu, events.links, hiddenBy, events.onSfwOff, events.playlistArt, onPlay) }
    val series = if (selected != null && memberKey != null && memberKey.kind == SubscriptionKind.SERIES && !memberKey.isReference) {
        key(memberKey) {
            val seriesItems = remember(items.statuses, items.covers, events) { SeriesItemsUi(items.statuses, events.menu, events.onSfwOff, items.covers, events.setOwnCover) }
            rememberSeriesBody(events.sections, seriesItems, memberKey.source, memberKey.refId, content?.series, state.reload, selected.view.member.type)
        }
    } else {
        null
    }
    var pickingAvatar by remember { mutableStateOf(false) }
    var unfollowing by remember { mutableStateOf<MemberView?>(null) }

    val faces = members.map { it.view }.filter { it.avatar != null }
    // why: the link's own pick may be a member the gate hides
    val face = faces.firstOrNull { it.key == link?.avatarMember } ?: faces.firstOrNull()
    val overflow = listOfNotNull(
        // why: a second labelled button pushes the menu to a line of its own on a phone and in the pane
        DetailAction(stringResource(SubscriptionsRes.string.media_link_add_member), Icons.Default.PersonAdd, enabled = !blurred) { events.onAddingMember(true) },
        DetailAction(stringResource(SubscriptionsRes.string.media_link_rename), Icons.Default.Edit, enabled = !blurred) { events.onRenaming(true) },
        if (faces.size > 1) DetailAction(stringResource(SubscriptionsRes.string.media_link_avatar), Icons.Default.AccountCircle, enabled = !blurred) { pickingAvatar = true } else null,
    )
    val watched = if (state.watchedMillis > 0) stringResource(SubscriptionsRes.string.media_link_watched, watchTime(state.watchedMillis)) else null
    val parts = members.mapNotNull { m ->
        val text = m.view.subscription?.description?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val source = m.view.key.source
        DetailPart(attributed(m.view, extensions), DetailSynopsis(text, LinkContext(source), events.links, events.menu, onPlay = onPlay))
    }
    val carryingOn = rememberActionRunner()
    val carryOn: (MemberContinue) -> Unit = { c ->
        if (c.next.known) {
            onPlay(c.next.item)
        } else {
            carryingOn.runIfIdle {
                val next = events.entryToContinue(c.key)
                val member = members.firstOrNull { it.view.key == c.key }?.view
                // why: a source that is offline or names no next entry still has the series' page to pick from
                if (next != null) onPlay(next) else nav.openSeries(SeriesRoute(c.key.source, c.key.refId, member?.name, member?.avatar))
            }
        }
    }
    val recentRows = remember(page?.recent, gate) { page?.recent.orEmpty().filter { gate.visibility(it.item) != ContentVisibility.HIDE } }
    val recentFacets = remember(recentRows) { FacetRows(recentRows, RecentItem::facets) }
    val picked by filters.state.collectAsStateWithLifecycle(filters.now)
    // why: the filters name the members' sources, which a masked page does not tell, and a hidden one still less
    val filter = if (visibility != ContentVisibility.SHOW) FacetFilterState() else recentFacets.offered(picked)
    val facetLabel: @Composable (FacetValue) -> String = { facetName(it, extensions) }
    val model = DetailModel(
        DetailIdentity(
            link?.name ?: route.name ?: stringResource(CoreRes.string.a11y_sr_loading),
            source = null,
            art = DetailArt.Portrait(face?.avatar, face?.key?.source),
            rating = rating,
            ratingPending = ratingPending,
            sourceName = members.map { it.view.key }.filter { !it.isReference }.map { sourceLabel(it.source, extensions) }.distinct().joinToString(", ").ifEmpty { null },
            summary = listOfNotNull(stringResource(SubscriptionsRes.string.media_link), watched).joinToString(" · "),
        ),
        // why: editing the link needs its members' names, avatars and sources, which are what a masked page hides; while a rating loads the
        // actions only wait, so the header keeps its height
        if (link == null || masked) {
            DetailActions()
        } else {
            DetailActions(
                secondary = listOf(DetailAction(stringResource(SubscriptionsRes.string.media_link_edit_members), Icons.Default.Group, enabled = !blurred) { events.onEditing(true) }),
                overflow = overflow,
            )
        },
        // why: as facts with no owner, the strictest member's rating would read as every member's, and the sources as the link's own
        about = if (parts.isEmpty()) null else DetailAbout(facts = listOf(DetailFact(DetailFactKind.RATING, ""), DetailFact(DetailFactKind.SOURCE, "")), parts = parts),
        notice = link?.let { linkNotice(it, members, state.error.takeUnless { state.editing }, extensions, events.onPreferred) },
    )
    val recent = stringResource(SubscriptionsRes.string.media_link_recent)
    val tabs = if (page == null) {
        null
    } else {
        DetailSections(
            listOf(DetailSection(RECENT_TAB, recent, tag = "link-tab-recent")) + members.map { memberSection(it, sources, blurred) },
            selected?.view?.tabKey ?: RECENT_TAB,
            events.onTab,
        )
    }
    val contents = DetailContents(
        recent,
        // why: a series tab lists its entries as the series page does
        { width -> series?.layout(width) ?: gridLayout(density, width) },
        { layout, _ ->
            when {
                page == null -> loadingSkeletons(layout)

                selected == null -> {
                    val continues = page.continues.filter { c -> members.any { it.view.key == c.key } }
                    continueItem(continues, members, state.progress, blurred, extensions, layout, carryingOn.busy, carryOn)
                    if (filter.offers.isNotEmpty()) {
                        item(key = "recent-filters", span = { GridItemSpan(maxLineSpan) }, contentType = "filters") {
                            // why: the grid already pads its edges, so the bar takes only what lines it up with the cards
                            CompositionLocalProvider(LocalGridMargin provides layout.inset) { FacetFilterBar(filters, filter, "link", name = facetLabel) }
                        }
                    }
                    val shown = recentFacets.narrowed(filter.picks)
                    if (shown.isEmpty() && recentRows.isNotEmpty()) {
                        item(key = "recent-no-match", span = { GridItemSpan(maxLineSpan) }) { NoMatchState(Icons.Outlined.VideoLibrary, filters::clear, Modifier.heightIn(max = 320.dp)) }
                    } else {
                        recentItems(page.recent, shown, members.any { it.loading }, gate, layout, sources, items.statuses, events, onPlay)
                    }
                }

                else -> {
                    val view = selected.view
                    memberItem(selected, sources, blurred, layout, events, onUnfollow = { unfollowing = view }) {
                        if (view.key.kind == SubscriptionKind.CHANNEL) {
                            nav.openChannel(ChannelRoute(view.key.source, view.key.refId, view.name, view.avatar))
                        } else {
                            nav.openSeries(SeriesRoute(view.key.source, view.key.refId, view.name, view.avatar))
                        }
                    }
                    continueItem(page.continues.filter { it.key == view.key }, null, state.progress, blurred, extensions, layout, carryingOn.busy, carryOn)
                    when {
                        channel != null -> channelBody(channel, layout, layout.width, channelItems, onPlay, nav::openPlaylist)
                        series != null -> seriesBody(series, layout, open = onPlay)
                    }
                }
            }
        },
        tabs,
        loading = when {
            page == null -> true
            selected == null -> members.any { it.loading } && page.recent.none { gate.visibility(it.item) != ContentVisibility.HIDE }
            channel != null -> channel.loading
            series != null -> series.loadingEntries
            else -> false
        },
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll()
        if (state.gone) {
            Column(Modifier.fillMaxSize()) {
                AppBar("", onBack = onBack)
                EmptyState(Icons.Default.LinkOff, stringResource(SubscriptionsRes.string.media_link_gone))
            }
        } else {
            CompositionLocalProvider(LocalContentGate provides rowGate) {
                DetailPage(
                    model,
                    "link",
                    onSfwOff = events.onSfwOff,
                    bar = { bar ->
                        AppBar(bar.title, onBack = onBack, scroll = scroll, container = bar.container) {
                            // why: the View button is only for the card grids
                            if (series == null) ViewAction(LayoutScreen.CHANNEL, density, width, events.onDensity)
                            bar.actions()
                        }
                        LoadingBar(state.loading || members.any { it.loading } || channel?.state?.loading == true)
                    },
                    barScroll = scroll,
                    contents = contents,
                    refreshing = state.refreshing,
                    onRefresh = events.onRefresh,
                )
            }
        }
    }

    if (selected == null) FacetFilterSheet(filters, filter, "link", facetLabel)
    // why: a page the gate hides has nothing over it either, which would name a member
    unfollowing?.takeUnless { visibility == ContentVisibility.HIDE }?.let { m ->
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, if (blurred) m.name.masked() else m.name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { events.onUnfollow(m.key) },
            onDismiss = { unfollowing = null },
        )
    }

    // why: a dialog that edits the link names its members, so none stays open over a page that came to be masked or hidden, nor comes back with the names
    val editable = visibility == ContentVisibility.SHOW
    SideEffect(masked) {
        if (masked) {
            pickingAvatar = false
            events.onRenaming(false)
            events.onEditing(false)
            events.onAddingMember(false)
        }
    }
    if (pickingAvatar && editable) AvatarDialog(faces, face?.key, extensions, events.onAvatar) { pickingAvatar = false }

    val l = link
    if (state.renaming && editable && l != null) {
        var name by remember { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { events.onRenaming(false) },
            title = { Text(stringResource(SubscriptionsRes.string.media_link_rename)) },
            text = { VoiceTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(SubscriptionsRes.string.media_link_name)) }, singleLine = true) },
            confirmButton = {
                ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, {
                    events.onRename(name)
                    events.onRenaming(false)
                }, enabled = name.isNotBlank())
            },
            dismissButton = { TextButton({ events.onRenaming(false) }) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }
    if (state.editing && editable && l != null) EditMembersDialog(sources, l, page.members, page.members.filter { it !in members }.mapTo(HashSet()) { it.view.key }, state.error, events, onAddMember = { events.onAddingMember(true) }) { events.onEditing(false) }
    if (state.addingMember && editable && l != null) AddMemberScreen(l) { events.onAddingMember(false) }
    // why: removing members down to one removes the media link, so the page has nothing left to show
    val backNow by rememberUpdatedState(onBack)
    val gone = state.gone
    DisposableEffect(gone) {
        if (gone) backNow()
        onDispose {}
    }
}

/** The values the filters of Recent know this row by: a copy on another member counts for that member's source too. */
private fun RecentItem.facets(): List<FacetValue> = listOf(familyFacet(item.type.feedKind(item.isSeriesMedia(member.kind)))) + (listOf(item) + otherCopies).map { FacetValue(FacetKind.SOURCE, it.source) }.distinct()

/** Whose something is and which source gave it: "Alpha · RSS". */
@Composable
private fun attributed(m: MemberView, extensions: List<InstalledExtension>): String = m.name + " · " + if (m.key.isReference) stringResource(CoreRes.string.media_link_reference) else sourceLabel(m.key.source, extensions)

/** A member's tab: its source and type icons, its name and an error mark when it failed; the masked name and the error mark while the gate blurs the page. */
@Composable
private fun memberSection(m: MemberState, sources: InstalledSources, blurred: Boolean): DetailSection {
    val v = m.view
    return DetailSection(v.tabKey, if (blurred) v.name.masked() else v.name, memberDescription(m, sources.installed.orEmpty(), blurred), "link-tab-member") {
        if (!blurred) MemberIcons(listOf(v.key to v.member.type), sources, 16.dp)
        if (m.error != null) Icon(Icons.Default.Warning, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
    }
}

/** Under the link's actions: which source its copies play from, while there is a choice, and [error], why the last action failed; null when there is neither. */
private fun linkNotice(link: MediaLinkView, members: List<MemberState>, error: String?, extensions: List<InstalledExtension>, onPreferred: (String?) -> Unit): (@Composable () -> Unit)? {
    val choices = members.map { it.view.key }.filter { !it.isReference }.map { it.source }.distinct()
    if (error == null && choices.size < 2) return null
    return {
        Column {
            if (choices.size > 1) PreferenceMenu(choices, link.link.preferredSource, extensions, onPreferred)
            error?.let { Text(stringResource(SubscriptionsRes.string.media_link_failed, it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun PreferenceMenu(sources: List<String>, preferred: String?, extensions: List<InstalledExtension>, onPreferred: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }, Modifier.testTag("link-preference")) {
            Text(preferenceLabel(preferred, extensions), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(open, { open = false }) {
            PreferenceChoices(sources, preferred, extensions) { s ->
                open = false
                onPreferred(s)
            }
        }
    }
}

/** Which member's avatar the link shows: [faces] are the members that have one, [selected] the one it shows now. */
@Composable
private fun AvatarDialog(faces: List<MemberView>, selected: MemberKey?, extensions: List<InstalledExtension>, onPick: (MemberKey) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(SubscriptionsRes.string.media_link_avatar)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            faces.forEach { m ->
                ListItem(
                    headlineContent = { Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("link-avatar").clip(MaterialTheme.shapes.small).selectable(m.key == selected, role = Role.RadioButton) {
                        onDismiss()
                        onPick(m.key)
                    },
                    supportingContent = { Text(sourceLabel(m.key.source, extensions)) },
                    leadingContent = { Avatar(m.name, m.avatar, source = m.key.source) },
                    trailingContent = { RadioButton(m.key == selected, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    },
    confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
)

/** The open member on its own: what it is and on which source, its own Follow and the way to its page, then what it failed with or why it lists nothing. */
private fun LazyGridScope.memberItem(m: MemberState, sources: InstalledSources, blurred: Boolean, layout: GridLayout, events: MediaLinkEvents, onUnfollow: () -> Unit, onOpen: () -> Unit) {
    val v = m.view
    item(key = "link-member", span = { GridItemSpan(maxLineSpan) }, contentType = "link-member") {
        Column(Modifier.padding(horizontal = layout.inset, vertical = Spacing.md).testTag("link-member"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val type = memberTypeLabel(v.key.kind, v.member.type)
            val what = when {
                blurred -> type
                v.key.isReference -> type + " · " + stringResource(CoreRes.string.media_link_reference)
                else -> stringResource(SubscriptionsRes.string.media_link_member_on, type, sourceLabel(v.key.source, sources.installed.orEmpty()))
            }
            Text(what, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!v.key.isReference) {
                val open = if (v.key.kind == SubscriptionKind.CHANNEL) CoreRes.string.channel_open else CoreRes.string.series_open
                DetailActionRow(
                    DetailActions(
                        follow = DetailFollow(v.followed, { follow -> if (follow) events.onFollow(v.key) else onUnfollow() }).takeIf { v.followed || canFollow(v.key.source) },
                        secondary = listOf(DetailAction(stringResource(open), Icons.AutoMirrored.Filled.ArrowForward, onClick = onOpen)),
                    ),
                    Modifier.widthIn(max = Sizes.textMax),
                )
            }
            m.error?.let { e ->
                val failed = if (blurred) stringResource(SubscriptionsRes.string.media_link_member_failed_badge) else stringResource(SubscriptionsRes.string.media_link_member_failed, e)
                Text(failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
                TextButton(events.onRefresh) { Text(stringResource(CoreRes.string.error_try_again)) }
            }
        }
    }
    if (v.key.isReference) {
        item(key = "member-ref", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Outlined.VideoLibrary, stringResource(SubscriptionsRes.string.media_link_reference_note), Modifier.heightIn(max = 320.dp))
        }
    }
}

/**
 * One Continue per series member with history (docs/library.md), labelled in its own terms: "Comic · Ch. 40 · p. 8/20". [members] names whose each
 * is where several show; null in a member's own tab. [blurred], a button says only what kind of thing it opens. While one is [looking] for its entry, no other can.
 */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyGridScope.continueItem(
    continues: List<MemberContinue>,
    members: List<MemberState>?,
    progress: Map<String, HistoryEntry>,
    blurred: Boolean,
    extensions: List<InstalledExtension>,
    layout: GridLayout,
    looking: Boolean,
    onContinue: (MemberContinue) -> Unit,
) {
    if (continues.isEmpty()) return
    item(key = "continue", span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
        Column(Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm)) {
            Text(stringResource(SubscriptionsRes.string.media_link_continue), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(Modifier.padding(top = Spacing.xs).testTag("link-continue"), horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                continues.forEach { c ->
                    val owner = members?.firstOrNull { it.view.key == c.key }?.view.takeUnless { blurred }
                    Column {
                        owner?.let { Text(attributed(it, extensions), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        ContinueButton(c, progress[c.key.source + "/" + c.next.item.itemId], blurred, enabled = c.next.known || !looking) { onContinue(c) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueButton(c: MemberContinue, progress: HistoryEntry?, blurred: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val item = c.next.item
    val type = c.type ?: item.type
    val label = listOfNotNull(
        memberTypeLabel(SubscriptionKind.SERIES, type),
        item.entry.takeUnless { blurred }?.let { entryLabel(Terms.of(type), it.section, it.number) },
        pageProgress(progress).takeUnless { blurred },
    ).joinToString(" · ")
    HeaderButton(if (item.type.readable) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow, label, onClick, HeaderButtonStyle.TONAL, enabled)
}

/** What a member is, in words: its name, its type and its source, and whether it is followed, on no source, or failed to load. [blurred], neither its name nor its source. */
@Composable
private fun memberDescription(m: MemberState, extensions: List<InstalledExtension>, blurred: Boolean = false): String {
    val v = m.view
    val type = memberTypeLabel(v.key.kind, v.member.type)
    val base = when {
        blurred -> type
        v.key.isReference -> listOf(v.name, type, stringResource(CoreRes.string.media_link_reference)).joinToString(", ")
        else -> stringResource(SubscriptionsRes.string.media_link_member_label, v.name, type, sourceLabel(v.key.source, extensions))
    }
    return listOfNotNull(
        base,
        if (!v.followed && !v.key.isReference) stringResource(SubscriptionsRes.string.media_link_not_followed) else null,
        m.error?.let { stringResource(SubscriptionsRes.string.media_link_member_failed_badge) },
    ).joinToString(", ")
}

/**
 * [shown], what the gate and the filters leave of [recent], as the Feed shows items: each copy group once, with its source badge and the other copies' icons
 * and Play on actions. A list that [gate] emptied says why; [loading], a member is still being fetched, so an empty list is not empty yet.
 */
private fun LazyGridScope.recentItems(
    recent: List<RecentItem>,
    shown: List<RecentItem>,
    loading: Boolean,
    gate: ContentGate,
    layout: GridLayout,
    sources: InstalledSources,
    statuses: ItemStatuses,
    events: MediaLinkEvents,
    open: (PlayItem) -> Unit,
) {
    val extensions = sources.installed.orEmpty()
    val icons = sources.extensionIcons
    if (shown.isEmpty() && loading) {
        loadingSkeletons(layout)
    } else if (shown.isEmpty()) {
        item(key = "recent-empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyRoom {
                GateOrEmpty(gate.emptiedBy(recent.map { it.item }), events.onSfwOff) {
                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(SubscriptionsRes.string.media_link_recent_empty), Modifier.heightIn(max = 320.dp))
                }
            }
        }
    } else {
        items(shown, key = { "recent/" + it.item.source + "/" + it.item.itemId }, contentType = { "item" }) { r ->
            val item = r.item
            val play = item.toPlayItem().copy(origin = ItemOrigin.SOURCE)
            val copies = gate.visible(r.otherCopies)
            val also = copies.map { SourceBadge(sourceLabel(it.source, extensions), icons[it.source]) }
            val actions = copies.mapIndexed { i, copy -> ItemAction(stringResource(SubscriptionsRes.string.match_play_on, also[i].name), Icons.Default.PlayArrow) { open(copy.toPlayItem().copy(origin = ItemOrigin.SOURCE)) } }
            val meta = listOfNotNull(creatorLine(play), item.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ")
            MediaEntry(statuses.of(play), events.menu, { open(play) }, layout, meta = meta, actions = actions, source = SourceBadge(sourceLabel(item.source, extensions), icons[item.source], also))
        }
    }
}

/**
 * Edit members: drag a member's grip, or use Move up and Move down, to reorder the tabs; Follow or Unfollow each one; remove one, which
 * removes the media link once one member is left (the page then closes); [onAddMember] opens Add member. The members the gate leaves out,
 * [hidden], are not listed and keep their places in the order.
 */
@Composable
private fun EditMembersDialog(sources: InstalledSources, link: MediaLinkView, states: List<MemberState>, hidden: Set<MemberKey>, error: String?, events: MediaLinkEvents, onAddMember: () -> Unit, onDismiss: () -> Unit) {
    val extensions = sources.installed.orEmpty()
    var removing by remember { mutableStateOf<MemberView?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SubscriptionsRes.string.media_link_edit_members), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("link-edit-list")) {
                error?.let { Text(stringResource(SubscriptionsRes.string.media_link_failed, it), Modifier.padding(bottom = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                val shown = remember(link.members, hidden) { link.members.filter { it.key !in hidden } }
                ReorderableItems(shown, onCommit = { order ->
                    val next = order.iterator()
                    events.onReorder(link.members.map { if (it.key in hidden) it.key else next.next().key })
                }) { m, reorder ->
                    val up = stringResource(SubscriptionsRes.string.source_order_up, m.name)
                    val down = stringResource(SubscriptionsRes.string.source_order_down, m.name)
                    val state = states.firstOrNull { it.view.key == m.key } ?: MemberState(m, loading = false, error = null)
                    val description = memberDescription(state, extensions)
                    Row(
                        Modifier.fillMaxWidth().testTag("link-edit-member").semantics {
                            // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
                            customActions = listOfNotNull(
                                if (reorder.index > 0) {
                                    CustomAccessibilityAction(up) {
                                        reorder.move(-1)
                                        true
                                    }
                                } else {
                                    null
                                },
                                if (reorder.index < reorder.last) {
                                    CustomAccessibilityAction(down) {
                                        reorder.move(1)
                                        true
                                    }
                                } else {
                                    null
                                },
                            )
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DragGrip(reorder)
                        Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar, source = m.key.source) }
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics(mergeDescendants = true) { contentDescription = description }) {
                            Text(m.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                MemberIcons(listOf(m.key to m.member.type), sources, 14.dp)
                                val status = when {
                                    m.key.isReference -> stringResource(CoreRes.string.media_link_reference)
                                    !m.followed && canFollow(m.key.source) -> stringResource(SubscriptionsRes.string.media_link_not_followed)
                                    else -> null
                                }
                                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                            }
                        }
                        if (!m.key.isReference) {
                            if (m.followed) {
                                TextButton({ events.onUnfollow(m.key) }) { Text(stringResource(SubscriptionsRes.string.media_link_unfollow)) }
                            } else if (canFollow(m.key.source)) {
                                TextButton({ events.onFollow(m.key) }) { Text(stringResource(SubscriptionsRes.string.media_link_follow)) }
                            }
                        }
                        IconAction(Icons.Default.LinkOff, stringResource(SubscriptionsRes.string.media_link_unlink), { removing = m })
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } },
        dismissButton = { TextButton(onAddMember, Modifier.testTag("link-add-member")) { Text(stringResource(SubscriptionsRes.string.media_link_add_member)) } },
    )
    removing?.let { m ->
        ConfirmDialog(
            title = stringResource(SubscriptionsRes.string.media_link_unlink_title, m.name),
            text = stringResource(SubscriptionsRes.string.media_link_unlink_body),
            confirmLabel = stringResource(SubscriptionsRes.string.media_link_unlink),
            onConfirm = { events.onUnlink(m.key) },
            onDismiss = { removing = null },
        )
    }
}
