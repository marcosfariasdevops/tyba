package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.download.DEFAULT_ARCHIVE_CAP_BYTES
import io.gitlab.marcosfariasdev.tyba.core.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.core.download.archiveCapBytes
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadAction
import io.gitlab.marcosfariasdev.tyba.core.download.archiveUsedBytes
import io.gitlab.marcosfariasdev.tyba.core.download.keptBytes
import io.gitlab.marcosfariasdev.tyba.core.download.rowActions
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private fun bytes(b: Long): String = if (b >= 1_000_000_000L) "%.1f GB".format(b / 1e9) else "%.0f MB".format(b / 1e6)

@Composable
internal fun DownloadsSection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, tabs: @Composable () -> Unit) {
    val downloads = LocalPlayerUi.current.downloads
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing downloaded"
    val loaded by remember { downloads.downloads() }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.DOWNLOADS) }.collectAsState(null)
    val cap by remember { library.archiveCapBytes() }.collectAsState(DEFAULT_ARCHIVE_CAP_BYTES)
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.nav_library)) { LayoutAction(library, LayoutScreen.DOWNLOADS, density, width) }
        tabs()
        val rows = loaded
        val layout = density?.let { GridLayout(it, width) }
        when {
            layout == null -> {}
            rows == null -> MediaGrid(layout) { loadingSkeletons(layout) }
            rows.isEmpty() -> EmptyState(Icons.Default.Download, stringResource(Res.string.downloads_empty))
            else -> {
                val kept = keptBytes(rows)
                MediaGrid(layout, gridState) {
                    for ((kind, title) in listOf(DownloadKind.MANUAL to Res.string.downloads_section_manual, DownloadKind.ARCHIVE to Res.string.downloads_section_archive)) {
                        val list = rows.filter { it.kind == kind }
                        sectionHeader("section/$kind", layout) {
                            val used = if (kind == DownloadKind.MANUAL) bytes(kept) else stringResource(Res.string.downloads_progress, bytes(archiveUsedBytes(rows)), bytes(cap))
                            stringResource(Res.string.downloads_section, stringResource(title), used)
                        }
                        if (list.isEmpty()) sectionNote("empty/$kind", layout) { stringResource(Res.string.downloads_section_empty) }
                        items(list, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { e -> DownloadEntryItem(e, layout, onPlay) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadEntryItem(e: DownloadEntry, layout: GridLayout, onPlay: (PlayItem) -> Unit) {
    val downloads = LocalPlayerUi.current.downloads
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val item = remember(e) { e.toPlayItem() }
    val done = e.status == DownloadStatus.DONE
    val unavailable = e.status == DownloadStatus.FAILED && e.error == UNAVAILABLE_ERROR
    val total = e.totalBytes?.takeIf { it > 0 }
    val status = when (e.status) {
        DownloadStatus.QUEUED -> stringResource(Res.string.downloads_queued)
        DownloadStatus.RUNNING -> if (total != null) stringResource(Res.string.downloads_progress, bytes(e.downloadedBytes), bytes(total)) else bytes(e.downloadedBytes)
        DownloadStatus.PAUSED -> stringResource(Res.string.downloads_paused)
        DownloadStatus.FAILED ->
            if (unavailable) stringResource(Res.string.downloads_unavailable)
            else stringResource(Res.string.common_failed, e.error.orEmpty())
        DownloadStatus.MISSING -> stringResource(Res.string.downloads_missing)
        DownloadStatus.DONE -> bytes(e.sizeBytes)
    }
    val pinned = stringResource(Res.string.downloads_pinned)
    val audio = stringResource(Res.string.downloads_audio)
    val problem = e.status == DownloadStatus.FAILED || e.status == DownloadStatus.MISSING
    val resume = { scope.launch { downloads.resume(e.source, e.itemId) }; Unit }
    @Composable fun map(a: DownloadAction): ItemAction = when (a) {
        DownloadAction.PAUSE -> ItemAction(stringResource(Res.string.downloads_pause), Icons.Default.Pause) { scope.launch { downloads.pause(e.source, e.itemId) } }
        DownloadAction.RESUME -> ItemAction(stringResource(Res.string.downloads_resume), Icons.Default.PlayArrow, onClick = resume)
        DownloadAction.RETRY -> ItemAction(stringResource(Res.string.downloads_retry), Icons.Default.Refresh, onClick = resume)
        DownloadAction.DOWNLOAD_AGAIN -> ItemAction(stringResource(Res.string.downloads_again), Icons.Default.Download, onClick = resume)
        DownloadAction.CANCEL -> ItemAction(stringResource(Res.string.common_cancel), Icons.Default.Close) { scope.launch { downloads.cancel(e.source, e.itemId) } }
        DownloadAction.DELETE -> ItemAction(stringResource(Res.string.common_delete), Icons.Default.Delete) { confirmDelete = true }
        DownloadAction.PIN -> ItemAction(stringResource(Res.string.downloads_pin), Icons.Default.PushPin) { scope.launch { downloads.setPinned(e.source, e.itemId, true) } }
        DownloadAction.UNPIN -> ItemAction(stringResource(Res.string.downloads_unpin), Icons.Outlined.PushPin) { scope.launch { downloads.setPinned(e.source, e.itemId, false) } }
    }
    val row = rowActions(e)

    MediaEntry(
        item,
        onClick = if (done) { { onPlay(item) } } else null,
        layout = layout,
        status = listOfNotNull(status, pinned.takeIf { e.pinned }, audio.takeIf { e.audioOnly }).joinToString(" \u00b7 "),
        statusColor = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        progress = if (!done && !problem && total != null) (e.downloadedBytes.toFloat() / total).coerceIn(0f, 1f) else null,
        indeterminate = e.status == DownloadStatus.RUNNING && total == null,
        actions = row.menu.map { map(it) },
        primary = row.primary?.let { map(it) },
        // why: queueing needs the file, and downloading again is what the primary action is for
        queueActions = done,
        downloadActions = false,
    )

    if (confirmDelete) ConfirmDialog(
        title = stringResource(Res.string.downloads_delete_title),
        text = stringResource(Res.string.downloads_delete_body),
        confirmLabel = stringResource(Res.string.common_delete),
        destructive = true,
        onConfirm = { scope.launch { downloads.delete(e.source, e.itemId) } },
        onDismiss = { confirmDelete = false },
    )
}
