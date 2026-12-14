package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.blockPrefOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.blockPresetsOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.CoverViewer
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.EntryLanguagesSection
import io.gitlab.marcosfariasdev.tyba.sharedui.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.LanguageFlags
import io.gitlab.marcosfariasdev.tyba.sharedui.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.OrganizeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.PORTRAIT_ASPECT
import io.gitlab.marcosfariasdev.tyba.sharedui.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.Tab
import io.gitlab.marcosfariasdev.tyba.sharedui.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.barInsets
import io.gitlab.marcosfariasdev.tyba.sharedui.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.emptyRes
import io.gitlab.marcosfariasdev.tyba.sharedui.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.entryStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.group
import io.gitlab.marcosfariasdev.tyba.sharedui.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.label
import io.gitlab.marcosfariasdev.tyba.sharedui.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.onSecondaryClick
import io.gitlab.marcosfariasdev.tyba.sharedui.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberCoverPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_cover_view
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_load_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_queued
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_skipped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_unread
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_download_which
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_organize
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_change_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_load_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_queued
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_skipped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_unwatched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_download_which
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_finished_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_move
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_options
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_organize_over_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_organize_own
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_range_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_rename_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_restore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_restore_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_to
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_seasons
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_selected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_selection_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_change_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_change_cover
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_download
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_finished_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_move
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_options
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_organize_over_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_organize_own
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_range_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_rename_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_restore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_restore_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_restore_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_to
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volumes
import io.gitlab.marcosfariasdev.tyba.sharedui.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.show
import io.gitlab.marcosfariasdev.tyba.sharedui.text
import io.gitlab.marcosfariasdev.tyba.sharedui.title
import io.gitlab.marcosfariasdev.tyba.sharedui.toggle
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.count
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.span
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// why: docs/library.md, a series' volumes or seasons are a shelf of covers and only the chosen one's entries are listed, as compact rows

/** The words of a shelf: a comic's volumes and chapters, or a video series' seasons and episodes (docs/library.md). */
internal class ShelfWords(
    val shelf: StringResource,
    val entries: PluralStringResource,
    val done: StringResource,
    val finishedCount: StringResource,
    val download: StringResource,
    val new: StringResource,
    val edit: StringResource,
    val renameTitle: StringResource,
    val changeEntries: StringResource,
    val delete: StringResource,
    val options: StringResource,
    val other: StringResource,
    val from: StringResource,
    val to: StringResource,
    val rangeHint: StringResource,
    val restore: StringResource,
    val restoreBody: StringResource,
    val move: StringResource,
    val overSource: StringResource,
    val ownNote: StringResource,
    val pickTitle: StringResource,
    val pickWhich: StringResource,
    val pickUnfinished: StringResource,
    val pickFinished: StringResource,
    val pickNone: StringResource,
    val pickSkipped: StringResource,
    val pickLoadFailed: StringResource,
    val pickSummary: PluralStringResource,
    val queueFailed: StringResource,
    val queued: PluralStringResource,
) {
    companion object {
        val COMIC = ShelfWords(
            Res.string.series_volumes, Res.plurals.series_volume_chapters, Res.string.series_volume_done, Res.string.series_volume_finished_count,
            Res.string.series_volume_download, Res.string.series_volume_new, Res.string.series_volume_edit, Res.string.series_volume_rename_title,
            Res.string.series_volume_change_chapters, Res.string.series_volume_delete, Res.string.series_volume_options, Res.string.series_volume_other,
            Res.string.series_volume_from, Res.string.series_volume_to, Res.string.series_volume_range_hint, Res.string.series_volume_restore,
            Res.string.series_volume_restore_body, Res.string.series_volume_move, Res.string.series_volume_organize_over_source, Res.string.series_volume_organize_own,
            Res.string.series_download_title, Res.string.series_download_which, Res.string.series_download_unread, Res.string.series_download_read,
            Res.string.series_download_none, Res.string.series_download_skipped, Res.string.series_download_load_failed, Res.plurals.series_download_summary,
            Res.string.series_download_failed, Res.plurals.series_download_queued,
        )
        val VIDEO = ShelfWords(
            Res.string.series_seasons, Res.plurals.series_season_episodes, Res.string.series_season_done, Res.string.series_season_finished_count,
            Res.string.series_season_download, Res.string.series_season_new, Res.string.series_season_edit, Res.string.series_season_rename_title,
            Res.string.series_season_change_episodes, Res.string.series_season_delete, Res.string.series_season_options, Res.string.series_season_other,
            Res.string.series_season_from, Res.string.series_season_to, Res.string.series_season_range_hint, Res.string.series_season_restore,
            Res.string.series_season_restore_body, Res.string.series_season_move, Res.string.series_season_organize_over_source, Res.string.series_season_organize_own,
            Res.string.series_season_download_title, Res.string.series_season_download_which, Res.string.series_season_download_unwatched,
            Res.string.series_season_download_watched, Res.string.series_season_download_none, Res.string.series_season_download_skipped,
            Res.string.series_season_download_load_failed, Res.plurals.series_season_download_summary,
            Res.string.series_season_download_failed, Res.plurals.series_season_download_queued,
        )

        /** A comic's words, or a video series'. */
        fun of(comic: Boolean): ShelfWords = if (comic) COMIC else VIDEO
    }
}

