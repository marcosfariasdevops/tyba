package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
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
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.core.download.UNAVAILABLE_ERROR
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
import io.gitlab.marcosfariasdev.tyba.core.library.paged
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private fun bytes(b: Long): String = if (b >= 1_000_000_000L) "%.1f GB".format(b / 1e9) else "%.0f MB".format(b / 1e6)

/** A chapter download's progress by pages; null while the page count is unknown. */
internal fun pagesFraction(done: Int, count: Int?): Float? = count?.takeIf { it > 0 }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }

@Composable
internal fun DownloadsSection(library: Library, onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar) {
    val downloads = LocalPlayerUi.current.downloads
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing downloaded"
    val loaded by remember { downloads.downloads() }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.DOWNLOADS) }.collectAsState(null)
    val cap = rememberPref(library, ArchiveCapPref).value
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(Routes.LIBRARY, gridState)

    val scroll = rememberBarScroll()
    val series = remember(ProtoDownloads.covers) { protoSeries() }
    Box(Modifier.fillMaxSize()) {
    if (ProtoDownloads.seriesOpen) ProtoSeriesPage { ProtoDownloads.seriesOpen = false }
    else Column(Modifier.fillMaxSize().barScroll(scroll)) {
        AppBar(bar.title, bar.onBack, scroll = scroll) { ViewAction(library, LayoutScreen.DOWNLOADS, density, width) }
        val rows = loaded
        val layout = density?.let { gridLayout(it, width) }
        when {
            layout == null -> {}
            rows == null -> MediaGrid(layout) { loadingSkeletons(layout) }
            ProtoDownloads.variant == 1 -> ProtoComicsB(series) { m ->
                val list = remember(width) { GridLayout(FeedDensity.LIST, width, fixedColumns = 1) }
                Column(m) {
                    SectionHeader("Videos · ${bytes(keptBytes(rows))}", inset = 0.dp)
                    rows.take(4).forEach { DownloadEntryItem(it, list, onPlay) }
                }
            }
            else -> {
                val kept = keptBytes(rows)
                MediaGrid(layout, gridState) {
                    if (ProtoDownloads.variant == 0) protoComicsA(series, layout) else protoComicsC(series, layout)
                    for ((kind, title) in listOf(DownloadKind.MANUAL to Res.string.downloads_section_manual, DownloadKind.ARCHIVE to Res.string.downloads_section_archive)) {
                        val list = rows.filter { it.kind == kind }
                        sectionHeader("section/$kind", layout) {
                            val used = if (kind == DownloadKind.MANUAL) bytes(kept) else stringResource(Res.string.downloads_progress, bytes(archiveUsedBytes(rows)), bytes(cap))
                            "Videos · " + stringResource(Res.string.downloads_section, stringResource(title), used)
                        }
                        if (list.isEmpty()) sectionNote("empty/$kind", layout) { stringResource(Res.string.downloads_section_empty) }
                        items(list, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { e -> DownloadEntryItem(e, layout, onPlay) }
                    }
                }
            }
        }
    }
    ProtoSwitcher(Modifier.align(Alignment.BottomCenter))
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
    val paged = e.type.paged
    val total = if (paged) null else e.totalBytes?.takeIf { it > 0 }
    val pageFraction = if (paged) pagesFraction(e.pagesDone, e.pageCount) else null
    val status = when (e.status) {
        DownloadStatus.QUEUED -> stringResource(Res.string.downloads_queued)
        DownloadStatus.RUNNING -> if (paged) e.pageCount?.let { stringResource(Res.string.downloads_pages_progress, e.pagesDone, it) } ?: bytes(e.downloadedBytes)
            else if (total != null) stringResource(Res.string.downloads_progress, bytes(e.downloadedBytes), bytes(total)) else bytes(e.downloadedBytes)
        DownloadStatus.PAUSED -> stringResource(Res.string.downloads_paused)
        DownloadStatus.FAILED ->
            if (unavailable) stringResource(Res.string.downloads_unavailable)
            else stringResource(Res.string.common_failed, e.error.orEmpty())
        DownloadStatus.MISSING -> stringResource(Res.string.downloads_missing)
        DownloadStatus.DONE -> if (paged) pluralStringResource(Res.plurals.downloads_pages_done, e.pageCount ?: e.pagesDone, e.pageCount ?: e.pagesDone, bytes(e.sizeBytes)) else bytes(e.sizeBytes)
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
    val base = rowActions(e)
    // why: a chapter is never evicted, so there is nothing for a pin to protect
    val row = if (paged) base.copy(menu = base.menu.filter { it != DownloadAction.PIN && it != DownloadAction.UNPIN }) else base

    MediaEntry(
        item,
        onClick = if (done) { { onPlay(item) } } else null,
        layout = layout,
        status = listOfNotNull(status, pinned.takeIf { e.pinned }, audio.takeIf { e.audioOnly }).joinToString(" \u00b7 "),
        statusColor = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        progress = if (done || problem) null else pageFraction ?: total?.let { (e.downloadedBytes.toFloat() / it).coerceIn(0f, 1f) },
        indeterminate = e.status == DownloadStatus.RUNNING && total == null && pageFraction == null,
        actions = row.menu.map { map(it) },
        primary = row.primary?.let { map(it) },
        // why: queueing needs the file
        queueActions = done,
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
