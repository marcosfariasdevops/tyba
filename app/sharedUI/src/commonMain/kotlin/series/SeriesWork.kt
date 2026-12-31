package io.gitlab.marcosfariasdev.tyba.sharedui.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.shelved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourcePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.Work
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSuggestion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The key of the source this row is. */
internal val WorkSource.key: WorkKey get() = WorkKey(source, seriesId)

/**
 * The work the page's series is of (ADR 0030). [sources] are its several ones, the preferred first, empty for a work of one and null until that is known. The
 * [entries] of all of them come merged in [listing], for a type whose sections are a shelf; [refreshing] while they are read again. [related] are the same work in other formats.
 */
internal data class SeriesWork(
    val sources: List<WorkSource>? = null,
    val merges: Boolean = false,
    val entries: WorkEntries? = null,
    val listing: WorkListing? = null,
    val refreshing: Boolean = false,
    val related: List<RelatedWork> = emptyList(),
) {
    /** The page can list entries: it knows whose they are, and has some of them or all there are. */
    val ready: Boolean get() = sources != null && (!merges || listing != null)

    /** Why there are no entries at all: every source failed, and nothing was kept of any. */
    val error: String? get() = entries?.takeIf { it.rows.isEmpty() && !it.loading }?.listings?.takeIf { all -> all.all { it.error != null } }?.firstNotNullOfOrNull { it.error }
}

/** The [saved] work that looks like the one the page is [adding] to the library, for the user to say whether they are one; [rating] is what is known of the saved one. */
internal data class SameWork(val suggestion: WorkSuggestion, val saved: Work, val adding: Work, val rating: ContentRating?)

/** A [work] in another format and the age [rating] known of it, which the content gate reads; null when nothing saved tells it. */
internal data class RelatedWork(val work: Work, val rating: ContentRating?)

/** What of a work's entries is shown while they are read again: the last whole answer, or the most there was before one. */
private data class Shown(val entries: WorkEntries? = null, val refreshing: Boolean = false) {
    fun with(next: WorkEntries) = if (next.loading && entries != null && (!entries.loading || entries.rows.size > next.rows.size)) copy(refreshing = true) else Shown(next)
}

