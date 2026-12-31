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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.coverRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entry_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_replace_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_replace_title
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_finished_of
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_from
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_move
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_range_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_rename_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_restore_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_to
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_seasons
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_select_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selected
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_selection_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_change_chapters
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_change_cover
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_finished_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_finished_of
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_from
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_move
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_options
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_sources_all
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// why: docs/library.md, a series' volumes or seasons are a row of covers over the chosen one's entries, all on the page's margin at every width

/** The words of a shelf: a comic's volumes and chapters, or a video series' seasons and episodes (docs/library.md). */
class ShelfWords(
    val shelf: StringResource,
    val done: StringResource,
    val finishedCount: StringResource,
    val finishedOf: StringResource,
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
    val organize: OrganizeWords,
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
            CoreRes.string.series_volumes, CoreRes.string.series_volume_done, CoreRes.string.series_volume_finished_count, CoreRes.string.series_volume_finished_of,
            CoreRes.string.series_volume_download, CoreRes.string.series_volume_new, CoreRes.string.series_volume_edit, CoreRes.string.series_volume_rename_title,
            CoreRes.string.series_volume_change_chapters, CoreRes.string.series_volume_delete, CoreRes.string.series_volume_options, CoreRes.string.series_volume_other,
            CoreRes.string.series_volume_from, CoreRes.string.series_volume_to, CoreRes.string.series_volume_range_hint, CoreRes.string.series_volume_restore,
            CoreRes.string.series_volume_restore_body, CoreRes.string.series_volume_move, OrganizeWords.VOLUME,
            CoreRes.string.series_download_title, CoreRes.string.series_download_which, CoreRes.string.series_download_unread, CoreRes.string.series_download_read,
            CoreRes.string.series_download_none, CoreRes.string.series_download_skipped, CoreRes.string.series_download_load_failed, CoreRes.plurals.series_download_summary,
            CoreRes.string.series_download_failed, CoreRes.plurals.series_download_queued, CoreRes.string.item_mark_read, CoreRes.string.item_mark_unread,
        )
        val VIDEO = ShelfWords(
            CoreRes.string.series_seasons, CoreRes.string.series_season_done, CoreRes.string.series_season_finished_count, CoreRes.string.series_season_finished_of,
            CoreRes.string.series_season_download, CoreRes.string.series_season_new, CoreRes.string.series_season_edit, CoreRes.string.series_season_rename_title,
            CoreRes.string.series_season_change_episodes, CoreRes.string.series_season_delete, CoreRes.string.series_season_options, CoreRes.string.series_season_other,
            CoreRes.string.series_season_from, CoreRes.string.series_season_to, CoreRes.string.series_season_range_hint, CoreRes.string.series_season_restore,
            CoreRes.string.series_season_restore_body, CoreRes.string.series_season_move, OrganizeWords.SEASON,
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

/** A tile is as wide as its cover and holds its name under it, so the cover grows with the font, up to half again, for "Season 1" to stay whole. */
@Composable
@ReadOnlyComposable
private fun grown(cover: Dp): Dp = cover * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/** The least width of an episode's card in a grid, with the room around it. */
private val EPISODE_CELL = 250.dp

/** The least width of a chapter's row beside another, with the room around it: what a phone gives one. */
private val CHAPTER_CELL = 400.dp

/** How many chapters fit side by side in [room]: two at most, so their order is still read row by row, and one where [fontScale] leaves a row less text than on a phone. */
fun chapterColumns(room: Dp, fontScale: Float): Int = (room / (CHAPTER_CELL * fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 2)

/**
 * The grid a work's entries list in: a shelf's across the whole width, with two columns of a comic's [chapters] where they fit ([chapterColumns]) and, from a
 * medium column, a grid of a video series' [episodes]; else, for a work to listen to, one column of rows no wider than a list reads.
 */
@Composable
@ReadOnlyComposable
fun shelfLayout(width: Dp, episodes: Boolean = false, chapters: Boolean = false): GridLayout {
    val margin = LocalGridMargin.current
    // why: a grid pads its cells by 8 dp, which its margin includes
    val room = width - (margin - Spacing.sm) * 2
    if (episodes && paneSizeClass(width).atLeastMedium) return GridLayout(FeedDensity.AUTO, width, margin = margin, fixedColumns = (room / EPISODE_CELL).toInt().coerceAtLeast(2))
    val columns = if (chapters) chapterColumns(room, LocalDensity.current.fontScale) else 1
    return GridLayout(FeedDensity.LIST, width, margin = margin, fixedColumns = columns, fills = chapters || episodes)
}

/** The dialogs of a comic's volumes. */
sealed interface VolumeDialog {
    /** A new volume holding [itemIds] (the chapters picked, none from the menus). */
    data class Create(val itemIds: List<String> = emptyList()) : VolumeDialog
    data class Edit(val volume: CustomVolume) : VolumeDialog
    data class Rename(val volume: CustomVolume) : VolumeDialog
    data object Move : VolumeDialog
    data object Organize : VolumeDialog

    /** Asks before the own volumes are deleted for groups of [size] ([VolumeEvents.onReplace]). */
    data class Replace(val size: Int?, val overSource: Boolean) : VolumeDialog
    data object Restore : VolumeDialog
}

/** What the page does for a volume: queue its download, open a dialog, delete an own volume. No [show]: the volumes are not the person's to arrange. */
class VolumeActions(val download: (Volume) -> Unit, val show: ((VolumeDialog) -> Unit)?, val delete: (CustomVolume) -> Unit)

/** A shelf's loading state: a horizontal row of portrait volume covers at the real shelf width, from [inset]. */
@Composable
fun VolumeShelfSkeleton(modifier: Modifier = Modifier, cover: Dp = SHELF_COVER, inset: Dp = LocalGridMargin.current) {
    val type = MaterialTheme.typography
    val width = grown(cover)
    LazyRow(
        modifier.testTag("volume-shelf-skeleton").fillMaxWidth().clearAndSetSemantics {},
        contentPadding = PaddingValues(horizontal = (inset - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm),
        userScrollEnabled = false,
    ) {
        items(4) {
            Column(Modifier.width(width + Spacing.sm * 2).padding(Spacing.sm)) {
                ThumbnailSkeleton(Modifier.width(width), MaterialTheme.shapes.small, CardShape.PORTRAIT.aspect)
                SkeletonLines(type.labelLarge, Modifier.padding(top = Spacing.xs), 1f)
                SkeletonLines(type.bodySmall, Modifier, 0.6f)
            }
        }
    }
}

/** Measures like the row of a book's table of contents: a 48 dp leading number block, no artwork, and two lines of text. */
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
 * A shelved series' volumes as one page at every width: the shelf in a row, also of a single volume, then the chosen one's heading and entries.
 */
fun LazyGridScope.shelfVolumes(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val st = b.shelfState
    if (b.info == null || st == null) {
        shelfSkeleton(layout)
        entrySkeletons(b, layout)
        return
    }
    if (st.noEntries) {
        return item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(if (b.comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Outlined.VideoLibrary, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
        }
    }
    // why: a single section's volumes come from the chapters still loading, so their place is held and the first chapters show below
    if (st.walk == ShelfWalk.WALKING && st.volumes.size == 1) {
        shelfSkeleton(layout)
    } else {
        item(key = "shelf", span = { GridItemSpan(maxLineSpan) }, contentType = "shelf") { VolumeShelf(b, st, layout, actions) }
    }
    volumeChapters(b, st, layout, open, actions)
}

private fun LazyGridScope.shelfSkeleton(layout: GridLayout) = item(key = "shelf-skeleton", span = { GridItemSpan(maxLineSpan) }, contentType = "skeleton") {
    VolumeShelfSkeleton(cover = shelfCover(layout), inset = layout.inset)
}

private fun LazyGridScope.entrySkeletons(b: SeriesBody, layout: GridLayout) = items(6, key = { "chapter-skeleton$it" }, contentType = { "skeleton" }) { if (b.comic) ChapterSkeleton(layout.inset) else EpisodeSkeleton(layout) }

private fun shelfCover(layout: GridLayout): Dp = if (layout.wide) WIDE_SHELF_COVER else SHELF_COVER

/** The volumes in a row of covers that scrolls sideways and keeps the chosen one in view; where the source sets no groups it ends with [NewVolumeTile]. */
@Composable
private fun VolumeShelf(b: SeriesBody, st: ShelfState, layout: GridLayout, actions: VolumeActions?) {
    val chosen = st.volumes.indexOfFirst { it.id == st.open?.id }.coerceAtLeast(0)
    // why: it opens with what comes before the chosen one in view, as finished volumes do; a narrow phone holds three covers
    val start = (chosen - 2).coerceAtLeast(0)
    val state = rememberLazyListState(start)
    val cover = grown(shelfCover(layout))
    // why: the volume to read is known only after the shelf shows, and the list picks one far away; a tap on a volume in view moves nothing
    LaunchedEffect(chosen) {
        val shown = state.layoutInfo
        val inView = shown.visibleItemsInfo.any { it.index == chosen && it.offset >= shown.viewportStartOffset && it.offset + it.size <= shown.viewportEndOffset }
        if (!inView) state.animateScrollToItem(start)
    }
    HorizontalScrollFrame(state) {
        LazyRow(
            Modifier.fillMaxWidth().selectableGroup().testTag("volume-shelf"),
            state,
            // why: a tile holds its own padding
            contentPadding = PaddingValues(horizontal = (layout.inset - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm),
        ) {
            items(st.volumes, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, st, it, cover, actions) }
            // why: a volume of the user's takes the place of the source's own, so the menus alone offer it there
            val show = actions?.show
            if (show != null && st.groupsKnown && st.sourceGroups == null) item(key = "volume-new", contentType = "volume") { NewVolumeTile(b.words, cover, st.selected.isEmpty()) { show(VolumeDialog.Create()) } }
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
            Modifier.width(width).aspectRatio(CardShape.PORTRAIT.aspect).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(stringResource(words.new), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Volume [v]'s name: an own volume's title, the source's section name, "Season 2", also for a group of the app's, "Other episodes" or, of several, "Other episodes 2". */
@Composable
internal fun volumeTitle(b: SeriesBody, v: ShelfVolume): String = titleText(b, v.title)

@Composable
private fun titleText(b: SeriesBody, t: VolumeTitle): String = when (t) {
    is VolumeTitle.Named -> t.text
    is VolumeTitle.Numbered -> sectionName(b.terms.section, t.number)
    is VolumeTitle.Other -> listOfNotNull(stringResource(b.words.other), t.number).joinToString(" ")
}

/** The entry numbers volume [v] holds: "Ch. 1–10", or "S1 E9–S2 E8" where they start again in every section; null without any, or while pages are left. */
@Composable
internal fun volumeRange(b: SeriesBody, v: ShelfVolume): String? {
    val span = v.span ?: return v.numbers?.let { entryNumbers(b.terms, it) }
    val ends = listOf(span.first to span.firstIn, span.last to span.lastIn).distinctBy { (e, _) -> e.sectionId to e.number }
    return ends.map { (e, section) -> listOfNotNull(section?.let { titleText(b, it) }, entryLabel(b.terms, e.section, e.number)).joinToString(" ") }.joinToString("–")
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

/** One volume on the shelf: its cover (an own volume's, else [SeriesBody.artOf]), its name and how far it is read; the chosen one is outlined. */
@Composable
private fun VolumeBook(b: SeriesBody, st: ShelfState, v: ShelfVolume, width: Dp, actions: VolumeActions?) {
    val context = LocalPlatformContext.current
    val selected = v.id == st.open?.id
    val state = volumeState(b, v)
    val own = volumeOwnCover(b, v)
    val art = b.artOf(v)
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
                    Modifier.semantics { disabled() }.pointerHoverIcon(PointerIcon.Hand).pointerInput(hasMenu) { detectTapGestures(onLongPress = { menu = hasMenu }) }
                } else {
                    Modifier.combinedClickable(role = Role.Tab, onLongClickLabel = stringResource(CoreRes.string.common_more).takeIf { hasMenu }, onLongClick = { menu = true }.takeIf { hasMenu }) { b.shelf?.open(v.id) }
                },
            )
            .padding(Spacing.sm).testTag("volume-${v.id}"),
    ) {
        // why: one box exactly the cover's size carries the outline on top, so it is inset the same on every side
        Box(Modifier.width(width).aspectRatio(CardShape.PORTRAIT.aspect).testTag("volume-cover-${v.id}")) {
            Thumbnail(art, b.info?.series?.type ?: ContentType.COMIC, Modifier.fillMaxSize(), shape = MaterialTheme.shapes.small, aspect = CardShape.PORTRAIT.aspect, watched = state.done && !blurred, pinned = own, blurred = blurred, itemSource = b.source)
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
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            // why: a tile is as narrow as its cover, where "Season 1" in a longer language or a larger font takes two lines
            maxLines = 2,
        )
        state.label?.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
    if (viewing && !blurred) CoverViewer(own?.let { keptImageModel(context, it) } ?: art?.let { sourceImageModel(context, it, b.source) }, volumeTitle(b, v), null, null) { viewing = false }
}

/** The chosen volume's heading, then its entries; a source volume's pull the next page as the end comes into view. */
private fun LazyGridScope.volumeChapters(b: SeriesBody, st: ShelfState, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val v = st.open ?: return
    item(key = "volume-head", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { GroupHeading(b, st, v, layout, actions) }
    b.work?.let { work -> item(key = "source-filter", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") { SourceChips(work, layout.inset) } }
    val tools = b.tools
    // why: a wide page of chapters has room for the filters at all times
    val quick = b.comic && layout.wide
    if (tools.open && v.entries.isNotEmpty()) {
        item(key = "volume-tools", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") { EntryToolsPanel(b, v.languages, layout.inset, filters = !quick) }
    }
    if (quick && (v.complete == null || v.entries.size > 1 || tools.view.filters)) {
        item(key = "entry-chips", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") { EntryChips(b, v.languages, Modifier.padding(horizontal = layout.inset)) }
    }
    // why: a changed list has no footer to page it on, so it says that it stops at what is loaded, also with the tools closed
    if (v.more && tools.view.changes) {
        item(key = "part-loaded/${v.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "note") { PartLoadedNote(entryCountText(b.terms.entry, v.entries.size), v.loadingRest || st.walk == ShelfWalk.WALKING, layout.inset) { b.shelf?.rest(v.id) } }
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
    val hiddenBy = b.gate.emptiedBy(v.entries, { b.play(it.shown).source }, { it.shown.contentRating ?: b.rating })
    when {
        v.complete == null -> entrySkeletons(b, layout)

        v.entries.isEmpty() -> if (failure.isEmpty()) {
            item(key = "empty/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(if (b.comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Outlined.VideoLibrary, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
            }
        }

        // why: entries the gate hides all of are not a filter's doing; say what hides them
        hiddenBy != null -> item(key = "hidden/${v.id}", span = { GridItemSpan(maxLineSpan) }) { GateOrEmpty(hiddenBy, b.items.onSfwOff) {} }

        // why: the group stays open when the source picked has nothing in it, and the chips are the way back
        b.work?.picked != null && b.work.of(v.entries).isEmpty() -> item(key = "none-there/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(if (b.comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Outlined.VideoLibrary, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp), stringResource(CoreRes.string.work_sources_all), { b.work.onPick(null) })
        }

        rows.isEmpty() -> item(key = "no-match/${v.id}", span = { GridItemSpan(maxLineSpan) }) { NoEntryMatches(tools) }

        else -> {
            items(rows, key = { "${v.id}/${it.key}" }, contentType = { "chapter" }) { entry ->
                if (b.comic) ChapterRow(b, st, entry, layout.inset, open) else EpisodeEntry(b, st, entry, layout, open)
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

/** An own volume's own cover, null for any other volume or until one is picked. */
internal fun volumeOwnCover(b: SeriesBody, v: ShelfVolume): KeptImage? = v.custom?.let { b.items.covers[it.source to it.coverRef] }

// why: the picker outlives the menu that starts it, so it is remembered where the menu is anchored; only an own volume has a cover to change
@Composable
internal fun volumeCoverPicker(b: SeriesBody, v: ShelfVolume): () -> Unit {
    val custom = v.custom ?: return {}
    return rememberCoverPicker({ bytes -> b.items.setCover(custom.source, custom.coverRef, bytes) }, rememberCoroutineScope(), LocalNotices.current)
}

/**
 * The menu of volume [v], the same from its three-dots button, a right click on its cover or name and a long press on its cover: View cover (null
 * [viewCover] leaves it out, on a page the content gate blurs), then, with [actions] and once the volumes are walked, its download, an own volume's Rename,
 * Change chapters (neither on a blurred page, since their form opens on the name), Change cover and Delete, Organize (disabled until the source's groups are known) and New volume.
 * A [headed] menu is beside the heading's buttons, so it leaves the download and Organize to them.
 */
@Composable
internal fun VolumeMenuItems(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?, dismiss: () -> Unit, viewCover: (() -> Unit)?, pickCover: () -> Unit, headed: Boolean = false) {
    val item = @Composable { label: String, icon: ImageVector, tag: String, onClick: () -> Unit ->
        VolumeMenuItem(label, icon, tag) {
            dismiss()
            onClick()
        }
    }
    if (viewCover != null) item(stringResource(CoreRes.string.series_cover_view), Icons.Default.Image, "volume-view-cover", viewCover)
    // why: until every chapter is walked the volumes are provisional, and an action on one would act on the wrong volume
    if (actions == null || st.walk == ShelfWalk.WALKING) return
    if (!headed) item(stringResource(b.words.download), Icons.Default.Download, "volume-download") { actions.download(v.volume) }
    val show = actions.show ?: return
    val custom = v.custom
    if (custom != null) {
        if (!b.blurred()) {
            item(stringResource(CoreRes.string.series_volume_rename), Icons.Default.Edit, "volume-rename") { show(VolumeDialog.Rename(custom)) }
            item(stringResource(b.words.changeEntries), Icons.Default.Tune, "volume-change-entries") { show(VolumeDialog.Edit(custom)) }
        }
        item(stringResource(CoreRes.string.series_volume_change_cover), Icons.Default.Image, "volume-change-cover", pickCover)
        item(stringResource(b.words.delete), Icons.Default.Delete, "volume-delete") { actions.delete(custom) }
    }
    if (!headed) {
        VolumeMenuItem(stringResource(CoreRes.string.series_organize), Icons.Outlined.Folder, "volume-organize", st.groupsKnown) {
            dismiss()
            show(VolumeDialog.Organize)
        }
    }
    item(stringResource(b.words.new), Icons.Default.Add, "volume-menu-new") { show(VolumeDialog.Create()) }
}

@Composable
private fun VolumeMenuItem(label: String, icon: ImageVector, tag: String, enabled: Boolean = true, onClick: () -> Unit) = DropdownMenuItem({ Text(label) }, onClick, Modifier.testTag(tag), enabled = enabled, leadingIcon = { Icon(icon, null) })

/** What an entry's row draws ([ui]) and offers ([menu]), and whether it waits in the Inbox ([new]). */
internal class EntryRow(val ui: MediaItemUi, val menu: ItemMenuEvents, val new: Boolean)

/** An entry's row over all its releases: read or downloaded in any of them is read or downloaded, whichever release [play] opens, and its menu marks the entry. */
@Composable
internal fun entryRow(b: SeriesBody, st: ShelfState, entry: EntryTranslations, play: PlayItem): EntryRow {
    val ui = b.ui(play)
    val new = entry.itemIds.any { it in b.pending }
    if (entry.translations.size == 1) return EntryRow(ui, b.items.menu, new)
    val read = entry.itemIds.filter { b.status(it).watched || st.progress[it]?.finished == true }
    val releases = entry.itemIds.map(b::status)
    val status = ui.status.copy(watched = read.isNotEmpty(), downloaded = releases.any { it.downloaded }, downloading = releases.any { it.downloading })
    // why: the open menu collects what these events offer, and would start over with new ones on every recomposition
    val menu = remember(b.items.menu, b.source, b.work?.listing, entry, read) { b.items.menu.ofEntry(entry, read, b::play) }
    return EntryRow(MediaItemUi(ui.item, status, ui.queued, ui.pinnedThumbnail), menu, new)
}

/** The mark of an entry that waits in the Inbox: published and not opened yet, which says nothing about how far it is read. The row says it to a screen reader. */
// why: Material's badge sets its label smaller than the least text the app draws
@Composable
internal fun NewBadge(modifier: Modifier = Modifier) = Box(
    modifier.heightIn(min = 20.dp).background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape).padding(horizontal = Spacing.sm).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
) { Text(stringResource(CoreRes.string.series_entry_new), color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.labelMedium, maxLines = 1) }

/** The releases of [entry] to pick from in its menu, by source in a work of several; null for one with a single release. */
internal fun languagesSection(b: SeriesBody, entry: EntryTranslations, open: (PlayItem) -> Unit): (@Composable ColumnScope.(() -> Unit) -> Unit)? = when {
    b.work != null -> { dismiss ->
        OpenInItem(b) {
            dismiss()
            b.work.onOpenIn(entry)
        }
    }

    entry.translations.size > 1 -> { dismiss -> EntryLanguagesSection(entry, b.source, b.comic, b.items.statuses, dismiss, open) }

    else -> null
}

/** What the page does with the picked entries: mark them finished or not, queue their [download] and open the Move dialog ([move]), each null on a work that has none, and pick every row shown. */
class SelectionActions(val finish: (Boolean) -> Unit, val download: (() -> Unit)?, val move: (() -> Unit)?, val all: () -> Unit)

/** The bar of a selection of chapters: Material's contextual top bar, with a close button, the batch actions and, in the menu, the rarer ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterSelectionBar(words: ShelfWords, count: Int, onClear: () -> Unit, actions: SelectionActions) = TopAppBar(
    title = { Text(pluralStringResource(CoreRes.plurals.series_selected, count, count), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    modifier = Modifier.testTag("chapter-selection"),
    navigationIcon = { IconAction(Icons.Default.Close, stringResource(CoreRes.string.series_selection_clear), onClear) },
    actions = {
        IconAction(Icons.Default.DoneAll, stringResource(words.markFinished), { actions.finish(true) })
        actions.download?.let { IconAction(Icons.Default.Download, stringResource(CoreRes.string.dlmenu_download), it) }
        actions.move?.let { IconAction(Icons.AutoMirrored.Filled.DriveFileMove, stringResource(words.move), it) }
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
    /** Deletes the own volumes for what [onGroup] would set, as one change. */
    val onReplace: (size: Int?, overSource: Boolean) -> Unit,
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
            val own = body.shelfState?.custom?.isNotEmpty() == true
            OrganizeDialog(
                words, body.terms.entry, blockPresetsOf(type), body.shelfState?.grouping, body.shelfState?.sourceGroups, body.shelfState?.blockSize ?: blockPrefOf(type).default,
                ownVolumes = own,
                onSave = { size, overSource ->
                    if (own) {
                        change(VolumeDialog.Replace(size, overSource))
                    } else {
                        events.onGroup(size, overSource)
                        close()
                    }
                },
                onNewVolume = { change(VolumeDialog.Create()) },
                onRestore = { change(VolumeDialog.Restore) },
                onDismiss = close,
            )
        }

        is VolumeDialog.Replace -> ConfirmDialog(
            title = stringResource(CoreRes.string.series_organize_replace_title),
            text = stringResource(CoreRes.string.series_organize_replace_body),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = { events.onReplace(dialog.size, dialog.overSource) },
            onDismiss = close,
        )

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
                VoiceTextField(name, { name = it }, Modifier.fillMaxWidth(), fieldModifier = Modifier.testTag("volume-title"), label = { Text(stringResource(CoreRes.string.series_volume_name)) }, singleLine = true)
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
