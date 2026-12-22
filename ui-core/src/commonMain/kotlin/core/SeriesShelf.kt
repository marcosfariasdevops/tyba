package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.blockPrefOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.blockPresetsOf
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_mark_unwatched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_mark_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_unread
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_cover_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_load_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_queued
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_skipped
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_summary
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_unread
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_download_which
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_tools
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entry_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_change_episodes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_load_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_queued
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_skipped
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_summary
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_unwatched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_download_which
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_finished_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_from
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_move
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize_over_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize_own
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_range_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_rename_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_restore_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_to
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_seasons
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_see_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_select_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selected
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selection_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_change_chapters
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_change_cover
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_finished_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_from
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_move
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize_over_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize_own
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_progress
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_range_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_rename
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_rename_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_restore_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_restore_confirm
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_to
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volumes
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// why: docs/library.md, a series' volumes or seasons are a row of covers or names over the chosen one's entries, in one column at every width

/** The words of a shelf: a comic's volumes and chapters, or a video series' seasons and episodes (docs/library.md). */
class ShelfWords(
    val shelf: StringResource,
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
    val markFinished: StringResource,
    val markUnfinished: StringResource,
) {
    companion object {
        val COMIC = ShelfWords(
            CoreRes.string.series_volumes, CoreRes.string.series_volume_done, CoreRes.string.series_volume_finished_count,
            CoreRes.string.series_volume_download, CoreRes.string.series_volume_new, CoreRes.string.series_volume_edit, CoreRes.string.series_volume_rename_title,
            CoreRes.string.series_volume_change_chapters, CoreRes.string.series_volume_delete, CoreRes.string.series_volume_options, CoreRes.string.series_volume_other,
            CoreRes.string.series_volume_from, CoreRes.string.series_volume_to, CoreRes.string.series_volume_range_hint, CoreRes.string.series_volume_restore,
            CoreRes.string.series_volume_restore_body, CoreRes.string.series_volume_move, CoreRes.string.series_volume_organize_over_source, CoreRes.string.series_volume_organize_own,
            CoreRes.string.series_download_title, CoreRes.string.series_download_which, CoreRes.string.series_download_unread, CoreRes.string.series_download_read,
            CoreRes.string.series_download_none, CoreRes.string.series_download_skipped, CoreRes.string.series_download_load_failed, CoreRes.plurals.series_download_summary,
            CoreRes.string.series_download_failed, CoreRes.plurals.series_download_queued, CoreRes.string.item_mark_read, CoreRes.string.item_mark_unread,
        )
        val VIDEO = ShelfWords(
            CoreRes.string.series_seasons, CoreRes.string.series_season_done, CoreRes.string.series_season_finished_count,
            CoreRes.string.series_season_download, CoreRes.string.series_season_new, CoreRes.string.series_season_edit, CoreRes.string.series_season_rename_title,
            CoreRes.string.series_season_change_episodes, CoreRes.string.series_season_delete, CoreRes.string.series_season_options, CoreRes.string.series_season_other,
            CoreRes.string.series_season_from, CoreRes.string.series_season_to, CoreRes.string.series_season_range_hint, CoreRes.string.series_season_restore,
            CoreRes.string.series_season_restore_body, CoreRes.string.series_season_move, CoreRes.string.series_season_organize_over_source, CoreRes.string.series_season_organize_own,
            CoreRes.string.series_season_download_title, CoreRes.string.series_season_download_which, CoreRes.string.series_season_download_unwatched,
            CoreRes.string.series_season_download_watched, CoreRes.string.series_season_download_none, CoreRes.string.series_season_download_skipped,
            CoreRes.string.series_season_download_load_failed, CoreRes.plurals.series_season_download_summary,
            CoreRes.string.series_season_download_failed, CoreRes.plurals.series_season_download_queued, CoreRes.string.history_mark_watched, CoreRes.string.history_mark_unwatched,
        )

        /** A comic's words, or a video series', whose groups the series calls [term]. */
        fun of(comic: Boolean, term: SectionTerm): ShelfWords = (if (comic) COMIC else VIDEO).calling(term)
    }
}

private val SHELF_COVER = 72.dp
private val WIDE_SHELF_COVER = 88.dp

/** The most volumes a shelf lists by itself; a longer one also opens as a list. */
private const val SHORT_SHELF = 6

