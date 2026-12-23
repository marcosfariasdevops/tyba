package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.collapseRuns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardFact
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedCell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedPlan
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedSlot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewOptions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryMeta
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryRangesText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.justifiedPlan
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.metaLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rowRule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.viewIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilteredList
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.quickFamily
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.copyExtras
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_row_chapter_percent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_device_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_device_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_device_unknown
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_paused_notice
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_tab_stats
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.uicore.resources.chapters_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.episodes_position
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.parts_position
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/**
 * Library › History (docs/ui.md): the entries by day, narrowed by the search, the device chips and the filters, with Stats as a page under it. Its state is [viewModel]'s.
 */
@Composable
internal fun HistoryScreen(onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar, viewModel: HistoryViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryContent(
        state,
        viewModel.query,
        viewModel.filters,
        HistoryEvents(
            viewModel::search,
            viewModel::selectDevice,
            viewModel::showStats,
            viewModel::selectPeriod,
            viewModel::toggleRun,
            viewModel::remove,
            viewModel::clear,
            viewModel::setDensity,
            viewModel::turnSfwOff,
            viewModel.menu,
        ),
        onPlay,
        width,
        bar,
    )
}

/** What the History section asks of its ViewModel; each is one of [HistoryViewModel]'s functions. */
internal class HistoryEvents(
    val onQuery: (String) -> Unit,
    val onDevice: (DeviceFilter) -> Unit,
    val onStats: (Boolean) -> Unit,
    val onPeriod: (StatsPeriod) -> Unit,
    val onToggleRun: (String) -> Unit,
    val onRemove: (List<HistoryEntry>) -> Unit,
    val onClear: () -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val menu: ItemMenuEvents,
)

