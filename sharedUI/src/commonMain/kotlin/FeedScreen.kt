package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.acceptArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.archiveOfferShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedPager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.feedPager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.feedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.refresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.refreshAndReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stopRefresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesOnScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.util.Locale

// why: the next page is asked for this many grid entries before the end, so scrolling rarely reaches the bottom first
private const val LOAD_AHEAD = 40

internal fun typeLabel(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> Res.string.type_video
    ContentType.LIVE -> Res.string.type_live
    ContentType.PODCAST -> Res.string.type_podcast
    ContentType.MUSIC -> Res.string.type_music
    ContentType.COMIC -> Res.string.type_comic
    ContentType.BOOK -> Res.string.type_book
    ContentType.AUDIOBOOK -> Res.string.type_audiobook
}

internal fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

internal fun duration(s: Long): String {
    val h = s / 3600
    val m = s / 60 % 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.getDefault(), h, m, sec) else "%d:%02d".format(Locale.getDefault(), m, sec)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun FeedScreen(library: Library, onOpenSubscriptions: () -> Unit, modifier: Modifier = Modifier, onSearchSources: (String) -> Unit = {}) {
    val search = rememberBarSearch()
    val scopeState = rememberLibraryScope(library)
    val filter = scopeState.scope
    val scope = rememberCoroutineScope()
    // why: the pager lives in the tab's memory, so a return to the Feed shows its last page in the first frame (#433); when the memory is new
    // (the activity was recreated), the saved limit makes the new pager, so the scroll position survives that too
    val memory = rememberTabMemory()
    val pager = rememberSaveable(memory, saver = Saver<FeedPager, Int>(save = { it.limit }, restore = { limit -> memory.value("feed.pager") { s -> library.feedPager(s, limit) } })) {
        memory.value("feed.pager") { s -> library.feedPager(s) }
    }
    DisposableEffect(pager) {
        pager.resume()
        onDispose { pager.pause() }
    }
    val searched = search.query.trim()
    // why: the filter must reach the pager in this composition, before the grid below reads its items; an effect would run a frame late
    @Suppress("RememberReturnType")
    remember(pager, filter.selection, searched) { pager.setFilter(filter.selection, searched) }
    val items by pager.items.collectAsState()
    val feedEnd by pager.end.collectAsState()
    val more by pager.more.collectAsState()
    val density = rememberDensity(library, LayoutScreen.FEED)
    val grouped by rememberRetained("feed.grouped", library, null) { library.groupedSubscriptions() }
    val subs = grouped?.subscriptions
    val installed = grouped?.extensions.orEmpty()
    val icons = rememberSourceIcons(library)
    val matches = rememberMatchIndex(library)
    val player = LocalPlayerUi.current
    val archiveOffer by rememberRetained("feed.archiveOffer", library, false) { library.archiveOfferShown() }
    // why: progress ticks several times a round; only the strips below read it, so the grid is not recomposed for each
    val updates = library.updates.collectAsState()
    val refreshing by remember(updates) { derivedStateOf { updates.value.running } }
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
            library.titlesOnScreen(onScreen.filter { "${it.source}/${it.itemId}" in keys }.map { SubKey(it.source, it.creatorId) }.distinct())
        }
    }

    val shell = LocalShell.current
    fun refresh(mode: RefreshMode) {
        if (refreshing) return
        followNewest = true
        library.refreshAndReport(mode)
    }
    fun refresh() = refresh(RefreshMode.SMART)

    val sources = subs.orEmpty().map { it.source }.distinct()

    val hideWatched = rememberPref(library, HideWatchedPref)
    val avatars = remember(subs) { subs.orEmpty().associate { (it.source to it.creatorId) to it.avatar } }
    val strip = remember(items, avatars) { stripChannels(items.orEmpty(), avatars) }
    var channelFilter by rememberSaveable(filter.selection, searched) { mutableStateOf<String?>(null) }
    var inspecting by remember { mutableStateOf<ChipInspect?>(null) }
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
                            FeedNarrowing(sources, installed, filter.selection.sources, { scopeState.set(filter.toggleSource(it)) }, hideWatched.value, hideWatched::set),
                            onInspect = { inspecting = it },
                        ) { scopeState.set(it) }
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
                    BarAction(Icons.Default.Stop, stringResource(Res.string.feed_stop), library::stopRefresh)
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
            RefreshStrips(library, installed) { shell.nav.openSettings(SettingsSection.UPDATES_SMART) }
            if (archiveOffer) {
                ArchiveBanner(
                    onEnable = { scope.launch { library.acceptArchiveOffer() } },
                    onLater = { scope.launch { library.declineArchiveOffer() } },
                )
            }
            if (LocalCompactWindow.current && strip.isNotEmpty()) {
                FeedChannelStrip(
                    strip,
                    channelFilter,
                    onSelect = { channelFilter = it },
                    onOpen = { shell.nav.openChannel(ChannelRoute(it.source, it.creatorId, it.name, it.avatar)) },
                    onAll = onOpenSubscriptions,
                )
            }
            RefreshBox(refreshing, ::refresh) {
                val current = items
                val layout = gridLayout(density, width)
                val feedList = StoredList.Feed(filter.selection, pager.limit, searched)
                when (feedView(current, subs, filter.narrowed || searched.isNotEmpty(), hideWatched.value)) {
                    FeedView.LOADING ->
                        MediaGrid(layout, margin = margin) { loadingSkeletons(layout) }

                    FeedView.NO_SUBSCRIPTIONS ->
                        EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_subs), actionLabel = stringResource(Res.string.feed_empty_open_subscriptions), onAction = onOpenSubscriptions)

                    FeedView.FILTERED_EMPTY -> GateOrEmpty(library, feedList) {
                        if (searched.isNotEmpty()) {
                            EmptyState(Icons.Default.Search, stringResource(Res.string.feed_search_empty, searched), actionLabel = stringResource(Res.string.feed_search_sources), onAction = { onSearchSources(searched) })
                        } else {
                            EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(Res.string.feed_clear_filters), onAction = { scopeState.set(FeedFilter()) })
                        }
                    }

                    FeedView.ALL_WATCHED ->
                        EmptyState(Icons.Default.VisibilityOff, stringResource(Res.string.feed_empty_all_watched), actionLabel = stringResource(Res.string.feed_show_watched), onAction = { hideWatched.set(false) })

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
    inspecting?.let { target ->
        ChipChannelsDialog(
            library = library,
            target = target,
            onDismiss = { inspecting = null },
            onManage = { shell.nav.openGroups(it) },
        )
    }
}

@Composable
private fun RefreshStrips(library: Library, installed: List<InstalledExtension>, onOpenHeavy: () -> Unit) {
    val updates by library.updates.collectAsState()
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
