package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Ballot
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isSetUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.recentAtMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.AckToken
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkBucket
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipBarSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipChannelsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FeedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HintTip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedCell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedSlot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneMainOnly
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryRangesText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.justified
import io.gitlab.marcosfariasdev.tyba.sharedui.core.justifiedPlan
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.metaLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneDirective
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rowRule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.showsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.trailingSlotCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.BlockedViewState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorPane
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberFilterTap
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberSavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.shownMedia
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.copyExtras
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_all_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_filtered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_recent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filters_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filters_hint_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_heavy_strip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_heavy_strip_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_caught_up
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_marked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_scope_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_search_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_search_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_show_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_stop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_back
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.SavedWorksViewModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

// why: the next page is asked for this many grid entries before the end, so scrolling rarely reaches the bottom first
private const val LOAD_AHEAD = 40

private const val LOADING_CARDS = 12

/** The narrowest pane whose bar holds the media chips beside the names of the Feed's parts. */
private val OneLineBar = 1000.dp

/** The widest pane, at the normal font size, whose bar has room for no more than two icons after the names of the Feed's parts. */
private val TightBar = 480.dp

/**
 * The Feed destination (docs/ui.md): Recent and the Inbox, and Upcoming, the release calendar beside them, which keeps a state of its own. An item's tap goes
 * to [onOpen], and a copy's Play on to [onPlay].
 */
@Composable
internal fun FeedScreen(onPlay: (PlayItem) -> Unit, onOpenSubscriptions: () -> Unit, modifier: Modifier = Modifier, onSearchSources: (String) -> Unit = {}, onOpen: (PlayItem) -> Unit = onPlay) {
    val viewModel: FeedViewModel = koinViewModel()
    val mode by viewModel.shownMode.collectAsStateWithLifecycle()
    val pending by viewModel.inboxBadge.collectAsStateWithLifecycle(0)
    val nav = LocalShell.current.nav
    SideEffect(nav.upcomingFocus) { if (nav.upcomingFocus != null) viewModel.selectMode(FeedMode.UPCOMING) }
    // why: the lists and Upcoming each draw a bar, so the buttons of the one that comes take over the focus that the other's had
    val focus = remember { ModeFocus() }
    val modes: @Composable () -> Unit = { FeedModeButtons(mode, pending, viewModel::selectMode, focus) }
    val held = rememberSaveableStateHolder()
    if (mode == FeedMode.UPCOMING) {
        held.SaveableStateProvider("upcoming") { UpcomingScreen(onOpen, onOpenSubscriptions, modifier, modes = modes) }
    } else {
        held.SaveableStateProvider("lists") { FeedListsScreen(onPlay, onOpenSubscriptions, onSearchSources, modifier, onOpen = onOpen, modes = modes) }
    }
}