private val SHELF_COVER = 72.dp
private val PANE_COVER = 88.dp

// why: the chapters pane's width until it is dragged, the share it had before it could be
private const val CHAPTERS_SHARE = 0.58f

/** The grid a shelf's entries list in: one column of rows. */
@Composable
internal fun shelfLayout(width: Dp): GridLayout = GridLayout(FeedDensity.LIST, width, multiColumnList = false, margin = LocalGridMargin.current, fixedColumns = 1)

/** The dialogs of a comic's volumes. */
internal sealed interface VolumeDialog {
    /** A new volume holding [itemIds] (the chapters picked, none from the menus). */
    data class Create(val itemIds: List<String> = emptyList()) : VolumeDialog
    data class Edit(val volume: CustomVolume) : VolumeDialog
    data class Rename(val volume: CustomVolume) : VolumeDialog
    data object Move : VolumeDialog
    data object Organize : VolumeDialog
    data object Restore : VolumeDialog
}

/** What the page does for a volume: queue its download, open a dialog, delete an own volume. */
internal class VolumeActions(val download: (Volume) -> Unit, val show: (VolumeDialog) -> Unit, val delete: (CustomVolume) -> Unit)

private fun volumeCoverRef(c: CustomVolume): String = "${c.seriesId}#volume:${c.id}"

/** A shelved series' volumes as one page: the shelf in a row, then the chosen volume's chapters. */
internal fun LazyGridScope.shelfVolumes(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val st = b.shelfState
    if (b.info == null || st == null) return loadingSkeletons(layout, 6)
    if (st.noEntries) {
        return item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.AutoMirrored.Filled.MenuBook, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
        }
    }
    item(key = "shelf", span = { GridItemSpan(maxLineSpan) }, contentType = "shelf") { VolumeShelf(b, st, layout.inset, actions) }
    volumeChapters(b, st, layout, open, actions)
}

