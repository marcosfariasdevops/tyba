package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.collapseRuns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deviceChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.history
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.portraitArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeFromHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_row_chapter_percent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chapters_position
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_chapter_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.episodes_position
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_clear_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_device_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_device_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_device_unknown
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_no_matches
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_paused_notice
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_run_collapse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_run_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_run_expand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_tab_stats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_yesterday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.parts_position
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

@Composable
internal fun dayLabel(day: HistoryDay): String = when (day) {
    HistoryDay.Today -> stringResource(Res.string.history_today)
    HistoryDay.Yesterday -> stringResource(Res.string.history_yesterday)
    is HistoryDay.On -> localizedDate(day.date, TextLength.MEDIUM)
}

@Composable
internal fun HistorySection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar) {
    val search = rememberBarSearch()
    val query = search.query
    var showStats by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing watched"
    var device by remember { mutableStateOf<DeviceFilter>(DeviceFilter.All) }
    val devices by rememberRetained("history.devices", library, emptyList()) { library.deviceChoices() }
    // why: a chip that went away (a removed device with no entries left) falls back to All
    val filter = device.takeIf { d -> d == DeviceFilter.All || devices.any { it.filter == d } } ?: DeviceFilter.All
    val entries by rememberRetained("history.entries", query to filter, null) { library.history(query, filter) }
    val density = rememberDensity(library, LayoutScreen.HISTORY)
    val paused = rememberPref(library, HistoryPausedPref).value
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    val zone = remember { TimeZone.currentSystemDefault() }
    val gridState = rememberLazyGridState()
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    val installed = rememberInstalled(library).orEmpty()
    val icons = rememberSourceIcons(library)
    val matches = rememberMatchIndex(library)
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    val scroll = rememberBarScroll(if (showStats) BarKind.Small else BarKind.Search)
    Column(Modifier.fillMaxSize().barScroll(scroll)) {
        // why: stats is a page under History, as in Tracking: its icon opens it and Back returns to the list
        AppBar(
            if (showStats) stringResource(Res.string.history_tab_stats) else bar.title,
            if (showStats) ({ showStats = false }) else bar.onBack,
            search = if (showStats) null else search.spec(stringResource(Res.string.history_search)),
            scroll = scroll,
        ) {
            if (!showStats) {
                ViewAction(library, LayoutScreen.HISTORY, density, width)
                IconAction(Icons.Outlined.Insights, stringResource(Res.string.history_tab_stats), { showStats = true })
            }
            OverflowAction { close ->
                OverflowItem(stringResource(Res.string.history_clear), Icons.Default.DeleteSweep, enabled = !entries.isNullOrEmpty()) {
                    close()
                    confirmClear = true
                }
            }
        }
        if (paused) {
            Text(
                stringResource(Res.string.history_paused_notice),
                Modifier.padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showStats) PeriodChips(period) { period = it }
        if (devices.isNotEmpty()) DeviceChips(devices, filter) { device = it }
        if (showStats) {
            WatchStatsView(library, period, filter)
            return@Column
        }
        val current = entries
        val layout = gridLayout(density, width)
        when {
            current == null -> MediaGrid(layout) { loadingSkeletons(layout) }

            current.isEmpty() && query.isBlank() -> GateOrEmpty(library, StoredList.History) { EmptyState(Icons.Default.History, stringResource(Res.string.history_empty)) }

            current.isEmpty() -> EmptyState(Icons.Default.History, stringResource(Res.string.history_no_matches))

            else -> {
                val days = remember(current) {
                    groupByDay(current, Clock.System.todayIn(zone), zone) { it.lastWatchedAtMillis }.map { (day, rows) -> day to collapseRuns(rows) }
                }
                MediaGrid(layout, gridState) {
                    days.forEach { (day, rows) ->
                        sectionHeader("day/$day", layout) { dayLabel(day) }
                        val shown = rows.flatMap { r -> if (r is HistoryRow.Run && runKey(r) in expanded) listOf(r) + r.entries.map { HistoryRow.Single(it) } else listOf(r) }
                        items(shown, key = { r -> if (r is HistoryRow.Run) runKey(r) else "${r.latest.source}/${r.latest.itemId}" }, contentType = { "item" }) { r ->
                            val e = r.latest
                            val item = remember(e) { e.toPlayItem() }
                            val extras = copyExtras(e.source, e.itemId, matches, installed, icons)
                            val remove = ItemAction(stringResource(Res.string.history_remove), Icons.Default.Delete) {
                                scope.launch { (if (r is HistoryRow.Run) r.entries else listOf(e)).forEach { library.removeFromHistory(it.source, it.itemId) } }
                            }
                            if (r is HistoryRow.Run) {
                                val key = runKey(r)
                                val open = key in expanded
                                MediaEntry(
                                    item,
                                    { onPlay(item) },
                                    layout,
                                    meta = e.entry?.seriesTitle,
                                    portrait = true,
                                    beside = runFacts(r),
                                    source = extras.source,
                                    actions = listOf(remove) + extras.actions,
                                    primary = ItemAction(
                                        stringResource(if (open) Res.string.history_run_collapse else Res.string.history_run_expand),
                                        if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    ) { expanded = if (open) expanded - key else expanded + key },
                                )
                            } else {
                                MediaEntry(
                                    item,
                                    { onPlay(item) },
                                    layout,
                                    meta = historyMeta(e, extras.copies),
                                    portrait = e.type.portraitArt,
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
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(Res.string.history_clear_title),
            text = stringResource(Res.string.history_clear_body),
            confirmLabel = stringResource(Res.string.common_clear),
            destructive = true,
            onConfirm = { scope.launch { library.clearHistory() } },
            onDismiss = { confirmClear = false },
        )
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
        else -> stringResource(Res.string.book_row_percent, percent)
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

// why: chapters within 1.0 of each other read as one range ("1–5, 8"); unknown numbers are left out.
internal fun chapterRangesText(numbers: List<Double?>): String {
    val sorted = numbers.filterNotNull().distinct().sorted()
    if (sorted.isEmpty()) return ""
    val ranges = mutableListOf<Pair<Double, Double>>()
    var start = sorted.first()
    var end = start
    for (n in sorted.drop(1)) {
        if (n - end <= 1.0) {
            end = n
        } else {
            ranges += start to end
            start = n
            end = n
        }
    }
    ranges += start to end
    return ranges.joinToString(", ") { (a, b) -> if (a == b) entryNumberText(a) else "${entryNumberText(a)}–${entryNumberText(b)}" }
}

@Composable
private fun runFacts(r: HistoryRow.Run): List<CardFact> {
    val numbers = r.entries.map { it.entry?.number }
    val text = chapterRangesText(numbers)
    val contiguous = !text.contains(", ")
    val label = stringResource(Res.string.entry_chapter_short, text) +
        if (contiguous) "" else " · " + pluralStringResource(Res.plurals.history_run_count, r.entries.size, r.entries.size)
    return listOfNotNull(
        CardFact(Icons.Outlined.Bookmark, label),
        r.latest.progress.pageLabel?.let { CardFact(Icons.Outlined.AutoStories, "${it.page} / ${it.count}") },
    )
}

/** "Part 3 of 12 · Creator" for a multi-part item (partIndex is 1-based), else the creator; an entry names "Series · S2 E5" in its place. */
@Composable
private fun historyMeta(e: HistoryEntry, copies: List<FeedItem> = emptyList()): String? {
    val creator = e.toPlayItem().channelTargets(copies).map { it.creator }.channelLabel().ifEmpty { e.creatorName }
    val who = listOfNotNull(e.entry?.let { entryMeta(it, Terms.of(e.type)) } ?: creator, pageProgress(e)).joinToString(" · ").ifEmpty { null }
    val count = e.partCount?.takeIf { it >= 2 } ?: return who
    val res = when {
        e.type == ContentType.AUDIOBOOK -> Res.string.chapters_position
        e.partsKind == "episodes" -> Res.string.episodes_position
        else -> Res.string.parts_position
    }
    val label = stringResource(res, e.partIndex ?: 1, count)
    return listOfNotNull(label, who).joinToString(" · ")
}
