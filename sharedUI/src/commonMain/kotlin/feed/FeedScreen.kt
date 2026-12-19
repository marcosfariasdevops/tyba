package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkBucket
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipBarSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipChannelsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FeedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneMainOnly
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryRangesText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.metaLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.copyExtras
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_clear_filters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_all_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_filtered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_items
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_subs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_open_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_sources_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_heavy_strip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_heavy_strip_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_search_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_search_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_show_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_stop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.music_shelf_back
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categorySegment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_included
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_audiobook
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_book
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_comic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_live
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_podcast
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_video
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

// why: the next page is asked for this many grid entries before the end, so scrolling rarely reaches the bottom first
private const val LOAD_AHEAD = 40

/**
 * The Feed destination (docs/ui.md): the subscriptions' items by day, filtered by the scope bar and the search, all [viewModel]'s; an item's tap
 * and a copy's Play on go to [onPlay].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun FeedScreen(onPlay: (PlayItem) -> Unit, onOpenSubscriptions: () -> Unit, modifier: Modifier = Modifier, onSearchSources: (String) -> Unit = {}, viewModel: FeedViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val failures by viewModel.failures.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val search = rememberBarSearch(viewModel.query, viewModel::search)
    val filter = state.scope
    val pager = viewModel.list
    DisposableEffect(viewModel) {
        viewModel.resume()
        onDispose { viewModel.pause() }
    }
    // why: the Dynamic feed and Automatic resolved to a family pick their layout by themselves (docs/ui.md): with groups, the row below the expanded width class and the pane from it
    val expandedWindow = LocalShell.current.window.atLeastExpanded
    val highlighted = state.layout == FeedLayout.HIGHLIGHTS
    val alsoNew = state.alsoNew
    val searched = search.query.trim()
    val items = state.items
    val feedEnd = state.end
    val more = state.more
    // why: the Comics feed keeps its own layout, so the Feed's grid of video cards and the comics' grid of covers each stay as the user left them;
    // a highlight pick switches its cards to the plain grid of those subscriptions' items, as Dynamic's pick does
    val comics = state.effective == FeedKind.COMICS && state.highlight == null
    val density = if (comics) state.comicsDensity else state.density
    val subs = state.subscriptions
    val installed = state.installed
    val icons = state.sources.sourceIcons
    val matches = state.matches
    val archiveOffer = state.archiveOffer
    val refreshing = state.running
    val gridState = rememberLazyGridState()
    var expandedGroups by rememberSaveable { mutableStateOf(emptyList<String>()) }
    ScrollToTopOnReselect(FeedRoute, gridState)
    // why: true while the reader sits at the newest items or asked for new ones; then newer items that land scroll into view
    var followNewest by remember { mutableStateOf(gridState.firstVisibleItemIndex == 0) }
    LaunchedEffect(gridState) {
        // why: the first item's key is read too, so a jump that starts and ends between two frames (scrollToItem) still lands here; items that land
        // above keep the same first item (the grid holds its place by key), so they leave it as it was
        snapshotFlow { gridState.isScrollInProgress to gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.key }.filter { (scrolling, _) -> !scrolling }.collect {
            followNewest = gridState.firstVisibleItemIndex <= gridState.layoutInfo.maxSpan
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
    val newest = items?.firstOrNull()?.let { it.publishedAtMillis ?: it.fetchedAtMillis }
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
    fun refresh(mode: RefreshMode) {
        if (refreshing) return
        followNewest = true
        viewModel.refresh(mode)
    }
    fun refresh() = refresh(RefreshMode.SMART)

    val avatars = remember(subs) { subs.orEmpty().associate { (it.source to it.creatorId) to it.avatar } }

    // why: a Music shelf's See all grid draws its items like this
    val feedEntry: @Composable (ItemRow, Long?, GridLayout) -> Unit = { item, publishedAtMillis, layout ->
        val play = remember(item) { item.toPlayItem() }
        val ui = remember(play, state.statuses) { state.statuses.of(play) }
        val extras = copyExtras(item.source, item.itemId, matches, installed, icons, onPlay)
        val creator = creatorLine(play, extras.copies)
        val open = remember(play, onPlay) { { onPlay(play) } }
        val creatorKey = item.creatorId?.let { item.source to it }
        val avatar = remember(avatars[creatorKey]) { CreatorAvatar(avatars[creatorKey]) }
        MediaEntry(
            ui,
            viewModel.menu,
            open,
            layout,
            meta = metaLine(creator, publishedAtMillis),
            compactMeta = creator,
            actions = extras.actions,
            source = extras.source,
            creatorAvatar = avatar,
            copies = extras.copies,
        )
    }
    val strip = remember(items, avatars) { stripChannels(items.orEmpty(), avatars) }
    val channelFilter = state.channel
    val margin = LocalShell.current.window.windowMargin
    BoxWithConstraints(modifier.fillMaxSize().testTag("feed-main-pane")) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Search)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            val toSources = stringResource(Res.string.feed_search_sources)
            AppBar(
                stringResource(CoreRes.string.nav_feed),
                scroll = scroll,
                filters = {
                    Column {
                        if (state.kinds.isNotEmpty()) {
                            FeedKindSwitcher(state.kinds, state.kind, state.resolved, compact = !paneSizeClass(width).atLeastMedium, onPick = viewModel::setKind)
                        }
                        if (subs == null) {
                            ChipBarSkeleton()
                        } else if (!subs.isNullOrEmpty()) {
                            FilterBar(
                                filter,
                                FeedNarrowing(state.offeredSources, installed, filter.selection.sources, { viewModel.select(filter.toggleSource(it)) }, state.hideWatched, viewModel::hideWatched),
                                state.effective,
                                state.frequencies,
                                onInspect = viewModel::inspect,
                            ) { viewModel.select(it) }
                        }
                    }
                },
                search = search.spec(
                    stringResource(Res.string.feed_search),
                    trailing = if (searched.isEmpty()) null else ({ IconAction(Icons.Default.TravelExplore, toSources, { onSearchSources(searched) }, tint = MaterialTheme.colorScheme.primary) }),
                ),
            ) {
                SfwAction(state.sfw, viewModel::setSfw)
                BarAction(Icons.Outlined.Subscriptions, stringResource(CoreRes.string.nav_subscriptions), onOpenSubscriptions)
                // why: touch layouts refresh by pulling and only show Stop while a round runs; a mouse cannot pull
                if (refreshing) {
                    BarAction(Icons.Default.Stop, stringResource(Res.string.feed_stop), viewModel::stopRefresh)
                } else if (LocalDesktop.current) {
                    BarAction(Icons.Default.Refresh, stringResource(Res.string.feed_refresh), ::refresh)
                }
                if (comics) {
                    ViewAction(LayoutScreen.FEED_COMICS, density, width, viewModel::setComicsDensity)
                } else {
                    ViewAction(LayoutScreen.FEED, density, width, viewModel::setDensity)
                }
                OverflowAction { close ->
                    OverflowItem(stringResource(Res.string.feed_refresh_all), Icons.Default.Refresh, enabled = !refreshing) {
                        close()
                        refresh(RefreshMode.ALL)
                    }
                }
            }
            RefreshStrips(viewModel.updates, installed) { shell.nav.openSettings(SettingsSection.UPDATES_SMART) }
            FeedRecoveryNotices(failures, subs.orEmpty(), viewModel::refreshSubscription, extensions, device)
            if (archiveOffer) {
                ArchiveBanner(
                    onEnable = viewModel::acceptArchiveOffer,
                    onLater = viewModel::declineArchiveOffer,
                )
            }
            if (LocalCompactWindow.current && strip.isNotEmpty()) {
                FeedChannelStrip(
                    strip,
                    channelFilter,
                    onSelect = viewModel::pick,
                    onOpen = { shell.nav.openChannel(ChannelRoute(it.source, it.creatorId, it.name, it.avatar)) },
                    onAll = onOpenSubscriptions,
                )
            }
            // why: below the expanded width class only (the pane takes over from it); the row stays while a pick empties the grid, so its card can be tapped again
            if (highlighted && !expandedWindow) {
                FeedHighlightsRow(state.highlights, state.highlight, viewModel::pickHighlight, alsoNew = alsoNew)
            }
            // why: the grid sits in the main pane when the highlights are a pane beside it, so its layout follows the pane's own width
            val body: @Composable (Dp) -> Unit = { gridWidth ->
                RefreshBox(refreshing, ::refresh) {
                    val current = items
                    // why: a highlight pick on the Comics feed switches its cards to the grid of those subscriptions' items, as Dynamic's pick does
                    val cards = comics && !density.list
                    val layout = if (cards) comicsGridLayout(density, gridWidth) else gridLayout(density, gridWidth)
                    // why: the gate is asked about the rows the pager reads (the kind's types and the highlight pick included), not the saved picks, or a hidden kind reads as "nothing new"
                    val feedList = StoredList.Feed(state.listFilter, state.limit, searched)
                    // why: a search or a strip's channel narrows to a list of results, so the shelves give way to the grid while either is set
                    // why: the shelves read the page the pager has loaded, on purpose and with no paging tail, so the Feed's filters apply to them as to the grid
                    // why: cards the content gate hides are dropped here, so a shelf of only hidden cards leaves no header and all-empty shelves fall to the empty state
                    // why: a highlight pick on the Music feed switches its shelves to the grid of those subscriptions' items, as Dynamic's pick does
                    val shelves = state.shelves.takeIf { state.effective == FeedKind.MUSIC && state.highlight == null && searched.isEmpty() && channelFilter == null && !subs.isNullOrEmpty() }.orEmpty().withoutHiddenCards()
                    val open = shelves.firstOrNull { it.shelf == state.shelf }
                    BackHandler(enabled = open != null) { viewModel.openShelf(null) }
                    if (open != null) {
                        MediaGrid(layout, gridState, margin) {
                            sectionHeader("shelf/${open.shelf}", layout, trailing = { TextButton({ viewModel.openShelf(null) }, Modifier.testTag("music-back")) { Text(stringResource(Res.string.music_shelf_back)) } }) { stringResource(open.shelf.label) }
                            items(open.items, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item -> feedEntry(item, (item as? FeedItem)?.publishedAtMillis, layout) }
                        }
                    } else if (shelves.isNotEmpty()) {
                        MusicShelves(shelves, state.statuses, margin, onPlay, viewModel::openShelf, onOpenArtist = { artist ->
                            shell.nav.openChannel(ChannelRoute(artist.source, artist.creatorId, artist.name, artist.avatar))
                        })
                    } else {
                        when (feedView(current, subs, state.narrowed || searched.isNotEmpty(), state.hideWatched)) {
                            FeedView.LOADING ->
                                MediaGrid(layout, margin = margin) { loadingSkeletons(layout, portrait = comics) }

                            FeedView.NO_SUBSCRIPTIONS ->
                                EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_subs), actionLabel = stringResource(Res.string.feed_empty_open_subscriptions), onAction = onOpenSubscriptions)

                            FeedView.FILTERED_EMPTY -> GateOrEmpty(rememberHiddenBy(feedList, viewModel::hiddenBy), { viewModel.setSfw(false) }) {
                                if (searched.isNotEmpty()) {
                                    EmptyState(Icons.Default.Search, stringResource(Res.string.feed_search_empty, searched), actionLabel = stringResource(Res.string.feed_search_sources), onAction = { onSearchSources(searched) })
                                } else {
                                    EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(Res.string.feed_clear_filters), onAction = viewModel::clearFilters)
                                }
                            }

                            FeedView.ALL_WATCHED ->
                                EmptyState(Icons.Default.VisibilityOff, stringResource(Res.string.feed_empty_all_watched), actionLabel = stringResource(Res.string.feed_show_watched), onAction = { viewModel.hideWatched(false) })

                            FeedView.NO_ITEMS -> GateOrEmpty(rememberHiddenBy(feedList, viewModel::hiddenBy), { viewModel.setSfw(false) }) {
                                EmptyState(
                                    if (comics) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Subscriptions,
                                    stringResource(if (comics) Res.string.feed_empty_comics else Res.string.feed_empty_no_items),
                                    actionLabel = stringResource(Res.string.feed_refresh),
                                    onAction = ::refresh,
                                )
                            }

                            FeedView.ITEMS -> if (current != null) {
                                val zone = remember { TimeZone.currentSystemDefault() }
                                val today by remember(zone) { viewModel.todayChanges(zone) }.collectAsStateWithLifecycle(remember(zone) { viewModel.today(zone) })
                                if (cards) {
                                    val works = remember(state.works, channelFilter) { channelFilter?.let { key -> state.works.filter { "${it.key.source}/${it.key.creatorId}" == key } } ?: state.works }
                                    // why: with more pages to come the grid stays, so its tail asks for them; only a feed read to its end with nothing unread says so
                                    if (works.isEmpty() && !more) {
                                        EmptyState(Icons.AutoMirrored.Outlined.MenuBook, stringResource(Res.string.feed_empty_comics), actionLabel = stringResource(Res.string.feed_refresh), onAction = ::refresh)
                                    } else {
                                        MediaGrid(layout, gridState, margin) {
                                            comicWorkCards(works, onOpen = { w -> shell.nav.openWork(w, subs?.firstOrNull { it.source == w.key.source && it.creatorId == w.key.creatorId }) }, onContinue = { onPlay(it.next.toPlayItem()) })
                                            pagedTail(pager, more, feedEnd, works.size, layout, portrait = true)
                                        }
                                    }
                                } else {
                                    val visible = channelFilter?.let { key -> current.filter { "${it.source}/${it.creatorId}" == key } } ?: current
                                    val itemCard: @Composable (FeedItem) -> Unit = { item ->
                                        val play = remember(item) { item.toPlayItem() }
                                        // why: the Comics feed's rows show the work's cover, not the chapter's thumbnail; a tap and the menu still act on the chapter itself
                                        val cover = if (comics) avatars[item.source to item.creatorId] else null
                                        val ui = remember(play, cover, state.statuses) { state.statuses.of(if (cover == null) play else play.copy(thumbnail = cover, thumbnails = emptyList(), thumbnailVariants = emptyList())) }
                                        val extras = copyExtras(item.source, item.itemId, matches, installed, icons, onPlay)
                                        val creator = creatorLine(play, extras.copies)
                                        val open = remember(play, onPlay) { { onPlay(play) } }
                                        val avatar = remember(avatars[item.source to item.creatorId]) { CreatorAvatar(avatars[item.source to item.creatorId]) }
                                        MediaEntry(
                                            ui,
                                            viewModel.menu,
                                            open,
                                            layout,
                                            meta = metaLine(if (comics) item.entry?.seriesTitle ?: creator else creator, item.publishedAtMillis),
                                            compactMeta = creator,
                                            actions = extras.actions,
                                            source = extras.source,
                                            creatorAvatar = if (comics) null else avatar,
                                            portrait = comics,
                                            copies = extras.copies,
                                        )
                                    }
                                    if (comics) {
                                        val days = remember(visible, today) { groupByDay(visible, today, zone) { it.publishedAtMillis ?: it.fetchedAtMillis } }
                                        MediaGrid(layout, gridState, margin) {
                                            days.forEach { (day, dayItems) ->
                                                sectionHeader("day/$day", layout) { dayLabel(day) }
                                                items(dayItems, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item -> itemCard(item) }
                                            }
                                            pagedTail(pager, more, feedEnd, days.sumOf { 1 + it.second.size }, layout, portrait = comics)
                                        }
                                    } else {
                                        val buckets = state.workGroups
                                        val days = remember(buckets, today) { groupByDay(buckets, today, zone) { bucket -> bucket.entries.first().let { it.publishedAtMillis ?: it.fetchedAtMillis } } }
                                        MediaGrid(layout, gridState, margin) {
                                            days.forEach { (day, dayBuckets) ->
                                                sectionHeader("day/$day", layout) { dayLabel(day) }
                                                val shown = dayBuckets.flatMap { bucket ->
                                                    when (bucket) {
                                                        is WorkBucket.Single -> listOf(FeedCell.One(bucket.item))

                                                        is WorkBucket.Group -> {
                                                            val key = feedGroupKey(bucket)
                                                            if (key in expandedGroups) listOf(FeedCell.Many(bucket)) + bucket.entries.map { FeedCell.One(it) } else listOf(FeedCell.Many(bucket))
                                                        }
                                                    }
                                                }
                                                items(shown, key = { it.key }, contentType = { "item" }) { cell ->
                                                    when (cell) {
                                                        is FeedCell.One -> itemCard(cell.item)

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
                                                                        for (entry in entries) feedback = viewModel.menu.perform(entry.toPlayItem(), offer) ?: feedback
                                                                        feedback
                                                                    },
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
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            pagedTail(pager, more, feedEnd, days.sumOf { 1 + it.second.size }, layout, portrait = comics)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (expandedWindow) {
                // why: the highlights show as Material's supporting pane from the expanded width class, the grid in the main pane, resized on the same anchors as every side pane;
                // the scaffold stays when the groups come and go (the pane hides in the Unified layout), so the grid and its pull-to-refresh keep their state
                SidePaneScaffold(
                    calculatePaneScaffoldDirective(paneAdaptiveInfo(width)).copy(maxHorizontalPartitions = 2),
                    if (highlighted) SidePaneBeside else SidePaneMainOnly,
                    "feed-grid",
                    "feed-highlights-pane",
                    Modifier.fillMaxSize(),
                    main = { BoxWithConstraints(Modifier.fillMaxSize()) { body(maxWidth) } },
                    side = { FeedHighlightsPane(state.highlights, state.highlight, viewModel::pickHighlight, alsoNew = alsoNew) },
                )
            } else {
                body(width)
            }
        }
    }
    state.inspecting?.let { target ->
        val tag = target.toScopeTag()
        val excluded = state.scope.tagState(tag) == TagState.EXCLUDED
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
                viewModel.select(state.scope.withTag(tag, if (exclude) TagState.EXCLUDED else TagState.INCLUDED))
            },
            typesOf = state.typesOf,
            frequenciesOf = state.frequenciesOf,
            titleOverride = titleOverride,
        )
    }
}

private fun ChipInspect.toScopeTag(): ScopeTag = when (this) {
    is ChipInspect.UserGroup -> ScopeTag.Group(group.id)
    is ChipInspect.AutoCategory -> ScopeTag.Category(category)
    is ChipInspect.Type -> ScopeTag.Type(type)
    is ChipInspect.Frequency -> ScopeTag.Frequency(frequency)
}

@Composable
private fun FeedRecoveryNotices(
    failures: Map<SubKey, Throwable>,
    subs: List<Subscription>,
    onRetry: (String, String) -> Unit,
    extensions: ExtensionRepository,
    device: DeviceState,
) {
    val shown = failures.filterValues { diagnoseSourceError(it) != SourceErrorKind.OTHER }
    if (shown.isEmpty()) return
    Column(
        Modifier.fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        shown.forEach { (key, cause) ->
            val sub = subs.firstOrNull { it.source == key.source && it.creatorId == key.creatorId }
            Surface(
                Modifier.fillMaxWidth().testTag("feed-recovery-${key.source}/${key.creatorId}"),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.fillMaxWidth().padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(sub?.name ?: key.creatorId, style = MaterialTheme.typography.titleSmall)
                    SourceRecovery(cause, { onRetry(key.source, key.creatorId) }, extensions, device)
                }
            }
        }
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

/** What narrows the feed besides the chips of [LibraryScope]: the sources it comes from and hide watched (docs/ui.md). */
internal class FeedNarrowing(
    val sources: List<String>,
    val installed: List<InstalledExtension>,
    val picked: Set<String>,
    val onToggleSource: (String) -> Unit,
    val hideWatched: Boolean,
    val onHideWatched: (Boolean) -> Unit,
)

