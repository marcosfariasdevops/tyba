package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import io.gitlab.marcosfariasdev.tyba.core.download.DEFAULT_ARCHIVE_CAP_BYTES
import io.gitlab.marcosfariasdev.tyba.core.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.core.download.archiveCapBytes
import io.gitlab.marcosfariasdev.tyba.core.download.archiveUsedBytes
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private fun bytes(b: Long): String = if (b >= 1_000_000_000L) "%.1f GB".format(b / 1e9) else "%.0f MB".format(b / 1e6)

@Composable
fun DownloadsPane(library: Library, onPlay: (PlayItem) -> Unit) {
    val downloads = LocalPlayerUi.current.downloads
    val rows by remember { downloads.downloads() }.collectAsState(emptyList())
    val cap by library.archiveCapBytes().collectAsState(DEFAULT_ARCHIVE_CAP_BYTES)
    val manual = rows.filter { it.kind == DownloadKind.MANUAL }
    val archive = rows.filter { it.kind == DownloadKind.ARCHIVE }
    val kept = rows.filter { it.status == DownloadStatus.DONE && (it.kind == DownloadKind.MANUAL || it.pinned) }.sumOf { it.sizeBytes }

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(Res.string.downloads_header, bytes(archiveUsedBytes(rows)), bytes(cap), bytes(kept)),
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
        )
        Box(Modifier.weight(1f)) {
            if (rows.isEmpty()) {
                Text(stringResource(Res.string.downloads_empty), Modifier.align(Alignment.Center).padding(24.dp))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    for ((kind, title, list) in listOf(
                        Triple("manual", Res.string.downloads_section_manual, manual),
                        Triple("archive", Res.string.downloads_section_archive, archive),
                    )) {
                        item(key = "section/$kind") {
                            Text(
                                stringResource(title),
                                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        if (list.isEmpty()) item(key = "empty/$kind") {
                            Text(stringResource(Res.string.downloads_section_empty), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                        items(list, key = { "${it.source}/${it.itemId}" }) { e -> DownloadRow(e, onPlay) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(e: DownloadEntry, onPlay: (PlayItem) -> Unit) {
    val downloads = LocalPlayerUi.current.downloads
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val active = e.status == DownloadStatus.RUNNING || e.status == DownloadStatus.QUEUED
    val unavailable = e.status == DownloadStatus.FAILED && e.error == UNAVAILABLE_ERROR
    val total = e.totalBytes
    val status = when (e.status) {
        DownloadStatus.QUEUED -> stringResource(Res.string.downloads_queued)
        DownloadStatus.RUNNING ->
            if (total != null) stringResource(Res.string.downloads_progress, bytes(e.downloadedBytes), bytes(total))
            else stringResource(Res.string.downloads_progress_unknown, bytes(e.downloadedBytes))
        DownloadStatus.PAUSED -> stringResource(Res.string.downloads_paused)
        DownloadStatus.FAILED ->
            if (unavailable) stringResource(Res.string.downloads_unavailable)
            else stringResource(Res.string.downloads_failed, e.error.orEmpty())
        DownloadStatus.MISSING -> stringResource(Res.string.downloads_missing)
        DownloadStatus.DONE -> stringResource(Res.string.downloads_done, bytes(e.sizeBytes))
    }
    val pinned = stringResource(Res.string.downloads_pinned)
    val audio = stringResource(Res.string.downloads_audio)
    val statusLine = listOfNotNull(status, pinned.takeIf { e.pinned }, audio.takeIf { e.audioOnly }).joinToString(" · ")

    ListItem(
        modifier = if (e.status == DownloadStatus.DONE) Modifier.clickable { onPlay(e.toPlayItem()) } else Modifier,
        leadingContent = {
            Box(Modifier.size(width = 120.dp, height = 68.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                AsyncImage(e.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (active) {
                    val mod = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    if (total != null && total > 0) LinearProgressIndicator({ (e.downloadedBytes.toFloat() / total).coerceIn(0f, 1f) }, mod)
                    else if (e.status == DownloadStatus.RUNNING) LinearProgressIndicator(mod)
                    else LinearProgressIndicator({ 0f }, mod)
                }
            }
        },
        headlineContent = { Text(e.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                e.creatorName?.let { Text(it) }
                Text(statusLine)
            }
        },
        trailingContent = {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    active -> IconButton({ scope.launch { downloads.pause(e.source, e.itemId) } }) {
                        Icon(Icons.Default.Pause, stringResource(Res.string.downloads_pause))
                    }
                    e.status == DownloadStatus.PAUSED -> IconButton({ scope.launch { downloads.resume(e.source, e.itemId) } }) {
                        Icon(Icons.Default.PlayArrow, stringResource(Res.string.downloads_resume))
                    }
                    e.status == DownloadStatus.FAILED && !unavailable -> IconButton({ scope.launch { downloads.resume(e.source, e.itemId) } }) {
                        Icon(Icons.Default.Refresh, stringResource(Res.string.downloads_retry))
                    }
                    e.status == DownloadStatus.MISSING -> IconButton({ scope.launch { downloads.resume(e.source, e.itemId) } }) {
                        Icon(Icons.Default.Download, stringResource(Res.string.downloads_again))
                    }
                }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.downloads_more)) }
                    DropdownMenu(menu, { menu = false }) {
                        if (e.status != DownloadStatus.DONE && e.status != DownloadStatus.MISSING) {
                            DropdownMenuItem({ Text(stringResource(Res.string.downloads_cancel)) }, { menu = false; scope.launch { downloads.cancel(e.source, e.itemId) } })
                        }
                        if (e.status == DownloadStatus.DONE || e.status == DownloadStatus.MISSING || e.status == DownloadStatus.FAILED) {
                            DropdownMenuItem({ Text(stringResource(Res.string.downloads_delete)) }, { menu = false; confirmDelete = true })
                        }
                        DropdownMenuItem(
                            { Text(stringResource(if (e.pinned) Res.string.downloads_unpin else Res.string.downloads_pin)) },
                            { menu = false; scope.launch { downloads.setPinned(e.source, e.itemId, !e.pinned) } },
                        )
                    }
                }
            }
        },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(Res.string.downloads_delete_title)) },
            text = { Text(stringResource(Res.string.downloads_delete_body)) },
            confirmButton = {
                TextButton({ scope.launch { downloads.delete(e.source, e.itemId) }; confirmDelete = false }) {
                    Text(stringResource(Res.string.downloads_delete_confirm))
                }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(Res.string.downloads_delete_dismiss)) } },
        )
    }
}
