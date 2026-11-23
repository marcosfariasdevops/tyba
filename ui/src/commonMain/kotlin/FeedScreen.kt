package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.AdaptStrategy
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.DockedEdge
import androidx.compose.material3.adaptive.layout.LevitatedPaneScrim
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffold
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldDefaults
import androidx.compose.material3.adaptive.layout.SupportingPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberDragToResizeState
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.rememberSupportingPaneScaffoldNavigator
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.backhandler.BackHandler
import io.gitlab.marcosfariasdev.tyba.core.library.FeedViewPanePref
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.core.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.core.download.archiveOfferShown
import io.gitlab.marcosfariasdev.tyba.core.library.FeedPager
import io.gitlab.marcosfariasdev.tyba.core.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.core.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.core.library.feedPager
import androidx.compose.runtime.saveable.Saver
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.flow.filter
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.download.key
import io.gitlab.marcosfariasdev.tyba.core.download.acceptArchiveOffer
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.core.library.FeedView
import io.gitlab.marcosfariasdev.tyba.core.library.feedView
import io.gitlab.marcosfariasdev.tyba.core.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.core.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.core.library.feedFilterOf
import io.gitlab.marcosfariasdev.tyba.core.library.saved
import io.gitlab.marcosfariasdev.tyba.core.library.scopeChoices
import io.gitlab.marcosfariasdev.tyba.core.library.within
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.core.library.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.core.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.Role
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.core.library.refresh
import io.gitlab.marcosfariasdev.tyba.core.library.stopRefresh
import io.gitlab.marcosfariasdev.tyba.core.library.notices
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneId

// why: the next page is asked for this many grid entries before the end, so scrolling rarely reaches the bottom first
private const val LOAD_AHEAD = 40

internal fun typeLabel(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> Res.string.type_video
    ContentType.LIVE -> Res.string.type_live
    ContentType.PODCAST -> Res.string.type_podcast
    ContentType.MUSIC -> Res.string.type_music
}

internal fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

