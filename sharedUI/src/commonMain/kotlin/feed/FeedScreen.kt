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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.feedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedui.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.ChipBarSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.ChipChannelsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.SfwAction
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.groupSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.copyExtras
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.rememberMatchIndex
import io.gitlab.marcosfariasdev.tyba.sharedui.metaLine
import io.gitlab.marcosfariasdev.tyba.sharedui.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberSourceIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_card_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_clear_filters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_all_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_filtered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_items
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_subs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_open_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_sources_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_daily
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_few_per_week
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_rarely
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_weekly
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_audiobook
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_comic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_podcast
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.type_video
import io.gitlab.marcosfariasdev.tyba.sharedui.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categorySegment
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.count
import io.gitlab.marcosfariasdev.tyba.sharedui.windowMargin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// why: the next page is asked for this many grid entries before the end, so scrolling rarely reaches the bottom first
private const val LOAD_AHEAD = 40

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
// why: library still feeds the parts the Feed shares with other screens (the View button and layout, installed sources and their icons, copies, the content gate, the chip channels dialog);
// they leave it as those features get their own ViewModels (#716)
internal fun FeedScreen(library: Library, onOpenSubscriptions: () -> Unit, modifier: Modifier = Modifier, onSearchSources: (String) -> Unit = {}, viewModel: FeedViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val search = rememberBarSearch(viewModel.query, viewModel::search)
    val filter = state.scope
    val pager = viewModel.list
    DisposableEffect(viewModel) {
        viewModel.resume()
        onDispose { viewModel.pause() }
    }
    val searched = search.query.trim()
    val items = state.items
    val feedEnd = state.end
    val more = state.more
    val density = rememberDensity(library.prefs, LayoutScreen.FEED)
    val subs = state.subscriptions
    val installed = state.installed
    val icons = rememberSourceIcons(library)
    val matches = rememberMatchIndex(library)
    val player = LocalPlayerUi.current
    val archiveOffer = state.archiveOffer
    val refreshing = state.running
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.FEED, gridState)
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
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.map { it.key }.toSet() }.distinctUntilChanged().collectLatest { keys ->
            delay(300)
            viewModel.onScreen(onScreen.filter { "${it.source}/${it.itemId}" in keys }.map { SubKey(it.source, it.creatorId) }.distinct())
        }
    }

    val shell = LocalShell.current
    fun refresh(mode: RefreshMode) {
        if (refreshing) return
        followNewest = true
        viewModel.refresh(mode)
    }
    fun refresh() = refresh(RefreshMode.SMART)

    val sources = subs.orEmpty().map { it.source }.distinct()

    val avatars = remember(subs) { subs.orEmpty().associate { (it.source to it.creatorId) to it.avatar } }
    val strip = remember(items, avatars) { stripChannels(items.orEmpty(), avatars) }
    val channelFilter = state.channel
    val margin = LocalShell.current.window.windowMargin
    BoxWithConstraints(modifier.fillMaxSize().testTag("feed-main-pane")) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Search)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            val toSources = stringResource(Res.string.feed_search_sources)
            AppBar(
                stringResource(Res.string.nav_feed),
                scroll = scroll,
                filters = {
                    if (subs == null) {
                        ChipBarSkeleton()
                    } else if (!subs.isNullOrEmpty()) {
                        FilterBar(
                            filter,
                            FeedNarrowing(sources, installed, filter.selection.sources, { viewModel.select(filter.toggleSource(it)) }, state.hideWatched, viewModel::hideWatched),
                            onInspect = viewModel::inspect,
                        ) { viewModel.select(it) }
                    }
                },
                search = search.spec(
                    stringResource(Res.string.feed_search),
                    trailing = if (searched.isEmpty()) null else ({ IconAction(Icons.Default.TravelExplore, toSources, { onSearchSources(searched) }, tint = MaterialTheme.colorScheme.primary) }),
                ),
            ) {
                SfwAction(library)
                BarAction(Icons.Outlined.Subscriptions, stringResource(Res.string.nav_subscriptions), onOpenSubscriptions)
                // why: touch layouts refresh by pulling and only show Stop while a round runs; a mouse cannot pull
                if (refreshing) {
                    BarAction(Icons.Default.Stop, stringResource(Res.string.feed_stop), viewModel::stopRefresh)
                } else if (LocalDesktop.current) {
                    BarAction(Icons.Default.Refresh, stringResource(Res.string.feed_refresh), ::refresh)
                }
                ViewAction(library, LayoutScreen.FEED, density, width)
                OverflowAction { close ->
                    OverflowItem(stringResource(Res.string.feed_refresh_all), Icons.Default.Refresh, enabled = !refreshing) {
                        close()
                        refresh(RefreshMode.ALL)
                    }
                }
            }
            RefreshStrips(viewModel.updates, installed) { shell.nav.openSettings(SettingsSection.UPDATES_SMART) }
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
            RefreshBox(refreshing, ::refresh) {
                val current = items
                val layout = gridLayout(density, width)
                val feedList = StoredList.Feed(filter.selection, state.limit, searched)
                when (feedView(current, subs, filter.narrowed || searched.isNotEmpty(), state.hideWatched)) {
                    FeedView.LOADING ->
                        MediaGrid(layout, margin = margin) { loadingSkeletons(layout) }

                    FeedView.NO_SUBSCRIPTIONS ->
                        EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_subs), actionLabel = stringResource(Res.string.feed_empty_open_subscriptions), onAction = onOpenSubscriptions)

                    FeedView.FILTERED_EMPTY -> GateOrEmpty(library, feedList) {
                        if (searched.isNotEmpty()) {
                            EmptyState(Icons.Default.Search, stringResource(Res.string.feed_search_empty, searched), actionLabel = stringResource(Res.string.feed_search_sources), onAction = { onSearchSources(searched) })
                        } else {
                            EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(Res.string.feed_clear_filters), onAction = { viewModel.select(FeedFilter()) })
                        }
                    }

                    FeedView.ALL_WATCHED ->
                        EmptyState(Icons.Default.VisibilityOff, stringResource(Res.string.feed_empty_all_watched), actionLabel = stringResource(Res.string.feed_show_watched), onAction = { viewModel.hideWatched(false) })

                    FeedView.NO_ITEMS -> GateOrEmpty(library, feedList) {
                        EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_items), actionLabel = stringResource(Res.string.feed_refresh), onAction = ::refresh)
                    }

                    FeedView.ITEMS -> if (current != null) {
                        val zone = remember { TimeZone.currentSystemDefault() }
                        val today by produceState(dayOf(library, zone), library, zone) {
                            while (true) {
                                value = dayOf(library, zone)
                                delay(untilMidnight(library, zone))
                            }
                        }
                        val visible = channelFilter?.let { key -> current.filter { "${it.source}/${it.creatorId}" == key } } ?: current
                        val days = remember(visible, today) { groupByDay(visible, today, zone) { it.publishedAtMillis ?: it.fetchedAtMillis } }
                        MediaGrid(layout, gridState, margin) {
                            days.forEach { (day, dayItems) ->
                                sectionHeader("day/$day", layout) { dayLabel(day) }
                                items(dayItems, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item ->
                                    val play = remember(item) { item.toPlayItem() }
                                    val extras = copyExtras(item.source, item.itemId, matches, installed, icons)
                                    val creator = creatorLine(play, extras.copies)
                                    val open = remember(play, player) { { player.open(play) } }
                                    val avatar = remember(avatars[item.source to item.creatorId]) { CreatorAvatar(avatars[item.source to item.creatorId]) }
                                    MediaEntry(
                                        play,
                                        open,
                                        layout,
                                        meta = metaLine(creator, item.publishedAtMillis),
                                        compactMeta = creator,
                                        actions = extras.actions,
                                        source = extras.source,
                                        creatorAvatar = avatar,
                                        copies = extras.copies,
                                    )
                                }
                            }
                            pagedTail(pager, more, feedEnd, days.sumOf { 1 + it.second.size }, layout)
                        }
                    }
                }
            }
        }
    }
    state.inspecting?.let { target ->
        ChipChannelsDialog(
            library = library,
            target = target,
            onDismiss = { viewModel.inspect(null) },
            onManage = { shell.nav.openGroups(it) },
        )
    }
}

