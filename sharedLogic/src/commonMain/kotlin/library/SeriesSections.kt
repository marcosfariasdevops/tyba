package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a series page knows of one section's entries: the pages loaded so far, in order, and when they were fetched. */
public class SectionPage(
    public val walk: SectionWalk,
    /** The reload generation this was fetched at; -1 for a copy from the cache. */
    public val generation: Int = -1,
    public val error: String? = null,
) {
    public val items: List<PlayItem> = walk.items.map { it.toPlayItem(walk.source) }.distinctBy { it.itemId }
    public val next: String? get() = walk.cursor
}

/** What a series page draws: the sections, the open one with its pages, the progress of the loaded entries and a shelf (comics and video). */
public data class SeriesSectionsState(
    val series: Series? = null,
    /** The series shows its sections as a shelf ([shelved]). */
    val shelved: Boolean = false,
    val sections: List<Section> = emptyList(),
    /** The open section: the picked one, else the first. */
    val section: Section? = null,
    /** The section the user picked, to keep across a recreation of the page. */
    val chosenSection: String? = null,
    /** The shelf's chosen volume, to keep across a recreation of the page. */
    val chosenVolume: String? = null,
    val pages: Map<String, SectionPage> = emptyMap(),
    /** History of every loaded entry, by item id; empty for a shelved series (its shelf has its own). */
    val progress: Map<String, HistoryEntry> = emptyMap(),
    /** The shelf (docs/library.md) once a shelved series is known; null for any other series. */
    val shelf: SeriesShelf? = null,
)

