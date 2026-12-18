package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesSections
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesShelf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.emptyRes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.stringResource

/** A series' sections and entries as the series page lists them; the series page and a media link's series tab both use it. */
internal class SeriesBody(
    val source: String,
    val info: SeriesInfo?,
    /** The series opens in the reader (a comic). */
    val comic: Boolean,
    /** Its sections are a shelf: a comic's volumes (docs/library.md) or a video series' seasons (docs/library.md). */
    val shelved: Boolean,
    val sections: List<Section>,
    val section: Section?,
    val terms: Terms,
    private val pages: Map<String, SectionPage>,
    val progress: Map<String, HistoryEntry>,
    val select: (String) -> Unit,
    /** Loads section [String]'s next page; a failure keeps what was loaded and shows its error. */
    val more: (String) -> Unit,
    /** The shelf (docs/library.md); null for a series that is not shelved, and until the series is known. */
    val shelf: SeriesShelf? = null,
    val shelfState: ShelfState? = null,
    /** The page can act on picked chapters (a media link's series tab cannot). */
    val selectable: Boolean = false,
    /** What [LocalContentGate] hides is dropped from the entries before they reach the lazy grid. */
    val gate: ContentGate = ContentGate(),
    /** What the entries and the shelf's own covers are drawn from, and what their menus do. */
    val items: SeriesItemsUi,
) {
    /** What the shelf calls its volumes and entries. */
    val words: ShelfWords get() = ShelfWords.of(comic)

    /** The open section's entries so far; null until they first load. */
    internal val page: SectionPage? get() = section?.let { pages[it.id] }

    /** The first openable entry of the shelf or of the first section, what Play starts with nothing to continue (unavailable entries are passed over). */
    val first: PlayItem? get() =
        if (shelved) shelfState?.first?.toPlayItem(source) else sections.firstOrNull()?.let { pages[it.id] }?.items?.firstOrNull { it.unavailable == null }
}

/** Makes the sections holder of a series in the caller's scope: `SeriesRepository.sections`, handed down from a destination's ViewModel. */
internal fun interface SectionsFactory {
    fun sections(scope: CoroutineScope, source: String, seriesId: String, chosenSection: String?, chosenVolume: String?, selectable: Boolean): SeriesSections
}

/**
 * The [SeriesBody] of series [seriesId] on [source] once [info] is known, its holder made by [sections] and its entries drawn from [items]: the open
 * section's entries are fetched again whenever [reload] changes, then [onSettled] runs. [fallbackType] names the entries while the series is unknown.
 */