/** The grid a shelf's entries list in: one column of rows. */
@Composable
@ReadOnlyComposable
fun shelfLayout(width: Dp): GridLayout = GridLayout(FeedDensity.LIST, width, multiColumnList = false, margin = LocalGridMargin.current, fixedColumns = 1)

/** The dialogs of a comic's volumes. */
sealed interface VolumeDialog {
    /** A new volume holding [itemIds] (the chapters picked, none from the menus). */
    data class Create(val itemIds: List<String> = emptyList()) : VolumeDialog
    data class Edit(val volume: CustomVolume) : VolumeDialog
    data class Rename(val volume: CustomVolume) : VolumeDialog
    data object Move : VolumeDialog
    data object Organize : VolumeDialog
    data object Restore : VolumeDialog
}

/** What the page does for a volume: queue its download, open a dialog, delete an own volume. */
class VolumeActions(val download: (Volume) -> Unit, val show: (VolumeDialog) -> Unit, val delete: (CustomVolume) -> Unit)

private fun volumeCoverRef(c: CustomVolume): String = "${c.seriesId}#volume:${c.id}"

/** A shelf's loading state: a horizontal row of portrait volume covers at the real shelf width. */
@Composable
fun VolumeShelfSkeleton(modifier: Modifier = Modifier, cover: Dp = SHELF_COVER) {
    val type = MaterialTheme.typography
    val margin = LocalGridMargin.current
    LazyRow(
        modifier.testTag("volume-shelf-skeleton").fillMaxWidth().clearAndSetSemantics {},
        contentPadding = PaddingValues(horizontal = (margin - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm),
        userScrollEnabled = false,
    ) {
        items(4) {
            Column(Modifier.width(cover + Spacing.sm * 2).padding(Spacing.sm)) {
                ThumbnailSkeleton(Modifier.width(cover), MaterialTheme.shapes.small, CardShape.PORTRAIT.aspect)
                SkeletonLines(type.labelLarge, Modifier.padding(top = Spacing.xs), 1f)
                SkeletonLines(type.bodySmall, Modifier, 0.6f)
            }
        }
    }
}

/** Measures like a comic's [ChapterRow]: a 48 dp leading number block, no artwork, and two lines of text. */
@Composable
fun ChapterRowSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val numberHeight = with(LocalDensity.current) { type.titleMedium.lineHeight.toDp() }
    Row(
        modifier.testTag("chapter-row-skeleton").fillMaxWidth().clearAndSetSemantics {}.padding(start = LocalGridMargin.current, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(48.dp).height(numberHeight).testTag("chapter-number-skeleton"), contentAlignment = Alignment.Center) { SkeletonBlock(Modifier.size(width = 24.dp, height = 20.dp)) }
        Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xs)) {
            SkeletonLines(type.titleSmall, Modifier, 1f)
            SkeletonLines(type.bodySmall, Modifier.padding(top = 2.dp), 0.5f)
        }
        Spacer(Modifier.size(48.dp))
    }
}

/**
 * A shelved series' volumes as one page at every width: the shelf in a row when there is more than one to choose from, then the chosen volume's
 * heading and chapters. A single volume is named by its heading alone.
 */