/** Recent and the Inbox: the subscriptions' items by day, filtered by the media chips, the filter editor and the search, beside the Inbox, all [viewModel]'s. Their bar starts with [modes]. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun FeedListsScreen(
    onPlay: (PlayItem) -> Unit,
    onOpenSubscriptions: () -> Unit,
    onSearchSources: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpen: (PlayItem) -> Unit = onPlay,
    // why: the destination's ViewModel again, from the same owner
    viewModel: FeedViewModel = koinViewModel(),
    modes: @Composable () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pending by viewModel.inboxBadge.collectAsStateWithLifecycle(0)
    val failures by viewModel.failures.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val search = rememberBarSearch(viewModel.query, viewModel::search)
    val searching = rememberSearchToggle(search)
    val inbox = state.mode == FeedMode.INBOX
    val saved by viewModel.savedViews.collectAsStateWithLifecycle()
    val views = rememberSavedViewsPicker(saved, viewModel.viewEvents, "feed")
    // why: read only while the Inbox shows; null until its groups load
    val inboxGroups = if (inbox) viewModel.inboxGroups.collectAsStateWithLifecycle(null).value else null
    // why: a highlight's one work is named only while a group shows its name, so the chip tells nothing the content gate masks
    val named = inboxGroups.orEmpty().any { it.visibility == ContentVisibility.SHOW }
    val applied = state.applied.map { if (it is AppliedChoice.Highlight && !named) it.copy(work = null) else it }
    val filter = state.scope
    val pager = viewModel.list
    val zone = remember { systemTimeZone() }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(zone) {
        viewModel.todayChanges(zone).collect { viewModel.onResume() }
    }
    DisposableEffect(viewModel) {
        viewModel.resume()
        onDispose { viewModel.pause() }
    }
    // why: the Dynamic feed and Automatic resolved to a family pick their layout by themselves (docs/ui.md): with groups, the row below the expanded width class and the pane from it
    val expandedWindow = LocalShell.current.window.atLeastExpanded
    val highlighted = state.layout == FeedLayout.HIGHLIGHTS && !inbox && !saved.blocked
    val presented = state.presented
    // why: a type feed picked in Settings fixes the media itself; its chip shows it, and picking any chip goes back to Automatic
    val typedFamily = state.kind.takeIf { it.isFamily }
    val searched = search.query.trim()
    val items = state.items
    val feedEnd = state.end
    val more = state.more
    // why: the Comics feed keeps its own layout, so the Feed's grid of video cards and the comics' grid of covers each stay as the user left them
    val comics = presented == FeedKind.COMICS
    val density = if (comics) state.comicsDensity else state.density
    val subs = state.subscriptions
    val installed = state.installed
    val icons = state.sources.sourceIcons
    val matches = state.matches
    val archiveOffer = state.archiveOffer
    val refreshing = state.running
    val recentScroll = remember { viewModel.scrollPosition(FeedMode.RECENT) }
    val inboxScroll = remember { viewModel.scrollPosition(FeedMode.INBOX) }
    val gridState = rememberLazyGridState(recentScroll.first, recentScroll.second)
    val inboxGridState = rememberLazyGridState(inboxScroll.first, inboxScroll.second)
    // why: held here, so the highlights keep their place while the filter editor takes the pane
    val highlightsList = rememberLazyListState()
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.saveScrollPosition(index, offset, FeedMode.RECENT)
        }
    }
    LaunchedEffect(inboxGridState) {
        snapshotFlow { inboxGridState.firstVisibleItemIndex to inboxGridState.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.saveScrollPosition(index, offset, FeedMode.INBOX)
        }
    }
    var expandedGroups by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // why: held here, since the Inbox is drawn anew after a visit to Recent and when a resize moves it into or out of the panes
    var openInboxCards by rememberSaveable { mutableStateOf(emptyMap<String, Int>()) }
    var olderAsk by rememberSaveable { mutableStateOf<String?>(null) }
    // why: the draft lives in the ViewModel, so the editor stays open with the same edits when a resize swaps the sheet for the pane
    val draft = state.draft
    val filtersOpen = draft != null
    if (inbox) ScrollToTopOnReselect(FeedRoute, inboxGridState) else ScrollToTopOnReselect(FeedRoute, gridState)
    // why: true while the reader sits at the newest items or asked for new ones; then newer items that land scroll into view
    val newestKeys by rememberUpdatedState(listOfNotNull(items?.firstOrNull()?.let { FeedCell.One(it) }, state.workGroups.firstOrNull()?.cells(emptyList())?.first()).map { it.key })
    var followNewest by remember { mutableStateOf(gridState.firstVisibleItemIndex == 0) }
    LaunchedEffect(gridState) {
        // why: the first item's key is read too, so a jump that starts and ends between two frames (scrollToItem) still lands here; items that land
        // above keep the same first item (the grid holds its place by key), so they leave it as it was
        snapshotFlow { gridState.isScrollInProgress to gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.key }.filter { (scrolling, _) -> !scrolling }.collect { (_, first) ->
            // why: under a day's header the newest card is the second item, while in rows of one card the second item is already older
            followNewest = gridState.firstVisibleItemIndex == 0 || first in newestKeys
        }
    }
    val imports = state.imports
    var seenImports by rememberSaveable { mutableIntStateOf(imports) }
    LaunchedEffect(imports) {
        if (imports == seenImports) return@LaunchedEffect
        seenImports = imports
        followNewest = true
        gridState.scrollToItem(0)
    }
    val newest = items?.firstOrNull()?.recentAtMillis(state.recentNow)
    var newestSeen by rememberSaveable(filter.selection, searched) { mutableStateOf<Long?>(null) }
    LaunchedEffect(newest) {
        val seen = newestSeen
        if (newest == null || (seen != null && newest <= seen)) return@LaunchedEffect
        newestSeen = newest
        if (seen != null && followNewest && !gridState.isScrollInProgress) gridState.scrollToItem(0)
    }
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_AHEAD
        }.collect { nearEnd -> if (nearEnd) pager.nearEnd() }
    }
    // why: works whose titles predate a change of titles language reload first when their items come on screen (docs/library.md)
    val onScreen by rememberUpdatedState(items.orEmpty())
    val onScreenWorks by rememberUpdatedState(state.works)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key }.toSet() }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            viewModel.onScreen(onScreenChannels(keys, onScreen, onScreenWorks))
        }
    }

    val shell = LocalShell.current
    // why: a highlight opened the Inbox, so back returns to the highlights it came from
    BackHandler(enabled = inbox && state.highlight != null) { viewModel.selectMode(FeedMode.RECENT) }
    fun refresh(mode: RefreshMode) {
        if (refreshing) return
        followNewest = true
        viewModel.refresh(mode)
    }
    fun refresh() = refresh(RefreshMode.SMART)

    val avatars = remember(subs) { subs.orEmpty().associate { (it.source to it.creatorId) to it.avatar } }
    val followKinds = remember(subs) { subs.orEmpty().associate { (it.source to it.creatorId) to it.kind } }

    // why: a Music shelf's See all grid draws its items like this
    val feedEntry: @Composable (FeedItem, GridLayout) -> Unit = { item, layout ->
        val play = remember(item) { item.toPlayItem() }
        val ui = remember(play, state.statuses) { state.statuses.of(play) }
        val extras = copyExtras(item.source, item.itemId, matches, installed, icons, onPlay)
        val creator = creatorLine(play, extras.copies)
        val open = remember(play, onOpen) { { onOpen(play) } }
        val artist = avatars[item.source to item.creatorId]
        val avatar = remember(artist) { CreatorAvatar(artist) }
        MediaEntry(
            ui,
            viewModel.menu,
            open,
            layout,
            meta = metaLine(creator, item.publishedAtMillis),
            compactMeta = creator,
            actions = extras.actions,
            source = extras.source.takeIf { state.manySources },
            creatorAvatar = avatar,
            copies = extras.copies,
        )
    }
    // why: the editor draws and edits the draft, never the committed selection the list reads
    val staged = if (draft == null) filter else state.selection.withFacets(draft).within(state.choices)
    fun edit(next: FeedFilter) = viewModel.editDraft { it.withFilter(next) }
    // why: a pick the Feed no longer offers still narrows it, so the editor keeps its row to lift it
    val picks = listOf(state.selection, staged.selection)
    val frequencies = UploadFrequency.entries.filter { f -> f in state.frequencies || picks.any { f in it.frequencies || f in it.excludedFrequencies } }
    val narrowing = FeedNarrowing(
        (state.offeredSources + picks.flatMap { (it.sources + it.excludedSources).sorted() }).distinct(),
        installed,
        draft?.hidesWatched ?: state.hideWatched,
        state.hideWatchedInSettings,
        { hide -> viewModel.editDraft { it.withHideWatched(hide) } },
        inbox,
    )
    val showTypes = !state.kind.isFamily
    var tap by rememberFilterTap(filtersOpen)
    // why: staged like the filters beside it; a media chip picked meanwhile can change which of the two layouts the panel sets
    var layoutDraft by remember(filtersOpen, comics, inbox) { mutableStateOf<FeedDensity?>(null) }
    var listWidth by remember { mutableStateOf(0.dp) }
    val applyEditor: () -> Unit = {
        layoutDraft?.let { if (comics) viewModel.setComicsDensity(it) else viewModel.setDensity(it) }
        viewModel.applyDraft()
    }
    val resetEditor: () -> Unit = {
        // why: the Inbox's panel has no layout, and a reset there must not change Recent's unseen
        if (!inbox) layoutDraft = FeedDensity.AUTO
        viewModel.resetDraft()
    }
    // why: the pane that opens narrows the list and moves the icon to the second line, and one icon is what takes the focus back when it closes
    val filterAction = remember {
        movableContentOf<Int, Boolean, () -> Unit> { count, open, toggle ->
            HintTip(Hint.FEED_FILTERS, stringResource(Res.string.feed_filters_hint_title), stringResource(Res.string.feed_filters_hint), enabled = !open) { FeedFilterAction(count, open, toggle) }
        }
    }
    val viewPanel: @Composable ColumnScope.() -> Unit = {
        // why: the Inbox is a list of its own, so the layouts belong to Recent
        val layout = if (inbox) null else FeedLayoutChoice(if (comics) LayoutScreen.FEED_COMICS else LayoutScreen.FEED, layoutDraft ?: density, listWidth) { layoutDraft = it }
        FeedViewPanel(views, layout, applyEditor)
    }
    val editor: @Composable () -> Unit = { FeedFilterPanel(staged, narrowing, tap, showTypes, frequencies, viewModel::inspect, ::edit) }
    val margin = LocalShell.current.window.windowMargin
    // why: only the pane beside the list has edges of its own; alone, the list fills the card the shell draws
    val beside = expandedWindow && (filtersOpen || highlighted)
    val paneShape = if (beside) MaterialTheme.shapes.large else RectangleShape
    val main: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // why: the bar, the chips and the grid sit in the main pane, so their layout follows the pane's own width
            val width = maxWidth
            SideEffect(width) { listWidth = width }
            val scroll = rememberBarScroll(if (searching.open) BarKind.Search else BarKind.Small, FeedRoute)
            // why: the bar holds the media chips while the pane has room for both, and an open search takes their place in it
            val roomy = width >= OneLineBar
            val chipsInBar = roomy && !searching.open
            val fontScale = LocalDensity.current.fontScale
            // why: the names of the Feed's three parts and two icons are what a phone's bar has room for, so what is rarer waits in the overflow
            val tight = width < TightBar * fontScale
            val toggleEditor = { if (filtersOpen) viewModel.cancelDraft() else viewModel.openEditor() }
            val chips: @Composable (Dp) -> Unit = { start ->
                FeedMediaChips(
                    choices = state.mediaChoices,
                    chip = typedFamily?.let { MediaChipState.Single(it) } ?: state.mediaChip,
                    onPickMedia = viewModel::pickMedia,
                    onEdit = toggleEditor,
                    // why: a highlight's scope is a mix of its own, whatever the picks it stands in for
                    shownMedia = if (state.highlight != null && inbox) 0 else state.selection.toFacetSelection().shownMedia,
                    startMargin = start,
                )
            }
            Column(Modifier.fillMaxSize()) {
                val toSources = stringResource(Res.string.feed_search_sources)
                AppBar(
                    stringResource(CoreRes.string.nav_feed),
                    scroll = scroll,
                    lead = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            modes()
                            if (chipsInBar) {
                                Box(Modifier.weight(1f).padding(horizontal = Spacing.lg)) {
                                    if (subs == null) {
                                        ChipBarSkeleton(icon = false)
                                    } else if (subs.isNotEmpty()) {
                                        chips(0.dp)
                                    }
                                }
                            }
                        }
                    },
                    filters = {
                        Column {
                            if (!chipsInBar && subs == null) {
                                ChipBarSkeleton(icon = !roomy, Modifier.fillMaxWidth().padding(horizontal = margin))
                            } else if (!chipsInBar && !subs.isNullOrEmpty()) {
                                // why: an icon button is 48dp around a 24dp icon, so this puts the icon under the last one of the bar
                                Row(Modifier.fillMaxWidth().padding(end = (margin - 12.dp).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { chips(margin) }
                                    if (!roomy) filterAction(applied.size, filtersOpen, toggleEditor)
                                }
                            }
                            if (!subs.isNullOrEmpty()) {
                                FeedActiveFilters(
                                    applied = applied,
                                    installed = installed,
                                    groups = state.choices?.groups.orEmpty(),
                                    subscriptions = subs,
                                    onRemove = viewModel::removeApplied,
                                    onClear = viewModel::clearApplied,
                                    view = views,
                                )
                                SavedViewNotice(views)
                            }
                        }
                    },
                    search = search.spec(
                        stringResource(Res.string.feed_search),
                        trailing = if (searched.isEmpty()) null else ({ IconAction(Icons.Default.TravelExplore, toSources, { onSearchSources(searched) }, tint = MaterialTheme.colorScheme.primary) }),
                        toggle = searching,
                    ),
                ) {
                    // why: first, so no other button moves under a press when a round starts or ends
                    if (refreshing && !tight) BarAction(Icons.Default.Stop, stringResource(Res.string.feed_stop), viewModel::stopRefresh)
                    if (roomy && !subs.isNullOrEmpty()) filterAction(applied.size, filtersOpen, toggleEditor)
                    if (!tight) BarAction(Icons.Outlined.Subscriptions, stringResource(CoreRes.string.nav_subscriptions), onOpenSubscriptions)
                    OverflowAction { close ->
                        if (tight) {
                            OverflowItem(stringResource(CoreRes.string.nav_subscriptions), Icons.Outlined.Subscriptions) {
                                close()
                                onOpenSubscriptions()
                            }
                        }
                        if (refreshing && tight) {
                            OverflowItem(stringResource(Res.string.feed_stop), Icons.Default.Stop) {
                                close()
                                viewModel.stopRefresh()
                            }
                        }
                        // why: a pull refreshes what is due, and a mouse cannot pull; the desktop's shortcut refreshes all
                        if (LocalDesktop.current) {
                            OverflowItem(stringResource(Res.string.feed_refresh), Icons.Default.Refresh, enabled = !refreshing) {
                                close()
                                refresh()
                            }
                        }
                        OverflowItem(stringResource(Res.string.feed_refresh_all), Icons.Default.Refresh, enabled = !refreshing) {
                            close()
                            refresh(RefreshMode.ALL)
                        }
                        // why: Also new belongs to Recent, and a picked media type has none to show or hide
                        if (!inbox && !state.kind.isFamily) {
                            HorizontalDivider()
                            OverflowToggle(stringResource(Res.string.feed_also_new_show), Icons.Outlined.Ballot, state.alsoNew, Modifier.testTag("feed-also-new-switch")) { on ->
                                close()
                                viewModel.showAlsoNew(on)
                            }
                        }
                    }
                }
                RefreshStrips(viewModel.updates, installed) { shell.nav.openSettings(SettingsSection.UPDATES_SMART) }
                FeedRecoveryNotices(failures, subs.orEmpty(), viewModel::refreshSubscription, extensions, device)
                if (archiveOffer && !inbox) {
                    ArchiveBanner(
                        onEnable = viewModel::acceptArchiveOffer,
                        onLater = viewModel::declineArchiveOffer,
                    )
                }
                // why: below the expanded width class only (the pane takes over from it)
                if (highlighted && !expandedWindow) {
                    FeedHighlightsRow(state.highlights, viewModel::openHighlight)
                }
                // why: the highlights' pane ends with this line itself, so it shows here where there is no pane or the editor has it
                if (!inbox && !saved.blocked && state.olderInbox > 0 && !(highlighted && expandedWindow && !filtersOpen)) {
                    OlderInboxLink(state.olderInbox, viewModel::openOlder, Modifier.padding(horizontal = Spacing.sm))
                }
                val inboxBody: @Composable (Dp) -> Unit = { listWidth ->
                    val today by remember(zone) { viewModel.todayChanges(zone) }.collectAsStateWithLifecycle(remember(zone) { viewModel.today(zone) })
                    val inboxSettled by viewModel.inboxSettled.collectAsStateWithLifecycle(searched.isEmpty())
                    val scopeName = inboxScopeName(searched, typedFamily ?: (state.mediaChip as? MediaChipState.Single)?.family, applied, state)
                    RefreshBox(refreshing, ::refresh) {
                        FeedInbox(
                            viewModel.inboxActs,
                            groups = inboxGroups,
                            list = inboxGridState,
                            width = listWidth,
                            scope = scopeName,
                            settled = inboxSettled,
                            state,
                            today,
                            zone,
                            onOpen,
                            opened = openInboxCards,
                            onShow = { id, shown -> openInboxCards = if (shown == null) openInboxCards - id else openInboxCards + (id to shown) },
                            ask = olderAsk,
                            onAsk = { olderAsk = it },
                        ) {
                            // why: the badge counts every pending group, so an empty list with a count above zero is the search's or the filters' doing
                            when {
                                subs != null && subs.isEmpty() ->
                                    FeedFirstRun(hasSources = state.installed.isNotEmpty())

                                pending > 0 && searched.isNotEmpty() ->
                                    EmptyState(Icons.Default.Search, stringResource(Res.string.feed_search_empty, searched))

                                // why: a highlight opens on what it held, so an empty scope is one the user got through
                                pending > 0 && state.highlight != null ->
                                    EmptyState(Icons.Default.DoneAll, stringResource(Res.string.feed_inbox_caught_up), actionLabel = stringResource(CoreRes.string.filter_clear), onAction = viewModel::clearFilters)

                                pending > 0 ->
                                    EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(CoreRes.string.filter_clear), onAction = viewModel::clearFilters)

                                else -> GateOrEmpty(rememberHiddenBy(StoredList.Inbox, viewModel::hiddenBy), { viewModel.turnSfwOff() }) {
                                    EmptyState(Icons.Default.DoneAll, stringResource(Res.string.feed_inbox_caught_up))
                                }
                            }
                        }
                    }
                }
                val recentBody: @Composable (Dp) -> Unit = { gridWidth ->
                    RefreshBox(refreshing, ::refresh) {
                        val current = items
                        val cards = comics && !density.list
                        val layout = if (cards) comicsGridLayout(density, gridWidth) else gridLayout(density, gridWidth)
                        // why: the gate is asked about the rows the pager reads (the kind's types included), not the saved picks, or a hidden kind reads as "nothing new"
                        val feedList = StoredList.Feed(state.listFilter, state.limit, searched)
                        // why: a search or a view's channel narrows to a list of results, so the shelves give way to the grid while either is set
                        // why: the shelves are read off the pager's pages, so the Feed's filters apply to them as to the grid
                        // why: cards the content gate hides are dropped here, so a shelf of only hidden cards leaves no header and all-empty shelves fall to the empty state
                        val shelves = state.shelves.takeIf { presented == FeedKind.MUSIC && searched.isEmpty() && state.channel == null && !subs.isNullOrEmpty() }.orEmpty().withoutHiddenCards()
                        val open = shelves.firstOrNull { it.shelf == state.shelf }
                        BackHandler(enabled = open != null) { viewModel.openShelf(null) }
                        if (open != null) {
                            MediaGrid(layout, gridState, margin) {
                                sectionHeader("shelf/${open.shelf}", layout, trailing = { TextButton({ viewModel.openShelf(null) }, Modifier.testTag("music-back")) { Text(stringResource(Res.string.music_shelf_back)) } }) { stringResource(open.shelf.label) }
                                items(open.items, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item -> feedEntry(item, layout) }
                                pagedTail(pager, more, feedEnd, 1 + open.items.size, layout, shape = presented.loadShape())
                            }
                        } else if (shelves.isNotEmpty()) {
                            MusicShelves(shelves, state.statuses, margin, pager, onPlay, viewModel::openShelf, onOpenArtist = { artist ->
                                shell.nav.openChannel(ChannelRoute(artist.source, artist.creatorId, artist.name, artist.avatar))
                            })
                        } else {
                            when (feedView(current, subs, state.narrowed || searched.isNotEmpty(), state.hideWatched)) {
                                FeedView.LOADING -> {
                                    val skeletonShown = rememberSkeletonDelay()
                                    val kind = presented
                                    when {
                                        kind == FeedKind.MUSIC && searched.isEmpty() && state.channel == null ->
                                            if (skeletonShown.value) MusicShelvesSkeleton(Modifier.fillMaxSize())

                                        kind == FeedKind.MUSIC -> MediaGrid(layout, margin = margin) {
                                            loadingSkeletons(layout, shape = kind.loadShape(), delay = skeletonShown)
                                        }

                                        kind == FeedKind.COMICS && cards -> MediaGrid(layout, margin = margin) {
                                            items(12, key = { "skeleton$it" }, contentType = { "skeleton" }) { if (skeletonShown.value) ComicWorkCardSkeleton() }
                                        }

                                        kind == FeedKind.COMICS -> MediaGrid(layout, margin = margin) {
                                            loadingSkeletons(layout, shape = kind.loadShape(), delay = skeletonShown)
                                        }

                                        // why: groups are only known once items arrive and most cells of the grid are plain media cards, so it loads with them
                                        else -> {
                                            val shape = kind.loadShape()
                                            val rowWidth = gridWidth - margin * 2
                                            val plan = if (layout.justified) justifiedPlan(List(LOADING_CARDS) { shape.aspect }, rowWidth, rowRule(layout, rowWidth, LocalCompactWindow.current, LocalDensity.current.fontScale)) else null
                                            MediaGrid(layout, margin = margin, plan = plan) {
                                                loadingSkeletons(layout, LOADING_CARDS, shape, delay = skeletonShown, plan = plan)
                                            }
                                        }
                                    }
                                }

                                FeedView.NO_SUBSCRIPTIONS ->
                                    FeedFirstRun(hasSources = state.installed.isNotEmpty())

                                FeedView.FILTERED_EMPTY -> GateOrEmpty(rememberHiddenBy(feedList, viewModel::hiddenBy), { viewModel.turnSfwOff() }) {
                                    if (searched.isNotEmpty()) {
                                        EmptyState(Icons.Default.Search, stringResource(Res.string.feed_search_empty, searched), actionLabel = stringResource(Res.string.feed_search_sources), onAction = { onSearchSources(searched) })
                                    } else {
                                        EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(CoreRes.string.filter_clear), onAction = viewModel::clearFilters)
                                    }
                                }

                                FeedView.ALL_WATCHED ->
                                    EmptyState(Icons.Default.VisibilityOff, stringResource(Res.string.feed_empty_all_watched), actionLabel = stringResource(Res.string.feed_show_watched), onAction = { viewModel.hideWatched(false) })

                                FeedView.NO_ITEMS -> GateOrEmpty(rememberHiddenBy(feedList, viewModel::hiddenBy), { viewModel.turnSfwOff() }) {
                                    EmptyState(
                                        if (comics) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Subscriptions,
                                        if (comics) stringResource(Res.string.feed_empty_comics) else pluralStringResource(Res.plurals.feed_empty_recent, state.window.days, state.window.days),
                                        actionLabel = stringResource(Res.string.feed_refresh),
                                        onAction = ::refresh,
                                    )
                                }

                                FeedView.ITEMS -> if (current != null) {
                                    val today by remember(zone) { viewModel.todayChanges(zone) }.collectAsStateWithLifecycle(remember(zone) { viewModel.today(zone) })
                                    if (cards) {
                                        val works = state.works
                                        val saved by koinViewModel<SavedWorksViewModel>().bySeries.collectAsStateWithLifecycle()
                                        // why: with more pages to come the grid stays, so its tail asks for them; only a feed read to its end with no chapter says so
                                        if (works.isEmpty() && !more) {
                                            EmptyState(Icons.AutoMirrored.Outlined.MenuBook, stringResource(Res.string.feed_empty_comics), actionLabel = stringResource(Res.string.feed_refresh), onAction = ::refresh)
                                        } else {
                                            MediaGrid(layout, gridState, margin) {
                                                comicWorkCards(works, saved, onOpen = { w -> shell.nav.openWork(w, subs?.firstOrNull { it.source == w.key.source && it.creatorId == w.key.creatorId }) }, onContinue = { onPlay(it.toPlayItem()) })
                                                pagedTail(pager, more, feedEnd, works.size, layout, shape = CardShape.PORTRAIT)
                                            }
                                        }
                                    } else {
                                        val itemCard: @Composable (FeedItem, JustifiedCell?) -> Unit = { item, place ->
                                            val play = remember(item) { item.toPlayItem() }
                                            val followed = item.source to item.creatorId
                                            val series = item.isSeriesMedia(followKinds[followed])
                                            // why: the Comics feed's rows and a series' entries draw the work's cover; a tap and the menu act on the entry as it is, so what they store keeps its own thumbnail
                                            val cover = when {
                                                comics -> avatars[followed]
                                                series -> state.art.poster(item.source, item.entry?.seriesId ?: item.creatorId)
                                                else -> null
                                            }
                                            val ui = remember(play, state.statuses) { state.statuses.of(play) }
                                            val extras = copyExtras(item.source, item.itemId, matches, installed, icons, onPlay)
                                            val creator = creatorLine(play, extras.copies)
                                            val open = remember(play, onOpen) { { onOpen(play) } }
                                            val avatar = remember(avatars[followed]) { CreatorAvatar(avatars[followed]) }
                                            val shape = item.cardShape(series)
                                            val badge = badgeFamily(item, series, presented)?.let { stringResource(it.itemLabel) }
                                            MediaEntry(
                                                ui,
                                                viewModel.menu,
                                                open,
                                                layout,
                                                meta = metaLine(if (comics) item.entry?.seriesTitle ?: creator else creator, item.publishedAtMillis),
                                                compactMeta = creator,
                                                actions = extras.actions,
                                                source = extras.source.takeIf { state.manySources },
                                                creatorAvatar = if (comics) null else avatar,
                                                badge = badge,
                                                shape = shape,
                                                art = cover,
                                                copies = extras.copies,
                                                cell = place,
                                            )
                                        }
                                        if (comics) {
                                            val days = remember(current, today, state.recentNow) { groupByDay(current, today, zone) { it.recentAtMillis(state.recentNow) } }
                                            MediaGrid(layout, gridState, margin) {
                                                days.forEach { (day, dayItems) ->
                                                    sectionHeader("day/$day", layout) { dayLabel(day) }
                                                    items(dayItems, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item -> itemCard(item, null) }
                                                }
                                                pagedTail(pager, more, feedEnd, days.sumOf { 1 + it.second.size }, layout, shape = CardShape.PORTRAIT)
                                            }
                                        } else {
                                            val buckets = state.workGroups
                                            val days = remember(buckets, today, state.recentNow) { groupByDay(buckets, today, zone) { bucket -> bucket.entries.first().recentAtMillis(state.recentNow) } }
                                            val sections = remember(days, expandedGroups) { days.map { (day, shown) -> day to shown.flatMap { it.cells(expandedGroups) } } }
                                            val cellCard: @Composable (FeedCell, JustifiedCell?) -> Unit = { cell, place ->
                                                when (cell) {
                                                    is FeedCell.One -> itemCard(cell.item, place)

                                                    is FeedCell.Many -> {
                                                        val entries = cell.bucket.entries
                                                        val first = entries.first()
                                                        val firstPlay = remember(first) { first.toPlayItem() }
                                                        val firstUi = remember(firstPlay, state.statuses) { state.statuses.of(firstPlay) }
                                                        val terms = Terms.of(first.type)
                                                        val term = stringResource(terms.entry.titleRes())
                                                        val seriesId = first.entry?.seriesId.orEmpty()
                                                        val groupMenu = remember(viewModel.menu, entries) {
                                                            ItemMenuEvents(
                                                                offered = { _, ctx -> viewModel.menu.offered(firstPlay, ctx) },
                                                                offeredNow = { _, ctx -> viewModel.menu.offeredNow(firstPlay, ctx) },
                                                                perform = { _, offer ->
                                                                    var feedback: ItemFeedback? = null
                                                                    // why: the menu offers what the first entry has not got, which says nothing of the format of a stopped one
                                                                    val each = if (offer is ItemOffer.Download) offer.copy(keepsFormat = true) else offer
                                                                    for (entry in entries) feedback = viewModel.menu.perform(entry.toPlayItem(), each) ?: feedback
                                                                    feedback
                                                                },
                                                                markUnwatched = viewModel.menu.markUnwatched,
                                                            )
                                                        }
                                                        WorkGroupCard(
                                                            WorkGroupUi(
                                                                key = cell.key,
                                                                title = first.entry?.seriesTitle?.takeIf { it.isNotBlank() } ?: first.title,
                                                                contentType = first.type,
                                                                primary = firstUi,
                                                                countLine = entryCountText(terms.entry, entries.size),
                                                                numbersLine = entryRangesText(terms, entries.map { it.entry?.number }),
                                                                expandLabel = stringResource(CoreRes.string.entries_show, term),
                                                                collapseLabel = stringResource(CoreRes.string.entries_hide, term),
                                                                poster = state.art.poster(first.source, seriesId),
                                                                cover = state.art.cover(first.source, seriesId),
                                                            ),
                                                            groupMenu,
                                                            layout,
                                                            { onPlay(entries.minWith(feedReadingOrder).toPlayItem()) },
                                                            cell.key in expandedGroups,
                                                            { expandedGroups = if (cell.key in expandedGroups) expandedGroups - cell.key else expandedGroups + cell.key },
                                                            cell = place,
                                                        )
                                                    }
                                                }
                                            }
                                            // why: the tail matches the first load's shape for the same kind
                                            val tailShape = presented.loadShape()
                                            if (layout.justified) {
                                                val feedCells = remember(sections) { sections.flatMap { it.second } }
                                                val dayStarts = remember(sections) { sections.runningFold(0) { at, (_, shown) -> at + shown.size }.zip(sections) { at, (day, _) -> at to day }.toMap() }
                                                val slots = if (showsSlots(more, feedEnd)) trailingSlotCount(layout) else 0
                                                val compactWindow = LocalCompactWindow.current
                                                val fontScale = LocalDensity.current.fontScale
                                                val rowWidth = gridWidth - margin * 2
                                                // why: a layout is a new object at every recomposition, so the plan is kept by the rule read from it
                                                val rule = rowRule(layout, rowWidth, compactWindow, fontScale)
                                                val plan = remember(feedCells, followKinds, dayStarts, slots, tailShape, rowWidth, rule) {
                                                    // why: the tail's slots are cells too, so they complete the last row the way the next page's cards will
                                                    justifiedPlan(feedCells.map { it.shape(followKinds).aspect } + List(slots) { tailShape.aspect }, rowWidth, rule, dayStarts.keys)
                                                }
                                                MediaGrid(layout, gridState, margin, plan) {
                                                    itemsIndexed(feedCells, key = { _, cell -> cell.key }, span = { i, _ -> GridItemSpan(plan.span(maxLineSpan, i)) }, contentType = { _, _ -> "item" }) { i, cell ->
                                                        JustifiedSlot(plan.cells[i], dayStarts[i]?.let { dayLabel(it) }) { cellCard(cell, plan.cells[i]) }
                                                    }
                                                    pagedTail(pager, more, feedEnd, feedCells.size, layout, tailShape, plan = plan)
                                                }
                                            } else {
                                                MediaGrid(layout, gridState, margin) {
                                                    sections.forEach { (day, shown) ->
                                                        sectionHeader("day/$day", layout) { dayLabel(day) }
                                                        items(shown, key = { it.key }, contentType = { "item" }) { cell -> cellCard(cell, null) }
                                                    }
                                                    pagedTail(pager, more, feedEnd, sections.sumOf { 1 + it.second.size }, layout, tailShape)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // why: only the list moves the bar; a side pane scrolling it away would change the pane's own height under the scroll
                Box(Modifier.fillMaxSize().barScroll(scroll)) {
                    when {
                        saved.blocked -> BlockedViewState(views)
                        inbox -> inboxBody(width)
                        else -> recentBody(width)
                    }
                }
            }
        }
    }
    // why: the highlights show as Material's supporting pane from the expanded width class, resized on the same anchors as every side pane; the scaffold
    // stays when the groups come and go, while the filter panel takes the side pane and in a narrower window, so the list keeps its state
    SidePaneScaffold(
        paneDirective(shell.window, partitions = if (expandedWindow) 2 else 1, spacer = Spacing.sm),
        if (beside) SidePaneBeside else SidePaneMainOnly,
        "feed-grid",
        if (filtersOpen) "feed-filter-pane" else "feed-highlights-pane",
        modifier.fillMaxSize().background(if (beside) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface).testTag("feed-main-pane"),
        main = { Surface(Modifier.fillMaxSize(), shape = paneShape, content = main) },
        side = {
            if (filtersOpen) {
                FilterEditorPane(
                    "feed",
                    tap,
                    { tap = it },
                    onApply = applyEditor,
                    onReset = resetEditor,
                    onCancel = viewModel::cancelDraft,
                    margin = PaddingValues(),
                    shape = paneShape,
                    intro = viewPanel,
                ) { editor() }
            } else {
                Surface(Modifier.fillMaxSize(), shape = paneShape) {
                    FeedHighlightsPane(
                        state.highlights,
                        viewModel::openHighlight,
                        onOpenInbox = viewModel::openOlder,
                        onHide = { viewModel.showAlsoNew(false) },
                        older = state.olderInbox,
                        list = highlightsList,
                    )
                }
            }
        },
    )
    SavedViewsDialogs(views)
    if (!expandedWindow && filtersOpen) {
        FilterEditorSheet(
            "feed",
            tap,
            { tap = it },
            onApply = applyEditor,
            onReset = resetEditor,
            onCancel = viewModel::cancelDraft,
            intro = viewPanel,
        ) { editor() }
    }
    state.inspecting?.let { target ->
        val tag = target.toScopeTag()
        val excluded = staged.tagState(tag) == TagState.EXCLUDED
        val titleOverride = when (target) {
            is ChipInspect.Frequency -> stringResource(target.frequency.label)
            else -> null
        }
        ChipChannelsDialog(
            grouped = state.grouped,
            categoriesOf = state.categoriesOf,
            target = target,
            onDismiss = { viewModel.inspect(null) },
            onManage = { shell.nav.openGroups(it) },
            excluded = excluded,
            onSetExcluded = { exclude ->
                val next = staged.withTag(tag, if (exclude) TagState.EXCLUDED else TagState.INCLUDED)
                // why: from the open editor the change is one more staged edit
                if (filtersOpen) edit(next) else viewModel.select(next)
            },
            typesOf = state.typesOf,
            frequenciesOf = state.frequenciesOf,
            titleOverride = titleOverride,
        )
    }
}

/** What narrows the Inbox now, as the chips name it, for the acts that reach only what it lists; null when nothing does. */
@Composable
private fun inboxScopeName(searched: String, family: FeedKind?, applied: List<AppliedChoice>, state: FeedUiState): String? {
    val query = if (searched.isEmpty()) null else stringResource(Res.string.feed_inbox_scope_search, searched)
    // why: a highlight's own chip names its scope, also when the scope is a whole family
    val media = if (state.highlight == null) family?.let { stringResource(it.label) } else null
    val picks = appliedLabels(applied, state.installed, state.choices?.groups.orEmpty(), state.subscriptions.orEmpty())
    return (listOfNotNull(query, media) + picks).joinToString(", ").ifEmpty { null }
}

