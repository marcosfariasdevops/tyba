package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryDay
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.clearHistory
import io.gitlab.marcosfariasdev.tyba.core.library.enqueue
import io.gitlab.marcosfariasdev.tyba.core.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.core.library.history
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromHistory
import io.gitlab.marcosfariasdev.tyba.core.library.setHistoryPaused
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HistoryPane(library: Library, onPlay: (PlayItem) -> Unit) {
    var query by remember { mutableStateOf("") }
    val entries by remember(query) { library.history(query) }.collectAsState(emptyList())
    val paused by library.historyPaused().collectAsState(false)
    val scope = rememberCoroutineScope()
    var topMenu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val groups = groupByDay(entries, LocalDate.now(zone), zone)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                query, { query = it }, Modifier.weight(1f),
                label = { Text(stringResource(Res.string.history_search)) },
                leadingIcon = { Icon(Icons.Default.Search, stringResource(Res.string.history_search_icon)) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton({ query = "" }) {
                        Icon(Icons.Default.Clear, stringResource(Res.string.history_search_clear))
                    }
                },
                singleLine = true,
            )
            Text(stringResource(Res.string.history_pause), Modifier.padding(start = 8.dp))
            Switch(paused, { scope.launch { library.setHistoryPaused(it) } }, Modifier.padding(start = 8.dp))
            Box {
                IconButton({ topMenu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.history_more)) }
                DropdownMenu(topMenu, { topMenu = false }) {
                    DropdownMenuItem({ Text(stringResource(Res.string.history_clear)) }, { topMenu = false; confirmClear = true })
                }
            }
        }
        if (paused) Text(stringResource(Res.string.history_paused_notice), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
        Box(Modifier.weight(1f)) {
            if (groups.isEmpty()) {
                val msg = if (query.isBlank()) Res.string.history_empty else Res.string.history_no_matches
                Text(stringResource(msg), Modifier.align(Alignment.Center).padding(24.dp))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    groups.forEach { (day, rows) ->
                        item(key = "day/$day") {
                            Text(
                                when (day) {
                                    HistoryDay.Today -> stringResource(Res.string.history_today)
                                    HistoryDay.Yesterday -> stringResource(Res.string.history_yesterday)
                                    is HistoryDay.On -> day.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                                },
                                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        items(rows, key = { "${it.source}/${it.itemId}" }) { e ->
                            HistoryRow(library, e, onPlay)
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(Res.string.history_clear_title)) },
            text = { Text(stringResource(Res.string.history_clear_body)) },
            confirmButton = {
                TextButton({ scope.launch { library.clearHistory() }; confirmClear = false }) {
                    Text(stringResource(Res.string.history_clear_confirm))
                }
            },
            dismissButton = { TextButton({ confirmClear = false }) { Text(stringResource(Res.string.history_cancel)) } },
        )
    }
}

@Composable
private fun HistoryRow(library: Library, e: HistoryEntry, onPlay: (PlayItem) -> Unit) {
    val scope = rememberCoroutineScope()
    val downloads = LocalPlayerUi.current.downloads
    var menu by remember { mutableStateOf(false) }
    val duration = e.durationMillis
    val progress = when {
        e.finished -> 1f
        duration != null && duration > 0 && e.positionMillis > 0 -> (e.positionMillis.toFloat() / duration).coerceIn(0f, 1f)
        else -> null
    }
    ListItem(
        modifier = Modifier.clickable { onPlay(e.toPlayItem()) },
        leadingContent = {
            Box(Modifier.size(width = 120.dp, height = 68.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                AsyncImage(e.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().align(Alignment.BottomCenter))
            }
        },
        headlineContent = { Text(e.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                e.creatorName?.let { Text(it) }
                if (e.finished) Text(stringResource(Res.string.history_watched))
            }
        },
        trailingContent = {
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.history_more)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(Res.string.history_remove)) }, { menu = false; scope.launch { library.removeFromHistory(e.source, e.itemId) } })
                    DropdownMenuItem({ Text(stringResource(Res.string.history_add_to_queue)) }, { menu = false; scope.launch { library.enqueue(e.toPlayItem()) } })
                    DropdownMenuItem({ Text(stringResource(Res.string.history_play_next)) }, { menu = false; scope.launch { library.playNext(e.toPlayItem()) } })
                    if (e.type != ContentType.LIVE) {
                        DropdownMenuItem({ Text(stringResource(Res.string.dlmenu_download)) }, { menu = false; scope.launch { downloads.download(e.toPlayItem(), audioOnly = false) } })
                        DropdownMenuItem({ Text(stringResource(Res.string.dlmenu_download_audio)) }, { menu = false; scope.launch { downloads.download(e.toPlayItem(), audioOnly = true) } })
                    }
                }
            }
        },
    )
}