internal fun duration(s: Long): String {
    val h = s / 3600
    val m = s / 60 % 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

internal val FeedFilterSaver = listSaver<FeedFilter, Any?>(save = { it.saved() }, restore = ::feedFilterOf)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun FeedScreen(library: Library, onOpenSubscriptions: () -> Unit, onSearchSources: (String) -> Unit = {}) {
    val search = rememberBarSearch()
    var selection by rememberSaveable(stateSaver = FeedFilterSaver) { mutableStateOf(FeedFilter()) }
    val choices by remember { library.scopeChoices() }.collectAsState(null)
    val filter = selection.within(choices)
    if (filter.selection != selection) selection = filter.selection
    val scope = rememberCoroutineScope()
    // why: the limit survives recreation, so the scroll position does too
    val pager = rememberSaveable(library, saver = Saver<FeedPager, Int>(save = { it.limit }, restore = { library.feedPager(scope, it) })) { library.feedPager(scope) }
    val searched = search.query.trim()
    remember(pager, filter.selection, searched) { pager.setFilter(filter.selection, searched) }
    val items by pager.items.collectAsState()
    val feedEnd by pager.end.collectAsState()
    val density by remember { library.density(LayoutScreen.FEED) }.collectAsState(null)
    val grouped by remember { library.groupedSubscriptions() }.collectAsState(null)
    val subs = grouped?.subscriptions
    val installed = grouped?.extensions.orEmpty()
    val icons = rememberSourceIcons(library)
    val matches = rememberMatchIndex(library)
    val player = LocalPlayerUi.current
    val archiveOffer by remember { library.archiveOfferShown() }.collectAsState(false)
    val updates by library.updates.collectAsState()
    val refreshing = updates.running
    val notices = LocalNotices.current
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.FEED, gridState)
    // why: true while the reader sits at the newest items or asked for new ones; then newer items that land scroll into view
    var followNewest by remember { mutableStateOf(gridState.firstVisibleItemIndex == 0) }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }.filter { !it }.collect {
            followNewest = gridState.firstVisibleItemIndex <= gridState.layoutInfo.maxSpan
        }
    }
    val imports by library.subscriptions.imports.collectAsState()
    var seenImports by rememberSaveable { mutableStateOf(imports) }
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

    val progress = updates.progress
    val shell = LocalShell.current
    fun refresh(mode: RefreshMode) {
        if (refreshing) return
        followNewest = true
        scope.launch {
            library.refresh(mode).notices().forEach { notices.show(it, shell.nav) }
        }
    }
    fun refresh() = refresh(RefreshMode.SMART)

    val sources = subs.orEmpty().map { it.source }.distinct()

    val hideWatched = rememberPref(library, HideWatchedPref)
    val paneShown = rememberPref(library, FeedViewPanePref)
    // why: ADR 0046, the View options are the supporting pane of Material's supporting-pane layout: beside the feed where the window has room for two panes, a bottom sheet over it otherwise
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val multiPane = directive.maxHorizontalPartitions > 1
    val sheetSize = rememberDragToResizeState(DockedEdge.Bottom)
    val closeSheet = remember { mutableStateOf({}) }
    val scrim = remember { @Composable { LevitatedPaneScrim(onClick = { closeSheet.value() }) } }
    val panes = rememberSupportingPaneScaffoldNavigator<Nothing>(
        scaffoldDirective = directive,
        adaptStrategies = SupportingPaneScaffoldDefaults.adaptStrategies(
            supportingPaneAdaptStrategy = AdaptStrategy.Levitate(Alignment.BottomCenter, scrim, sheetSize).onlyIfSinglePane(directive),
        ),
    )
    val sheetOpen = !multiPane && panes.currentDestination?.pane == SupportingPaneScaffoldRole.Supporting
    fun closeView() { if (multiPane) paneShown.set(false) else scope.launch { panes.navigateBack() } }
    closeSheet.value = ::closeView
    fun toggleView() = when {
        multiPane -> paneShown.set(!paneShown.value)
        sheetOpen -> closeView()
        else -> { scope.launch { panes.navigateTo(SupportingPaneScaffoldRole.Supporting) }; Unit }
    }
    BackHandler(enabled = sheetOpen) { closeView() }
    // why: on two panes Material always shows the supporting pane; the View button and the pane's close hide it, and that choice is kept per device
    val paneValue = if (multiPane && !paneShown.value) ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden, PaneAdaptedValue.Hidden) else panes.scaffoldValue
    var mainWidth by remember { mutableStateOf(0.dp) }
    val viewSpec = FeedViewSpec(
        sources, installed, filter.selection.sources, { selection = filter.toggleSource(it) },
        hideWatched.value, hideWatched::set,
        density ?: LayoutScreen.FEED.default, mainWidth.value.toInt(), { d -> scope.launch { library.setDensity(LayoutScreen.FEED, d) } },
        refreshing, { refresh(RefreshMode.ALL) },
    )
    val margin = LocalShell.current.window.windowMargin
    SupportingPaneScaffold(
        directive = directive,
        value = paneValue,
        mainPane = {
            AnimatedPane(Modifier.testTag("feed-main-pane")) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val width = maxWidth
                    SideEffect { mainWidth = width }
                    val scroll = rememberBarScroll(BarKind.Search)
                    Column(Modifier.fillMaxSize().barScroll(scroll)) {
                        val toSources = stringResource(Res.string.feed_search_sources)
                        AppBar(
                            stringResource(Res.string.nav_feed),
                            scroll = scroll,
                            filters = { if (subs == null) ChipBarSkeleton() else if (!subs.isNullOrEmpty()) FilterBar(filter) { selection = it } },
                            search = search.spec(
                                stringResource(Res.string.feed_search),
                                trailing = if (searched.isEmpty()) null else ({ IconAction(Icons.Default.TravelExplore, toSources, { onSearchSources(searched) }, tint = MaterialTheme.colorScheme.primary) }),
                            ) {
                                // why: the feed under a full-screen view cannot offer its own "search your sources", so the view does
                                if (searched.isNotEmpty()) ListItem(
                                    headlineContent = { Text(toSources) },
                                    leadingContent = { Icon(Icons.Default.TravelExplore, null) },
                                    modifier = Modifier.clickable { search.collapse(); onSearchSources(searched) },
                                )
                            },
                        ) {
                            BarAction(Icons.Outlined.Subscriptions, stringResource(Res.string.nav_subscriptions), onOpenSubscriptions)
                            // why: touch layouts refresh by pulling and only show Stop while a round runs; a mouse cannot pull
                            if (refreshing) BarAction(Icons.Default.Stop, stringResource(Res.string.feed_stop), library::stopRefresh)
                            else if (LocalDesktop.current) BarAction(Icons.Default.Refresh, stringResource(Res.string.feed_refresh), ::refresh)
                            FeedViewButton(viewSpec, ::toggleView)
                        }
                        HeavyLoadStrip(updates.heavy, installed) { shell.nav.openSettings(SettingsCategory.UPDATES) }
                        progress?.takeIf { refreshing && it.total > 0 }?.let { p ->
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
                        if (archiveOffer) ArchiveBanner(
                            onEnable = { scope.launch { library.acceptArchiveOffer() } },
                            onLater = { scope.launch { library.declineArchiveOffer() } },
                        )
                        val pull = rememberPullToRefreshState()
                        PullToRefreshBox(
                            refreshing, ::refresh, Modifier.fillMaxSize(), state = pull,
                            indicator = { PullToRefreshDefaults.LoadingIndicator(pull, refreshing, Modifier.align(Alignment.TopCenter)) },
                        ) {
                            val current = items
                            val layout = density?.let { gridLayout(it, width) }
                            when (if (layout == null) FeedView.LOADING else feedView(current, subs, filter.narrowed || searched.isNotEmpty(), hideWatched.value)) {
                                FeedView.LOADING ->
                                    (layout ?: gridLayout(FeedDensity.AUTO, width)).let { l -> MediaGrid(l, margin = margin) { loadingSkeletons(l) } }
                                FeedView.NO_SUBSCRIPTIONS ->
                                    EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_subs), actionLabel = stringResource(Res.string.feed_empty_open_subscriptions), onAction = onOpenSubscriptions)
                                FeedView.FILTERED_EMPTY -> if (searched.isNotEmpty())
                                    EmptyState(Icons.Default.Search, stringResource(Res.string.feed_search_empty, searched), actionLabel = stringResource(Res.string.feed_search_sources), onAction = { onSearchSources(searched) })
                                else
                                    EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(Res.string.feed_clear_filters), onAction = { selection = FeedFilter() })
                                FeedView.ALL_WATCHED ->
                                    EmptyState(Icons.Default.VisibilityOff, stringResource(Res.string.feed_empty_all_watched), actionLabel = stringResource(Res.string.feed_show_watched), onAction = { hideWatched.set(false) })
                                FeedView.NO_ITEMS ->
                                    EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_items), actionLabel = stringResource(Res.string.feed_refresh), onAction = ::refresh)
                                FeedView.ITEMS -> if (current != null && layout != null) {
                                    val avatars = remember(subs) { subs.orEmpty().associate { (it.source to it.creatorId) to it.avatar } }
                                    val zone = remember { ZoneId.systemDefault() }
                                    val days = remember(current) { groupByDay(current, LocalDate.now(zone), zone) { it.publishedAtMillis ?: it.fetchedAtMillis } }
                                    MediaGrid(layout, gridState, margin) {
                                        days.forEach { (day, dayItems) ->
                                            sectionHeader("day/$day", layout) { dayLabel(day) }
                                            items(dayItems, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item ->
                                                val play = remember(item) { item.toPlayItem() }
                                                val extras = copyExtras(item, matches, installed, icons)
                                                MediaEntry(
                                                    play, { player.open(play) }, layout,
                                                    meta = metaLine(item.creatorName, item.publishedAtMillis), compactMeta = item.creatorName,
                                                    actions = extras.actions,
                                                    source = extras.source,
                                                    creatorAvatar = CreatorAvatar(avatars[item.source to item.creatorId]),
                                                )
                                            }
                                        }
                                        if (feedEnd != ListEnd.NONE) pagedFooter(pager)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        supportingPane = {
            AnimatedPane(
                if (multiPane) Modifier.preferredWidth(Sizes.sidePanel).padding(top = Spacing.sm, end = Spacing.sm, bottom = Spacing.sm)
                else Modifier.preferredWidth(1f).preferredHeight(0.6f).levitatedSheet(),
                dragToResizeHandle = if (multiPane) null else ({ BottomSheetDefaults.DragHandle(Modifier.testTag("feed-view-sheet-handle")) }),
            ) { FeedViewPane(viewSpec, levitated = !multiPane, onClose = ::closeView) }
        },
        paneExpansionState = rememberPaneExpansionState(keyProvider = paneValue, anchors = FeedPaneAnchors),
        paneExpansionDragHandle = { state ->
            val interaction = remember { MutableInteractionSource() }
            VerticalDragHandle(
                Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("feed-pane-handle"),
                interactionSource = interaction,
            )
        },
    )
}

// why: the View pane's width snaps to narrow, the side panel's width, or wide
private val FeedPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromEnd(280.dp),
    PaneExpansionAnchor.Offset.fromEnd(Sizes.sidePanel),
    PaneExpansionAnchor.Offset.fromEnd(480.dp),
)