/** What [FeedInbox]'s "older than" question is about when it is every listed group, not one group's id. */
private const val EVERY_GROUP = ""

/** The kind the Inbox's notices go by, so the undo of the latest act replaces the one before. */
private const val INBOX_NOTICE = "inbox"

/**
 * The Inbox with its [acts], the ones on the whole list only once it is [settled]: each tells how many entries it marked seen, with an undo. [opened] holds how many entries each opened card lists; [ask] is what
 * the "older than" question is open for: a group's id, [EVERY_GROUP] or null while it is closed.
 */
@Composable
private fun FeedInbox(
    acts: InboxActs,
    groups: List<InboxGroup>?,
    list: LazyGridState,
    width: Dp,
    scope: String?,
    settled: Boolean,
    state: FeedUiState,
    today: LocalDate,
    zone: TimeZone,
    onPlay: (PlayItem) -> Unit,
    opened: Map<String, Int>,
    onShow: (id: String, shown: Int?) -> Unit,
    ask: String?,
    onAsk: (String?) -> Unit,
    empty: @Composable () -> Unit,
) {
    val notices = LocalNotices.current
    val marked: suspend (AckToken) -> Unit = { token ->
        // why: a refresh or another device can settle the entries first, and then there is nothing to undo
        if (token.entries > 0) {
            notices.showLatest(INBOX_NOTICE, getPluralString(Res.plurals.feed_inbox_marked, token.entries, token.entries), getString(CoreRes.string.player_undo)) { acts.undo(token) }
        }
    }
    fun open(event: InboxEvent) {
        acts.opened(event)
        onPlay(event.toPlayItem())
    }
    InboxList(
        groups = groups,
        state = list,
        width = width,
        opened = opened,
        onShow = onShow,
        scope = scope,
        settled = settled,
        events = InboxEvents(
            onOpen = ::open,
            onSeen = { acts.markSeen(it, marked) },
            onGroupSeen = { acts.markGroupsSeen(setOf(it.key), done = marked) },
            onOlder = { onAsk(it?.key?.id ?: EVERY_GROUP) },
            onAllSeen = { acts.markGroupsSeen(groups.orEmpty().mapTo(HashSet()) { it.key }, done = marked) },
        ),
        entries = acts::entries,
        subscriptions = state.subscriptions.orEmpty(),
        art = state.art,
        today = today,
        zone = zone,
        empty = empty,
    )
    val asked = if (ask == null) null else groups?.filter { ask == EVERY_GROUP || it.key.id == ask }
    val close by rememberUpdatedState { onAsk(null) }
    // why: a refresh or another device can settle what the question was about; left open, it would come back with the group
    val answered = asked?.isEmpty() == true
    SideEffect(answered) { if (answered) close() }
    if (!asked.isNullOrEmpty()) {
        val title = if (ask == EVERY_GROUP) null else asked.first().let { if (it.visibility == ContentVisibility.SHOW) it.title else it.title.masked() }
        OlderThanDialog(
            title ?: scope,
            asked.minOf { it.oldestPendingAtMillis },
            today,
            zone,
            onPick = { cutoff -> acts.markGroupsSeen(asked.mapTo(HashSet()) { it.key }, cutoff, marked) },
            onDismiss = close,
        )
    }
}