/**
 * The two panes of a comic on a wide page (docs/ui.md and docs/library.md): the volumes as a grid of covers, with [header] above them when the page header is not
 * beside, and the chosen volume's chapters in a supporting pane of their own, resized by the same handle and anchors as every side pane.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun ShelfPanes(b: SeriesBody, st: ShelfState, width: Dp, header: (@Composable (Dp) -> Unit)?, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val margin = LocalGridMargin.current
    // why: the shelf is shown from a medium pane, where Material's directive gives one partition, so two are asked for
    val directive = calculatePaneScaffoldDirective(paneAdaptiveInfo(width)).copy(maxHorizontalPartitions = 2)
    SidePaneScaffold(
        directive,
        SidePaneBeside,
        "volume",
        "volume-chapters-pane",
        Modifier.fillMaxSize().testTag("volume-panes"),
        sideModifier = { Modifier.preferredWidth(width * CHAPTERS_SHARE) },
        main = {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val shelfWidth = maxWidth
                val shelfGrid = rememberLazyGridState()
                LazyVerticalGrid(
                    GridCells.Adaptive(PANE_COVER + Spacing.sm * 2),
                    Modifier.fillMaxSize().selectableGroup().testTag("volume-shelf"),
                    shelfGrid,
                    contentPadding = PaddingValues(start = (margin - Spacing.sm).coerceAtLeast(0.dp), bottom = Spacing.lg),
                ) {
                    header?.let { h -> item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { h(shelfWidth) } }
                    item(key = "shelf-title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { SectionHeader(stringResource(b.words.shelf), inset = Spacing.sm) }
                    items(st.volumes, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, st, it, PANE_COVER, actions) }
                    if (actions != null) item(key = "volume-new", contentType = "volume") { NewVolumeTile(b.words, PANE_COVER, st.selected.isEmpty()) { actions.show(VolumeDialog.Create()) } }
                }
                ListScrollbar(shelfGrid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        },
        side = {
            BoxWithConstraints(Modifier.fillMaxSize().padding(end = margin, bottom = Spacing.lg)) {
                val chaptersWidth = maxWidth
                Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    val layout = GridLayout(FeedDensity.LIST, chaptersWidth, multiColumnList = false, margin = Spacing.lg, fixedColumns = 1)
                    val chaptersGrid = rememberLazyGridState()
                    Box {
                        LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize().testTag("volume-chapters"), chaptersGrid) { volumeChapters(b, st, layout, open, actions) }
                        ListScrollbar(chaptersGrid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                }
            }
        },
    )
}

/** The volumes in a row that scrolls sideways, starting at the chosen one. */
@Composable
private fun VolumeShelf(b: SeriesBody, st: ShelfState, inset: Dp, actions: VolumeActions?) {
    val state = rememberLazyListState(st.volumes.indexOfFirst { it.id == st.open?.id }.coerceAtLeast(0))
    HorizontalScrollFrame(state) {
        LazyRow(
            Modifier.fillMaxWidth().selectableGroup().testTag("volume-shelf"),
            state,
            contentPadding = PaddingValues(horizontal = (inset - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm),
        ) {
            items(st.volumes, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, st, it, SHELF_COVER, actions) }
            if (actions != null) item(key = "volume-new", contentType = "volume") { NewVolumeTile(b.words, SHELF_COVER, st.selected.isEmpty()) { actions.show(VolumeDialog.Create()) } }
        }
    }
}

