package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.border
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
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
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

/** A comic's sections as one page: the shelf of volumes in a row, then the chosen volume's chapters. [download] queues a whole volume. */
internal fun LazyGridScope.comicVolumes(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, download: ((Section) -> Unit)?) {
    if (b.info == null) return loadingSkeletons(layout, 6)
    if (b.sections.isEmpty()) return item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
        EmptyState(Icons.AutoMirrored.Filled.MenuBook, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
    }
    if (b.sections.size > 1) item(key = "shelf", span = { GridItemSpan(maxLineSpan) }, contentType = "shelf") { VolumeShelf(b, layout.inset) }
    volumeChapters(b, layout, open, download)
}

/**
 * The two panes of a comic on a wide page: the volumes as a grid of covers, with [header] above them when the page header is not
 * beside, and the chosen volume's chapters in a pane of their own.
 */
@Composable
internal fun ComicVolumePanes(b: SeriesBody, width: Dp, header: (@Composable (Dp) -> Unit)?, open: (PlayItem) -> Unit, download: ((Section) -> Unit)?) {
    val margin = LocalGridMargin.current
    val shelfWidth = width * 0.42f
    Row(Modifier.fillMaxSize().testTag("volume-panes")) {
        LazyVerticalGrid(
            GridCells.Adaptive(PANE_COVER + Spacing.sm * 2), Modifier.width(shelfWidth).fillMaxHeight().selectableGroup().testTag("volume-shelf"),
            contentPadding = PaddingValues(start = (margin - Spacing.sm).coerceAtLeast(0.dp), end = Spacing.sm, bottom = Spacing.lg),
        ) {
            header?.let { h -> item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { h(shelfWidth) } }
            item(key = "shelf-title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { SectionHeader(stringResource(Res.string.series_volumes), inset = Spacing.sm) }
            items(b.sections, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, it, PANE_COVER) }
        }
        Surface(
            Modifier.weight(1f).fillMaxHeight().padding(end = margin, bottom = Spacing.lg),
            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            val layout = GridLayout(FeedDensity.LIST, width - shelfWidth - margin, multiColumnList = false, margin = Spacing.lg, fixedColumns = 1)
            LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize().testTag("volume-chapters")) { volumeChapters(b, layout, open, download) }
        }
    }
}

/** The volumes in a row that scrolls sideways, starting at the chosen one. */
@Composable
private fun VolumeShelf(b: SeriesBody, inset: Dp) {
    val state = rememberLazyListState(b.sections.indexOfFirst { it.id == b.section?.id }.coerceAtLeast(0))
    LazyRow(
        Modifier.fillMaxWidth().selectableGroup().testTag("volume-shelf"), state,
        contentPadding = PaddingValues(horizontal = (inset - Spacing.sm).coerceAtLeast(0.dp), vertical = Spacing.sm),
    ) {
        items(b.sections, key = { it.id }, contentType = { "volume" }) { VolumeBook(b, it, SHELF_COVER) }
    }
}

@Composable
private fun sectionTitle(b: SeriesBody, s: Section): String = s.title.ifBlank { sectionName(b.terms.section, s.number ?: (b.sections.indexOf(s) + 1)) }

private class VolumeState(val label: String?, val done: Boolean)

/** How far volume [s] is read, from history: Read, 6/11, 6 read, or its chapter count when none is read. */
@Composable
private fun volumeState(b: SeriesBody, s: Section): VolumeState {
    val reads = b.reads[s.id]
    val page = b.pageOf(s.id)
    val total = page?.takeIf { it.next == null && it.error == null }?.items?.size ?: s.entryCount
    val finished = reads?.finished ?: 0
    return when {
        total != null && total > 0 && finished >= total -> VolumeState(stringResource(Res.string.series_volume_done), true)
        finished == 0 && reads?.started != true -> VolumeState(total?.let { pluralStringResource(Res.plurals.series_volume_chapters, it, it) }, false)
        total != null -> VolumeState(stringResource(Res.string.series_volume_progress, finished, total), false)
        else -> VolumeState(stringResource(Res.string.series_volume_finished_count, finished), false)
    }
}

/** One volume on the shelf: its cover (the source's, else the series poster), its name and how far it is read; the chosen one is outlined. */
@Composable
private fun VolumeBook(b: SeriesBody, s: Section, width: Dp) {
    val selected = s.id == b.section?.id
    val state = volumeState(b, s)
    val outline = if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier
    Column(
        Modifier.width(width + Spacing.sm * 2).clip(MaterialTheme.shapes.medium)
            .selectable(selected, role = Role.Tab) { b.select(s.id) }.padding(Spacing.sm).testTag("volume-${s.id}"),
    ) {
        Thumbnail(s.thumbnail ?: b.info?.series?.poster, ContentType.COMIC, Modifier.width(width).then(outline), shape = MaterialTheme.shapes.small, aspect = PORTRAIT_ASPECT, watched = state.done)
        Text(
            sectionTitle(b, s), Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        state.label?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** The chosen volume's heading, then its chapters as rows, pulling the next page as the end comes into view. */
private fun LazyGridScope.volumeChapters(b: SeriesBody, layout: GridLayout, open: (PlayItem) -> Unit, download: ((Section) -> Unit)?) {
    val s = b.section ?: return
    val page = b.pageOf(s.id)
    item(key = "volume-head", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { VolumeHeading(b, s, layout.inset, download) }
    page?.error?.let { msg ->
        item(key = "error/${s.id}", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    when {
        page == null -> loadingSkeletons(layout, 6)
        page.items.isEmpty() -> if (page.error == null) item(key = "empty/${s.id}", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.AutoMirrored.Filled.MenuBook, stringResource(b.terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
        }
        else -> {
            val listed = page.walk.items.associateBy { it.id }
            items(page.items, key = { "${s.id}/${it.itemId}" }, contentType = { "chapter" }) { play ->
                ChapterRow(b, play, listed[play.itemId]?.publishedAtMillis, listed[play.itemId]?.group, listed[play.itemId]?.language) { open(play) }
            }
            page.next?.let { more ->
                item(key = "more/${s.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                    // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                    LaunchedEffect(more) { b.more(s.id) }
                    Box(Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
    }
}

@Composable
private fun VolumeHeading(b: SeriesBody, s: Section, inset: Dp, download: ((Section) -> Unit)?) {
    val page = b.pageOf(s.id)
    val numbers = page?.items?.mapNotNull { it.entry?.number }.orEmpty()
    val count = page?.takeIf { it.next == null }?.items?.size ?: s.entryCount
    val line = listOfNotNull(
        numbers.takeIf { it.isNotEmpty() && page?.next == null }?.let { chapterRanges(it) },
        count?.let { pluralStringResource(Res.plurals.series_volume_chapters, it, it) },
    ).joinToString(" · ").ifEmpty { null }
    Row(Modifier.fillMaxWidth().padding(start = inset, end = Spacing.sm, top = Spacing.md, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(sectionTitle(b, s), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (download != null) TextButton({ download(s) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
            Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.series_volume_download))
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
    val reading = seen != null && !seen.finished
    val tone = when {
        reading -> MaterialTheme.colorScheme.primary
        read -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurface
    }
    MediaRow(
        play, onClick,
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
        trailing = { if (status.downloaded) Icon(Icons.Default.DownloadDone, stringResource(Res.string.dlmenu_badge), Modifier.padding(end = Spacing.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
}
