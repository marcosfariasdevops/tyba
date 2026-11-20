package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryDay
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.core.library.clearHistory
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.core.library.history
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromHistory
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun dayLabel(day: HistoryDay): String = when (day) {
    HistoryDay.Today -> stringResource(Res.string.history_today)
    HistoryDay.Yesterday -> stringResource(Res.string.history_yesterday)
    is HistoryDay.On -> day.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

@Composable
internal fun HistorySection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, tabs: @Composable () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing watched"
    val entries by remember(query) { library.history(query) }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.HISTORY) }.collectAsState(null)
    val paused by remember { library.historyPaused() }.collectAsState(false)
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    Column(Modifier.fillMaxSize()) {
        if (searching && !showStats) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            OutlinedTextField(
                query, { query = it }, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs).widthIn(max = Sizes.formMax).fillMaxWidth(),
                placeholder = { Text(stringResource(Res.string.history_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { IconAction(Icons.Default.Clear, stringResource(Res.string.history_search_close), { query = ""; searching = false }) },
                singleLine = true,
            )
        } else AppBar(stringResource(Res.string.nav_library)) {
            if (!showStats) {
                BarAction(Icons.Default.Search, stringResource(Res.string.history_search), { searching = true }, text = stringResource(Res.string.common_search))
                LayoutAction(library, LayoutScreen.HISTORY, density, width)
            }
            BarAction(Icons.Default.DeleteSweep, stringResource(Res.string.history_clear), { confirmClear = true }, enabled = !entries.isNullOrEmpty())
        }
        tabs()
        if (paused) Text(
            stringResource(Res.string.history_paused_notice), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HistoryViewChips(showStats, { showStats = it }, period, { period = it })
        if (showStats) {
            WatchStatsView(library, period)
            return@Column
        }
        val current = entries
        val layout = density?.let { GridLayout(it, width) }
        when {
            layout == null -> {}
            current == null -> MediaGrid(layout) { loadingSkeletons(layout) }
            current.isEmpty() -> EmptyState(Icons.Default.History, stringResource(if (query.isBlank()) Res.string.history_empty else Res.string.history_no_matches))
            else -> {
                val days = remember(current) { groupByDay(current, LocalDate.now(zone), zone) { it.lastWatchedAtMillis } }
                MediaGrid(layout, gridState) {
                    days.forEach { (day, rows) ->
                        sectionHeader("day/$day", layout) { dayLabel(day) }
                        items(rows, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { e ->
                            val item = remember(e) { e.toPlayItem() }
                            MediaEntry(
                                item, { onPlay(item) }, layout,
                                meta = historyMeta(e),
                                actions = listOf(ItemAction(stringResource(Res.string.history_remove), Icons.Default.Delete) { scope.launch { library.removeFromHistory(e.source, e.itemId) } }),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) ConfirmDialog(
        title = stringResource(Res.string.history_clear_title),
        text = stringResource(Res.string.history_clear_body),
        confirmLabel = stringResource(Res.string.common_clear),
        destructive = true,
        onConfirm = { scope.launch { library.clearHistory() } },
        onDismiss = { confirmClear = false },
    )
}

@Composable
private fun HistoryViewChips(showStats: Boolean, onShowStats: (Boolean) -> Unit, period: StatsPeriod, onPeriod: (StatsPeriod) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(!showStats, { onShowStats(false) }, { Text(stringResource(Res.string.history_tab_items)) })
        FilterChip(showStats, { onShowStats(true) }, { Text(stringResource(Res.string.history_tab_stats)) })
        if (showStats) {
            VerticalDivider(Modifier.height(24.dp))
            StatsPeriod.entries.forEach { p -> FilterChip(p == period, { onPeriod(p) }, { Text(stringResource(p.label)) }) }
        }
    }
}

/** "Part 3 of 12 · Creator" for a multi-part item (partIndex is 1-based), else the creator. */
@Composable
private fun historyMeta(e: HistoryEntry): String? {
    val count = e.partCount?.takeIf { it >= 2 } ?: return e.creatorName
    val label = stringResource(if (e.partsKind == "episodes") Res.string.episodes_position else Res.string.parts_position, e.partIndex ?: 1, count)
    return listOfNotNull(label, e.creatorName).joinToString(" · ")
}