/** The shelf's last tile: a blank cover that opens the New volume dialog. */
@Composable
private fun NewVolumeTile(words: ShelfWords, width: Dp, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium).then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(Spacing.sm).testTag("volume-new"),
    ) {
        Box(
            Modifier.width(width).aspectRatio(PORTRAIT_ASPECT).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(stringResource(words.new), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Volume [v]'s name: an own volume's title, "Volume N", a block's chapter range, or the source's section name. */
@Composable
private fun volumeTitle(b: SeriesBody, v: ShelfVolume): String = when (val t = v.title) {
    is VolumeTitle.Named -> t.text
    is VolumeTitle.Numbered -> sectionName(b.terms.section, t.number)
    is VolumeTitle.Range -> t.text
    VolumeTitle.Other -> stringResource(b.words.other)
}

private class VolumeState(val label: String?, val done: Boolean)

/** How far volume [v] is read, from history: Read, 6/11, 6 read, or its chapter count when none is read. */
@Composable
private fun volumeState(words: ShelfWords, v: ShelfVolume): VolumeState {
    val total = v.count
    val finished = v.finished
    return when {
        total != null && total > 0 && finished >= total -> VolumeState(stringResource(words.done), true)
        finished == 0 && !v.started -> VolumeState(total?.let { pluralStringResource(words.entries, it, it) }, false)
        total != null -> VolumeState(stringResource(Res.string.series_volume_progress, finished, total), false)
        else -> VolumeState(stringResource(words.finishedCount, finished), false)
    }
}

/** One volume on the shelf: its cover (an own volume's, else its first chapter's, else the series poster), its name and how far it is read; the chosen one is outlined. */
@Composable
private fun VolumeBook(b: SeriesBody, st: ShelfState, v: ShelfVolume, width: Dp, actions: VolumeActions?) {
    val selected = v.id == st.open?.id
    val state = volumeState(b.words, v)
    val own = volumeOwnCover(b, v)
    val art = v.art ?: b.info?.series?.poster
    var menu by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val pickCover = volumeCoverPicker(b, v)
    val sel = st.selected.isNotEmpty()
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium)
            // why: a right click opens the menu and must not also select, so it is consumed before the click sees it
            .onSecondaryClick { menu = true }
            .semantics { this.selected = selected }
            // why: a selection is of the chosen volume's chapters, so the shelf waits until it ends
            .then(
                if (sel) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).pointerInput(Unit) { detectTapGestures(onLongPress = { menu = true }) }
                } else {
                    Modifier.combinedClickable(role = Role.Tab, onLongClickLabel = stringResource(Res.string.common_more), onLongClick = { menu = true }) { b.shelf?.open(v.id) }
                },
            )
            .padding(Spacing.sm).testTag("volume-${v.id}"),
    ) {
        val bytes = own
        val coverBlurred = LocalContentGate.current.visibility(b.source, b.info?.series?.contentRating) == ContentVisibility.BLUR
        // why: one box exactly the cover's size carries the outline on top, so it is inset the same on every side
        Box(Modifier.width(width).aspectRatio(PORTRAIT_ASPECT).testTag("volume-cover-${v.id}")) {
            if (bytes != null) {
                Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    AsyncImage(bytes, null, Modifier.fillMaxSize().mediaCorrection().sfwBlur(coverBlurred, 24.dp), contentScale = ContentScale.Crop)
                }
            } else {
                Thumbnail(art, b.info?.series?.type ?: ContentType.COMIC, Modifier.fillMaxSize(), shape = MaterialTheme.shapes.small, aspect = PORTRAIT_ASPECT, watched = state.done, blurred = coverBlurred)
            }
            if (selected) Box(Modifier.matchParentSize().border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small).testTag("volume-outline-${v.id}"))
        }
        DropdownMenu(menu, { menu = false }, Modifier.testTag("volume-menu-${v.id}")) {
            VolumeMenuItems(b, st, v, actions, { menu = false }, { viewing = true }, pickCover)
        }
        Text(
            volumeTitle(b, v),
            Modifier.padding(top = Spacing.xs),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        state.label?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    if (viewing) CoverViewer(own ?: art, volumeTitle(b, v), null, null) { viewing = false }
}

