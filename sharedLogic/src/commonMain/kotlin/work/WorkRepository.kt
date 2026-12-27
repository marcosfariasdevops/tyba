package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlacedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.linkRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.withEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What a page shows of works with several sources (ADR 0030): a work and its merged entries, what a source would bring to it, and which works
 * look like the same one or like another format of it. It joins nothing by itself: [WorkSourceRepository] does, when the user says so.
 */
public interface WorkRepository {
    /** The work that [key] is a source of; null while the app has nothing of it: neither saved, followed, joined nor in a media link. */
    public fun work(key: WorkKey): Flow<Work?>

    /**
     * The entries of the work that [key] is a source of, those of the sources read so far. Each source is read to its end once per collection, and a
     * new order or an entry placed by hand reads none again. Each value of [retries] reads those that failed
     * again, whose kept entries stay until the answer. Never throws for a source.
     */
    public fun entries(key: WorkKey, retries: Flow<*> = emptyFlow<Unit>()): Flow<WorkEntries>

    /** The entries the work of [home] would have with [source] added, before [WorkSourceRepository.addSource]; it writes nothing. */
    public suspend fun preview(home: WorkKey, source: WorkKey): SourcePreview

    /** Every two works that look like the same one, those with the strongest evidence first, then by title. */
    public fun suggestions(): Flow<List<WorkSuggestion>>

    /** The [suggestions] of the work of [series], which need not be saved yet. */
    public fun suggestions(series: WorkSourceInfo): Flow<List<WorkSuggestion>>

    /** The works that look like the work of [series] in another format, those of a media link with it first, then by title. */
    public fun related(series: WorkSourceInfo): Flow<List<Work>>

    /** Never suggests the works of [suggestions] as one again, here and on every synced device. */
    public suspend fun keepSeparate(suggestions: Collection<WorkSuggestion>)

    /** The pairs that would be [suggestions] had the user not kept them separate, in the same order. */
    public fun keptSeparate(): Flow<List<WorkSuggestion>>

    /** Takes back [keepSeparate] for [suggestions], here and on every synced device. */
    public suspend fun suggestAgain(suggestions: Collection<WorkSuggestion>)
}

private const val SEPARATE_PREFIX = "work.separate."

/** That the user keeps two series apart, by their [linkPairKey][io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.linkPairKey]. */
// why: a settings row for each pair, so two devices that keep two pairs apart keep both answers
internal fun separatePref(pair: String): Pref<Boolean> = boolPref(SEPARATE_PREFIX + pair, PrefScope.SYNCED, false)

