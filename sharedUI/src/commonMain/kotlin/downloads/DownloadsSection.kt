package io.gitlab.marcosfariasdev.tyba.sharedui.downloads
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.archiveUsedBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.downloadKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.keptBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.rowActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadsChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Badge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Scrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionNote
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilteredList
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.NoMatchState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.quickFamily
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_audio
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_cancel_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_chapters_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_chapters_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_comics_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_all_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_all_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_read_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_read_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_in_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pages_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pages_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pause
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pause_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pinned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_queued
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_resume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_resume_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_retry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_downloaded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_left
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_series_tile
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_sort_recent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_sort_size
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_status_active
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_status_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_status_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_unpin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_section_archive
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_section_manual
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private fun bytes(b: Long): String = if (b >= 1_000_000_000L) localized("%.1f GB", b / 1e9) else localized("%.0f MB", b / 1e6)

/** A chapter download's progress by pages; null while the page count is unknown. */
internal fun pagesFraction(done: Int, count: Int?): Float? = count?.takeIf { it > 0 }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }

/** The one button of a chapter row: cancel what is on its way, retry what failed, delete what is done; a chapter the source cannot give is cancelled away. */
internal fun chapterAction(e: DownloadEntry): DownloadAction = when {
    e.inProgress -> DownloadAction.CANCEL
    e.status == DownloadStatus.DONE -> DownloadAction.DELETE
    else -> rowActions(e).primary ?: DownloadAction.CANCEL
}

/** A series' main button: Pause all while a chapter runs or waits, else Resume all while one is paused or can be retried; null when nothing is left to do. */
internal fun seriesBulkAction(s: SeriesDownloads): DownloadAction? = when {
    s.rows.any { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED } -> DownloadAction.PAUSE
    s.rows.any { rowActions(it).primary.let { a -> a == DownloadAction.RESUME || a == DownloadAction.RETRY || a == DownloadAction.DOWNLOAD_AGAIN } } -> DownloadAction.RESUME
    else -> null
}

/** The parts of [seriesSummary] in words: "14 of 24 chapters", "10 left", "1 failed". */
internal class SeriesWords(val chapters: String, val left: String, val failed: String)

/** "14 of 24 chapters · 589 MB · 10 left · 1 failed": the size only once something is done, the counts only when not zero. */
internal fun seriesSummary(s: SeriesDownloads, words: SeriesWords): String = listOfNotNull(
    words.chapters,
    bytes(s.bytes).takeIf { s.bytes > 0 },
    words.left.takeIf { s.active > 0 },
    words.failed.takeIf { s.failed > 0 },
).joinToString(" · ")

/** The number column of a chapter row, "10.5" or "3"; empty for a row with no entry. */
internal fun chapterNumber(e: DownloadEntry): String = e.entry?.number?.let { chapterRanges(listOf(it)) }.orEmpty()

@Composable
private fun seriesWords(s: SeriesDownloads) = SeriesWords(
    pluralStringResource(Res.plurals.downloads_series_chapters, s.rows.size, s.done, s.rows.size),
    pluralStringResource(Res.plurals.downloads_series_left, s.active, s.active),
    pluralStringResource(Res.plurals.downloads_series_failed, s.failed, s.failed),
)

private val DownloadSort.label: StringResource get() = when (this) {
    DownloadSort.RECENT -> Res.string.downloads_sort_recent
    DownloadSort.TITLE -> Res.string.tracking_sort_title
    DownloadSort.SIZE -> Res.string.downloads_sort_size
}

/** What Downloads calls a value of its filters. */
@Composable
private fun downloadFacetName(value: FacetValue, installed: List<InstalledExtension>): String = when (value.id.takeIf { value.kind == FacetKind.STATUS }) {
    DownloadState.ACTIVE.name -> stringResource(Res.string.downloads_status_active)
    DownloadState.DONE.name -> stringResource(Res.string.downloads_status_done)
    DownloadState.FAILED.name -> stringResource(Res.string.downloads_status_failed)
    else -> facetName(value, installed)
}

/**
 * Library › Downloads (docs/ui.md): the comics as a shelf of series and the videos by kind, narrowed by the search and the filters, with a series' chapters beside the
 * shelf or as a page under it. Its state is [viewModel]'s.
 */
