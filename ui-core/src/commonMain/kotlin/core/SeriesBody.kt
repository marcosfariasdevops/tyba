package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesSections
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesShelf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.viewed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_played
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_unplayed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A series' sections and entries as the series page lists them; the series page and a media link's series tab both use it. */
class SeriesBody(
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
    /** Retries section [String]'s failed page, from its first page or failed continuation. */
    val retry: (String) -> Unit,
    /** The shelf (docs/library.md); null for a series that is not shelved, and until the series is known. */
    val shelf: SeriesShelf? = null,
    val shelfState: ShelfState? = null,
    /** The page can act on picked chapters (a media link's series tab cannot). */
    val selectable: Boolean = false,
    /** What [LocalContentGate] hides is dropped from the entries before they reach the lazy grid. */
    val gate: ContentGate = ContentGate(),
    /** What the entries and the shelf's own covers are drawn from, and what their menus do. */
    val items: SeriesItemsUi,
    /** The shape of the entry skeleton, from the series' type (entries are media), else the screen's fallback type; landscape while unknown. */
    val entryShape: CardShape = CardShape.LANDSCAPE,
    /** The items of the series waiting in the Inbox, by id; their rows say New. */
    val pending: Set<String> = emptySet(),
    /** How the shelf's entries are searched, filtered and ordered. */
    val tools: EntryTools = EntryTools(),
    /** The rating an entry without one of its own goes by: the series'. */
    val rating: ContentRating? = info?.series?.contentRating,
    /** The entry the page's button carries on with, for a series without a shelf (a shelf has its own). */
    val continuing: String? = null,
    /** The sections whose pages left are all being loaded, which [rest] does. */
    val loadingRest: Set<String> = emptySet(),
    val rest: (String) -> Unit = {},
    /** The entries are those of a work of several sources, by the ids [WorkListing][io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkListing] gives them; null for the entries of [source] alone. */
    val work: SeriesWorkUi? = null,
) {
    /** What entry [item] of the list is at its source. */
    internal fun play(item: Item): PlayItem = work?.play(item) ?: item.toPlayItem(source)

    /** The history of [item] as the page knows it, by the id its entry has in the list. */
    fun seen(item: PlayItem): HistoryEntry? = (shelfState?.progress ?: progress)[idOf(item)]

    /** The entry [item] is on the page: its section and number in the work. */
    fun entryOf(item: PlayItem): EntryRef? = work?.listing?.placeOf(item) ?: item.entry

    internal fun idOf(item: PlayItem): String = work?.listing?.idOf(item.source, item.itemId) ?: item.itemId

    /** The status of the entry that is [id] in the list. */
    internal fun status(id: String): ItemStatus = work?.listing?.play(id)?.let { items.statuses.status(it.source, it.itemId) } ?: items.statuses.status(source, id)

    /** Its entries are listened to (music, a podcast, an audiobook), so they are rows with their number and length and never cards. */
    val audio: Boolean get() = entryShape == CardShape.SQUARE

    /** The grid its entries list in on a column [width] wide, where the page has no layout of the user's for them: a shelf's, or that of a work to listen to. */
    @Composable
    @ReadOnlyComposable
    fun layout(width: Dp): GridLayout = shelfLayout(width, episodes = shelved && !comic, chapters = shelved && comic)

    /** Its entries are searched, filtered and ordered; the tracks of an album are few and play in their order. */
    val searchable: Boolean get() = audio && terms.entry != EntryTerm.TRACK

    /** The source lists the newest entry first, as podcasts do, so the other way round starts with the oldest. */
    val newestFirst: Boolean get() {
        val listed = page?.walk?.items?.takeIf { !shelved && it.size > 1 } ?: return false
        val (first, last) = listed.first() to listed.last()
        val dates = listOf(first, last).mapNotNull { it.publishedAtMillis }
        if (dates.size == 2 && dates[0] != dates[1]) return dates[0] > dates[1]
        return (first.entry?.number ?: return false) > (last.entry?.number ?: return false)
    }

    /** What the entries not finished yet are called, and the finished ones. */
    val unfinishedLabel: StringResource get() = if (audio) CoreRes.string.series_entries_unplayed else words.pickUnfinished
    val finishedLabel: StringResource get() = if (audio) CoreRes.string.series_entries_played else words.pickFinished

    /** What the shelf calls its volumes and entries. */
    val words: ShelfWords get() = ShelfWords.of(comic, terms.section)

    /** The picture of group [v] without a cover the user picked: its own, else the series' poster. The only group of a work is the work, so there a frame of its first entry is no cover. */
    fun artOf(v: ShelfVolume): String? = v.art?.takeIf { v.volume.kind == VolumeKind.SOURCE || shelfState?.volumes.orEmpty().size > 1 } ?: info?.series?.poster

    /** The open section's entries so far; null until they first load. */
    val page: SectionPage? get() = section?.let { pages[it.id] }

    /** The open volume's loaded entries as [tools] shows them, without the ones [gate] hides. */
    val rows: List<EntryTranslations> get() {
        val st = shelfState ?: return emptyList()
        val entries = st.open?.entries.orEmpty().let { work?.of(it) ?: it }
        val view = tools.view
        val listed = if (view.changes) entries.viewed(view, { st.progress[it]?.finished == true }, { status(it).downloaded }, { it in pending }) else entries
        return listed.filter { gate.shows(play(it.shown).source, it.shown.contentRating ?: rating) }
    }

    /** The loaded entries of [page] as [tools] shows them, without the ones [gate] hides. */
    val listed: List<PlayItem> get() {
        val page = page ?: return emptyList()
        val view = tools.view
        if (!searchable || !view.changes) return shown(page.items)
        val entries = page.walk.items.map { EntryTranslations(it.id, listOf(it)) }
        val ids = entries.viewed(view, { items.statuses.status(source, it).watched || progress[it]?.finished == true }, { items.statuses.status(source, it).downloaded }, { it in pending }).map { it.key }
        val byId = page.items.associateBy { it.itemId }
        return shown(ids.mapNotNull { byId[it] })
    }

    /** The picked entries, each as its row shows it, so an action takes the release the row opens. */
    val picked: List<EntryTranslations> get() {
        val listed = rows.associateBy { it.key }
        return shelfState?.picked.orEmpty().map { listed[it.key] ?: it }
    }

    /** What an entry of the series is drawn from: an entry its source gives no rating has the series' own, so the content gate treats the two alike. */
    fun ui(play: PlayItem): MediaItemUi = items.statuses.of(rated(play))

    private fun rated(play: PlayItem): PlayItem = if (play.contentRating == null && rating != null) play.copy(contentRating = rating) else play

    /** What of [entries] [gate] shows, each by its own rating or the series'. */
    fun shown(entries: List<PlayItem>): List<PlayItem> = entries.filter { gate.shows(it.source, rated(it).contentRating, it.creatorId) }

    /** This body with its unrated entries going by [rating], which a detail page gives its rows (`DetailContents.items`). */
    internal fun ratedBy(rating: ContentRating?): SeriesBody = if (rating == this.rating) {
        this
    } else {
        SeriesBody(source, info, comic, shelved, sections, section, terms, pages, progress, select, more, retry, shelf, shelfState, selectable, gate, items, entryShape, pending, tools, rating, continuing, loadingRest, rest, work)
    }

    /** The first openable entry of the shelf or of the first section, what Play starts with nothing to continue (unavailable entries are passed over). */
    val first: PlayItem? get() =
        if (shelved) shelfState?.first?.let(::play) else sections.firstOrNull()?.let { pages[it.id] }?.items?.firstOrNull { it.unavailable == null }

    /** The first section, which Play starts, has not answered yet: it may not be the one on screen. */
    val awaitsFirst: Boolean get() = !shelved && sections.firstOrNull()?.let { pages[it.id] == null } == true
}