/** A series page's sections, pages and shelf. Not thread-safe: call from one dispatcher (the UI's). */
@OptIn(ExperimentalCoroutinesApi::class)
public class SeriesSections internal constructor(
    scope: CoroutineScope,
    private val library: Library,
    private val source: String,
    chosenSection: String?,
    chosenVolume: String?,
    private val cached: suspend (EntryRef) -> SectionWalk?,
    private val load: suspend (SectionWalk) -> SectionWalk = { it.load() },
    private val next: suspend (SectionWalk) -> SectionWalk = { it.more() },
    progressOf: (List<String>) -> Flow<Map<String, HistoryEntry>>,
    private val shelfOf: (CoroutineScope, Series, String?) -> SeriesShelf,
) {
    private val job = SupervisorJob(scope.coroutineContext[Job])
    private val own = CoroutineScope(scope.coroutineContext + job)
    private val mutable = MutableStateFlow(SeriesSectionsState(chosenSection = chosenSection, chosenVolume = chosenVolume))
    private var generation = 0
    private val inFlight = mutableMapOf<String, Deferred<Unit>>()
    private val paging = mutableSetOf<String>()
    private var shelfScope: CoroutineScope? = null
    private var shelfSeries: Series? = null

    /** What to draw. */
    public val state: StateFlow<SeriesSectionsState> = mutable.asStateFlow()

    init {
        own.launch {
            mutable.map { s -> if (s.shelved) emptyList() else s.sections.flatMap { sec -> s.pages[sec.id]?.items.orEmpty() }.map { it.itemId }.distinct() }
                .distinctUntilChanged()
                .flatMapLatest { progressOf(it) }
                .collect { p -> publish { it.copy(progress = p) } }
        }
    }

    // why: every change goes through here so the open section always follows the sections and the pick
    private fun publish(transform: (SeriesSectionsState) -> SeriesSectionsState) {
        mutable.update { old ->
            val s = transform(old)
            s.copy(section = s.sections.firstOrNull { it.id == s.chosenSection } ?: s.sections.firstOrNull())
        }
    }

    private fun putPage(id: String, page: SectionPage) = publish { it.copy(pages = it.pages + (id to page)) }

    /** The series is known (or was fetched again): loads what the page shows, or hands a shelved series to its shelf. */
    public fun show(series: Series?) {
        if (series == null) return
        val shelved = series.type.shelved
        publish { it.copy(series = series, shelved = shelved, sections = series.sections) }
        if (shelved) {
            if (mutable.value.shelf == null || series != shelfSeries) startShelf(series)
        } else {
            dropShelf()
            fetchShown()
        }
    }

    // why: the shelf's collectors end with the shelf, not only with the page, so a changed series does not leave the old one running
    private fun startShelf(series: Series) {
        shelfScope?.cancel()
        val shelfScope = CoroutineScope(own.coroutineContext + SupervisorJob(job))
        this.shelfScope = shelfScope
        shelfSeries = series
        val shelf = shelfOf(shelfScope, series, mutable.value.chosenVolume)
        publish { it.copy(shelf = shelf) }
        shelfScope.launch {
            shelf.state.map { it.chosen }.distinctUntilChanged().collect { c -> if (c != null) publish { it.copy(chosenVolume = c) } }
        }
    }

    private fun dropShelf() {
        shelfScope?.cancel()
        shelfScope = null
        shelfSeries = null
        if (mutable.value.shelf != null) publish { it.copy(shelf = null) }
    }

    // why: with nothing to continue, Play starts the first section, which may not be the one on screen
    private fun fetchShown() {
        val s = mutable.value
        val series = s.series ?: return
        listOfNotNull(s.section, s.sections.firstOrNull()).distinctBy { it.id }.forEach { begin(series, it) }
    }

    /** Opens section [sectionId] and loads it. */
    public fun select(sectionId: String) {
        publish { it.copy(chosenSection = sectionId) }
        val s = mutable.value
        val series = s.series ?: return
        if (s.shelved) return
        s.section?.let { begin(series, it) }
    }

    // why: the cached first page shows at once and the fetch replaces it; one fetch per section and reload, however many ask
    private fun begin(series: Series, section: Section): Deferred<Unit>? {
        if (mutable.value.pages[section.id]?.generation == generation) return null
        inFlight[section.id]?.let { return it }
        val generation = generation
        val run = own.async(start = CoroutineStart.LAZY) {
            val empty = SectionWalk(library, source, EntryRef(series.id, series.title, section.id, section.number), series = series)
            if (mutable.value.pages[section.id] == null) cached(empty.ref)?.let { putPage(section.id, SectionPage(it)) }
            val page = try {
                SectionPage(load(empty), generation)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                SectionPage(mutable.value.pages[section.id]?.walk ?: empty, generation, e.errorText())
            }
            putPage(section.id, page)
        }
        inFlight[section.id] = run
        run.invokeOnCompletion { if (inFlight[section.id] === run) inFlight.remove(section.id) }
        run.start()
        return run
    }

    /** Loads section [sectionId]'s next page; a failure keeps what was loaded, shows the error and stops paging. */
    public fun more(sectionId: String) {
        val cur = mutable.value.pages[sectionId] ?: return
        if (!paging.add(sectionId)) return
        own.launch {
            try {
                putPage(sectionId, SectionPage(next(cur.walk), cur.generation))
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                putPage(sectionId, SectionPage(SectionWalk(library, source, cur.walk.ref, cur.walk.items), cur.generation, e.errorText()))
            } finally {
                paging.remove(sectionId)
            }
        }
    }

    /** Fetches the open section again (a shelved series: its shelf); returns once that answered. */
    public suspend fun reload() {
        generation++
        val s = mutable.value
        if (s.shelved) {
            s.shelf?.reload()
            return
        }
        val series = s.series ?: return
        s.section?.let { begin(series, it)?.await() }
    }

    /** Ends the shelf and every fetch. */
    public fun close() {
        job.cancel()
    }
}

/** The sections holder of series [seriesId] on [source]; it does nothing until [SeriesSections.show] gives it the series. */
public fun Library.seriesSections(
    scope: CoroutineScope,
    source: String,
    seriesId: String,
    chosenSection: String? = null,
    chosenVolume: String? = null,
    selectable: Boolean = false,
): SeriesSections = SeriesSections(
    scope,
    this,
    source,
    chosenSection,
    chosenVolume,
    cached = { ref -> cachedSectionEntries(source, ref.seriesId, checkNotNull(ref.sectionId))?.let { SectionWalk(this, source, ref, it.items, it.nextCursor) } },
    progressOf = { seriesProgress(source, it) },
    shelfOf = { s, series, volume -> seriesShelf(s, source, series, volume, selectable) },
)