@Composable
internal fun DownloadsScreen(onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar, viewModel: DownloadsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val events = DownloadsEvents(
        viewModel::search,
        viewModel::sortBy,
        viewModel::select,
        RowEvents(viewModel::pause, viewModel::resume, viewModel::cancel, viewModel::pin, viewModel::askDelete, viewModel.menu),
        SeriesEvents(viewModel::pauseAll, viewModel::resumeAll, viewModel::cancelAll, viewModel::readRows, viewModel::askRead, viewModel::askAll),
        DialogEvents(viewModel::dismissDelete, viewModel::delete, viewModel::dismissRead, viewModel::deleteRead, viewModel::dismissAll, viewModel::deleteAll),
        viewModel::setDensity,
        viewModel::turnSfwOff,
    )
    DownloadsContent(state, viewModel.query, viewModel.filters, events, onPlay, width, bar)
}

/** What a download row asks of its ViewModel; each is one of [DownloadsViewModel]'s functions. */
internal class RowEvents(
    val onPause: (DownloadEntry) -> Unit,
    val onResume: (DownloadEntry) -> Unit,
    val onCancel: (DownloadEntry) -> Unit,
    val onPin: (DownloadEntry, Boolean) -> Unit,
    val onAskDelete: (DownloadEntry) -> Unit,
    val menu: ItemMenuEvents,
)

/** What a series' page asks of its ViewModel: the bulk actions, and the questions that open a dialog. */
internal class SeriesEvents(
    val onPauseAll: (List<DownloadEntry>) -> Unit,
    val onResumeAll: (List<DownloadEntry>) -> Unit,
    val onCancelAll: (List<DownloadEntry>) -> Unit,
    val onReadRows: suspend (List<DownloadEntry>) -> List<DownloadEntry>,
    val onAskRead: (List<DownloadEntry>) -> Unit,
    val onAskAll: () -> Unit,
)

/** Answers to the confirm dialogs: each dialog's dismissal and what its confirmation deletes. */
internal class DialogEvents(
    val onDismissDelete: () -> Unit,
    val onDelete: (DownloadEntry) -> Unit,
    val onDismissRead: () -> Unit,
    val onDeleteRead: (List<DownloadEntry>) -> Unit,
    val onDismissAll: () -> Unit,
    val onDeleteAll: (List<DownloadEntry>) -> Unit,
)

/** What the Downloads section asks of its ViewModel. */
internal class DownloadsEvents(
    val onQuery: (String) -> Unit,
    val onSort: (DownloadSort) -> Unit,
    val onSelect: (String?) -> Unit,
    val row: RowEvents,
    val series: SeriesEvents,
    val dialogs: DialogEvents,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DownloadsContent(state: DownloadsUiState, query: String, filters: FacetFilters, events: DownloadsEvents, onPlay: (PlayItem) -> Unit, width: Dp, bar: SectionBar) {
    val d = state.density
    val gridState = rememberLazyGridState()
    ScrollToTopOnReselect(LibraryRoute, gridState)
    val selected = state.selected
    // why: from an expanded page width (docs/ui.md) a series' detail is a supporting pane beside the shelf, shown only while a series is picked
    val wide = paneSizeClass(width).atLeastExpanded

    if (!wide && selected != null) {
        BackHandler { events.onSelect(null) }
        SeriesDownloadsPage(selected, onPlay, LocalGridMargin.current, events, onBack = { events.onSelect(null) })
    } else {
        val search = rememberBarSearch(query, events.onQuery)
        val scroll = rememberBarScroll(BarKind.Search)
        Column(Modifier.fillMaxSize()) {
            AppBar(bar.title, bar.onBack, search = search.spec(stringResource(Res.string.downloads_search)), scroll = scroll) {
                SortAction(state.sort, events.onSort)
                ViewAction(LayoutScreen.DOWNLOADS, d, width, events.onDensity)
            }
            val rows = state.rows
            when {
                // why: only the Comics filter knows its rows are series tiles before they load; any other filter loads with media cards
                rows == null -> DownloadsLoading(comics = state.filter.picks.quickFamily == FeedKind.COMICS, gridLayout(d, width))

                rows.isEmpty() -> GateOrEmpty(state.hiddenBy, events.onSfwOff) { EmptyState(Icons.Default.Download, stringResource(Res.string.downloads_empty)) }

                else -> {
                    val detail: (@Composable () -> Unit)? = if (selected == null) {
                        null
                    } else {
                        { SeriesDownloadsPage(selected, onPlay, Spacing.md, events, onClose = { events.onSelect(null) }) }
                    }
                    FacetFilteredList(
                        filters,
                        state.filter,
                        width,
                        "downloads",
                        name = { downloadFacetName(it, state.installed) },
                        pane = detail,
                        paneTag = "downloads-series-pane",
                    ) { mainWidth ->
                        // why: only the list moves the bar; a pane scrolling it away would change the pane's own height under the scroll
                        Column(Modifier.fillMaxSize().barScroll(scroll)) {
                            FacetFilterBar(filters, state.filter, "downloads") { downloadFacetName(it, state.installed) }
                            if (state.narrowed && state.shown == ShownDownloads()) {
                                NoMatchState(Icons.Default.Download, {
                                    events.onQuery("")
                                    filters.clear()
                                })
                            } else {
                                DownloadsGrid(rows, state, gridLayout(d, mainWidth), gridState, state.selectedKey.takeIf { wide }, onPlay, events.row) { events.onSelect(it.key) }
                            }
                        }
                    }
                }
            }
        }
    }
    DownloadDialogs(state, events.dialogs)
}

/** The orders of Downloads, in a menu. */
@Composable
private fun SortAction(sort: DownloadSort, onSort: (DownloadSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.AutoMirrored.Filled.Sort, stringResource(Res.string.tracking_sort), { open = true })
        DropdownMenu(open, { open = false }) {
            DownloadSort.entries.forEach { s ->
                DropdownMenuItem({ Text(stringResource(s.label)) }, {
                    onSort(s)
                    open = false
                }, trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) })
            }
        }
    }
}