/** The work the page had last. */
private class HeldWork(var work: SeriesWorkUi? = null)

/** Makes the sections holder of a series in the caller's scope: `SeriesRepository.sections`, handed down from a destination's ViewModel. */
fun interface SectionsFactory {
    fun sections(scope: CoroutineScope, source: String, seriesId: String, chosenSection: String?, chosenVolume: String?, selectable: Boolean): SeriesSections
}

/**
 * The [SeriesBody] of series [seriesId] on [source] once [info] is known, its holder made by [sections] and its entries drawn from [items]: the open
 * section's entries are fetched again whenever [reload] changes, then [onSettled] runs. [fallbackType] names the entries while the series is unknown,
 * [pending] are its items waiting in the Inbox, and [continuing] is the entry its button carries on with, whose place is read wherever it is listed. The entries of
 * a [work] of several sources take the place of the ones [source] lists.
 */
// why: the holder lives in the composition's scope, as long as the page shows this series: a media link's tab shows one member's series at a time
@Composable
fun rememberSeriesBody(
    sections: SectionsFactory,
    items: SeriesItemsUi,
    source: String,
    seriesId: String,
    info: SeriesInfo?,
    reload: Int,
    fallbackType: ContentType?,
    selectable: Boolean = false,
    pending: Set<String> = emptySet(),
    continuing: String? = null,
    work: SeriesWorkUi? = null,
    onSettled: () -> Unit = {},
): SeriesBody {
    var savedSection by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
    var savedVolume by rememberSaveable(source, seriesId) { mutableStateOf<String?>(null) }
    val tools = rememberSaveable(source, seriesId, saver = EntryTools.Saver) { EntryTools() }
    val scope = rememberCoroutineScope()
    val holder = remember(source, seriesId) { sections.sections(scope, source, seriesId, savedSection, savedVolume, selectable) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val st by holder.state.collectAsStateWithLifecycle()
    val series = work?.listing?.series ?: info?.series
    DisposableEffect(holder, series, work?.listing) {
        holder.show(series, work?.listing)
        onDispose {}
    }
    DisposableEffect(holder, continuing) {
        holder.follow(continuing)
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
    // why: a changed listing reaches the shelf a frame later, and until then its rows go by the ids of the one before, also once the work has one source again
    val held = remember(holder) { HeldWork() }
    if (work != null) held.work = work
    val shown = st.work?.let { held.work?.over(it) }
    val settled by rememberUpdatedState(onSettled)
    val firstReload = remember(source, seriesId) { reload }
    LaunchedEffect(reload) {
        try {
            if (reload != firstReload) holder.reload()
        } finally {
            settled()
        }
    }
    // why: without the key a new shelf shows the entries of the one before for a frame, whose ids its work does not know
    val shelfState = key(st.shelf) { st.shelf?.state?.collectAsStateWithLifecycle()?.value }
    val terms = series?.let { Terms.of(it) } ?: Terms.of(fallbackType ?: ContentType.VIDEO)
    val type = series?.type ?: fallbackType
    val comic = type?.readable == true
    val entryShape = type?.let { cardShape(it) } ?: CardShape.LANDSCAPE
    return SeriesBody(source, info, comic, type?.shelved == true, st.sections, st.section, terms, st.pages, st.progress, holder::select, holder::more, holder::retry, st.shelf, shelfState, selectable, LocalContentGate.current, items, entryShape, pending, tools, continuing = continuing, loadingRest = st.loadingRest, rest = holder::rest, work = shown)
}

/**
 * How a series' entries are drawn: each from [statuses] with its menu doing what [menu] says, [onSfwOff] the way out of a section the gate
 * empties, and an own volume's cover from [covers] (by source and ref, `ArtworkRepository.customCovers`), changed through [setCover].
 */
@Stable
class SeriesItemsUi(
    val statuses: ItemStatuses,
    val menu: ItemMenuEvents,
    val onSfwOff: () -> Unit,
    val covers: Map<Pair<String, String>, KeptImage>,
    val setCover: suspend (source: String, refId: String, image: ByteArray) -> Unit,
)

/**
 * [body]'s section tabs and entries, as items of a [MediaGrid]; a shelved series shows its shelf instead ([shelfVolumes]), [volumeActions] act on a
 * volume. An entry without a rating of its own goes by [rating]. A page that has the sections in its own tab row passes no [ownTabs]; under a media
 * link's member tabs they are secondary ones. With [barTools] the page draws the [ShelfTools] in its bar.
 */
fun LazyGridScope.seriesBody(
    body: SeriesBody,
    layout: GridLayout,
    volumeActions: VolumeActions? = null,
    rating: ContentRating? = body.rating,
    ownTabs: Boolean = true,
    barTools: Boolean = false,
    open: (PlayItem) -> Unit,
) {
    val b = body.ratedBy(rating)
    if (b.shelved) return shelfVolumes(b, layout, open, volumeActions, barTools)
    val section = b.section
    val page = b.page
    val terms = b.terms
    if (ownTabs && b.sections.size > 1) sectionTabs(b, layout)
    if (b.audio) audioTools(b, layout, barTools, named = ownTabs || b.sections.size == 1)
    page?.error?.let { msg ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(CoreRes.string.series_failed, msg), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
        }
    }
    // why: entries the gate hides all of are not an empty section; say what hides them instead of an empty grid
    val hiddenBy = page?.items?.let { b.gate.emptiedBy(it, { e -> e.source }, { e -> e.contentRating ?: b.rating }, { e -> e.creatorId }) }
    when {
        // why: a refresh can bring a series without sections while the open one is still to load
        b.loadingEntries || (section != null && page == null) -> if (b.audio) {
            items(6, key = { "audio-skeleton$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) { AudioRowSkeleton(layout.inset) }
        } else {
            loadingSkeletons(layout, 6, shape = b.entryShape)
        }

        hiddenBy != null -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            GateOrEmpty(hiddenBy, b.items.onSfwOff) {}
        }

        section == null || page?.items?.isEmpty() == true -> if (page?.error == null) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.Outlined.VideoLibrary, stringResource(terms.entry.emptyRes()), Modifier.heightIn(max = 320.dp))
            }
        }

        else -> {
            checkNotNull(page)
            if (b.audio) {
                audioEntries(b, page, layout, open)
            } else {
                mediaEntries(b, page, layout, open)
            }
            val more = page.next
            // why: a filter that leaves few rows keeps the footer in view, which would load every page unasked; the note above the rows offers that instead
            if (more != null && !(b.searchable && b.tools.view.changes)) {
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

/** The sections in a tab row of their own. */
private fun LazyGridScope.sectionTabs(b: SeriesBody, layout: GridLayout) = item(key = "sections", span = { GridItemSpan(maxLineSpan) }, contentType = "sections") {
    SecondaryScrollableTabRow(
        b.sections.indexOf(b.section).coerceAtLeast(0),
        minTabWidth = 0.dp,
        edgePadding = (layout.inset - Spacing.md).coerceAtLeast(0.dp),
    ) {
        b.sections.forEach { s ->
            Tab(s == b.section, { b.select(s.id) }, Modifier.height(48.dp)) {
                Text(b.sectionLabel(s), Modifier.padding(horizontal = Spacing.md), maxLines = 1, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** The loaded entries of [page] as cards or rows, by the page's [layout]. */
private fun LazyGridScope.mediaEntries(b: SeriesBody, page: SectionPage, layout: GridLayout, open: (PlayItem) -> Unit) = items(b.shown(page.items), key = { it.itemId }, contentType = { "entry" }) { play ->
    val seen = b.progress[play.itemId]
    MediaEntry(
        b.ui(play),
        b.items.menu,
        { open(play) },
        layout,
        meta = listOfNotNull(play.entry?.let { entryLabel(b.terms, it.section, it.number) }, pageProgress(seen)).joinToString(" · ").ifEmpty { null },
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        creatorLink = false,
        badge = if (play.unavailable != null) stringResource(CoreRes.string.series_unavailable) else null,
    )
}

/** The name of section [s] on a tab: the source's, or its place in the series' own term ("Season 2") without one and while the content gate masks the series. */
@Composable
fun SeriesBody.sectionLabel(s: Section): String {
    val named = s.title.takeIf { it.isNotBlank() && gate.visibility(source, rating) == ContentVisibility.SHOW }
    return named ?: sectionName(terms.section, s.number ?: sections.indexOf(s) + 1)
}
