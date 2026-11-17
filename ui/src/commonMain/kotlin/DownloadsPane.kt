package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing downloaded"
    val loaded by remember { downloads.downloads() }.collectAsState(null)
    val cap by remember { library.archiveCapBytes() }.collectAsState(DEFAULT_ARCHIVE_CAP_BYTES)
    val rows = loaded
    when {
        rows == null -> LoadingRows()
        rows.isEmpty() -> EmptyState(Icons.Default.Download, stringResource(Res.string.downloads_empty))
        else -> {
            val kept = rows.filter { it.status == DownloadStatus.DONE && (it.kind == DownloadKind.MANUAL || it.pinned) }.sumOf { it.sizeBytes }
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "usage") {
                    Text(
                        stringResource(Res.string.downloads_header, bytes(archiveUsedBytes(rows)), bytes(cap), bytes(kept)),
                        Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.md),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                for ((kind, title) in listOf(DownloadKind.MANUAL to Res.string.downloads_section_manual, DownloadKind.ARCHIVE to Res.string.downloads_section_archive)) {
                    val list = rows.filter { it.kind == kind }
                    item(key = "section/$kind") { SectionHeader(stringResource(title)) }
                    if (list.isEmpty()) item(key = "empty/$kind") {
                        Text(
                            stringResource(Res.string.downloads_section_empty), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(list, key = { "${it.source}/${it.itemId}" }) { e -> DownloadRow(e, onPlay) }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(e: DownloadEntry, onPlay: (PlayItem) -> Unit) {
    val downloads = LocalPlayerUi.current.downloads
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val item = remember(e) { e.toPlayItem() }
    val done = e.status == DownloadStatus.DONE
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
    val problem = e.status == DownloadStatus.FAILED || e.status == DownloadStatus.MISSING

    MediaRow(
        item,
        onClick = if (done) { { onPlay(item) } } else null,
        status = listOfNotNull(status, pinned.takeIf { e.pinned }, audio.takeIf { e.audioOnly }).joinToString(" \u00b7 "),
        statusColor = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        progress = if (!done && !problem && total != null && total > 0) (e.downloadedBytes.toFloat() / total).coerceIn(0f, 1f) else null,
        actions = listOfNotNull(
            if (!done && e.status != DownloadStatus.MISSING) ItemAction(stringResource(Res.string.downloads_cancel), Icons.Default.Close) { scope.launch { downloads.cancel(e.source, e.itemId) } } else null,
            if (done || problem) ItemAction(stringResource(Res.string.downloads_delete), Icons.Default.Delete) { confirmDelete = true } else null,
            ItemAction(stringResource(if (e.pinned) Res.string.downloads_unpin else Res.string.downloads_pin), if (e.pinned) Icons.Outlined.PushPin else Icons.Default.PushPin) {
                scope.launch { downloads.setPinned(e.source, e.itemId, !e.pinned) }
            },
        ),
        // queueing needs the file; downloading again is what the trailing button is for
        queueActions = done,
        downloadActions = false,
        trailing = {
            val resume = { scope.launch { downloads.resume(e.source, e.itemId) }; Unit }
            when {
                active -> IconAction(Icons.Default.Pause, stringResource(Res.string.downloads_pause), { scope.launch { downloads.pause(e.source, e.itemId) } })
                e.status == DownloadStatus.PAUSED -> IconAction(Icons.Default.PlayArrow, stringResource(Res.string.downloads_resume), resume)
                e.status == DownloadStatus.FAILED && !unavailable -> IconAction(Icons.Default.Refresh, stringResource(Res.string.downloads_retry), resume)
                e.status == DownloadStatus.MISSING -> IconAction(Icons.Default.Download, stringResource(Res.string.downloads_again), resume)
            }
        },
    )

    if (confirmDelete) ConfirmDialog(
        title = stringResource(Res.string.downloads_delete_title),
        text = stringResource(Res.string.downloads_delete_body),
        confirmLabel = stringResource(Res.string.downloads_delete_confirm),
        destructive = true,
        onConfirm = { scope.launch { downloads.delete(e.source, e.itemId) } },
        onDismiss = { confirmDelete = false },
    )
}