/** Material's filter chip with a menu: the sources to show, several at once, the menu staying open as they are ticked. */
@Composable
private fun SourceMenuChip(n: FeedNarrowing) = Box {
    var open by remember { mutableStateOf(false) }
    val picked = n.sources.filter { it in n.picked }
    val label = when (picked.size) {
        0 -> stringResource(Res.string.feed_filter_sources)
        1 -> sourceLabel(picked.single(), n.installed)
        else -> stringResource(Res.string.feed_filter_sources_count, picked.size)
    }
    FilterChip(
        picked.isNotEmpty(),
        { open = true },
        { Text(label) },
        Modifier.testTag("feed-source-chip"),
        leadingIcon = if (picked.isNotEmpty()) {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
    DropdownMenu(open, { open = false }) {
        n.sources.forEach { s ->
            val on = s in n.picked
            DropdownMenuItem(
                { Text(sourceLabel(s, n.installed)) },
                { n.onToggleSource(s) },
                Modifier.semantics { selected = on }.testTag("feed-source-$s"),
                trailingIcon = { Checkbox(on, null) },
            )
        }
    }
}

@Composable
private fun narrowingSegment(n: FeedNarrowing) = ChipSegment(
    listOfNotNull(
        if (n.sources.size > 1) RowChip("sources", n.picked.isNotEmpty()) { SourceMenuChip(n) } else null,
        RowChip("hide-watched", n.hideWatched) {
            FilterChip(
                n.hideWatched,
                { n.onHideWatched(!n.hideWatched) },
                { Text(stringResource(Res.string.feed_hide_watched)) },
                Modifier.testTag("feed-hide-watched"),
                leadingIcon = if (n.hideWatched) {
                    { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        },
    ),
    collapseRank = 1,
    title = stringResource(Res.string.feed_filter),
    divider = true,
)

// why: on a narrow row, categories and frequencies go behind the filter icon first, then groups, then types
@Composable
private fun FilterBar(scope: LibraryScope, narrowing: FeedNarrowing, kind: FeedKind, frequencies: List<UploadFrequency>, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    val filter = scope.selection
    val groups = scope.groups.orEmpty()
    val inspectLabel = stringResource(CoreRes.string.groups_channels)
    val types = ChipSegment(
        ContentType.entries.map { t ->
            val tag = ScopeTag.Type(t)
            val state = scope.tagState(tag)
            RowChip("type/$t", state != TagState.OFF) {
                TagFilterChip(
                    stringResource(typeLabel(t)),
                    state,
                    Modifier.chipInspectable("type/$t", inspectLabel) { onInspect(ChipInspect.Type(t)) }.testTag("feed-chip-type-${t.name}"),
                ) { onChange(scope.tapTag(tag)) }
            }
        },
        // why: types collapse only when nothing else is left to, so the filter icon chip stays on screen on the narrowest phone
        collapseRank = 2,
        title = stringResource(CoreRes.string.groups_content_types),
        divider = true,
    )
    OverflowChipRow(
        listOfNotNull(
            if (groups.isEmpty()) {
                null
            } else {
                groupSegment(
                    groups,
                    filter.groupId,
                    stringResource(CoreRes.string.groups_title),
                    onInspect = { onInspect(ChipInspect.UserGroup(it)) },
                    stateOf = { scope.tagState(ScopeTag.Group(it.id)) },
                    onTap = { onChange(scope.tapTag(ScopeTag.Group(it.id))) },
                ) { onChange(scope.selectGroup(it)) }
            },
            // why: a type feed already narrows the types, so its chips would only repeat the switcher
            if (kind.types.isEmpty()) types else null,
            narrowingSegment(narrowing),
            frequencySegment(frequencies, scope, onInspect) { tag -> onChange(scope.tapTag(tag)) },
            categorySegment(
                scope.categories,
                filter.categories,
                stringResource(CoreRes.string.groups_categories),
                onInspect = { onInspect(ChipInspect.AutoCategory(it)) },
                stateOf = { scope.tagState(ScopeTag.Category(it)) },
                onTap = { onChange(scope.tapTag(ScopeTag.Category(it))) },
            ) { c -> onChange(scope.toggleCategory(c)) },
        ),
        overflow = { FeedFilterPanel(scope, narrowing, kind, frequencies, onChange) },
    )
}

@Composable
private fun frequencySegment(offered: List<UploadFrequency>, scope: LibraryScope, onInspect: (ChipInspect) -> Unit, onTap: (ScopeTag.Frequency) -> Unit) = ChipSegment(
    offered.map { f ->
        val tag = ScopeTag.Frequency(f)
        val state = scope.tagState(tag)
        RowChip("frequency/$f", state != TagState.OFF) {
            val inspectLabel = stringResource(CoreRes.string.groups_channels)
            TagFilterChip(
                stringResource(f.label),
                state,
                Modifier.chipInspectable("frequency/$f", inspectLabel) { onInspect(ChipInspect.Frequency(f)) }.testTag("feed-chip-frequency-${f.name}"),
            ) { onTap(tag) }
        }
    },
    collapseRank = 0,
    title = stringResource(Res.string.feed_frequency),
    divider = true,
    help = stringResource(Res.string.feed_frequency_help),
)

@Composable
private fun TagFilterChip(label: String, state: TagState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val excluded = state == TagState.EXCLUDED
    val on = state != TagState.OFF
    val stateLabel = tagStateLabel(state)
    val described = stateLabel?.let { labelText -> modifier.semantics { stateDescription = labelText } } ?: modifier
    FilterChip(
        on,
        onClick,
        { Text(label, textDecoration = if (excluded) TextDecoration.LineThrough else null) },
        modifier = described,
        leadingIcon = when {
            excluded -> {
                { Icon(Icons.Default.Block, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            on -> {
                { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            else -> null
        },
    )
}

@Composable
private fun tagStateLabel(state: TagState): String? = when (state) {
    TagState.INCLUDED -> stringResource(CoreRes.string.common_included)
    TagState.EXCLUDED -> stringResource(CoreRes.string.common_excluded)
    TagState.OFF -> null
}

@Composable
private fun PanelHeader(title: String, help: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (help != null) HelpButton(title, help, Modifier.padding(start = Spacing.xs))
    }
}

@Composable
private fun TagRow(label: String, state: TagState, testTag: String, onSet: (TagState) -> Unit) {
    val next = when (state) {
        TagState.OFF -> TagState.INCLUDED
        TagState.INCLUDED -> TagState.EXCLUDED
        TagState.EXCLUDED -> TagState.OFF
    }
    val checked = when (state) {
        TagState.OFF -> ToggleableState.Off
        TagState.INCLUDED -> ToggleableState.On
        TagState.EXCLUDED -> ToggleableState.Indeterminate
    }
    val described = tagStateLabel(state) ?: stringResource(CoreRes.string.common_off)
    Row(
        Modifier.fillMaxWidth().triStateToggleable(state = checked, role = Role.Checkbox) { onSet(next) }
            .semantics { stateDescription = described }
            .testTag(testTag)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TriStateCheckbox(checked, null)
        Text(
            label,
            Modifier.padding(start = Spacing.sm),
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (state == TagState.EXCLUDED) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun SourceRow(narrowing: FeedNarrowing, source: String) {
    val on = source in narrowing.picked
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { narrowing.onToggleSource(source) }
            .testTag("feed-filter-source-$source")
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, null)
        Text(sourceLabel(source, narrowing.installed), Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FeedFilterPanel(scope: LibraryScope, narrowing: FeedNarrowing, kind: FeedKind, frequencies: List<UploadFrequency>, onChange: (FeedFilter) -> Unit) {
    val groups = scope.groups.orEmpty()
    if (groups.isNotEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_title))
        groups.forEach { g ->
            val tag = ScopeTag.Group(g.id)
            TagRow(g.name, scope.tagState(tag), "feed-filter-group-${g.id}") { onChange(scope.withTag(tag, it)) }
        }
    }
    if (kind.types.isEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_content_types))
        ContentType.entries.forEach { t ->
            val tag = ScopeTag.Type(t)
            TagRow(stringResource(typeLabel(t)), scope.tagState(tag), "feed-filter-type-${t.name}") { onChange(scope.withTag(tag, it)) }
        }
    }
    PanelHeader(stringResource(Res.string.feed_filter))
    if (narrowing.sources.size > 1) {
        narrowing.sources.forEach { s -> SourceRow(narrowing, s) }
    }
    Box(Modifier.testTag("feed-filter-hide-watched")) {
        SwitchRow(stringResource(Res.string.feed_hide_watched), checked = narrowing.hideWatched, onChange = narrowing.onHideWatched)
    }
    PanelHeader(stringResource(Res.string.feed_frequency), stringResource(Res.string.feed_frequency_help))
    frequencies.forEach { f ->
        val tag = ScopeTag.Frequency(f)
        TagRow(stringResource(f.label), scope.tagState(tag), "feed-filter-frequency-${f.name}") { onChange(scope.withTag(tag, it)) }
    }
    if (scope.categories.isNotEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_categories))
        scope.categories.forEach { c ->
            val tag = ScopeTag.Category(c)
            TagRow(categoryLabelOrSourceName(c), scope.tagState(tag), "feed-filter-category-$c") { onChange(scope.withTag(tag, it)) }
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

private sealed interface FeedCell {
    val key: String

    data class One(val item: FeedItem) : FeedCell {
        override val key: String get() = "${item.source}/${item.itemId}"
    }

    data class Many(val bucket: WorkBucket.Group<FeedItem>) : FeedCell {
        override val key: String get() = feedGroupKey(bucket)
    }
}

private fun feedGroupKey(bucket: WorkBucket.Group<FeedItem>): String = bucket.entries.first().let { "group/${it.source}/${it.itemId}" }

private val feedReadingOrder: Comparator<FeedItem> = compareBy<FeedItem>(
    { it.entry?.section ?: Int.MAX_VALUE },
    { it.entry?.number ?: Double.MAX_VALUE },
    { it.publishedAtMillis ?: Long.MAX_VALUE },
    { it.itemId },
)