/** Downloads' loading state in the same shape as its grid: portrait series tiles for comics and media cards for videos. */
@Composable
private fun DownloadsLoading(comics: Boolean, layout: GridLayout) {
    val skeletonShown = rememberSkeletonDelay()
    val margin = LocalGridMargin.current
    MediaGrid(layout) {
        if (comics) {
            val perRow = ((layout.width - (margin - Spacing.sm) * 2) / ComicTile).toInt().coerceAtLeast(3)
            items(2, key = { "comics-skeleton$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) {
                if (skeletonShown.value) {
                    Row(Modifier.fillMaxWidth()) {
                        repeat(perRow) { Box(Modifier.weight(1f)) { SkeletonCard(shape = CardShape.PORTRAIT) } }
                    }
                }
            }
        }
        if (!comics) {
            loadingSkeletons(layout, count = layout.columns * 2, shape = CardShape.LANDSCAPE, delay = skeletonShown)
        }
    }
}

/** The three confirm dialogs, each held in [DownloadsUiState] so an open one survives process death. */
@Composable
private fun DownloadDialogs(state: DownloadsUiState, events: DialogEvents) {
    state.confirmDelete?.let { e ->
        ConfirmDialog(
            title = stringResource(Res.string.downloads_delete_title),
            text = stringResource(Res.string.downloads_delete_body),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = { events.onDelete(e) },
            onDismiss = events.onDismissDelete,
        )
    }
    val read = state.confirmRead
    if (read.isNotEmpty()) {
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.downloads_delete_read_title, read.size, read.size),
            text = stringResource(Res.string.downloads_delete_body),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = { events.onDeleteRead(read) },
            onDismiss = events.onDismissRead,
        )
    }
    val s = state.selected
    if (state.confirmAll && s != null) {
        ConfirmDialog(
            title = stringResource(Res.string.downloads_delete_all_title, s.title),
            text = pluralStringResource(Res.plurals.downloads_delete_all_body, s.rows.size, s.rows.size),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = { events.onDeleteAll(s.rows) },
            onDismiss = events.onDismissAll,
        )
    }
}