@Composable
private fun HistoryContent(state: HistoryUiState, query: String, filters: FacetFilters, events: HistoryEvents, onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar) {
    val search = rememberBarSearch(query, events.onQuery)
    val showStats = state.showStats
    val entries = state.entries
    val density = state.density
    var confirmClear by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, gridState)

    val scroll = rememberBarScroll(if (showStats) BarKind.Small else BarKind.Search)
    Column(Modifier.fillMaxSize()) {
        // why: stats is a page under History, as in Tracking: the overflow menu opens it and Back returns to the list
        AppBar(
            if (showStats) stringResource(Res.string.history_tab_stats) else bar.title,
            if (showStats) ({ events.onStats(false) }) else bar.onBack,
            search = if (showStats) null else search.spec(stringResource(Res.string.history_search)),
            scroll = scroll,
        ) {
            HistoryActions(state, width, events) { confirmClear = true }
        }
        if (showStats) {
            Column(Modifier.fillMaxSize().barScroll(scroll)) {
                if (state.paused) PausedNotice()
                PeriodChips(state.period, events.onPeriod)
                if (state.devices.isNotEmpty()) DeviceChips(state.devices, state.device, events.onDevice)
                WatchStatsView(state.stats, state.period)
            }
            return@Column
        }
        val installed = state.sources.installed.orEmpty()
        FacetFilteredList(filters, state.filter, width, "history", name = { facetName(it, installed) }) { mainWidth ->
            // why: only the list moves the bar; the editor's pane scrolling it away would change the pane's own height under the scroll
            Column(Modifier.fillMaxSize().barScroll(scroll)) {
                if (state.paused) PausedNotice()
                FacetFilterBar(filters, state.filter, "history") { facetName(it, installed) }
                if (state.devices.isNotEmpty()) DeviceChips(state.devices, state.device, events.onDevice)
                val layout = gridLayout(density, mainWidth)
                when {
                    entries == null -> {
                        val plan = if (layout.justified) rememberPlan(LoadingAspects, layout) else null
                        MediaGrid(layout, plan = plan) { loadingSkeletons(layout, count = LoadingAspects.size, delayed = true, plan = plan) }
                    }

                    entries.isNotEmpty() -> EntryList(entries, state, layout, gridState, events, onPlay)

                    query.isBlank() && !state.held -> GateOrEmpty(state.hiddenBy, events.onSfwOff) { EmptyState(Icons.Default.History, stringResource(Res.string.history_empty)) }

                    else -> NoMatchState(Icons.Default.History, {
                        events.onQuery("")
                        filters.clear()
                    })
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(Res.string.history_clear_title),
            text = stringResource(Res.string.history_clear_body),
            confirmLabel = stringResource(CoreRes.string.common_clear),
            destructive = true,
            onConfirm = events.onClear,
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun PausedNotice() = Text(
    stringResource(Res.string.history_paused_notice),
    Modifier.padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** What History does as a whole: its layout, in the bar from medium width and in the overflow menu on compact windows, Statistics and clearing it ([onClear]). */
@Composable
private fun HistoryActions(state: HistoryUiState, width: Dp, events: HistoryEvents, onClear: () -> Unit) {
    var viewOpen by remember { mutableStateOf(false) }
    // why: a phone's search field needs the room of a second button
    val beside = LocalShell.current.window.atLeastMedium
    if (!state.showStats && beside) ViewAction(LayoutScreen.HISTORY, state.density, width, events.onDensity)
    Box {
        OverflowAction { close ->
            if (!state.showStats) {
                if (!beside) {
                    OverflowItem(stringResource(CoreRes.string.feed_view), viewIcon(state.density)) {
                        close()
                        viewOpen = true
                    }
                }
                OverflowItem(stringResource(Res.string.history_tab_stats), Icons.Outlined.Insights) {
                    close()
                    events.onStats(true)
                }
            }
            OverflowItem(stringResource(Res.string.history_clear), Icons.Default.DeleteSweep, enabled = state.held) {
                close()
                onClear()
            }
        }
        if (viewOpen) ViewOptions(LayoutScreen.HISTORY, state.density, width, events.onDensity, { viewOpen = false })
    }
}

/** History mixes shapes in justified rows, as the Feed's Recent does; a list, and one card per row, keep columns of one width. */
private val GridLayout.justified: Boolean get() = !list && (density.columns == null || columns > 1)

/** The shapes of the first load: a video's, the most common card. */
private val LoadingAspects = List(12) { CardShape.LANDSCAPE.aspect }

/** The [JustifiedPlan] of cards of these [aspects] in [layout]; [dayStarts] are the cards a day begins with. */
@Composable
private fun rememberPlan(aspects: List<Float>, layout: GridLayout, dayStarts: Set<Int> = emptySet()): JustifiedPlan {
    val rowWidth = layout.width - LocalGridMargin.current * 2
    // why: a layout is a new object at every recomposition, so the plan is kept by the rule read from it
    val rule = rowRule(layout, rowWidth, LocalCompactWindow.current, LocalDensity.current.fontScale)
    return remember(aspects, rowWidth, rule, dayStarts) { justifiedPlan(aspects, rowWidth, rule, dayStarts) }
}

/** A [row] as the list shows it; [inRun] is an entry listed under its open run, which already names the work. */
@Immutable
private data class ShownRow(val row: HistoryRow, val inRun: Boolean = false)

/** This row's key, the same while its newest entry is. */
private val HistoryRow.key: String get() = if (this is HistoryRow.Run) runKey(this) else "${latest.source}/${latest.itemId}"

/** The artwork's shape: an entry of a work, and a run of them, stand for the work, so they have its cover's. */
private val HistoryRow.shape: CardShape get() = cardShape(latest.type, if (latest.entry != null) ItemKind.SERIES else latest.itemKind)

/** The [entries] by day, the chapters of a run together under one card. */
@Composable
private fun EntryList(entries: List<HistoryEntry>, state: HistoryUiState, layout: GridLayout, gridState: LazyGridState, events: HistoryEvents, onPlay: (PlayItem) -> Unit) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val days = remember(entries) {
        groupByDay(entries, Clock.System.todayIn(zone), zone) { it.lastWatchedAtMillis }.map { (day, rows) -> day to collapseRuns(rows) }
    }
    val sections = remember(days, state.expanded) {
        days.map { (day, rows) -> day to rows.flatMap { r -> if (r is HistoryRow.Run && r.key in state.expanded) listOf(ShownRow(r)) + r.entries.map { ShownRow(HistoryRow.Single(it), inRun = true) } else listOf(ShownRow(r)) } }
    }
    if (!layout.justified) {
        MediaGrid(layout, gridState) {
            sections.forEach { (day, rows) ->
                sectionHeader("day/$day", layout) { dayLabel(day) }
                items(rows, key = { it.row.key }, contentType = { "item" }) { HistoryCard(it, state, layout, null, false, events, onPlay) }
            }
        }
        return
    }
    val cards = remember(sections) { sections.flatMap { it.second } }
    val aspects = remember(cards) { cards.map { it.row.shape.aspect } }
    val dayStarts = remember(sections) { sections.runningFold(0) { at, (_, rows) -> at + rows.size }.zip(sections) { at, (day, _) -> at to day }.toMap() }
    val today = sections.firstOrNull()?.takeIf { it.first == HistoryDay.Today }?.second.orEmpty().size
    val plan = rememberPlan(aspects, layout, dayStarts.keys)
    MediaGrid(layout, gridState, plan = plan) {
        itemsIndexed(cards, key = { _, r -> r.row.key }, span = { i, _ -> GridItemSpan(plan.span(maxLineSpan, i)) }, contentType = { _, _ -> "item" }) { i, r ->
            JustifiedSlot(plan.cells[i], dayStarts[i]?.let { dayLabel(it) }) { HistoryCard(r, state, layout, plan.cells[i], i < today, events, onPlay) }
        }
    }
}

/** The card of [shown]; in a justified row ([cell]) an entry of a work goes by the work's name and cover (custom first, then the poster), and any other opened [today] says how long ago. */
@Composable
private fun HistoryCard(shown: ShownRow, state: HistoryUiState, layout: GridLayout, cell: JustifiedCell?, today: Boolean, events: HistoryEvents, onPlay: (PlayItem) -> Unit) {
    val r = shown.row
    val e = r.latest
    val ui = remember(e, state.items) { state.items["${e.source}/${e.itemId}"] ?: MediaItemUi(e.toPlayItem()) }
    val item = ui.item
    val extras = copyExtras(e.source, e.itemId, state.matches, state.sources.installed.orEmpty(), state.sources.sourceIcons, onPlay)
    val remove = ItemAction(stringResource(Res.string.history_remove), Icons.Default.Delete) { events.onRemove(if (r is HistoryRow.Run) r.entries else listOf(e)) }
    val actions = listOf(remove) + extras.actions
    val work = e.entry
    if (r is HistoryRow.Run) {
        val terms = Terms.of(e.type)
        val term = stringResource(terms.entry.titleRes())
        val seriesId = work?.seriesId.orEmpty()
        WorkGroupCard(
            WorkGroupUi(
                key = r.key,
                title = work?.seriesTitle ?: e.title,
                contentType = e.type,
                primary = ui,
                countLine = entryCountText(terms.entry, r.entries.size),
                numbersLine = entryRangesText(terms, r.entries.map { it.entry?.number }),
                expandLabel = stringResource(CoreRes.string.entries_show, term),
                collapseLabel = stringResource(CoreRes.string.entries_hide, term),
                poster = state.art.poster(e.source, seriesId),
                cover = state.art.cover(e.source, seriesId),
                source = extras.source,
            ),
            events.menu,
            layout,
            { onPlay(item) },
            r.key in state.expanded,
            { events.onToggleRun(r.key) },
            actions = actions,
            copies = extras.copies,
            cell = cell,
        )
    } else if (cell != null && work != null) {
        val family = e.type.feedKind(series = true)
        val cover = state.art.cover(e.source, work.seriesId)
        val poster = state.art.poster(e.source, work.seriesId)
        // why: the card stands for the work, so the work's artwork goes before the image pinned for this one entry of it
        val shownUi = remember(ui, cover, poster) { MediaItemUi(item, ui.status, ui.queued, cover ?: ui.pinnedThumbnail.takeIf { poster == null }) }
        val place = listOfNotNull(partPosition(e), entryPlace(e)).joinToString(" · ").ifEmpty { null }
        MediaEntry(
            shownUi,
            events.menu,
            { onPlay(item) },
            layout,
            // why: a source often titles an entry by its number alone, which the place says already
            meta = listOfNotNull(place, e.title.takeIf { it != work.seriesTitle && !shown.inRun }).joinToString(" · ").ifEmpty { e.creatorName },
            compactMeta = place ?: e.creatorName,
            badge = stringResource(family.itemLabel).takeIf { state.filter.picks.quickFamily != family },
            source = extras.source,
            shape = r.shape,
            art = poster,
            actions = actions,
            copies = extras.copies,
            cell = cell,
            title = work.seriesTitle.takeUnless { shown.inRun },
        )
    } else {
        // why: without the facts beside its cover, a book says how far it was read under its title
        val meta = listOfNotNull(historyMeta(e, extras.copies), if (cell == null) null else bookPercent(e)).joinToString(" · ").ifEmpty { null }
        MediaEntry(
            ui,
            events.menu,
            { onPlay(item) },
            layout,
            meta = if (today) metaLine(meta, e.lastWatchedAtMillis) else meta,
            compactMeta = meta,
            beside = if (e.type.readable && cell == null) chapterFacts(e) else null,
            source = extras.source,
            creatorAvatar = if (cell == null) null else CreatorAvatar(state.art.poster(e.source, e.creatorId.orEmpty())),
            actions = actions,
            copies = extras.copies,
            cell = cell,
        )
    }
}

/** Where an entry stands in its work and how far it was read: "S1 E1", "Ch. 12 · p. 8/24", "Ch. 3 · 42%"; null when its source tells neither. */
@Composable
private fun entryPlace(e: HistoryEntry): String? = listOfNotNull(e.entry?.let { entryLabel(Terms.of(e.type), it.section, it.number) }, bookPercent(e) ?: pageProgress(e)).joinToString(" · ").ifEmpty { null }

/** How far a book was read, "42%"; null for anything else and for a finished one. */
@Composable
private fun bookPercent(e: HistoryEntry): String? = e.progress.percent?.takeIf { e.type == ContentType.BOOK }?.let { stringResource(CoreRes.string.book_row_percent, it) }

@Composable
private fun PeriodChips(period: StatsPeriod, onPeriod: (StatsPeriod) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatsPeriod.entries.forEach { p -> FilterChip(p == period, { onPeriod(p) }, { Text(stringResource(p.label)) }) }
    }
}

/** All, then one chip per device (docs/sync.md). */
@Composable
private fun DeviceChips(devices: List<DeviceChoice>, selected: DeviceFilter, onSelect: (DeviceFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(selected == DeviceFilter.All, { onSelect(DeviceFilter.All) }, { Text(stringResource(Res.string.history_device_all)) })
        devices.forEach { d ->
            val label = when {
                d.thisDevice -> stringResource(Res.string.history_device_this)
                d.filter == DeviceFilter.Unknown -> stringResource(Res.string.history_device_unknown)
                else -> d.name.orEmpty()
            }
            FilterChip(selected == d.filter, { onSelect(d.filter) }, { Text(label) })
        }
    }
}

/** A comic or book chapter's place and the page reached, each on a line of its own beside its cover. */
@Composable
private fun chapterFacts(e: HistoryEntry): List<CardFact> = if (e.type == ContentType.BOOK) bookFacts(e) else comicFacts(e)

// why: a book has no page count, only a place in the text as a percent; a finished book has no percent, like a finished comic has no page label.
@Composable
private fun bookFacts(e: HistoryEntry): List<CardFact> {
    val percent = e.progress.percent
    val number = e.entry?.number?.let { entryNumberText(it) }
    val text = when {
        percent == null -> null
        number != null -> stringResource(Res.string.book_row_chapter_percent, number, percent)
        else -> stringResource(CoreRes.string.book_row_percent, percent)
    }
    return listOfNotNull(
        (e.entry?.let { entryLabel(Terms.of(e.type), it.section, it.number) } ?: e.title).let { CardFact(Icons.Outlined.Bookmark, it) },
        text?.let { CardFact(Icons.Outlined.AutoStories, it) },
    )
}

@Composable
private fun comicFacts(e: HistoryEntry): List<CardFact> = listOfNotNull(
    (e.entry?.let { entryLabel(Terms.of(e.type), it.section, it.number) } ?: e.title).let { CardFact(Icons.Outlined.Bookmark, it) },
    e.progress.pageLabel?.let { CardFact(Icons.Outlined.AutoStories, "${it.page} / ${it.count}") },
)

private fun runKey(r: HistoryRow.Run): String = "run/${r.latest.source}/${checkNotNull(r.latest.entry).seriesId}/${r.latest.itemId}"

/** "Part 3 of 12 · Creator" for a multi-part item, else the creator; an entry names "Series · S2 E5" in its place. */
@Composable
internal fun historyMeta(e: HistoryEntry, copies: List<FeedItem> = emptyList()): String? {
    val creator = e.toPlayItem().channelTargets(copies).map { it.creator }.channelLabel().ifEmpty { e.creatorName }
    val who = listOfNotNull(e.entry?.let { entryMeta(it, Terms.of(e.type)) } ?: creator, pageProgress(e)).joinToString(" · ").ifEmpty { null }
    return listOfNotNull(partPosition(e), who).joinToString(" · ").ifEmpty { null }
}

/** "Part 3 of 12" for a multi-part item (partIndex is 1-based), in what its parts are called; null for any other. */
@Composable
private fun partPosition(e: HistoryEntry): String? {
    val count = e.partCount?.takeIf { it >= 2 } ?: return null
    val res = when {
        e.type == ContentType.AUDIOBOOK -> CoreRes.string.chapters_position
        e.partsKind == "episodes" -> CoreRes.string.episodes_position
        else -> CoreRes.string.parts_position
    }
    return stringResource(res, e.partIndex ?: 1, count)
}
