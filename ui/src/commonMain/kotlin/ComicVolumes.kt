package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.CustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Volume
import io.gitlab.marcosfariasdev.tyba.core.library.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.core.library.VolumeKind
import io.gitlab.marcosfariasdev.tyba.core.library.addCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.clearCustomVolumes
import io.gitlab.marcosfariasdev.tyba.core.library.customCover
import io.gitlab.marcosfariasdev.tyba.core.library.moveToCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.updateCustomVolume
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.itemStatus
import io.gitlab.marcosfariasdev.tyba.core.library.itemStatusNow
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// why: ADR 0080, a comic's volumes are a shelf of covers and only the chosen volume's chapters are listed, as compact rows

private val SHELF_COVER = 72.dp
private val PANE_COVER = 88.dp

/** The grid a comic's chapters list in: one column of rows. */
@Composable
internal fun comicLayout(width: Dp): GridLayout = GridLayout(FeedDensity.LIST, width, multiColumnList = false, margin = LocalGridMargin.current, fixedColumns = 1)

/** The chapters picked on a comic's page (ADR 0088), in the order picked. */
internal class ChapterSelection {
    private val picked = mutableStateListOf<String>()
    val ids: List<String> get() = picked
    val active: Boolean get() = picked.isNotEmpty()
    operator fun contains(id: String): Boolean = id in picked
    fun toggle(id: String) { if (!picked.remove(id)) picked.add(id) }
    fun clear() = picked.clear()
}

/** The dialogs of a comic's volumes. */
internal sealed interface VolumeDialog {
    /** A new volume holding [itemIds] (the chapters picked, none from the menus). */
    data class Create(val itemIds: List<String> = emptyList()) : VolumeDialog
    data class Edit(val volume: CustomVolume) : VolumeDialog
    data class Rename(val volume: CustomVolume) : VolumeDialog
    data object Move : VolumeDialog
    data object BlockSize : VolumeDialog
    data object Restore : VolumeDialog
}

/** What the page does for a volume: queue its download, open a dialog, delete an own volume. */
internal class VolumeActions(val download: (Volume) -> Unit, val show: (VolumeDialog) -> Unit, val delete: (CustomVolume) -> Unit)

private fun volumeCoverRef(c: CustomVolume): String = "${c.seriesId}#volume:${c.id}"

/** A comic's volumes as one page: the shelf in a row (from two volumes), then the chosen volume's chapters. */
internal fun LazyGridScope.comicVolumes(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    if (b.info == null) return loadingSkeletons(layout, 6)
    if (b.volumes.isEmpty()) return item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
        EmptyState(Icons.AutoMirrored.Filled.MenuBook, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
    }
    if (b.volumes.size > 1) item(key = "shelf", span = { GridItemSpan(maxLineSpan) }, contentType = "shelf") { VolumeShelf(b, layout.inset, actions) }
    volumeChapters(b, layout, open, actions)
}

/**
 * The two panes of a comic on a wide page: the volumes as a grid of covers, with [header] above them when the page header is not
 * beside, and the chosen volume's chapters in a pane of their own.
 */
@Composable
internal fun ComicVolumePanes(b: SeriesBody, width: Dp, header: (@Composable (Dp) -> Unit)?, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val margin = LocalGridMargin.current
    val shelfWidth = width * 0.42f
    Row(Modifier.fillMaxSize().testTag("volume-panes")) {
        LazyVerticalGrid(
            GridCells.Adaptive(PANE_COVER + Spacing.sm * 2), Modifier.width(shelfWidth).fillMaxHeight().selectableGroup().testTag("volume-shelf"),
            contentPadding = PaddingValues(start = (margin - Spacing.sm).coerceAtLeast(0.dp), end = Spacing.sm, bottom = Spacing.lg),
        ) {
            header?.let { h -> item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { h(shelfWidth) } }
            item(key = "shelf-title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { SectionHeader(stringResource(Res.string.series_volumes), inset = Spacing.sm) }
            items(b.volumes, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, it, PANE_COVER) }
            if (actions != null) item(key = "volume-new", contentType = "volume") { NewVolumeTile(PANE_COVER, b.selection?.active != true) { actions.show(VolumeDialog.Create()) } }
        }
        Surface(
            Modifier.weight(1f).fillMaxHeight().padding(end = margin, bottom = Spacing.lg),
            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            val layout = GridLayout(FeedDensity.LIST, width - shelfWidth - margin, multiColumnList = false, margin = Spacing.lg, fixedColumns = 1)
            LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize().testTag("volume-chapters")) { volumeChapters(b, layout, open, actions) }
        }
    }
}

