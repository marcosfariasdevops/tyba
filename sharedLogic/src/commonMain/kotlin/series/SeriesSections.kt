package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkListing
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
import kotlinx.coroutines.flow.combine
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
    /** Typed cause of [error] while in memory; cleared on success and retry. */
    public val errorCause: Throwable? = null,
    internal val continuationFailed: Boolean = false,
) {
    public val items: List<PlayItem> = walk.items.map { it.toPlayItem(walk.source) }.distinctBy { it.itemId }

    /** When each loaded entry was published, by id. */
    public val publishedAt: Map<String, Long?> by lazy { walk.items.associate { it.id to it.publishedAtMillis } }

    /** The pictures the entries have, each once. */
    public val thumbnails: Set<String> by lazy { items.mapNotNullTo(HashSet()) { it.thumbnail } }

    public val next: String? get() = walk.cursor.takeIf { error == null }

    /** Pages are left, also after the last one asked for failed, which stops [next]; [SeriesSections.rest] goes on from here. */
    public val partial: Boolean get() = walk.cursor != null && (error == null || continuationFailed)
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
    /** The sections whose pages left are all being loaded ([SeriesSections.rest]). */
    val loadingRest: Set<String> = emptySet(),
    /** History of every loaded entry and of the one to continue ([SeriesSections.follow]), by item id; empty for a shelved series (its shelf has its own). */
    val progress: Map<String, HistoryEntry> = emptyMap(),
    /** The shelf (docs/library.md) once a shelved series is known; null for any other series. */
    val shelf: SeriesShelf? = null,
    /** The work of several sources whose entries [shelf] has; null for the entries of the series alone. */
    val work: WorkListing? = null,
)