/** The chosen volume's heading, then its chapters as rows; a source volume's pull the next page as the end comes into view. */
private fun LazyGridScope.volumeChapters(b: SeriesBody, st: ShelfState, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val v = st.open ?: return
    item(key = "volume-head", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { VolumeHeading(b, st, v, layout.inset, actions) }
    val failure = listOfNotNull(v.error, st.walkError.takeIf { st.walk == ShelfWalk.FAILED })
    failure.forEachIndexed { i, msg ->
        item(key = "error/${v.id}/$i", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        v.complete == null -> loadingSkeletons(layout, 6)

        v.entries.isEmpty() -> if (failure.isEmpty()) {
            item(key = "empty/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.AutoMirrored.Filled.MenuBook, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
            }
        }

        else -> {
            items(v.entries, key = { "${v.id}/${it.key}" }, contentType = { "chapter" }) { entry ->
                if (b.comic) ChapterRow(b, st, entry, open) else EpisodeRow(b, st, entry, open)
            }
            if (v.more) {
                item(key = "more/${v.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                    // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                    DisposableEffect(v.chapters.size) {
                        b.shelf?.more(v.id)
                        onDispose {}
                    }
                    Box(Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun VolumeHeading(b: SeriesBody, st: ShelfState, v: ShelfVolume, inset: Dp, actions: VolumeActions?) {
    val line = listOfNotNull(v.numbers, v.count?.let { pluralStringResource(b.words.entries, it, it) }).joinToString(" · ").ifEmpty { null }
    val pickCover = volumeCoverPicker(b, v)
    val own = volumeOwnCover(b, v)
    var viewing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = inset, end = Spacing.sm, top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(volumeTitle(b, v), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // why: until every chapter is walked the volumes are provisional, and a menu opened on one would act on the wrong volume
        if (actions != null && st.walk != ShelfWalk.WALKING) {
            TextButton({ actions.download(v.volume) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(b.words.download))
            }
        }
        // why: the menu always offers View cover, so its button shows on a page that cannot edit the volumes too
        Box {
            var open by remember { mutableStateOf(false) }
            IconAction(Icons.Default.MoreVert, stringResource(b.words.options), { open = true })
            DropdownMenu(open, { open = false }) { VolumeMenuItems(b, st, v, actions, { open = false }, { viewing = true }, pickCover) }
        }
    }
    if (viewing) CoverViewer(own ?: v.art ?: b.info?.series?.poster, volumeTitle(b, v), null, null) { viewing = false }
}

/** An own volume's own cover, null for any other volume or until one is picked. */
@Composable
private fun volumeOwnCover(b: SeriesBody, v: ShelfVolume): ByteArray? {
    val library = LocalPlayerUi.current.library
    val custom = v.custom
    val own by remember(library, custom?.id) { custom?.let { library.artwork.customCover(b.source, volumeCoverRef(it)) } ?: flowOf(null) }.collectAsState(null)
    return own
}

// why: the picker outlives the menu that starts it, so it is remembered where the menu is anchored; only an own volume has a cover to change
@Composable
private fun volumeCoverPicker(b: SeriesBody, v: ShelfVolume): () -> Unit {
    val custom = v.custom ?: return {}
    return rememberCoverPicker(LocalPlayerUi.current.library, b.source, volumeCoverRef(custom), rememberCoroutineScope(), LocalNotices.current)
}

/**
 * The menu of volume [v], the same from its three-dots button and from a right click or long press on its cover: View cover, then, with
 * [actions] and once the volumes are walked, an own volume's Rename, Change chapters, Change cover and Delete, Organize and New volume.
 */
@Composable
private fun VolumeMenuItems(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?, dismiss: () -> Unit, viewCover: () -> Unit, pickCover: () -> Unit) {
    val item = @Composable { label: String, icon: ImageVector, tag: String, onClick: () -> Unit ->
        DropdownMenuItem(
            { Text(label) },
            {
                dismiss()
                onClick()
            },
            Modifier.testTag(tag),
            leadingIcon = { Icon(icon, null) },
        )
    }
    item(stringResource(Res.string.series_cover_view), Icons.Default.Image, "volume-view-cover", viewCover)
    // why: until every chapter is walked the volumes are provisional, and an action on one would act on the wrong volume
    if (actions == null || st.walk == ShelfWalk.WALKING) return
    val custom = v.custom
    if (custom != null) {
        item(stringResource(Res.string.series_volume_rename), Icons.Default.Edit, "volume-rename") { actions.show(VolumeDialog.Rename(custom)) }
        item(stringResource(b.words.changeEntries), Icons.Default.Tune, "volume-change-entries") { actions.show(VolumeDialog.Edit(custom)) }
        item(stringResource(Res.string.series_volume_change_cover), Icons.Default.Image, "volume-change-cover", pickCover)
        item(stringResource(b.words.delete), Icons.Default.Delete, "volume-delete") { actions.delete(custom) }
    }
    item(stringResource(Res.string.series_organize), Icons.Default.Tune, "volume-organize") { actions.show(VolumeDialog.Organize) }
    item(stringResource(b.words.new), Icons.Default.Add, "volume-menu-new") { actions.show(VolumeDialog.Create()) }
}

/** A chapter as a list row led by its number, dimmed and checked once read; its menu is the item menu of any row. */
@Composable
private fun ChapterRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, open: (PlayItem) -> Unit) {
    val shown = entry.shown
    val play = shown.toPlayItem(b.source)
    val onClick = { open(play) }
    val library = LocalPlayerUi.current.library
    val status by remember(library, play.source, play.itemId) { library.history.status(play.source, play.itemId) }.collectAsState(library.history.statusNow(play.source, play.itemId))
    val seen = st.progress[play.itemId]
    val read = status.watched
    val shelf = b.shelf
    val selecting = st.selected.isNotEmpty()
    val picked = entry.itemIds.any { it in st.selected }
    val reading = seen != null && !seen.finished
    val tone = when {
        reading -> MaterialTheme.colorScheme.primary
        read -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurface
    }
    MediaRow(
        play, if (shelf != null && selecting) ({ shelf.toggle(entry) }) else onClick,
        modifier = if (picked) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
        meta = listOfNotNull(shown.language?.let(::languageName), shown.group, pageProgress(seen), shown.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ").ifEmpty { null },
        metaLeading = entryFlags(entry),
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        watched = read, downloaded = status.downloaded, creatorLink = false,
        leading = {
            Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(play.entry?.number?.let { entryNumberText(it) }.orEmpty(), style = MaterialTheme.typography.titleMedium, color = tone, maxLines = 1)
                if (read) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = tone)
            }
        },
        onSelect = shelf?.takeIf { b.selectable }?.let { s -> { s.toggle(entry) } },
        selected = if (selecting) picked else null,
        menuSection = languagesSection(entry, b.source, comic = true, open),
        trailing = { if (status.downloaded) Icon(Icons.Default.DownloadDone, stringResource(Res.string.dlmenu_badge), Modifier.padding(end = Spacing.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
}

/** An episode as a list row led by its 16:9 thumbnail with the progress bar, dimmed once watched; its menu is the item menu of any row (ADR 0002). */
@Composable
private fun EpisodeRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, open: (PlayItem) -> Unit) {
    val shown = entry.shown
    val play = shown.toPlayItem(b.source)
    val onClick = { open(play) }
    val library = LocalPlayerUi.current.library
    val status by remember(library, play.source, play.itemId) { library.history.status(play.source, play.itemId) }.collectAsState(library.history.statusNow(play.source, play.itemId))
    val seen = st.progress[play.itemId]
    val shelf = b.shelf
    val selecting = st.selected.isNotEmpty()
    val picked = entry.itemIds.any { it in st.selected }
    MediaRow(
        play, if (shelf != null && selecting) ({ shelf.toggle(entry) }) else onClick,
        modifier = if (picked) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
        meta = listOfNotNull(play.entry?.let { entryLabel(b.terms, it.section, it.number) }, shown.language?.let(::languageName), shown.publishedAtMillis?.let { relativeTime(it) })
            .joinToString(" · ").ifEmpty { null },
        metaLeading = entryFlags(entry),
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        progress = seen?.takeIf { !it.finished }?.progress?.fraction,
        watched = status.watched, downloaded = status.downloaded, creatorLink = false,
        badge = if (play.unavailable != null) stringResource(Res.string.series_unavailable) else null,
        onSelect = shelf?.takeIf { b.selectable }?.let { s -> { s.toggle(entry) } },
        selected = if (selecting) picked else null,
        menuSection = languagesSection(entry, b.source, comic = false, open),
    )
}

/** The flags a row's meta line leads with: the strip for a many-language entry, else the one flag as before. */
private fun entryFlags(entry: EntryTranslations): (@Composable () -> Unit)? = if (entry.languages.size > 1) {
    { LanguageFlags(entry.languages) }
} else {
    entry.shown.language?.let { { LanguageFlag(it) } }
}

private fun languagesSection(entry: EntryTranslations, source: String, comic: Boolean, open: (PlayItem) -> Unit): (@Composable ColumnScope.(() -> Unit) -> Unit)? = if (entry.translations.size > 1) {
    { dismiss -> EntryLanguagesSection(entry, source, comic, dismiss, open) }
} else {
    null
}

/** The bar of a selection of chapters: Material's contextual top bar, with a close button and the move action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterSelectionBar(words: ShelfWords, count: Int, onClear: () -> Unit, onMove: () -> Unit) {
    val move = stringResource(words.move)
    TopAppBar(
        title = { Text(stringResource(Res.string.series_selected, count)) },
        modifier = Modifier.testTag("chapter-selection"),
        navigationIcon = { IconAction(Icons.Default.Close, stringResource(Res.string.series_selection_clear), onClear) },
        actions = {
            // why: a text action with the same description, so screen readers and the menu agree on its name
            TextButton(onMove, Modifier.semantics { contentDescription = move }) {
                Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(move)
            }
        },
        windowInsets = barInsets(),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    )
}

/** What the volume dialogs change, as plain functions (docs/ui.md); the series page's [SeriesViewModel] does it. */
internal class VolumeEvents(
    /** Makes a volume of [itemIds]; [made] gets its id. */
    val onAdd: (name: String, from: Double?, to: Double?, itemIds: List<String>, made: (String) -> Unit) -> Unit,
    val onUpdate: (CustomVolume) -> Unit,
    val onMove: (volumeId: String, itemIds: List<String>) -> Unit,
    val onGroup: (size: Int?, overSource: Boolean) -> Unit,
    val onRestore: () -> Unit,
)

/** The dialog [dialog] names, if any; [change] opens another or closes with null. */
@Composable
internal fun VolumeDialogs(events: VolumeEvents, body: SeriesBody, dialog: VolumeDialog?, change: (VolumeDialog?) -> Unit) {
    val close = { change(null) }
    val words = body.words
    when (dialog) {
        null -> {}

        is VolumeDialog.Create -> VolumeForm(words, stringResource(words.new), null, true, { name, from, to ->
            events.onAdd(name, from, to, dialog.itemIds) { id ->
                body.shelf?.clearSelection()
                body.shelf?.open("custom:$id")
            }
        }, close)

        is VolumeDialog.Edit -> VolumeForm(words, stringResource(words.edit), dialog.volume, true, { name, from, to ->
            events.onUpdate(dialog.volume.copy(title = name, fromNumber = from, toNumber = to))
        }, close)

        is VolumeDialog.Rename -> VolumeForm(words, stringResource(words.renameTitle), dialog.volume, false, { name, _, _ ->
            events.onUpdate(dialog.volume.copy(title = name))
        }, close)

        VolumeDialog.Move -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(words.move)) },
            text = {
                Column {
                    body.shelfState?.custom.orEmpty().forEach { v ->
                        ListItem(
                            { Text(v.title) },
                            Modifier.clickable(role = Role.Button) {
                                val ids = body.shelfState?.selected.orEmpty()
                                events.onMove(v.id, ids)
                                body.shelf?.clearSelection()
                                close()
                            },
                        )
                    }
                    ListItem(
                        { Text(stringResource(words.new)) },
                        Modifier.clickable(role = Role.Button) { change(VolumeDialog.Create(body.shelfState?.selected.orEmpty())) },
                        leadingContent = { Icon(Icons.Default.Add, null) },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(close) { Text(stringResource(Res.string.common_cancel)) } },
        )

        VolumeDialog.Organize -> {
            val type = body.info?.series?.type ?: ContentType.COMIC
            OrganizeDialog(
                words, blockPresetsOf(type), body.shelfState?.grouping, body.shelfState?.blockSize ?: blockPrefOf(type).default,
                ownVolumes = body.shelfState?.custom?.isNotEmpty() == true,
                onSave = { size, overSource -> events.onGroup(size, overSource) },
                onNewVolume = { change(VolumeDialog.Create()) },
                onRestore = { change(VolumeDialog.Restore) },
                onDismiss = close,
            )
        }

        VolumeDialog.Restore -> ConfirmDialog(
            title = stringResource(words.restore),
            text = stringResource(words.restoreBody),
            confirmLabel = stringResource(Res.string.series_volume_restore_confirm),
            onConfirm = { events.onRestore() },
            onDismiss = close,
        )
    }
}

/** The form of an own volume: its name and, with [ranges], the chapter numbers it spans (either end may stay empty). */
@Composable
private fun VolumeForm(words: ShelfWords, title: String, initial: CustomVolume?, ranges: Boolean, onSave: (String, Double?, Double?) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial?.title.orEmpty()) }
    var from by remember { mutableStateOf(initial?.fromNumber?.let { entryNumberText(it) }.orEmpty()) }
    var to by remember { mutableStateOf(initial?.toNumber?.let { entryNumberText(it) }.orEmpty()) }
    val number = { t: String -> t.trim().replace(',', '.').toDoubleOrNull() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("volume-title"), label = { Text(stringResource(Res.string.series_volume_name)) }, singleLine = true)
                if (ranges) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedTextField(from, { from = it }, Modifier.weight(1f).testTag("volume-from"), label = { Text(stringResource(words.from)) }, singleLine = true)
                        OutlinedTextField(to, { to = it }, Modifier.weight(1f).testTag("volume-to"), label = { Text(stringResource(words.to)) }, singleLine = true)
                    }
                    Text(stringResource(words.rangeHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton({
                onDismiss()
                onSave(name.trim(), if (ranges) number(from) else initial?.fromNumber, if (ranges) number(to) else initial?.toNumber)
            }, enabled = name.isNotBlank()) {
                Text(stringResource(Res.string.common_save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