/** The volumes in a row that scrolls sideways, starting at the chosen one. */
@Composable
private fun VolumeShelf(b: SeriesBody, inset: Dp, actions: VolumeActions?) {
    val state = rememberLazyListState(b.volumes.indexOfFirst { it.id == b.volume?.id }.coerceAtLeast(0))
    LazyRow(
        Modifier.fillMaxWidth().selectableGroup().testTag("volume-shelf"), state,
        contentPadding = PaddingValues(horizontal = (inset - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm),
    ) {
        items(b.volumes, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, it, SHELF_COVER) }
        if (actions != null) item(key = "volume-new", contentType = "volume") { NewVolumeTile(SHELF_COVER, b.selection?.active != true) { actions.show(VolumeDialog.Create()) } }
    }
}

/** The shelf's last tile: a blank cover that opens the New volume dialog. */
@Composable
private fun NewVolumeTile(width: Dp, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium).then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(Spacing.sm).testTag("volume-new"),
    ) {
        Box(
            Modifier.width(width).aspectRatio(PORTRAIT_ASPECT).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(stringResource(Res.string.series_volume_new), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Volume [v]'s name: an own volume's title, "Volume N", a block's chapter range, or the source's section name. */
@Composable
private fun volumeTitle(b: SeriesBody, v: Volume): String = when (v.kind) {
    VolumeKind.SOURCE -> b.sections.firstOrNull { it.id == v.id }?.let { s -> s.title.ifBlank { sectionName(b.terms.section, s.number ?: (b.sections.indexOf(s) + 1)) } }.orEmpty()
    VolumeKind.CUSTOM -> v.title.orEmpty()
    VolumeKind.NUMBERED -> sectionName(b.terms.section, v.number ?: 1)
    VolumeKind.BLOCK -> b.chaptersOf(v).mapNotNull { it.entry?.number }.let { n -> if (n.isEmpty()) (v.number ?: 1).toString() else chapterRanges(n) }
    VolumeKind.LOOSE -> stringResource(Res.string.series_volume_other)
}

private class VolumeState(val label: String?, val done: Boolean)

/** How far volume [v] is read, from history: Read, 6/11, 6 read, or its chapter count when none is read. */
@Composable
private fun volumeState(b: SeriesBody, v: Volume): VolumeState {
    val source = v.kind == VolumeKind.SOURCE
    val page = if (source) b.pageOf(v.id) else null
    val total = if (source) page?.takeIf { it.next == null && it.error == null }?.items?.size ?: b.sections.firstOrNull { it.id == v.id }?.entryCount else v.itemIds.size
    val finished = if (source) b.reads[v.id]?.finished ?: 0 else v.itemIds.count { b.progress[it]?.finished == true }
    val started = if (source) b.reads[v.id]?.started == true else v.itemIds.any { b.progress[it]?.finished == false }
    return when {
        total != null && total > 0 && finished >= total -> VolumeState(stringResource(Res.string.series_volume_done), true)
        finished == 0 && !started -> VolumeState(total?.let { pluralStringResource(Res.plurals.series_volume_chapters, it, it) }, false)
        total != null -> VolumeState(stringResource(Res.string.series_volume_progress, finished, total), false)
        else -> VolumeState(stringResource(Res.string.series_volume_finished_count, finished), false)
    }
}

/** One volume on the shelf: its cover (an own volume's, else its first chapter's, else the series poster), its name and how far it is read; the chosen one is outlined. */
@Composable
private fun VolumeBook(b: SeriesBody, v: Volume, width: Dp) {
    val selected = v.id == b.volume?.id
    val state = volumeState(b, v)
    val library = LocalPlayerUi.current.library
    val custom = b.customVolumes.firstOrNull { "custom:${it.id}" == v.id }
    val own by remember(library, custom?.id) { custom?.let { library.customCover(b.source, volumeCoverRef(it)) } ?: flowOf(null) }.collectAsState(null)
    val art = when (v.kind) {
        VolumeKind.SOURCE -> b.sections.firstOrNull { it.id == v.id }?.thumbnail
        else -> b.chaptersOf(v).firstOrNull()?.thumbnail
    } ?: b.info?.series?.poster
    val outline = if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium)
            // why: a selection is of the chosen volume's chapters, so the shelf waits until it ends
            .then(if (b.selection?.active == true) Modifier else Modifier.selectable(selected, role = Role.Tab) { b.select(v.id) }).padding(Spacing.sm).testTag("volume-${v.id}"),
    ) {
        val bytes = own
        if (bytes != null) Box(Modifier.width(width).then(outline).aspectRatio(PORTRAIT_ASPECT).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            AsyncImage(bytes, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
        } else Thumbnail(art, ContentType.COMIC, Modifier.width(width).then(outline), shape = MaterialTheme.shapes.small, aspect = PORTRAIT_ASPECT, watched = state.done)
        Text(
            volumeTitle(b, v), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        state.label?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** The chosen volume's heading, then its chapters as rows; a source's pull the next page as the end comes into view. */
private fun LazyGridScope.volumeChapters(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, actions: VolumeActions?) {
    val v = b.volume ?: return
    item(key = "volume-head", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { VolumeHeading(b, v, layout.inset, actions) }
    val empty: LazyGridScope.() -> Unit = {
        item(key = "empty/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.AutoMirrored.Filled.MenuBook, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
        }
    }
    if (v.kind != VolumeKind.SOURCE) {
        val chapters = b.chaptersOf(v)
        if (chapters.isEmpty()) return empty()
        items(chapters, key = { "${v.id}/${it.itemId}" }, contentType = { "chapter" }) { play ->
            val listed = b.itemOf(play.itemId)
            ChapterRow(b, play, listed?.publishedAtMillis, listed?.group, listed?.language) { open(play) }
        }
        return
    }
    val page = b.pageOf(v.id)
    page?.error?.let { msg ->
        item(key = "error/${v.id}", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        page == null -> loadingSkeletons(layout, 6)
        page.items.isEmpty() -> if (page.error == null) empty()
        else -> {
            val listed = page.walk.items.associateBy { it.id }
            items(page.items, key = { "${v.id}/${it.itemId}" }, contentType = { "chapter" }) { play ->
                ChapterRow(b, play, listed[play.itemId]?.publishedAtMillis, listed[play.itemId]?.group, listed[play.itemId]?.language) { open(play) }
            }
            page.next?.let { more ->
                item(key = "more/${v.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                    // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                    LaunchedEffect(more) { b.more(v.id) }
                    Box(Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun VolumeHeading(b: SeriesBody, v: Volume, inset: Dp, actions: VolumeActions?) {
    val source = v.kind == VolumeKind.SOURCE
    val page = if (source) b.pageOf(v.id) else null
    val chapters = b.chaptersOf(v)
    val numbers = chapters.mapNotNull { it.entry?.number }
    val count = if (source) page?.takeIf { it.next == null }?.items?.size ?: b.sections.firstOrNull { it.id == v.id }?.entryCount else chapters.size
    val line = listOfNotNull(
        // why: a block is named by its range already
        numbers.takeIf { it.isNotEmpty() && v.kind != VolumeKind.BLOCK && (!source || page?.next == null) }?.let { chapterRanges(it) },
        count?.let { pluralStringResource(Res.plurals.series_volume_chapters, it, it) },
    ).joinToString(" · ").ifEmpty { null }
    val custom = b.customVolumes.firstOrNull { "custom:${it.id}" == v.id }
    val library = LocalPlayerUi.current.library
    val pickCover = rememberCoverPicker(library, b.source, custom?.let { volumeCoverRef(it) }.orEmpty(), rememberCoroutineScope(), LocalNotices.current)
    Row(Modifier.fillMaxWidth().padding(start = inset, end = Spacing.sm, top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(volumeTitle(b, v), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // why: until every chapter is walked the volumes are provisional, and a menu opened on one would act on the wrong volume
        if (actions != null && !b.walking) {
            TextButton({ actions.download(v) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
                Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(Res.string.series_volume_download))
            }
            Box {
                var open by remember { mutableStateOf(false) }
                IconAction(Icons.Default.MoreVert, stringResource(Res.string.series_volume_options), { open = true })
                DropdownMenu(open, { open = false }) {
                    if (custom != null) {
                        OverflowItem(stringResource(Res.string.series_volume_rename), Icons.Default.Edit) { open = false; actions.show(VolumeDialog.Rename(custom)) }
                        OverflowItem(stringResource(Res.string.series_volume_change_chapters), Icons.Default.Tune) { open = false; actions.show(VolumeDialog.Edit(custom)) }
                        OverflowItem(stringResource(Res.string.series_volume_change_cover), Icons.Default.Image) { open = false; pickCover() }
                        OverflowItem(stringResource(Res.string.series_volume_delete), Icons.Default.Delete) { open = false; actions.delete(custom) }
                    }
                    if (v.kind == VolumeKind.BLOCK) OverflowItem(stringResource(Res.string.series_volume_per_group), Icons.Default.Tune) { open = false; actions.show(VolumeDialog.BlockSize) }
                    OverflowItem(stringResource(Res.string.series_volume_new), Icons.Default.Add) { open = false; actions.show(VolumeDialog.Create()) }
                }
            }
        }
    }
}

/** A chapter as a list row led by its number, dimmed and checked once read; its menu is the item menu of any row. */
@Composable
private fun ChapterRow(b: SeriesBody, play: PlayItem, publishedAtMillis: Long?, group: String?, language: String?, onClick: () -> Unit) {
    val library = LocalPlayerUi.current.library
    val status by remember(library, play.source, play.itemId) { library.itemStatus(play.source, play.itemId) }.collectAsState(library.itemStatusNow(play.source, play.itemId))
    val seen = b.progress[play.itemId]
    val read = status.watched
    val selection = b.selection
    val selecting = selection?.active == true
    val picked = selection?.contains(play.itemId) == true
    val reading = seen != null && !seen.finished
    val tone = when {
        reading -> MaterialTheme.colorScheme.primary
        read -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurface
    }
    MediaRow(
        play, if (selection != null && selecting) ({ selection.toggle(play.itemId) }) else onClick,
        modifier = if (picked) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier,
        meta = listOfNotNull(language?.let(::languageName), group, pageProgress(seen), publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ").ifEmpty { null },
        metaLeading = language?.let { { LanguageFlag(it) } },
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        watched = read, downloaded = status.downloaded, creatorLink = false,
        leading = {
            Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(play.entry?.number?.let { entryNumberText(it) }.orEmpty(), style = MaterialTheme.typography.titleMedium, color = tone, maxLines = 1)
                if (read) Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = tone)
            }
        },
        onSelect = selection?.let { s -> { s.toggle(play.itemId) } },
        selected = if (selecting) picked else null,
        trailing = { if (status.downloaded) Icon(Icons.Default.DownloadDone, stringResource(Res.string.dlmenu_badge), Modifier.padding(end = Spacing.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
}

/** The bar of a selection of chapters: Material's contextual top bar, with a close button and the move action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterSelectionBar(selection: ChapterSelection, onMove: () -> Unit) {
    val move = stringResource(Res.string.series_volume_move)
    TopAppBar(
        title = { Text(stringResource(Res.string.series_selected, selection.ids.size)) },
        modifier = Modifier.testTag("chapter-selection"),
        navigationIcon = { IconAction(Icons.Default.Close, stringResource(Res.string.series_selection_clear), selection::clear) },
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

/** The choice of how many chapters a block of a source without volumes holds (the reader's settings and a block's menu). */
@Composable
internal fun ChaptersPerGroup(value: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, titled: Boolean = true) {
    val options = listOf(5, 10, 20, 25, 50)
    Column(modifier.fillMaxWidth()) {
        if (titled) Text(stringResource(Res.string.series_volume_per_group), style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
            options.forEachIndexed { i, o ->
                SegmentedButton(o == value, { onPick(o) }, SegmentedButtonDefaults.itemShape(i, options.size)) { Text(o.toString(), maxLines = 1) }
            }
        }
    }
}

/** The dialog [dialog] names, if any; [change] opens another or closes with null. */
@Composable
internal fun VolumeDialogs(library: Library, source: String, seriesId: String, body: SeriesBody, dialog: VolumeDialog?, change: (VolumeDialog?) -> Unit) {
    val scope = rememberCoroutineScope()
    val close = { change(null) }
    when (dialog) {
        null -> {}
        is VolumeDialog.Create -> VolumeForm(stringResource(Res.string.series_volume_new), null, true, { name, from, to ->
            scope.launch {
                val made = library.addCustomVolume(source, seriesId, name, from, to, dialog.itemIds)
                body.select("custom:${made.id}")
                body.selection?.clear()
            }
        }, close)
        is VolumeDialog.Edit -> VolumeForm(stringResource(Res.string.series_volume_edit), dialog.volume, true, { name, from, to ->
            scope.launch { library.updateCustomVolume(dialog.volume.copy(title = name, fromNumber = from, toNumber = to)) }
        }, close)
        is VolumeDialog.Rename -> VolumeForm(stringResource(Res.string.series_volume_rename_title), dialog.volume, false, { name, _, _ ->
            scope.launch { library.updateCustomVolume(dialog.volume.copy(title = name)) }
        }, close)
        VolumeDialog.Move -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(Res.string.series_volume_move)) },
            text = {
                Column {
                    body.customVolumes.forEach { v ->
                        ListItem(
                            { Text(v.title) },
                            Modifier.clickable {
                                val ids = body.selection?.ids.orEmpty().toList()
                                scope.launch { library.moveToCustomVolume(source, seriesId, v.id, ids) }
                                body.selection?.clear()
                                close()
                            },
                        )
                    }
                    ListItem(
                        { Text(stringResource(Res.string.series_volume_new)) },
                        Modifier.clickable { change(VolumeDialog.Create(body.selection?.ids.orEmpty().toList())) },
                        leadingContent = { Icon(Icons.Default.Add, null) },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(close) { Text(stringResource(Res.string.common_cancel)) } },
        )
        VolumeDialog.BlockSize -> {
            val perGroup = rememberPref(library, VolumeBlockPref)
            AlertDialog(
                onDismissRequest = close,
                title = { Text(stringResource(Res.string.series_volume_per_group)) },
                text = { ChaptersPerGroup(perGroup.value, perGroup::set, titled = false) },
                confirmButton = { TextButton(close) { Text(stringResource(Res.string.common_done)) } },
            )
        }
        VolumeDialog.Restore -> ConfirmDialog(
            title = stringResource(Res.string.series_volume_restore),
            text = stringResource(Res.string.series_volume_restore_body),
            confirmLabel = stringResource(Res.string.series_volume_restore_confirm),
            onConfirm = { scope.launch { library.clearCustomVolumes(source, seriesId) } },
            onDismiss = close,
        )
    }
}

/** The form of an own volume: its name and, with [ranges], the chapter numbers it spans (either end may stay empty). */
@Composable
private fun VolumeForm(title: String, initial: CustomVolume?, ranges: Boolean, onSave: (String, Double?, Double?) -> Unit, onDismiss: () -> Unit) {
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
                        OutlinedTextField(from, { from = it }, Modifier.weight(1f).testTag("volume-from"), label = { Text(stringResource(Res.string.series_volume_from)) }, singleLine = true)
                        OutlinedTextField(to, { to = it }, Modifier.weight(1f).testTag("volume-to"), label = { Text(stringResource(Res.string.series_volume_to)) }, singleLine = true)
                    }
                    Text(stringResource(Res.string.series_volume_range_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton({ onDismiss(); onSave(name.trim(), if (ranges) number(from) else initial?.fromNumber, if (ranges) number(to) else initial?.toNumber) }, enabled = name.isNotBlank()) {
                Text(stringResource(Res.string.common_save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