private fun ChipInspect.toScopeTag(): ScopeTag = when (this) {
    is ChipInspect.UserGroup -> ScopeTag.Group(group.id)
    is ChipInspect.AutoCategory -> ScopeTag.Category(category)
    is ChipInspect.Type -> ScopeTag.Type(type)
    ChipInspect.Series -> ScopeTag.Series
    is ChipInspect.Frequency -> ScopeTag.Frequency(frequency)
}

@Composable
internal fun FeedRecoveryNotices(
    failures: Map<SubKey, Throwable>,
    subs: List<Subscription>,
    onRetry: (String, String) -> Unit,
    extensions: ExtensionRepository,
    device: DeviceState,
) {
    val shown = failures.filterValues { diagnoseSourceError(it) != SourceErrorKind.OTHER }
    if (shown.isEmpty()) return
    val gate = LocalContentGate.current
    Column(
        Modifier.fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        // why: one page sets up what is missing for every channel of the source, so it is said once
        val (setup, failed) = shown.entries.partition { diagnoseSourceError(it.value).isSetUp }
        for ((key, cause) in setup.distinctBy { it.key.source to diagnoseSourceError(it.value) }) {
            Surface(Modifier.fillMaxWidth().testTag("feed-setup-${key.source}"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                SourceRecovery(cause, { onRetry(key.source, key.creatorId) }, extensions, device)
            }
        }
        val named = failed.map { it to subs.firstOrNull { sub -> sub.key == it.key } }
        val left = named.filter { (_, sub) -> sub == null || gate.visibility(sub) != ContentVisibility.HIDE }
        for ((failure, sub) in left) {
            val (key, cause) = failure
            Surface(
                Modifier.fillMaxWidth().testTag("feed-recovery-${key.source}/${key.creatorId}"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.fillMaxWidth().padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(sub?.let { gate.drawn(it).name } ?: key.creatorId, style = MaterialTheme.typography.titleSmall)
                    SourceRecovery(cause, { onRetry(key.source, key.creatorId) }, extensions, device)
                }
            }
        }
        LeftOutNote(named.size - left.size)
    }
}

@Composable
private fun RefreshStrips(state: StateFlow<UpdatesState>, installed: List<InstalledExtension>, onOpenHeavy: () -> Unit) {
    val updates by state.collectAsStateWithLifecycle()
    HeavyLoadStrip(updates.heavy, installed, onOpenHeavy)
    updates.progress?.takeIf { updates.running && it.total > 0 }?.let { p ->
        Column(Modifier.fillMaxWidth().testTag("feed-progress")) {
            LinearWavyProgressIndicator(progress = { p.done.toFloat() / p.total }, Modifier.fillMaxWidth())
            Text(
                stringResource(Res.string.feed_progress, p.done, p.total),
                Modifier.align(Alignment.End).padding(horizontal = Spacing.gutter),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// why: a quiet line, not a banner: heavy load is the app pacing itself, nothing for the user to fix
@Composable
private fun HeavyLoadStrip(heavy: Map<String, RefreshProgress>, installed: List<InstalledExtension>, onOpen: () -> Unit) {
    val (source, p) = heavy.entries.maxByOrNull { it.value.total }?.toPair() ?: return
    Text(
        stringResource(Res.string.feed_heavy_strip, sourceLabel(source, installed), count(p.done), count(p.total)),
        Modifier.fillMaxWidth().testTag("feed-heavy-strip")
            .clickable(onClickLabel = stringResource(Res.string.feed_heavy_strip_open), role = Role.Button, onClick = onOpen)
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The one-time archive offer, as an inline banner that never stretches across a wide window. */
@Composable
private fun ArchiveBanner(onEnable: () -> Unit, onLater: () -> Unit) {
    Surface(
        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.bannerMax).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.sm, bottom = Spacing.sm)) {
            Icon(Icons.Outlined.Inventory2, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = Spacing.md)) {
                Text(stringResource(Res.string.dlmenu_card_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(Res.string.dlmenu_card_body),
                    Modifier.padding(top = Spacing.xs, end = Spacing.sm),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.align(Alignment.End).padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton(onLater) { Text(stringResource(Res.string.dlmenu_card_later)) }
                    FilledTonalButton(onEnable) { Text(stringResource(Res.string.dlmenu_card_on)) }
                }
            }
        }
    }
}

/** Why the gate emptied the stored rows of [list] (the ViewModel's [hiddenBy]), live; read only where the empty state asks. */
@Composable
private fun rememberHiddenBy(list: StoredList, hiddenBy: (StoredList) -> Flow<HiddenBy?>): HiddenBy? = remember(list) { hiddenBy(list) }.collectAsStateWithLifecycle(null).value

/** One card of Recent's mixed grid: an entry on its own or the group of a work's entries. */
private sealed interface FeedCell {
    val key: String

    /** The artwork's shape, given what each followed creator is ([followKinds]). */
    fun shape(followKinds: Map<Pair<String, String>, SubscriptionKind>): CardShape

    data class One(val item: FeedItem) : FeedCell {
        override val key: String get() = "${item.source}/${item.itemId}"

        override fun shape(followKinds: Map<Pair<String, String>, SubscriptionKind>): CardShape = item.cardShape(item.isSeriesMedia(followKinds[item.source to item.creatorId]))
    }

    data class Many(val bucket: WorkBucket.Group<FeedItem>) : FeedCell {
        override val key: String get() = feedGroupKey(bucket)

        override fun shape(followKinds: Map<Pair<String, String>, SubscriptionKind>): CardShape = cardShape(bucket.entries.first().type, ItemKind.SERIES)
    }
}

/** The cards of this bucket: a group whose key is [expanded] shows its entries after its own card. */
private fun WorkBucket<FeedItem>.cells(expanded: List<String>): List<FeedCell> = when (this) {
    is WorkBucket.Single -> listOf(FeedCell.One(item))
    is WorkBucket.Group -> listOf(FeedCell.Many(this)) + if (feedGroupKey(this) in expanded) entries.map { FeedCell.One(it) } else emptyList()
}

private fun FeedItem.cardShape(series: Boolean): CardShape = cardShape(type, if (series) ItemKind.SERIES else itemKind)

/** The family a card in a list of [presented] names on its artwork; null for a plain video, and where the whole list is one family. */
internal fun badgeFamily(item: FeedItem, series: Boolean, presented: FeedKind): FeedKind? = item.type.feedKind(series).takeIf { it != FeedKind.VIDEOS && !presented.isFamily }

private fun feedGroupKey(bucket: WorkBucket.Group<FeedItem>): String = bucket.entries.first().let { "group/${it.source}/${it.itemId}" }

private val feedReadingOrder: Comparator<FeedItem> = compareBy<FeedItem>(
    { it.entry?.section ?: Int.MAX_VALUE },
    { it.entry?.number ?: Double.MAX_VALUE },
    { it.publishedAtMillis ?: Long.MAX_VALUE },
    { it.itemId },
)

/** The card shape the grid of [this] layout loads and pages with (docs/ui.md): the shape of the family's own cards, landscape for the mixed grid. */
private fun FeedKind.loadShape(): CardShape = types.firstOrNull()?.let { cardShape(it) } ?: if (series) CardShape.PORTRAIT else CardShape.LANDSCAPE