/** A series page's sections, pages and shelf. Not thread-safe: call from one dispatcher (the UI's). */
@OptIn(ExperimentalCoroutinesApi::class)
public class SeriesSections internal constructor(
    scope: CoroutineScope,
    private val entries: SeriesRepository,
    private val source: String,
    chosenSection: String?,
    chosenVolume: String?,
    private val cached: suspend (EntryRef) -> SectionWalk?,
    private val load: suspend (SectionWalk) -> SectionWalk = { it.load() },
    private val next: suspend (SectionWalk) -> SectionWalk = { it.more() },
    progressOf: (List<String>) -> Flow<Map<String, HistoryEntry>>,
    /** The shelf of a series over the repository that has its entries, with the volume chosen before. */
    private val shelfOf: (CoroutineScope, SeriesRepository, Series, String?) -> SeriesShelf,
) {
    private val job = SupervisorJob(scope.coroutineContext[Job])
    private val own = CoroutineScope(scope.coroutineContext + job)
    private val mutable = MutableStateFlow(SeriesSectionsState(chosenSection = chosenSection, chosenVolume = chosenVolume))
    private val continued = MutableStateFlow<String?>(null)
    private var generation = 0
    private val inFlight = mutableMapOf<String, Deferred<Unit>>()
    private val paging = mutableMapOf<String, Paging>()

    /** The [job] that asks for the page after [page], begun in reload [generation]. */
    private class Paging(val page: SectionPage, val generation: Int, val job: Job)

    private var shelfScope: CoroutineScope? = null
    private var shelfSeries: Series? = null
    private var shelfWork: WorkListing? = null

    /** What to draw. */
    public val state: StateFlow<SeriesSectionsState> = mutable.asStateFlow()

    init {
        own.launch {
            combine(mutable, continued) { s, id -> if (s.shelved) emptyList() else (s.sections.flatMap { sec -> s.pages[sec.id]?.items.orEmpty() }.map { it.itemId } + listOfNotNull(id)).distinct() }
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

    /**
     * The series is known (or was fetched again): loads what the page shows, or hands a shelved series to its shelf. With a [work] the shelf has the entries of all its
     * sources, by the ids and sections of [WorkListing.series], and [series] is that one.
     */
    public fun show(series: Series?, work: WorkListing? = null) {
        if (series == null) return
        val shelved = series.type.shelved
        val before = mutable.value.series
        // why: entries are asked for with the header's languages and rating, so a header that changes them (the stored one, then the source's) asks again
        if (before != null && (before.languages != series.languages || before.contentRating != series.contentRating)) {
            generation++
            inFlight.values.toList().forEach { it.cancel() }
            inFlight.clear()
        }
        publish { it.copy(series = series, shelved = shelved, sections = series.sections) }
        if (shelved) {
            if (mutable.value.shelf == null || series.readByShelf() != shelfSeries?.readByShelf() || work != shelfWork) startShelf(series, work)
        } else {
            dropShelf()
            fetchShown()
        }
    }

    // why: a new shelf drops the selection and asks again, which a new description or poster is no reason for
    private fun Series.readByShelf(): List<Any?> = listOf(id, title, type, sections, languages, contentRating)

    // why: the shelf's collectors end with the shelf, not only with the page, so a changed series does not leave the old one running
    private fun startShelf(series: Series, work: WorkListing?) {
        shelfScope?.cancel()
        val shelfScope = CoroutineScope(own.coroutineContext + SupervisorJob(job))
        this.shelfScope = shelfScope
        shelfSeries = series
        shelfWork = work
        val shelf = shelfOf(shelfScope, work?.over(entries) ?: entries, series, mutable.value.chosenVolume)
        // why: a work's listing replaces the shelf while the page is in use, and draws the old one until the next frame. A pick is kept at once, or the new
        // shelf is made without it, and one that lands on a replaced shelf goes to the one that took its place
        shelf.onOpen = { id ->
            publish { it.copy(chosenVolume = id) }
            mutable.value.shelf?.takeIf { it !== shelf }?.open(id)
        }
        publish { it.copy(shelf = shelf, work = work) }
        shelfScope.launch {
            shelf.state.map { it.chosen }.distinctUntilChanged().collect { c -> if (c != null) publish { it.copy(chosenVolume = c) } }
        }
    }

    private fun dropShelf() {
        shelfScope?.cancel()
        shelfScope = null
        shelfSeries = null
        shelfWork = null
        if (mutable.value.shelf != null) publish { it.copy(shelf = null, work = null) }
    }

    // why: with nothing to continue, Play starts the first section, which may not be the one on screen
    private fun fetchShown() {
        val s = mutable.value
        val series = s.series ?: return
        listOfNotNull(s.section, s.sections.firstOrNull()).distinctBy { it.id }.forEach { begin(series, it) }
    }

    /** Retries loading the failed part of section [sectionId]: its failed first page, or its failed continuation from the same cursor. */
    public fun retry(sectionId: String) {
        val s = mutable.value
        if (s.shelved) return
        val series = s.series ?: return
        val section = series.sections.firstOrNull { it.id == sectionId } ?: return
        if (inFlight[sectionId] != null) return
        val cur = s.pages[sectionId]
        if (cur != null && cur.continuationFailed) {
            val cleared = SectionPage(cur.walk, cur.generation)
            publish { it.copy(pages = it.pages + (sectionId to cleared)) }
            fetchMore(sectionId, cleared)
            return
        }
        cur?.let { page ->
            publish { state -> state.copy(pages = state.pages + (sectionId to SectionPage(page.walk, page.generation))) }
        }
        begin(series, section, retry = true)
    }

    /** Reads the history of [itemId] too, the entry the page continues with: its section may not be loaded yet. */
    public fun follow(itemId: String?) {
        continued.value = itemId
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
    private fun begin(series: Series, section: Section, retry: Boolean = false): Deferred<Unit>? {
        if (!retry && mutable.value.pages[section.id]?.generation == generation) return null
        inFlight[section.id]?.let { return it }
        val generation = generation
        val run = own.async(start = CoroutineStart.LAZY) {
            val empty = SectionWalk(entries, source, EntryRef(series.id, series.title, section.id, section.number), series = series)
            if (mutable.value.pages[section.id] == null) cached(empty.ref)?.let { putPage(section.id, SectionPage(it)) }
            val page = runCatchingExceptions {
                SectionPage(load(empty), generation)
            }.getOrElse { e ->
                SectionPage(mutable.value.pages[section.id]?.walk ?: empty, generation, e.errorText(), e)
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
        if (cur.error != null) return
        fetchMore(sectionId, cur)
    }

    /**
     * Loads the pages section [sectionId] has left, one after another, for a search or an order over all of it. A failure stops it, keeps what was loaded
     * and sets its error; another call goes on from there. One call loads at most [WALK_TO_END_MAX_PAGES] pages, so a source that never ends does not hold the page.
     */
    public fun rest(sectionId: String): Unit = rest(sectionId, WALK_TO_END_MAX_PAGES)

    /** [rest] with a smaller cap, for tests. */
    internal fun rest(sectionId: String, maxPages: Int) {
        val cur = mutable.value.pages[sectionId] ?: return
        if (!cur.partial || sectionId in mutable.value.loadingRest) return
        publish { it.copy(loadingRest = it.loadingRest + sectionId) }
        if (cur.continuationFailed) putPage(sectionId, SectionPage(cur.walk, cur.generation))
        own.launch {
            try {
                var page = pending(sectionId)
                var pages = 0
                while (page != null && pages++ < maxPages) {
                    fetchMore(sectionId, page).join()
                    // why: a page a refresh replaced, or one that did not land, must not be asked for again and again
                    page = pending(sectionId)?.takeIf { it !== page }
                }
            } finally {
                publish { it.copy(loadingRest = it.loadingRest - sectionId) }
            }
        }
    }

    private fun pending(sectionId: String): SectionPage? = mutable.value.pages[sectionId]?.takeIf { it.next != null }

    // why: a pending page belongs to this page and reload generation; a refresh or replacement must win
    private fun fetchMore(sectionId: String, cur: SectionPage): Job {
        val requestGeneration = generation
        paging[sectionId]?.let {
            if (it.page === cur && it.generation == requestGeneration) return it.job
            it.job.cancel()
        }
        val run = own.launch(start = CoroutineStart.LAZY) {
            val page = runCatchingExceptions {
                SectionPage(next(cur.walk), cur.generation)
            }.getOrElse { e ->
                SectionPage(cur.walk, cur.generation, e.errorText(), e, continuationFailed = true)
            }
            val current = mutable.value.pages[sectionId]
            if (current === cur && generation == requestGeneration) putPage(sectionId, page)
        }
        paging[sectionId] = Paging(cur, requestGeneration, run)
        run.invokeOnCompletion { if (paging[sectionId]?.job === run) paging.remove(sectionId) }
        run.start()
        return run
    }

    /** Fetches the open section again (a shelved series: its shelf); returns once that answered. */
    public suspend fun reload() {
        generation++
        val s = mutable.value
        val series = s.series ?: return
        // why: a person asked, so a chapter added in the middle must not wait for the pages kept to run out (docs/library.md)
        entries.forgetPages(source, series.id)
        if (s.shelved) {
            s.shelf?.reload()
            return
        }
        s.section?.let { begin(series, it)?.await() }
    }

    /** Ends the shelf and every fetch. */
    public fun close() {
        job.cancel()
    }
}