/** [WorkRepository] over the tables of [db], the lists the sources give ([series]) and the media links. */
internal class RoomWorkRepository(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val series: SeriesRepository,
    private val mediaLinks: MediaLinkRepository,
    private val copies: Copies,
    /** [io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
) : WorkRepository {
    override fun work(key: WorkKey): Flow<Work?> = read { pool -> pool.find(key)?.typed() }

    override fun entries(key: WorkKey, retries: Flow<*>): Flow<WorkEntries> = channelFlow {
        val listed = MutableStateFlow<Map<WorkKey, Listed>>(emptyMap())
        val sources = db.workSources().observe(key.source, key.seriesId).map { rows -> rows.map { WorkKey(it.source, it.seriesId) }.ifEmpty { listOf(key) } }.distinctUntilChanged()
        fun list(source: WorkKey) = launch {
            val answer = listing(source)
            listed.update { it + (source to answer) }
        }
        launch {
            val started = HashSet<WorkKey>()
            sources.collect { now -> now.filter(started::add).forEach(::list) }
        }
        launch {
            val again = HashMap<WorkKey, Job>()
            retries.collect {
                // why: what is kept of a source stays listed until its answer, and one asked again already is not asked twice
                listed.value.filterValues { it.error != null }.keys.filter { again[it]?.isActive != true }.forEach { again[it] = list(it) }
            }
        }
        combine(sources, listed, db.entryPlaces().observeAll()) { now, lists, places -> workEntries(now, lists, places.byEntry()) }.distinctUntilChanged().collect { send(it) }
    }.flowOn(defaultDispatcher)

    override suspend fun preview(home: WorkKey, source: WorkKey): SourcePreview = withContext(defaultDispatcher) {
        val sources = db.workSources().list(home.source, home.seriesId).map { WorkKey(it.source, it.seriesId) }.ifEmpty { listOf(home) } - source + source
        val listed = coroutineScope { sources.map { async { it to listing(it) } }.awaitAll() }.toMap()
        SourcePreview(source, workEntries(sources, listed, db.entryPlaces().listAll().byEntry()))
    }

    private fun List<PlacedEntry>.byEntry() = associate { EntryKey(it.source, it.itemId) to EntryPlace(it.section, it.number) }

    /** What [key] lists, to its end; when it cannot be read, what was kept of it. */
    private suspend fun listing(key: WorkKey): Listed {
        val info = series.info(key.source, key.seriesId)
        val sections = info.series.sections
        return runCatchingExceptions { Listed(series.allChapters(key.source, info.series).numberedBy(sections), info.error, sections) }
            .getOrElse { e -> Listed(runCatchingExceptions { kept(key, info.series) }.getOrDefault(emptyList()).numberedBy(sections), e.errorText(), sections) }
    }

    // why: a source may number its sections and not say it again in each entry, and two seasons would then match on the entry's number alone
    private fun List<Item>.numberedBy(sections: List<Section>): List<Item> {
        val numbers = sections.associate { it.id to it.number }
        return map { item ->
            val entry = item.entry
            val number = entry?.sectionId?.let(numbers::get)
            if (entry == null || entry.section != null || number == null) item else item.copy(entry = entry.copy(section = number))
        }
    }

    private suspend fun kept(key: WorkKey, series: Series): List<Item> = series.sections.flatMap { section ->
        val ref = EntryRef(key.seriesId, series.title, section.id, section.number)
        this.series.cachedSectionEntries(key.source, key.seriesId, section.id, series)?.items.orEmpty().map { it.withEntry(ref) }
    }

    override fun suggestions(): Flow<List<WorkSuggestion>> = read(comparedOnly = true) { pool -> pool.alike().suggestions() }

    override fun keptSeparate(): Flow<List<WorkSuggestion>> = read(comparedOnly = true) { pool -> pool.alike(kept = true).suggestions() }

    override fun suggestions(series: WorkSourceInfo): Flow<List<WorkSuggestion>> = read(series) { pool -> pool.alike(series.key).suggestions() }

    override fun related(series: WorkSourceInfo): Flow<List<Work>> = read(series) { pool ->
        pool.alike(series.key).typed().filter { it.related }.sortedWith(compareBy({ WorkEvidence.MEDIA_LINK !in it.evidence }, { it.b.title.lowercase() })).map { it.b }
    }

    private suspend fun List<Alike>.suggestions(): List<WorkSuggestion> = typed().mapNotNull { it.suggestion() }.sortedWith(compareBy({ it.evidence.min() }, { it.into.title.lowercase() }))

    // why: read only for the works that look like another, since a follow alone has its type in its entries
    private suspend fun List<Alike>.typed(): List<Alike> {
        val works = flatMap { listOf(it.a, it.b) }.distinct().associateWith { it.typed() }
        return map { Alike(works.getValue(it.a), works.getValue(it.b), it.evidence) }
    }

    private suspend fun Work.typed(): Work = if (type != null) this else copy(type = sources.firstNotNullOfOrNull { mediaLinks.seriesTypeOf(it.key.member) })

    override suspend fun keepSeparate(suggestions: Collection<WorkSuggestion>): Unit = prefs.atOnce {
        for (pair in suggestions.flatMap { separateKeys(it.into, it.other) }.distinct()) prefs.set(separatePref(pair), true)
    }

    override suspend fun suggestAgain(suggestions: Collection<WorkSuggestion>): Unit = prefs.atOnce {
        val pairs = suggestions.flatMapTo(HashSet()) { separateKeys(it.into, it.other) }
        for (pair in pairs) prefs.set(separatePref(pair), false)
        val dismissed = prefs.prefValue(DismissedLinksPref)
        if (dismissed.any { it in pairs }) prefs.set(DismissedLinksPref, dismissed - pairs)
    }

    /**
     * [answer] over the works as they are now, with the one of [series] among them. [comparedOnly]: a saved work is read again only when what
     * tells two works apart or orders them changes, so its progress and status may be old in the answer.
     */
    private fun <T> read(series: WorkSourceInfo? = null, comparedOnly: Boolean = false, answer: suspend (WorkPool) -> T): Flow<T> {
        // why: a refresh round stamps every follow it checks, and nothing of that is shown here
        val follows = db.subscriptions().observe().map { all -> all.filter { it.kind == SubscriptionKind.SERIES }.map { Subscription(it.source, it.creatorId, it.name, url = it.url, avatar = it.avatar, kind = it.kind) } }.distinctUntilChanged()
        val tracked = db.tracked().observe().let { rows -> if (comparedOnly) rows.distinctUntilChangedBy { all -> all.mapTo(HashSet()) { it.compared() } } else rows }
        val works = combine(tracked, follows, db.workSources().observeAll(), db.linkRows()) { tracked, subscriptions, joined, (links, members) ->
            val linked = mediaLinks(links, members, subscriptions)
            worksOf(tracked, subscriptions, joined, linked) to linked
        }
        val separate = combine(db.settings().observePrefix(SEPARATE_PREFIX), prefs.pref(DismissedLinksPref)) { rows, dismissed -> rows.mapTo(HashSet()) { it.key.removePrefix(SEPARATE_PREFIX) } + dismissed }
        // why: the first entries of a follow come after it and tell its type. Conflated and never cancelled, so changes that keep coming cannot take an answer away
        return combine(works, db.externalIds().observeSeries().distinctUntilChanged(), separate.distinctUntilChanged(), copies.feedChanges()) { (all, links), ids, apart, _ ->
            WorkPool(all.with(series), links, ids, apart)
        }.conflate().map { answer(it) }.distinctUntilChanged().flowOn(defaultDispatcher)
    }

    private fun TrackedWork.compared() = listOf(source, seriesId, type, title, url, poster, addedAtMillis)

    private fun List<Work>.with(series: WorkSourceInfo?): List<Work> {
        if (series == null) return this
        val held = firstOrNull { it.has(series.key) } ?: return this + series.run { Work(key, listOf(WorkMember(key, name, url, poster)), type, null) }
        return if (held.type != null) this else map { if (it == held) it.copy(type = series.type) else it }
    }
}