@Composable
private fun RefreshStrips(state: StateFlow<UpdatesState>, installed: List<InstalledExtension>, onOpenHeavy: () -> Unit) {
    val updates by state.collectAsState()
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
private fun FilterBar(scope: LibraryScope, narrowing: FeedNarrowing, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    val filter = scope.selection
    val groups = scope.groups.orEmpty()
    val types = ChipSegment(
        ContentType.entries.map { t ->
            val on = t in filter.types
            RowChip("type/$t", on) {
                FilterChip(
                    on,
                    { onChange(scope.toggleType(t)) },
                    { Text(stringResource(typeLabel(t))) },
                    leadingIcon = if (on) {
                        { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }
        },
        // why: types collapse only when nothing else is left to, so the filter icon chip stays on screen on the narrowest phone
        collapseRank = 2,
        title = stringResource(Res.string.groups_content_types),
        divider = true,
    )
    OverflowChipRow(
        listOfNotNull(
            if (groups.isEmpty()) null else groupSegment(groups, filter.groupId, stringResource(Res.string.groups_title), onInspect = { onInspect(ChipInspect.UserGroup(it)) }) { onChange(scope.selectGroup(it)) },
            types,
            narrowingSegment(narrowing),
            frequencySegment(filter.frequencies) { f -> onChange(scope.toggleFrequency(f)) },
            categorySegment(scope.categories, filter.categories, stringResource(Res.string.groups_categories), onInspect = { onInspect(ChipInspect.AutoCategory(it)) }) { c -> onChange(scope.toggleCategory(c)) },
        ),
    )
}

private val UploadFrequency.label get() = when (this) {
    UploadFrequency.DAILY -> Res.string.feed_frequency_daily
    UploadFrequency.FEW_PER_WEEK -> Res.string.feed_frequency_few_per_week
    UploadFrequency.WEEKLY -> Res.string.feed_frequency_weekly
    UploadFrequency.RARELY -> Res.string.feed_frequency_rarely
}

@Composable
private fun frequencySegment(picked: Set<UploadFrequency>, onToggle: (UploadFrequency) -> Unit) = ChipSegment(
    UploadFrequency.entries.map { f ->
        val on = f in picked
        RowChip("frequency/$f", on) {
            FilterChip(
                on,
                { onToggle(f) },
                { Text(stringResource(f.label)) },
                leadingIcon = if (on) {
                    { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
    },
    collapseRank = 0,
    title = stringResource(Res.string.feed_frequency),
    divider = true,
    help = stringResource(Res.string.feed_frequency_help),
)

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

private fun dayOf(library: Library, zone: TimeZone): LocalDate = localDateOf(library.clock(), zone)

private fun untilMidnight(library: Library, zone: TimeZone): Long {
    val now = library.clock()
    return (dayOf(library, zone).plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - now).coerceAtLeast(1)
}
