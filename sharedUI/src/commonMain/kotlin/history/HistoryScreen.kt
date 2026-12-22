package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.collapseRuns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardFact
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkGroupUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryMeta
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryRangesText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilteredList
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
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
        // why: stats is a page under History, as in Tracking: its icon opens it and Back returns to the list
        AppBar(
            if (showStats) stringResource(Res.string.history_tab_stats) else bar.title,
            if (showStats) ({ events.onStats(false) }) else bar.onBack,
            search = if (showStats) null else search.spec(stringResource(Res.string.history_search)),
            scroll = scroll,
        ) {
            if (!showStats) {
                ViewAction(LayoutScreen.HISTORY, density, width, events.onDensity)
                IconAction(Icons.Outlined.Insights, stringResource(Res.string.history_tab_stats), { events.onStats(true) })
            }
            OverflowAction { close ->
                OverflowItem(stringResource(Res.string.history_clear), Icons.Default.DeleteSweep, enabled = state.held) {
                    close()
                    confirmClear = true
                }
            }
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
                if (state.devices.isNotEmpty()) DeviceChips(state.devices, state.device, events.onDevice)
                FacetFilterBar(filters, state.filter, "history") { facetName(it, installed) }
                val layout = gridLayout(density, mainWidth)
                when {
                    entries == null -> MediaGrid(layout) { loadingSkeletons(layout, delayed = true) }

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

/** The [entries] by day, the chapters of a run together under one card. */
@Composable
private fun EntryList(entries: List<HistoryEntry>, state: HistoryUiState, layout: GridLayout, gridState: LazyGridState, events: HistoryEvents, onPlay: (PlayItem) -> Unit) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val installed = state.sources.installed.orEmpty()
    val icons = state.sources.sourceIcons
    val matches = state.matches
    val days = remember(entries) {
        groupByDay(entries, Clock.System.todayIn(zone), zone) { it.lastWatchedAtMillis }.map { (day, rows) -> day to collapseRuns(rows) }
    }
    val expanded = state.expanded
    MediaGrid(layout, gridState) {
        days.forEach { (day, rows) ->
            sectionHeader("day/$day", layout) { dayLabel(day) }
            val shown = rows.flatMap { r -> if (r is HistoryRow.Run && runKey(r) in expanded) listOf(r) + r.entries.map { HistoryRow.Single(it) } else listOf(r) }
            items(shown, key = { r -> if (r is HistoryRow.Run) runKey(r) else "${r.latest.source}/${r.latest.itemId}" }, contentType = { "item" }) { r ->
                val e = r.latest
                val ui = remember(e, state.items) { state.items["${e.source}/${e.itemId}"] ?: MediaItemUi(e.toPlayItem()) }
                val item = ui.item
                val extras = copyExtras(e.source, e.itemId, matches, installed, icons, onPlay)
                val remove = ItemAction(stringResource(Res.string.history_remove), Icons.Default.Delete) {
                    events.onRemove(if (r is HistoryRow.Run) r.entries else listOf(e))
                }
                if (r is HistoryRow.Run) {
                    val key = runKey(r)
                    val open = key in expanded
                    val terms = Terms.of(e.type)
                    val term = stringResource(terms.entry.titleRes())
                    val seriesId = e.entry?.seriesId.orEmpty()
                    WorkGroupCard(
                        WorkGroupUi(
                            key = key,
                            title = e.entry?.seriesTitle ?: e.title,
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
                        open,
                        { events.onToggleRun(key) },
                        actions = listOf(remove) + extras.actions,
                        copies = extras.copies,
                    )
                } else {
                    MediaEntry(
                        ui,
                        events.menu,
                        { onPlay(item) },
                        layout,
                        meta = historyMeta(e, extras.copies),
                        beside = if (e.type.readable) chapterFacts(e) else null,
                        source = extras.source,
                        actions = listOf(remove) + extras.actions,
                        copies = extras.copies,
                    )
                }
            }
        }
    }
}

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

/** "Part 3 of 12 · Creator" for a multi-part item (partIndex is 1-based), else the creator; an entry names "Series · S2 E5" in its place. */
@Composable
internal fun historyMeta(e: HistoryEntry, copies: List<FeedItem> = emptyList()): String? {
    val creator = e.toPlayItem().channelTargets(copies).map { it.creator }.channelLabel().ifEmpty { e.creatorName }
    val who = listOfNotNull(e.entry?.let { entryMeta(it, Terms.of(e.type)) } ?: creator, pageProgress(e)).joinToString(" · ").ifEmpty { null }
    val count = e.partCount?.takeIf { it >= 2 } ?: return who
    val res = when {
        e.type == ContentType.AUDIOBOOK -> CoreRes.string.chapters_position
        e.partsKind == "episodes" -> CoreRes.string.episodes_position
        else -> CoreRes.string.parts_position
    }
    val label = stringResource(res, e.partIndex ?: 1, count)
    return listOfNotNull(label, who).joinToString(" · ")
}