@Composable
private fun DownloadsGrid(
    rows: List<DownloadEntry>,
    state: DownloadsUiState,
    layout: GridLayout,
    gridState: LazyGridState,
    selected: String?,
    onPlay: (PlayItem) -> Unit,
    row: RowEvents,
    onOpen: (SeriesDownloads) -> Unit,
) {
    val comics = state.shown.series
    val videos = state.shown.videos
    // why: with only comics downloaded or left by the filters, two empty video sections would be all noise
    val showVideos = videos.isNotEmpty() || comics.isEmpty()
    val margin = LocalGridMargin.current
    MediaGrid(layout, gridState) {
        if (comics.isNotEmpty()) {
            sectionHeader("section/comics", layout) {
                pluralStringResource(Res.plurals.downloads_comics_section, comics.size, comics.size, bytes(comics.sumOf { it.bytes }))
            }
            // why: the shelf keeps its cover size whatever layout the videos use, so it is laid out in rows of its own
            val perRow = ((layout.width - (margin - Spacing.sm) * 2) / ComicTile).toInt().coerceAtLeast(3)
            comics.chunked(perRow).forEach { line ->
                item(key = "shelf/${line.first().key}", span = { GridItemSpan(maxLineSpan) }, contentType = "shelf") {
                    Row(Modifier.fillMaxWidth()) {
                        line.forEach { s -> SeriesTile(s, s.key == selected, Modifier.weight(1f)) { onOpen(s) } }
                        repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (showVideos) {
            // why: a section's bytes are what its downloads take on this device, whatever a filter hides of them
            val kept = keptBytes(rows.filter { !it.type.readable })
            for ((kind, title) in listOf(DownloadKind.MANUAL to CoreRes.string.downloads_section_manual, DownloadKind.ARCHIVE to CoreRes.string.downloads_section_archive)) {
                val list = videos.filter { it.kind == kind }
                if (state.narrowed && list.isEmpty()) continue
                sectionHeader("section/$kind", layout) {
                    val used = if (kind == DownloadKind.MANUAL) bytes(kept) else stringResource(Res.string.downloads_progress, bytes(archiveUsedBytes(rows)), bytes(state.cap))
                    stringResource(Res.string.downloads_section, stringResource(title), used)
                }
                if (list.isEmpty()) sectionNote("empty/$kind", layout) { stringResource(Res.string.downloads_section_empty) }
                items(list, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { e -> DownloadEntryItem(e, state.items[downloadKey(e.source, e.itemId)], layout, row, onPlay) }
            }
        }
    }
}

// why: the width of a comic's chapter cards on its series page, so a cover reads the same size in both places
private val ComicTile = 120.dp

/** A series on the shelf: its cover with the count of done chapters and, while chapters are on their way, a progress ring; then its name and size. */
@Composable
internal fun SeriesTile(s: SeriesDownloads, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(Spacing.sm).testTag("downloads-series-tile"),
    ) {
        Box {
            Thumbnail(s.cover, ContentType.COMIC, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, aspect = CardShape.PORTRAIT.aspect, itemSource = s.source)
            if (s.done > 0) {
                Badge(Alignment.TopEnd) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        BadgeIcon(Icons.Default.DownloadDone, null)
                        Text("${s.done}", style = MaterialTheme.typography.labelSmall, color = OnScrim)
                    }
                }
            }
            s.fraction?.let { f ->
                Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(32.dp).background(Scrim, CircleShape), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator({ f }, Modifier.size(24.dp), color = OnScrim, trackColor = OnScrim.copy(alpha = 0.3f), strokeWidth = 3.dp)
                }
            }
        }
        Text(s.title, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            pluralStringResource(Res.plurals.downloads_series_tile, s.rows.size, s.rows.size, bytes(s.bytes)),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (s.failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One series' chapter downloads: the cover and a summary, bulk actions, then the chapters on their way and the done ones. Full screen with [onBack]
 * on a narrow page, else a pane beside the shelf that [onClose] hides. [inset] is where its text and rows land.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeriesDownloadsPage(s: SeriesDownloads, onPlay: (PlayItem) -> Unit, inset: Dp, events: DownloadsEvents, onBack: (() -> Unit)? = null, onClose: (() -> Unit)? = null) {
    val shell = LocalShell.current
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val pending = s.rows.filter { it.status != DownloadStatus.DONE }
    val done = s.rows.filter { it.status == DownloadStatus.DONE }
    val menu: @Composable () -> Unit = {
        OverflowAction { close ->
            OverflowItem(stringResource(Res.string.downloads_delete_read), Icons.Default.DeleteSweep, enabled = done.isNotEmpty()) {
                close()
                scope.launch {
                    val read = events.series.onReadRows(s.rows)
                    if (read.isEmpty()) notices.show(getString(Res.string.downloads_delete_read_none)) else events.series.onAskRead(read)
                }
            }
            OverflowItem(stringResource(Res.string.downloads_delete_all), Icons.Default.Delete) {
                close()
                events.series.onAskAll()
            }
            OverflowItem(stringResource(CoreRes.string.series_open), Icons.AutoMirrored.Filled.MenuBook) {
                close()
                shell.nav.openSeries(SeriesRoute(s.source, s.seriesId, s.title, s.cover))
            }
        }
    }
    val seriesList = rememberLazyListState()
    Column(Modifier.fillMaxSize().testTag("downloads-series")) {
        if (onBack != null) AppBar(s.title, onBack) { menu() }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), seriesList, contentPadding = PaddingValues(bottom = Spacing.lg)) {
                item(key = "header", contentType = "header") {
                    Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
                        Row {
                            Thumbnail(s.cover, ContentType.COMIC, Modifier.width(72.dp), shape = MaterialTheme.shapes.medium, aspect = CardShape.PORTRAIT.aspect, itemSource = s.source)
                            Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                                if (onBack == null) Text(s.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(seriesSummary(s, seriesWords(s)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (onBack == null) {
                                menu()
                                onClose?.let { IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_close), it) }
                            }
                        }
                        val bulk = seriesBulkAction(s)
                        if (bulk != null || s.active > 0) {
                            FlowRow(
                                Modifier.padding(top = Spacing.md),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                if (bulk == DownloadAction.PAUSE) {
                                    HeaderButton(Icons.Default.Pause, stringResource(Res.string.downloads_pause_all), {
                                        events.series.onPauseAll(s.rows.filter { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED })
                                    }, HeaderButtonStyle.TONAL)
                                }
                                if (bulk == DownloadAction.RESUME) {
                                    HeaderButton(Icons.Default.PlayArrow, stringResource(Res.string.downloads_resume_all), {
                                        events.series.onResumeAll(s.rows)
                                    }, HeaderButtonStyle.TONAL)
                                }
                                if (s.active > 0) {
                                    HeaderButton(Icons.Default.Close, pluralStringResource(Res.plurals.downloads_cancel_count, s.active, s.active), {
                                        events.series.onCancelAll(s.rows.filter { it.inProgress })
                                    })
                                }
                            }
                        }
                    }
                }
                if (pending.isNotEmpty()) {
                    item(key = "pending", contentType = "title") { SectionHeader(stringResource(Res.string.downloads_in_progress, pending.size), inset = inset) }
                    items(pending, key = { "${it.source}/${it.itemId}" }, contentType = { "chapter" }) { ChapterRow(it, inset, events.row, onPlay) }
                }
                if (done.isNotEmpty()) {
                    item(key = "done", contentType = "title") {
                        SectionHeader(stringResource(Res.string.downloads_series_downloaded, chapterRanges(done.mapNotNull { it.entry?.number })), inset = inset)
                    }
                    items(done, key = { "${it.source}/${it.itemId}" }, contentType = { "chapter" }) { ChapterRow(it, inset, events.row, onPlay) }
                }
            }
            ListScrollbar(seriesList, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}

/** A compact chapter row: its number, title and state, a thin bar while it downloads, and one button ([chapterAction]); a done one opens in the reader. */
@Composable
private fun ChapterRow(e: DownloadEntry, inset: Dp, row: RowEvents, onPlay: (PlayItem) -> Unit) {
    val done = e.status == DownloadStatus.DONE
    val problem = e.status == DownloadStatus.FAILED || e.status == DownloadStatus.MISSING
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (done) Modifier.clickable(role = Role.Button) { onPlay(e.toPlayItem()) } else Modifier)
            .padding(start = inset, end = (inset - Spacing.sm).coerceAtLeast(0.dp)).testTag("downloads-chapter"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(chapterNumber(e), Modifier.width(40.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Column(Modifier.weight(1f).padding(vertical = Spacing.xs)) {
            Text(e.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                downloadStatus(e),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (e.status == DownloadStatus.RUNNING || e.status == DownloadStatus.PAUSED) {
                val bar = Modifier.fillMaxWidth().padding(top = Spacing.xs).height(Sizes.progressBar)
                val f = pagesFraction(e.pagesDone, e.pageCount)
                if (f == null && e.status == DownloadStatus.RUNNING) LinearProgressIndicator(bar) else LinearProgressIndicator({ f ?: 0f }, bar)
            }
        }
        val resume = { row.onResume(e) }
        when (chapterAction(e)) {
            DownloadAction.DELETE -> IconAction(Icons.Default.Delete, stringResource(CoreRes.string.common_delete), { row.onAskDelete(e) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            DownloadAction.RETRY -> IconAction(Icons.Default.Refresh, stringResource(Res.string.downloads_retry), resume)
            DownloadAction.DOWNLOAD_AGAIN -> IconAction(Icons.Default.Refresh, stringResource(Res.string.downloads_again), resume)
            else -> IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_cancel), { row.onCancel(e) })
        }
    }
}

/** A download's state in words, the same on a video card and on a chapter row. */
@Composable
private fun downloadStatus(e: DownloadEntry): String {
    val paged = e.type.readable
    val chapters = e.type.downloadsChapters
    val total = if (paged) null else e.totalBytes?.takeIf { it > 0 }
    return when (e.status) {
        DownloadStatus.QUEUED -> stringResource(Res.string.downloads_queued)

        DownloadStatus.RUNNING -> when {
            paged -> e.pageCount?.let { stringResource(Res.string.downloads_pages_progress, e.pagesDone, it) } ?: bytes(e.downloadedBytes)
            chapters -> e.pageCount?.let { stringResource(Res.string.downloads_chapters_progress, e.pagesDone, it) } ?: bytes(e.downloadedBytes)
            total != null -> stringResource(Res.string.downloads_progress, bytes(e.downloadedBytes), bytes(total))
            else -> bytes(e.downloadedBytes)
        }

        DownloadStatus.PAUSED -> stringResource(Res.string.downloads_paused)

        DownloadStatus.FAILED ->
            if (e.error == UNAVAILABLE_ERROR) {
                stringResource(Res.string.downloads_unavailable)
            } else {
                stringResource(CoreRes.string.common_failed, e.error.orEmpty())
            }

        DownloadStatus.MISSING -> stringResource(Res.string.downloads_missing)

        DownloadStatus.DONE -> when {
            paged -> (e.pageCount ?: e.pagesDone).let { pluralStringResource(Res.plurals.downloads_pages_done, it, it, bytes(e.sizeBytes)) }
            chapters -> (e.pageCount ?: e.pagesDone).let { pluralStringResource(Res.plurals.downloads_chapters_done, it, it, bytes(e.sizeBytes)) }
            else -> bytes(e.sizeBytes)
        }
    }
}

@Composable
private fun DownloadEntryItem(e: DownloadEntry, shown: MediaItemUi?, layout: GridLayout, events: RowEvents, onPlay: (PlayItem) -> Unit) {
    val ui = remember(e, shown) { shown ?: MediaItemUi(e.toPlayItem()) }
    val item = ui.item
    val done = e.status == DownloadStatus.DONE
    val total = e.totalBytes?.takeIf { it > 0 }
    // why: an audiobook's bar counts chapters done (docs/library.md), as a comic chapter's counts pages
    val fraction = if (e.type.downloadsChapters) pagesFraction(e.pagesDone, e.pageCount) else total?.let { (e.downloadedBytes.toFloat() / it).coerceIn(0f, 1f) }
    val pinned = stringResource(Res.string.downloads_pinned)
    val audio = stringResource(Res.string.downloads_audio)
    val problem = e.status == DownloadStatus.FAILED || e.status == DownloadStatus.MISSING
    val resume = { events.onResume(e) }

    @Composable fun map(a: DownloadAction): ItemAction = when (a) {
        DownloadAction.PAUSE -> ItemAction(stringResource(Res.string.downloads_pause), Icons.Default.Pause) { events.onPause(e) }
        DownloadAction.RESUME -> ItemAction(stringResource(Res.string.downloads_resume), Icons.Default.PlayArrow, onClick = resume)
        DownloadAction.RETRY -> ItemAction(stringResource(Res.string.downloads_retry), Icons.Default.Refresh, onClick = resume)
        DownloadAction.DOWNLOAD_AGAIN -> ItemAction(stringResource(Res.string.downloads_again), Icons.Default.Download, onClick = resume)
        DownloadAction.CANCEL -> ItemAction(stringResource(CoreRes.string.common_cancel), Icons.Default.Close) { events.onCancel(e) }
        DownloadAction.DELETE -> ItemAction(stringResource(CoreRes.string.common_delete), Icons.Default.Delete) { events.onAskDelete(e) }
        DownloadAction.PIN -> ItemAction(stringResource(Res.string.downloads_pin), Icons.Default.PushPin) { events.onPin(e, true) }
        DownloadAction.UNPIN -> ItemAction(stringResource(Res.string.downloads_unpin), Icons.Outlined.PushPin) { events.onPin(e, false) }
    }
    val row = rowActions(e)

    MediaEntry(
        ui,
        events.menu,
        onClick = if (done) {
            { onPlay(item) }
        } else {
            null
        },
        layout = layout,
        status = listOfNotNull(downloadStatus(e), pinned.takeIf { e.pinned }, audio.takeIf { e.audioOnly }).joinToString(" · "),
        statusColor = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        progress = if (done || problem) null else fraction,
        indeterminate = e.status == DownloadStatus.RUNNING && fraction == null,
        actions = row.menu.map { map(it) },
        primary = row.primary?.let { map(it) },
        // why: queueing needs the file
        queueActions = done,
    )
}