// why: the holder lives in the composition's scope, as long as the page shows this series: a media link's tab shows one member's series at a time
@Composable
internal fun rememberSeriesBody(
    sections: SectionsFactory,
    items: SeriesItemsUi,
    source: String,
    seriesId: String,
    info: SeriesInfo?,
    reload: Int,
    fallbackType: ContentType?,
    selectable: Boolean = false,
    onSettled: () -> Unit = {},
): SeriesBody {
    var savedSection by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
    var savedVolume by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val holder = remember(source, seriesId) { sections.sections(scope, source, seriesId, savedSection, savedVolume, selectable) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val st by holder.state.collectAsStateWithLifecycle()
    val series = info?.series
    DisposableEffect(holder, series) {
        holder.show(series)
        onDispose {}
    }
    DisposableEffect(st.chosenSection) {
        st.chosenSection?.let { savedSection = it }
        onDispose {}
    }
    DisposableEffect(st.chosenVolume) {
        st.chosenVolume?.let { savedVolume = it }
        onDispose {}
    }
    val settled by rememberUpdatedState(onSettled)
    val firstReload = remember(source, seriesId) { reload }
    LaunchedEffect(reload) {
        try {
            if (reload != firstReload) holder.reload()
        } finally {
            settled()
        }
    }
    val shelfState = st.shelf?.state?.collectAsStateWithLifecycle()?.value
    val terms = series?.let { Terms.of(it) } ?: Terms.of(fallbackType ?: ContentType.VIDEO)
    val type = series?.type ?: fallbackType
    val comic = type?.readable == true
    return SeriesBody(source, info, comic, type?.shelved == true, st.sections, st.section, terms, st.pages, st.progress, holder::select, holder::more, st.shelf, shelfState, selectable, LocalContentGate.current, items)
}

/**
 * How a series' entries are drawn: each from [statuses] with its menu doing what [menu] says, [onSfwOff] the way out of a section the gate
 * empties, and an own volume's cover from [covers] (by source and ref, `ArtworkRepository.customCovers`), changed through [setCover].
 */
@Stable
internal class SeriesItemsUi(
    val statuses: ItemStatuses,
    val menu: ItemMenuEvents,
    val onSfwOff: () -> Unit,
    val covers: Map<Pair<String, String>, ByteArray>,
    val setCover: suspend (source: String, refId: String, image: ByteArray) -> Unit,
)

/** [b]'s section tabs and entries, as items of a [MediaGrid]; a shelved series shows its shelf instead ([shelfVolumes]), [volumeActions] act on a volume. */
internal fun LazyGridScope.seriesBody(b: SeriesBody, layout: GridLayout, volumeActions: VolumeActions? = null, open: (PlayItem) -> Unit) {
    if (b.shelved) return shelfVolumes(b, layout, open, volumeActions)
    val sections = b.sections
    val section = b.section
    val page = b.page
    val terms = b.terms
    if (sections.size > 1) {
        item(key = "sections", span = { GridItemSpan(maxLineSpan) }, contentType = "sections") {
            PrimaryScrollableTabRow(
                sections.indexOf(section).coerceAtLeast(0),
                minTabWidth = 0.dp,
                edgePadding = (layout.inset - Spacing.md).coerceAtLeast(0.dp),
            ) {
                sections.forEach { s ->
                    Tab(
                        s == section,
                        { b.select(s.id) },
                        Modifier.height(48.dp),
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Text(
                            s.title.ifBlank { sectionName(terms.section, s.number ?: sections.indexOf(s) + 1) },
                            Modifier.padding(horizontal = Spacing.md),
                            maxLines = 1,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }
    page?.error?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(Res.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    // why: entries the gate hides all of are not an empty section; say what hides them instead of an empty grid
    val hiddenBy = page?.items?.let { b.gate.emptiedBy(it, { e -> e.source }, { e -> e.contentRating }) }
    when {
        b.info == null || (section != null && page == null) -> loadingSkeletons(layout, 6)

        hiddenBy != null -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            GateOrEmpty(hiddenBy, b.items.onSfwOff) {}
        }

        section == null || page?.items?.isEmpty() == true -> if (page?.error == null) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.Outlined.VideoLibrary, stringResource(terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
            }
        }

        else -> {
            items(checkNotNull(page).items.filter { b.gate.shows(it.source, it.contentRating) }, key = { it.itemId }, contentType = { "entry" }) { play ->
                val seen = b.progress[play.itemId]
                MediaEntry(
                    b.items.statuses.of(play),
                    b.items.menu,
                    { open(play) },
                    layout,
                    meta = listOfNotNull(play.entry?.let { entryLabel(terms, it.section, it.number) }, pageProgress(seen)).joinToString(" · ").ifEmpty { null },
                    status = entryStatus(play),
                    statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    progress = seen?.let { it.progress.fraction },
                    creatorLink = false,
                    badge = if (play.unavailable != null) stringResource(CoreRes.string.series_unavailable) else null,
                )
            }
            val more = page.next
            if (more != null) {
                item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
                    // why: coming into view pulls the next page, and again when it lands while the footer is still in view
                    DisposableEffect(more) {
                        b.more(section.id)
                        onDispose {}
                    }
                    Box(Modifier.fillMaxWidth().height(48.dp))
                }
            }
        }
    }
}