fun LazyGridScope.shelfVolumes(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val st = b.shelfState
    if (b.info == null || st == null) {
        item(key = "shelf-skeleton", span = { GridItemSpan(maxLineSpan) }, contentType = "skeleton") { if (b.comic) VolumeShelfSkeleton() else SectionChipsSkeleton() }
        // why: only comic and book chapters are number-led rows; a video series lists episodes with a 16:9 thumbnail
        items(4, key = { "chapter-skeleton$it" }, contentType = { "skeleton" }) { if (b.comic) ChapterRowSkeleton() else SkeletonRow(layout.thumbnail, shape = b.entryShape) }
        return
    }
    if (st.noEntries) {
        return item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(if (b.comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Outlined.VideoLibrary, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
        }
    }
    if (st.volumes.size > 1) {
        item(key = "shelf", span = { GridItemSpan(maxLineSpan) }, contentType = "shelf") { VolumeShelf(b, st, layout, actions) }
    } else if (st.walk == ShelfWalk.WALKING) {
        // why: the volumes come from the chapters still loading, so their place is held and the first chapters show below
        item(key = "shelf-skeleton", span = { GridItemSpan(maxLineSpan) }, contentType = "skeleton") { if (b.comic) VolumeShelfSkeleton(cover = shelfCover(layout)) else SectionChipsSkeleton() }
    }
    volumeChapters(b, st, layout, open, actions)
}

private fun shelfCover(layout: GridLayout): Dp = if (paneSizeClass(layout.width).atLeastMedium) WIDE_SHELF_COVER else SHELF_COVER

/**
 * The volumes in a row that scrolls sideways and keeps the chosen one in view: covers, or their names where no picture tells them apart
 * ([SeriesBody.showsCovers]). A long shelf also opens as a list ([VolumePicker]).
 */
@Composable
private fun VolumeShelf(b: SeriesBody, st: ShelfState, layout: GridLayout, actions: VolumeActions?) {
    val chosen = st.volumes.indexOfFirst { it.id == st.open?.id }.coerceAtLeast(0)
    val state = rememberLazyListState(chosen)
    val cover = shelfCover(layout)
    val covers = b.showsCovers
    var picking by remember { mutableStateOf(false) }
    // why: the volume to read is known only after the shelf shows, and the list picks one far away; a tap on a volume in view moves nothing
    LaunchedEffect(chosen) {
        val shown = state.layoutInfo
        val inView = shown.visibleItemsInfo.any { it.index == chosen && it.offset >= shown.viewportStartOffset && it.offset + it.size <= shown.viewportEndOffset }
        if (!inView) state.animateScrollToItem(chosen)
    }
    Column {
        if (st.volumes.size > SHORT_SHELF) {
            Row(Modifier.fillMaxWidth().padding(start = layout.inset, end = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(b.words.shelf), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                // why: a selection is of the chosen volume's chapters, so the shelf waits until it ends
                TextButton({ picking = true }, Modifier.testTag("volume-see-all"), enabled = st.selected.isEmpty()) { Text(stringResource(CoreRes.string.series_see_all)) }
            }
        }
        HorizontalScrollFrame(state) {
            LazyRow(
                Modifier.fillMaxWidth().selectableGroup().testTag("volume-shelf"),
                state,
                // why: a cover's tile holds its own padding, a chip has none
                contentPadding = if (covers) PaddingValues(horizontal = (layout.inset - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm) else PaddingValues(horizontal = layout.inset),
                horizontalArrangement = Arrangement.spacedBy(if (covers) 0.dp else Spacing.sm),
            ) {
                items(st.volumes, key = { it.id }, contentType = { "volume" }) { if (covers) VolumeBook(b, st, it, cover, actions) else SectionChip(b, st, it, actions) }
                // why: a row of names has no blank cover to offer; the page's menu and the group's make a new one there
                if (covers && actions != null) item(key = "volume-new", contentType = "volume") { NewVolumeTile(b.words, cover, st.selected.isEmpty()) { actions.show(VolumeDialog.Create()) } }
            }
        }
    }
    if (picking) VolumePicker(b, st) { picking = false }
}

/** The shelf's last tile: a blank cover that opens the New volume dialog. */
@Composable
private fun NewVolumeTile(words: ShelfWords, width: Dp, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium).then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(Spacing.sm).testTag("volume-new"),
    ) {
        Box(
            Modifier.width(width).aspectRatio(CardShape.PORTRAIT.aspect).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(stringResource(words.new), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Volume [v]'s name: an own volume's title, "Volume N", a block's chapter range ("Ch. 1–10", only the numbers when [short]), or the source's section name. */
@Composable
internal fun volumeTitle(b: SeriesBody, v: ShelfVolume, short: Boolean = false): String = when (val t = v.title) {
    is VolumeTitle.Range -> if (short || v.chapters.none { it.entry?.number != null }) t.text else entryNumbers(b.terms, t.text)

    is VolumeTitle.Span -> {
        val ends = listOf(t.first to t.firstIn, t.last to t.lastIn).distinctBy { (e, _) -> e.sectionId to e.number }
        ends.map { (e, section) -> listOfNotNull(section?.let { sectionTitle(b, it) }, entryLabel(b.terms, e.section, e.number)).joinToString(" ") }.joinToString("–")
    }

    else -> sectionTitle(b, t).orEmpty()
}

/** The name of a group that is not a block of the app's: written, "Season 2", "Other episodes" or, of several, "Other episodes 2". */
@Composable
private fun sectionTitle(b: SeriesBody, t: VolumeTitle): String? = when (t) {
    is VolumeTitle.Named -> t.text
    is VolumeTitle.Numbered -> sectionName(b.terms.section, t.number)
    is VolumeTitle.Other -> listOfNotNull(stringResource(b.words.other), t.number).joinToString(" ")
    is VolumeTitle.Range, is VolumeTitle.Span -> null
}

internal class VolumeState(val label: String?, val done: Boolean)

/** How far volume [v] is read, from history: Read, 6/11, 6 read, or its chapter count when none is read. */
@Composable
internal fun volumeState(b: SeriesBody, v: ShelfVolume): VolumeState {
    val words = b.words
    val total = v.count
    val finished = v.finished
    return when {
        total != null && total > 0 && finished >= total -> VolumeState(stringResource(words.done), true)
        finished == 0 && !v.started -> VolumeState(total?.let { entryCountText(b.terms.entry, it) }, false)
        total != null -> VolumeState(stringResource(CoreRes.string.series_volume_progress, finished, total), false)
        else -> VolumeState(stringResource(words.finishedCount, finished), false)
    }
}

/** One volume on the shelf: its cover (an own volume's, else its first chapter's, else the series poster), its name and how far it is read; the chosen one is outlined. */
@Composable
private fun VolumeBook(b: SeriesBody, st: ShelfState, v: ShelfVolume, width: Dp, actions: VolumeActions?) {
    val context = LocalPlatformContext.current
    val selected = v.id == st.open?.id
    val state = volumeState(b, v)
    val own = volumeOwnCover(b, v)
    val art = v.art ?: b.info?.series?.poster
    var menu by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val pickCover = volumeCoverPicker(b, v)
    val sel = st.selected.isNotEmpty()
    val blurred = b.blurred()
    val hasMenu = hasGroupMenu(st, actions, blurred)
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium)
            // why: a right click opens the menu and must not also select, so it is consumed before the click sees it
            .onSecondaryClick { menu = hasMenu }
            .semantics { this.selected = selected }
            // why: a selection is of the chosen volume's chapters, so the shelf waits until it ends
            .then(
                if (sel) {
                    Modifier.pointerHoverIcon(PointerIcon.Hand).pointerInput(hasMenu) { detectTapGestures(onLongPress = { menu = hasMenu }) }
                } else {
                    Modifier.combinedClickable(role = Role.Tab, onLongClickLabel = stringResource(CoreRes.string.common_more).takeIf { hasMenu }, onLongClick = { menu = true }.takeIf { hasMenu }) { b.shelf?.open(v.id) }
                },
            )
            .padding(Spacing.sm).testTag("volume-${v.id}"),
    ) {
        val bytes = own
        // why: one box exactly the cover's size carries the outline on top, so it is inset the same on every side
        Box(Modifier.width(width).aspectRatio(CardShape.PORTRAIT.aspect).testTag("volume-cover-${v.id}")) {
            if (bytes != null) {
                Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    AsyncImage(bytes, null, Modifier.fillMaxSize().mediaCorrection().sfwBlur(blurred, 24.dp), contentScale = ContentScale.Crop)
                }
            } else {
                Thumbnail(art, b.info?.series?.type ?: ContentType.COMIC, Modifier.fillMaxSize(), shape = MaterialTheme.shapes.small, aspect = CardShape.PORTRAIT.aspect, watched = state.done && !blurred, blurred = blurred, itemSource = b.source)
            }
            if (selected) Box(Modifier.matchParentSize().border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small).testTag("volume-outline-${v.id}"))
        }
        DropdownMenu(menu, { menu = false }, Modifier.testTag("volume-menu-${v.id}")) {
            VolumeMenuItems(b, st, v, actions, { menu = false }, { viewing = true }.takeUnless { blurred }, pickCover)
        }
        GroupName(
            b,
            v,
            blurred,
            Modifier.padding(top = Spacing.xs),
            short = true,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        state.label?.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    if (viewing && !blurred) CoverViewer(own ?: art?.let { sourceImageModel(context, it, b.source) }, volumeTitle(b, v), null, null) { viewing = false }
}

/** The chosen volume's heading, then its chapters as rows; a source volume's pull the next page as the end comes into view. */
private fun LazyGridScope.volumeChapters(b: SeriesBody, st: ShelfState, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val v = st.open ?: return
    item(key = "volume-head", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { VolumeHeading(b, st, v, layout.inset, actions) }
    val tools = b.tools
    if (tools.open && v.entries.isNotEmpty()) {
        item(key = "volume-tools", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") { EntryToolsPanel(b, v, layout.inset) }
    }
    // why: a changed list has no footer to page it on, so it says that it stops at what is loaded, also with the tools closed
    if (v.more && tools.view.changes) {
        item(key = "part-loaded/${v.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "note") { PartLoadedNote(b, v, v.loadingRest || st.walk == ShelfWalk.WALKING, layout.inset) }
    }
    // why: a page and the walk of every chapter that stop at the same failure say it once
    val failure = listOfNotNull(v.error, st.walkError.takeIf { st.walk == ShelfWalk.FAILED }).distinct()
    failure.forEachIndexed { i, msg ->
        item(key = "error/${v.id}/$i", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(CoreRes.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    // why: a failure with a known cause has its recovery on the page (SourceRecovery), with its own button
    if (failure.isNotEmpty() && listOfNotNull(v.errorCause, st.walkErrorCause).all { diagnoseSourceError(it) == SourceErrorKind.OTHER }) {
        item(key = "retry/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.padding(horizontal = layout.inset)) {
                TextButton({ b.shelf?.retryAll(v.id) }, Modifier.testTag("volume-retry")) { Text(stringResource(CoreRes.string.error_try_again)) }
            }
        }
    }
    val rows = b.rows
    val hiddenBy = b.gate.emptiedBy(v.entries, { b.source }, { it.shown.contentRating ?: b.rating })
    when {
        v.complete == null -> items(6, key = { "chapter-skeleton$it" }, contentType = { "skeleton" }) { if (b.comic) ChapterRowSkeleton() else SkeletonRow(layout.thumbnail, shape = b.entryShape) }

        v.entries.isEmpty() -> if (failure.isEmpty()) {
            item(key = "empty/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(if (b.comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Outlined.VideoLibrary, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
            }
        }

        // why: entries the gate hides all of are not a filter's doing; say what hides them
        hiddenBy != null -> item(key = "hidden/${v.id}", span = { GridItemSpan(maxLineSpan) }) { GateOrEmpty(hiddenBy, b.items.onSfwOff) {} }

        rows.isEmpty() -> item(key = "no-match/${v.id}", span = { GridItemSpan(maxLineSpan) }) { NoEntryMatches(tools) }

        else -> {
            items(rows, key = { "${v.id}/${it.key}" }, contentType = { "chapter" }) { entry ->
                if (b.comic) ChapterRow(b, st, entry, open) else EpisodeRow(b, st, entry, open)
            }
            // why: a filter that leaves few rows keeps the footer in view, which would load the whole volume unasked; the note above the rows offers that instead
            if (v.more && !tools.view.changes) {
                item(key = "more/${v.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                    // why: coming into view pulls the next page, and again when it lands, or the walk that had the pages ends, while the footer is still in view
                    DisposableEffect(v.chapters.size, st.walk) {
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
    val context = LocalPlatformContext.current
    val line = listOfNotNull(v.numbers?.let { entryNumbers(b.terms, it) }, v.count?.let { entryCountText(b.terms.entry, it) }).joinToString(" · ").ifEmpty { null }
    val blurred = b.blurred()
    val pickCover = volumeCoverPicker(b, v)
    val own = volumeOwnCover(b, v)
    var viewing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = inset, end = Spacing.sm, top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            GroupName(b, v, blurred, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            line?.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // why: until every chapter is walked the volumes are provisional, and a menu opened on one would act on the wrong volume
        if (actions != null && st.walk != ShelfWalk.WALKING) {
            TextButton({ actions.download(v.volume) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(b.words.download))
            }
        }
        val tools = b.tools
        if (v.entries.size > 1 || tools.open || tools.view.changes) {
            IconAction(
                Icons.Default.FilterList,
                stringResource(CoreRes.string.series_entries_tools),
                { tools.open = !tools.open },
                Modifier.testTag("volume-tools"),
                tint = if (tools.view.changes) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }
        // why: the menu offers View cover unless the page is blurred, so its button shows on a page that cannot edit the volumes too
        if (hasGroupMenu(st, actions, blurred)) {
            Box {
                var open by remember { mutableStateOf(false) }
                IconAction(Icons.Default.MoreVert, stringResource(b.words.options), { open = true })
                DropdownMenu(open, { open = false }) { VolumeMenuItems(b, st, v, actions, { open = false }, { viewing = true }.takeUnless { blurred }, pickCover) }
            }
        }
    }
    val art = v.art ?: b.info?.series?.poster
    if (viewing && !blurred) CoverViewer(own ?: art?.let { sourceImageModel(context, it, b.source) }, volumeTitle(b, v), null, null) { viewing = false }
}

/** An own volume's own cover, null for any other volume or until one is picked. */
internal fun volumeOwnCover(b: SeriesBody, v: ShelfVolume): ByteArray? = v.custom?.let { b.items.covers[b.source to volumeCoverRef(it)] }

// why: the picker outlives the menu that starts it, so it is remembered where the menu is anchored; only an own volume has a cover to change
@Composable
internal fun volumeCoverPicker(b: SeriesBody, v: ShelfVolume): () -> Unit {
    val custom = v.custom ?: return {}
    val ref = volumeCoverRef(custom)
    return rememberCoverPicker({ bytes -> b.items.setCover(b.source, ref, bytes) }, rememberCoroutineScope(), LocalNotices.current)
}

/**
 * The menu of volume [v], the same from its three-dots button, a right click on its cover or name and a long press on its cover: View cover (null
 * [viewCover] leaves it out, on a page the content gate blurs), then, with [actions] and once the volumes are walked, an own volume's Rename,
 * Change chapters (neither on a blurred page, since their form opens on the name), Change cover and Delete, Organize and New volume.
 */
@Composable
internal fun VolumeMenuItems(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?, dismiss: () -> Unit, viewCover: (() -> Unit)?, pickCover: () -> Unit) {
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
    if (viewCover != null) item(stringResource(CoreRes.string.series_cover_view), Icons.Default.Image, "volume-view-cover", viewCover)
    // why: until every chapter is walked the volumes are provisional, and an action on one would act on the wrong volume
    if (actions == null || st.walk == ShelfWalk.WALKING) return
    val custom = v.custom
    if (custom != null) {
        if (!b.blurred()) {
            item(stringResource(CoreRes.string.series_volume_rename), Icons.Default.Edit, "volume-rename") { actions.show(VolumeDialog.Rename(custom)) }
            item(stringResource(b.words.changeEntries), Icons.Default.Tune, "volume-change-entries") { actions.show(VolumeDialog.Edit(custom)) }
        }
        item(stringResource(CoreRes.string.series_volume_change_cover), Icons.Default.Image, "volume-change-cover", pickCover)
        item(stringResource(b.words.delete), Icons.Default.Delete, "volume-delete") { actions.delete(custom) }
    }
    item(stringResource(CoreRes.string.series_organize), Icons.Default.Tune, "volume-organize") { actions.show(VolumeDialog.Organize) }
    item(stringResource(b.words.new), Icons.Default.Add, "volume-menu-new") { actions.show(VolumeDialog.Create()) }
}

/** A chapter as a list row led by its number, dimmed and checked once read; its menu is the item menu of any row. */
@Composable
private fun ChapterRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, open: (PlayItem) -> Unit) {
    val shown = entry.shown
    val play = shown.toPlayItem(b.source)
    val onClick = { open(play) }
    val row = entryRow(b, st, entry, play)
    val status = row.ui.status
    val seen = st.progress[play.itemId]
    val read = status.watched
    val shelf = b.shelf
    val selecting = st.selected.isNotEmpty()
    val picked = entry.itemIds.any { it in st.selected }
    val reading = !read && seen != null && !seen.finished
    MediaRow(
        row.ui, row.menu, if (shelf != null && selecting) ({ shelf.toggle(entry) }) else onClick,
        modifier = if (picked) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
        meta = listOfNotNull(shown.language?.let(::languageName), shown.group, pageProgress(seen), shown.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ").ifEmpty { null },
        metaLeading = entryFlags(entry),
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        // why: a chapter row is led by its number, not artwork with a progress bar
        progress = null,
        creatorLink = false,
        leading = { EntryNumber(play.entry?.number, started = reading, finished = read) },
        onSelect = shelf?.takeIf { b.selectable }?.let { s -> { s.toggle(entry) } },
        selected = if (selecting) picked else null,
        menuSection = languagesSection(entry, b.source, comic = true, b.items.statuses, open),
        note = if (row.new) stringResource(CoreRes.string.series_entry_new) else null,
        trailing = {
            if (row.new) NewBadge()
            if (status.downloaded) Icon(Icons.Default.DownloadDone, stringResource(CoreRes.string.dlmenu_badge), Modifier.padding(end = Spacing.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
    )
}

/** What leads a row that has no artwork: the entry's [number], or [icon] for an entry without one, marked while it is [started] and checked once [finished]. */
@Composable
internal fun EntryNumber(number: Double?, started: Boolean, finished: Boolean, icon: ImageVector? = null) {
    val tone = when {
        started -> MaterialTheme.colorScheme.primary
        finished -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(Modifier.width(48.dp).testTag("chapter-number"), horizontalAlignment = Alignment.CenterHorizontally) {
        if (number == null && icon != null) {
            Icon(icon, null, Modifier.size(24.dp), tint = tone)
        } else {
            Text(number?.let { entryNumberText(it) }.orEmpty(), style = MaterialTheme.typography.titleMedium, color = tone, maxLines = 1)
        }
        if (finished) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = tone)
    }
}

/** What an entry's row draws ([ui]) and offers ([menu]), and whether it waits in the Inbox ([new]). */
private class EntryRow(val ui: MediaItemUi, val menu: ItemMenuEvents, val new: Boolean)

/** An entry's row over all its releases: read or downloaded in any of them is read or downloaded, whichever release [play] opens, and its menu marks the entry. */
@Composable
private fun entryRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, play: PlayItem): EntryRow {
    val ui = b.ui(play)
    val new = entry.itemIds.any { it in b.pending }
    if (entry.translations.size == 1) return EntryRow(ui, b.items.menu, new)
    val read = entry.itemIds.filter { b.items.statuses.status(b.source, it).watched || st.progress[it]?.finished == true }
    val status = ui.status.copy(watched = read.isNotEmpty(), downloaded = entry.itemIds.any { b.items.statuses.status(b.source, it).downloaded })
    // why: the open menu collects what these events offer, and would start over with new ones on every recomposition
    val menu = remember(b.items.menu, b.source, entry, read) { b.items.menu.ofEntry(b.source, entry, read) }
    return EntryRow(MediaItemUi(ui.item, status, ui.queued, ui.pinnedThumbnail), menu, new)
}

/** The mark of an entry that waits in the Inbox: published and not opened yet, which says nothing about how far it is read. The row says it to a screen reader. */
@Composable
internal fun NewBadge() = Badge(Modifier.padding(end = Spacing.sm).clearAndSetSemantics {}, containerColor = MaterialTheme.colorScheme.tertiary) { Text(stringResource(CoreRes.string.series_entry_new)) }

/** An episode as a list row led by its 16:9 thumbnail with the progress bar, dimmed once watched; its menu is the item menu of any row (ADR 0002). */
@Composable
private fun EpisodeRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, open: (PlayItem) -> Unit) {
    val shown = entry.shown
    val play = shown.toPlayItem(b.source)
    val onClick = { open(play) }
    val row = entryRow(b, st, entry, play)
    // why: the button goes on from the release watched last, so the row tells that one's time, and none once any release is watched to the end
    val seen = entry.itemIds.mapNotNull { st.progress[it] }.maxByOrNull { it.lastWatchedAtMillis }.takeUnless { row.ui.status.watched }
    val shelf = b.shelf
    val selecting = st.selected.isNotEmpty()
    val picked = entry.itemIds.any { it in st.selected }
    MediaRow(
        row.ui, row.menu, if (shelf != null && selecting) ({ shelf.toggle(entry) }) else onClick,
        modifier = if (picked) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
        meta = listOfNotNull(play.entry?.let { entryLabel(b.terms, it.section, it.number) }, timePosition(seen), shown.publishedAtMillis?.let { relativeTime(it) }, shown.language?.let(::languageName), shown.group)
            .joinToString(" · ").ifEmpty { null },
        metaLeading = entryFlags(entry),
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        progress = seen?.takeIf { !it.finished }?.progress?.fraction,
        creatorLink = false,
        badge = if (play.unavailable != null) stringResource(CoreRes.string.series_unavailable) else null,
        note = if (row.new) stringResource(CoreRes.string.series_entry_new) else null,
        trailing = { if (row.new) NewBadge() },
        onSelect = shelf?.takeIf { b.selectable }?.let { s -> { s.toggle(entry) } },
        selected = if (selecting) picked else null,
        menuSection = languagesSection(entry, b.source, comic = false, b.items.statuses, open),
    )
}

/** The flags a row's meta line leads with: the strip for a many-language entry, else the one flag as before. */
private fun entryFlags(entry: EntryTranslations): (@Composable () -> Unit)? = if (entry.languages.size > 1) {
    { LanguageFlags(entry.languages) }
} else {
    entry.shown.language?.let { { LanguageFlag(it) } }
}

private fun languagesSection(entry: EntryTranslations, source: String, comic: Boolean, statuses: ItemStatuses, open: (PlayItem) -> Unit): (@Composable ColumnScope.(() -> Unit) -> Unit)? = if (entry.translations.size > 1) {
    { dismiss -> EntryLanguagesSection(entry, source, comic, statuses, dismiss, open) }
} else {
    null
}

/** What the page does with the picked entries: mark them finished or not, queue their download, open the Move dialog, pick every row shown. */
class SelectionActions(val finish: (Boolean) -> Unit, val download: () -> Unit, val move: () -> Unit, val all: () -> Unit)

/** The bar of a selection of chapters: Material's contextual top bar, with a close button, the batch actions and, in the menu, the rarer ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterSelectionBar(words: ShelfWords, count: Int, onClear: () -> Unit, actions: SelectionActions) = TopAppBar(
    title = { Text(stringResource(CoreRes.string.series_selected, count), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    modifier = Modifier.testTag("chapter-selection"),
    navigationIcon = { IconAction(Icons.Default.Close, stringResource(CoreRes.string.series_selection_clear), onClear) },
    actions = {
        IconAction(Icons.Default.DoneAll, stringResource(words.markFinished), { actions.finish(true) })
        IconAction(Icons.Default.Download, stringResource(CoreRes.string.dlmenu_download), actions.download)
        IconAction(Icons.AutoMirrored.Filled.DriveFileMove, stringResource(words.move), actions.move)
        OverflowAction { close ->
            OverflowItem(stringResource(words.markUnfinished), Icons.Default.RemoveDone) {
                close()
                actions.finish(false)
            }
            OverflowItem(stringResource(CoreRes.string.series_select_all), Icons.Default.SelectAll) {
                close()
                actions.all()
            }
        }
    },
    windowInsets = barInsets(),
    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
)

/** What the volume dialogs change, as plain functions (docs/ui.md); the series page's `SeriesViewModel` does it. */
class VolumeEvents(
    /** Makes a volume of [itemIds]; [made] gets its id. */
    val onAdd: (name: String, from: Double?, to: Double?, itemIds: List<String>, made: (String) -> Unit) -> Unit,
    val onUpdate: (CustomVolume) -> Unit,
    val onMove: (volumeId: String, itemIds: List<String>) -> Unit,
    val onGroup: (size: Int?, overSource: Boolean) -> Unit,
    val onRestore: () -> Unit,
)

/** The dialog [dialog] names, if any; [change] opens another or closes with null. */
@Composable
fun VolumeDialogs(events: VolumeEvents, body: SeriesBody, dialog: VolumeDialog?, change: (VolumeDialog?) -> Unit) {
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
                val blurred = body.blurred()
                Column {
                    body.shelfState?.custom.orEmpty().forEach { v ->
                        ListItem(
                            { Text(if (blurred) v.title.masked() else v.title, Modifier.sfwBlur(blurred)) },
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
            dismissButton = { TextButton(close) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )

        VolumeDialog.Organize -> {
            val type = body.info?.series?.type ?: ContentType.COMIC
            OrganizeDialog(
                words, body.terms.entry, blockPresetsOf(type), body.shelfState?.grouping, body.shelfState?.blockSize ?: blockPrefOf(type).default,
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
            confirmLabel = stringResource(CoreRes.string.series_volume_restore_confirm),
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
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("volume-title"), label = { Text(stringResource(CoreRes.string.series_volume_name)) }, singleLine = true)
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
                Text(stringResource(CoreRes.string.common_save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
