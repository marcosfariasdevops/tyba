package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryDay
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.clearHistory
import io.gitlab.marcosfariasdev.tyba.core.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.core.library.history
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromHistory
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
fun HistoryScreen(library: Library, onPlay: (PlayItem) -> Unit) {
    var query by remember { mutableStateOf("") }
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing watched"
    val entries by remember(query) { library.history(query) }.collectAsState(null)
    val paused by remember { library.historyPaused() }.collectAsState(false)
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val zone = remember { ZoneId.systemDefault() }

    Column(Modifier.fillMaxSize()) {
        if (searching) Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query, { query = it }, Modifier.weight(1f),
                label = { Text(stringResource(Res.string.history_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { IconAction(Icons.Default.Clear, stringResource(Res.string.history_search_close), { query = ""; searching = false }) },
                singleLine = true,
            )
        } else AppBar(stringResource(Res.string.nav_history)) {
            IconAction(Icons.Default.Search, stringResource(Res.string.history_search_icon), { searching = true })
            IconAction(Icons.Default.DeleteSweep, stringResource(Res.string.history_clear), { confirmClear = true }, enabled = !entries.isNullOrEmpty())
        }
        if (paused) Text(
            stringResource(Res.string.history_paused_notice), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.weight(1f)) {
            val current = entries
            when {
                current == null -> LoadingRows()
                current.isEmpty() -> EmptyState(Icons.Default.History, stringResource(if (query.isBlank()) Res.string.history_empty else Res.string.history_no_matches))
                else -> {
                    val days = remember(current) { groupByDay(current, LocalDate.now(zone), zone) { it.lastWatchedAtMillis } }
                    LazyColumn(Modifier.fillMaxSize()) {
                        days.forEach { (day, rows) ->
                            item(key = "day/$day") { SectionHeader(dayLabel(day)) }
                            items(rows, key = { "${it.source}/${it.itemId}" }) { e -> HistoryRow(library, e, onPlay) }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) ConfirmDialog(
        title = stringResource(Res.string.history_clear_title),
        text = stringResource(Res.string.history_clear_body),
        confirmLabel = stringResource(Res.string.history_clear_confirm),
        destructive = true,
        onConfirm = { scope.launch { library.clearHistory() } },
        onDismiss = { confirmClear = false },
    )
}

@Composable
private fun HistoryRow(library: Library, e: HistoryEntry, onPlay: (PlayItem) -> Unit) {
    val scope = rememberCoroutineScope()
    val item = remember(e) { e.toPlayItem() }
    MediaRow(
        item, { onPlay(item) },
        progress = watchProgress(e.finished, e.positionMillis, e.durationMillis),
        watched = e.finished,
        actions = listOf(ItemAction(stringResource(Res.string.history_remove), Icons.Default.Delete) { scope.launch { library.removeFromHistory(e.source, e.itemId) } }),
    )
}