/** The source chips of the View overlay's Filter tab. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceChips(sources: List<String>, installed: List<InstalledExtension>, picked: Set<String>, onToggle: (String) -> Unit) {
    Text(stringResource(Res.string.feed_filter_sources), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        sources.forEach { s ->
            val label = sourceLabel(s, installed)
            FilterChip(s in picked, { onToggle(s) }, { Text(label) })
        }
    }
}

// why: on a narrow row, categories and frequencies go behind "+N" first, then groups, then types
@Composable
private fun FilterBar(scope: LibraryScope, onChange: (FeedFilter) -> Unit) {
    val filter = scope.selection
    val groups = scope.groups.orEmpty()
    val types = ChipSegment(
        ContentType.entries.map { t ->
            val on = t in filter.types
            RowChip("type/$t", on) {
                FilterChip(
                    on, { onChange(scope.toggleType(t)) }, { Text(stringResource(typeLabel(t))) },
                    leadingIcon = if (on) { { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) } } else null,
                )
            }
        },
        // why: types collapse only when nothing else is left to, so the "+N" chip stays on screen on the narrowest phone
        collapseRank = 2, title = stringResource(Res.string.groups_content_types), divider = true,
    )
    OverflowChipRow(
        listOfNotNull(
            if (groups.isEmpty()) null else groupSegment(groups, filter.groupId, stringResource(Res.string.groups_title)) { onChange(scope.selectGroup(it)) },
            types,
            frequencySegment(filter.frequencies) { f -> onChange(scope.toggleFrequency(f)) },
            categorySegment(scope.categories, filter.categories, stringResource(Res.string.groups_categories)) { c -> onChange(scope.toggleCategory(c)) },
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
                on, { onToggle(f) }, { Text(stringResource(f.label)) },
                leadingIcon = if (on) { { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) } } else null,
            )
        }
    },
    collapseRank = 0, title = stringResource(Res.string.feed_frequency), divider = true, help = stringResource(Res.string.feed_frequency_help),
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
                    stringResource(Res.string.dlmenu_card_body), Modifier.padding(top = Spacing.xs, end = Spacing.sm),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.align(Alignment.End).padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton(onLater) { Text(stringResource(Res.string.dlmenu_card_later)) }
                    FilledTonalButton(onEnable) { Text(stringResource(Res.string.dlmenu_card_on)) }
                }
            }
        }
    }
}