/**
 * The sources of the work of [key] for its page, and what the page does with them: its entries are read again on each of [reloads], and [series] is what
 * the page's own source says of it. [ratings] are the age ratings known of the saved works. Whatever acts on an entry of the page goes through [play] and [entries], which know which source each is of.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SeriesSources(
    private val key: WorkKey,
    private val works: WorkRepository,
    private val sources: WorkSourceRepository,
    private val repository: SeriesRepository,
    private val inbox: InboxRepository,
    series: Flow<Series?>,
    reloads: Flow<Int>,
    ratings: Flow<Map<SubKey, ContentRating>>,
    private val scope: CoroutineScope,
    started: SharingStarted,
    dispatcher: CoroutineDispatcher,
) {
    private val retries = MutableStateFlow(0)

    // why: these flows stop a while after the page is left and start over on return, while its rows still have the ids of the last listing. An entry marked then,
    // with the series or the listing gone, would be stored under an id that no source has
    private val lastSeries = MutableStateFlow<Series?>(null)
    private val held = MutableStateFlow(Shown())
    private val known = series.map { now -> lastSeries.updateAndGet { now ?: it } }.distinctUntilChanged()
    private val joined: Flow<List<WorkSource>> = sources.sources(key).map { all -> all.takeIf { it.size > 1 }.orEmpty() }.distinctUntilChanged()
    private val merges: Flow<Boolean> = combine(joined, known) { all, s -> all.isNotEmpty() && s?.type?.shelved == true }.distinctUntilChanged()

    // why: the entries on the page stay while the sources are read again, since a reload would empty it otherwise
    private val shown: Flow<Shown> = merges.flatMapLatest { on ->
        if (on) {
            reloads.flatMapLatest { works.entries(key, retries.drop(1)) }.map { next -> held.updateAndGet { it.with(next) } }.onStart { emit(held.value) }
        } else {
            flowOf(Shown()).onStart { held.value = Shown() }
        }
    }

    // why: the ratings come again on each history write, and the same related works must not build the listing again
    private val related: Flow<List<RelatedWork>> = known.map { it?.let(::infoOf) }.distinctUntilChanged().flatMapLatest { info ->
        if (info == null) flowOf(emptyList()) else combine(works.related(info), ratings) { all, rated -> all.map { RelatedWork(it, rated[SubKey(it.home.source, it.home.seriesId)]) } }.distinctUntilChanged()
    }

    val state: StateFlow<SeriesWork> = combine(joined, merges, shown, known, related.onStart { emit(emptyList()) }) { all, on, now, s, alike ->
        val entries = now.entries.takeIf { on }
        val listing = if (entries == null || s == null || (entries.loading && entries.rows.isEmpty())) null else withContext(dispatcher) { WorkListing(entries, s) }
        SeriesWork(all, on, entries, listing, now.refreshing, alike)
    }.stateIn(scope, started, SeriesWork())

    /** The saved work that most looks like the page's; null without one, and for a page or a work whose entries would not merge. */
    val same: Flow<WorkSuggestion?> = known.filterNotNull().map(::infoOf).distinctUntilChanged().flatMapLatest { info ->
        if (info.type.shelved && key.source != LOCAL_SOURCE) works.suggestions(info).map { all -> all.firstOrNull { savedOf(it).joinable } } else flowOf(null)
    }

    private val Work.joinable: Boolean get() = saved != null && sources.none { it.key.source == LOCAL_SOURCE }

    private val listing: Flow<WorkListing?> = state.map { it.listing }.distinctUntilChanged()

    /** What to carry on with, over every source. */
    val continuing: Flow<SeriesContinue?> = listing.flatMapLatest { work ->
        work?.over(repository)?.seriesContinue(key.source, key.seriesId)?.map { next -> next?.run { copy(item = work.play(item.itemId) ?: item) } } ?: repository.seriesContinue(key.source, key.seriesId)
    }

    /** The entries waiting in the Inbox from any of the sources, by the ids the page lists them under. */
    // why: an entry stops being new once it is opened or cleared from the Inbox, whatever its progress says (docs/library.md)
    val pending: Flow<Set<String>> = joined.flatMapLatest { all ->
        val keys = all.map { it.key }.ifEmpty { listOf(key) }
        combine(keys.map { k -> inbox.entries(InboxGroupKey.Series(k)).map { events -> events.map { k.source to it.itemId } } }) { it.toList().flatten() }
    }.combine(listing) { waiting, work -> waiting.mapNotNullTo(HashSet()) { (source, id) -> if (work == null) id.takeIf { source == key.source } else work.idOf(source, id) } }

    /** The repository that knows the ids of the page's entries. */
    val entries: SeriesRepository get() = state.value.listing?.over(repository) ?: repository

    /** Entry [item] of the page at its source. */
    fun play(item: Item): PlayItem = state.value.listing?.play(item.id) ?: item.toPlayItem(key.source)

    /** What Continue opens where the page does not know it. Source errors propagate. */
    suspend fun entryToContinue(): PlayItem? = entries.entryToContinue(key.source, key.seriesId)?.let { state.value.listing?.play(it.itemId) ?: it }

    /** The work as the page's own source has it, to add another source to. */
    fun infoOf(series: Series): WorkSourceInfo = WorkSourceInfo(key, series.title, series.url, series.poster, series.type)

    /** Makes [source] one more source of the work of [series], after its others, with its entries at the [places] given by their ids, or back where it says for null. */
    fun add(series: Series, source: WorkSourceInfo, places: Map<String, EntryPlace?> = emptyMap()) {
        scope.launch { if (sources.addSource(infoOf(series), source)) places.forEach { (id, at) -> put(source.key, id, at) } }
    }

    /** Puts the entry [itemId] of [source] at [place] in the work, or back where its source says for null. */
    fun place(source: WorkKey, itemId: String, place: EntryPlace?) {
        scope.launch { put(source, itemId, place) }
    }

    private suspend fun put(source: WorkKey, itemId: String, place: EntryPlace?) {
        val entry = EntryKey(source.source, itemId)
        if (place == null) sources.clearPlace(entry) else sources.placeEntry(entry, source.seriesId, place)
    }

    private fun savedOf(suggestion: WorkSuggestion): Work = with(suggestion) { if (into.sources.any { it.key == key }) other else into }

    /** [suggestion] of the page's work as a question, with the age [ratings] known of the saved works. */
    fun question(suggestion: WorkSuggestion, ratings: Map<SubKey, ContentRating>): SameWork {
        val saved = savedOf(suggestion)
        return SameWork(suggestion, saved, if (saved == suggestion.into) suggestion.other else suggestion.into, ratings[SubKey(saved.home.source, saved.home.seriesId)])
    }

    /** Makes the two works of [suggestion] one. */
    suspend fun join(suggestion: WorkSuggestion) {
        val into = suggestion.into.info ?: return
        sources.join(into, suggestion.other.info ?: return)
    }

    /** Never asks about the two works of [suggestion] again. */
    suspend fun keepSeparate(suggestion: WorkSuggestion) = works.keepSeparate(listOf(suggestion))

    /** Reads the sources that failed again. */
    fun retry() = retries.update { it + 1 }

    /** Puts the sources in [order], the first being the preferred one. */
    fun reorder(order: List<WorkKey>) {
        scope.launch { sources.reorder(key, order) }
    }

    /** Makes [source] the one an entry opens from when it has it. */
    fun prefer(source: WorkKey) = reorder(listOf(source) + state.value.sources.orEmpty().map { it.key }.filter { it != source })

    fun remove(source: WorkKey) {
        scope.launch { sources.removeSource(key, source) }
    }

    /** How the entries of [source] match those of the others. */
    suspend fun preview(source: WorkKey): SourcePreview = works.preview(key, source)
}
