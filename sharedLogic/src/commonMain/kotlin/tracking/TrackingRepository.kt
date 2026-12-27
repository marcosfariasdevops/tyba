package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.LastOpened
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.work
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.Trackers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone

/**
 * Tracking (docs/library.md): the works saved in the library with their statuses, scores and tags, the first-run seeding from history, and the links
 * of a work to the external trackers (AniList, MyAnimeList) with the search that finds them. Saving a work never follows it, and following never saves it.
 */
public interface TrackingRepository {
    /** Every tracked work, last updated first. */
    public fun works(): Flow<List<TrackedWork>>

    /** The collection: every saved work with what its source and history tell of it, and what to continue. */
    public fun savedWorks(): Flow<SavedWorks>

    /** The tracked work of [source]/[seriesId], null while it is not tracked. */
    public fun work(source: String, seriesId: String): Flow<TrackedWork?>

    /** A new row for [series], not stored: the series page's dialog edits it before [save]. */
    public fun newWork(source: String, series: Series): TrackedWork

    /** Stores the user's edit, with the progress counted from history and the update time set. */
    public suspend fun save(row: TrackedWork)

    /**
     * Puts the film [item] in the library (docs/library.md), with the status, progress and dates history has of it. One that is there keeps what the user set on it.
     * Nothing else saves a film, since nothing tells one from any other video.
     */
    public suspend fun saveFilm(item: PlayItem)

    /** What plays the film [work], from history or from its own row; null for any other work. */
    public suspend fun filmItem(work: TrackedWork): PlayItem?

    /** Moves a tracked work to [status] from a list's menu, with the dates [withStatus] sets. */
    public suspend fun setStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone = systemTimeZone())

    /** Drops the tracked row of [source]/[seriesId] with its imported progress and tracker records, and what is kept of a film. */
    public suspend fun untrack(source: String, seriesId: String)

    /** Renames tag [from], the list of that name, on every work that has it; a work that has [to] already keeps it once. Its mark moves with it. */
    public suspend fun renameTag(from: String, to: String)

    /** Takes tag [name], the list of that name, off every work, with its mark. */
    public suspend fun deleteTag(name: String)

    /** What is kept of the user's lists besides their works, by name (docs/library.md); the lists that are only names on works have none. */
    public fun listMarks(): Flow<Map<String, ListMark>>

    /** The names of the user's lists, those with no work in them too, each once and sorted ignoring case. */
    public fun listNames(): Flow<List<String>>

    /** Makes an empty list called [name] and returns the name it has: the spelling of the list that is there already when the two differ only by case. */
    public suspend fun createList(name: String): String

    /** Puts [work] in [list] or takes it out, on the row stored now, so an older copy of it changes nothing else. A work not saved yet is saved as it is given. */
    public suspend fun setInList(work: TrackedWork, list: String, inList: Boolean)

    /** Pins the list called [name] over the others, or lets it go. */
    public suspend fun pinList(name: String, pinned: Boolean)

    /** The ids of the saved views that are pinned as lists by rules (docs/library.md). */
    public fun pinnedRules(): Flow<Set<String>>

    /** Pins the list by rules that the saved view [viewId] is over the others, or lets it go. */
    public suspend fun pinRules(viewId: String, pinned: Boolean)

    /**
     * Once per device (docs/library.md): series with finished episodes become In progress (Completed when every entry of an ended series is finished),
     * started on their earliest watch. Rows already tracked stay as they are.
     */
    public suspend fun seedOnce(zone: TimeZone = systemTimeZone())

    /** At every start: copies a stored user-wide score scale from before #250 onto every type without its own, then deletes it. Does nothing without the old row. */
    public suspend fun seedScoreScales()

    /** Searches [service] for [query] (ADR 0006: only when the user asks, with the text they confirmed); [comic] picks manga over anime. */
    public suspend fun searchTracker(service: TrackerService, query: String, comic: Boolean): List<TrackerMatch>

    /** Links [work], a series, to [id] on [service], as the user's confirmed choice; the push (ADR 0005) sends it. */
    public suspend fun link(work: TrackedWork, service: TrackerService, id: String)

    /** Removes the link of [work] to [service]. */
    public suspend fun unlink(work: TrackedWork, service: TrackerService)

    /** The tracker ids [source]/[seriesId] is linked to, by service. */
    public fun links(source: String, seriesId: String): Flow<Map<TrackerService, String>>

    /** [localKey]'s external ids, by scheme. */
    public fun externalIds(localKey: String): Flow<List<ExternalId>>

    /** The user's id for [localKey] in [scheme]: confirmed, replacing any row of that scheme; never overwritten by an automatic one. */
    public suspend fun setExternalId(localKey: String, scheme: String, id: String)

    /** Removes [localKey]'s id in [scheme]. */
    public suspend fun removeExternalId(localKey: String, scheme: String)

    /**
     * Brings the one series [items] belong to in step after their history rows changed: progress recounted, status moved (docs/library.md). [finishedNow]: they
     * just became finished. A film does so for its own row where it is saved. No-op for anything else.
     */
    public suspend fun trackAfterHistory(items: List<PlayItem>, finishedNow: Boolean, zone: TimeZone = systemTimeZone())

    /** Recounts a tracked work's progress after an episode left history; its status stays. */
    public suspend fun recountTracked(source: String, seriesId: String)
}

/**
 * [TrackingRepository] over the Room tracked, external id and tracker record tables of [db], with the history and watch sessions
 * it seeds from; [sourceCalls] and [torrents] read the stored series, [trackers] searches the trackers.
 */
internal class RoomTrackingRepository(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val sourceCalls: SourceCalls,
    private val torrents: AddedTorrents,
    private val trackers: Trackers,
    /** [Clock]. */
    private val clock: () -> Long,
    /** [DefaultDispatcher], for decoding the cached series and putting the collection together. */
    private val defaultDispatcher: CoroutineDispatcher,
) : TrackingRepository {

    override fun works(): Flow<List<TrackedWork>> = db.tracked().observe()

    override fun savedWorks(): Flow<SavedWorks> = combine(works(), savedSeries(), historyRatings(), opened(), prefs.prefRows.filterNotNull().map { rows -> rows.filterKeys(::isFilmFactsKey) }.distinctUntilChanged()) { rows, series, seen, (opened, listening, films), facts ->
        val works = rows.map { w -> series[SubKey(w.source, w.seriesId)]?.totalEntries()?.let { w.copy(total = it) } ?: w }
        SavedWorks(
            works,
            seen + series.mapNotNull { (key, s) -> s.contentRating?.let { key to it } },
            continueItems(works, opened, listening, films),
            opened.mapNotNull { o -> o.entry.entry?.let { SubKey(o.entry.source, it.seriesId) to o.entry } }.toMap() + readingFilms(works, films),
            series.mapValues { (_, s) -> s.genres.ifEmpty { s.tags.map { it.name } } }.filterValues { it.isNotEmpty() },
            localDateOf(clock(), systemTimeZone()),
            filmFacts(works, facts, films),
        )
    }.flowOn(defaultDispatcher)

    private data class Opened(val works: List<LastOpened>, val listening: List<HistoryEntry>, val films: List<HistoryEntry>)

    private fun opened(): Flow<Opened> = combine(db.history().observeLastOpened(), db.history().observeUnsavedListening(), db.history().observeSavedFilms(), ::Opened)

    /** The rows of history of the films begun and not completed, as the entry opened last is of a series. */
    private fun readingFilms(works: List<TrackedWork>, films: List<HistoryEntry>): Map<SubKey, HistoryEntry> {
        val begun = works.filter { it.isFilm && it.status != TrackStatus.PLANNED && it.status != TrackStatus.COMPLETED }.map { SubKey(it.source, it.seriesId) }.toSet()
        return films.associateBy { SubKey(it.source, filmId(it.itemId)) }.filterKeys { it in begun }
    }

    /** What this device knows of a work without asking its source; null when it knows nothing. */
    private suspend fun storedSeries(source: String, seriesId: String): Series? = if (source == TORRENT_SOURCE) torrents.work(seriesId).takeIf { it.sections.isNotEmpty() } else sourceCalls.read(CacheEntry.series(source, seriesId))?.value

    /** The cached series of the saved works; one that no longer decodes counts as absent. */
    private fun savedSeries(): Flow<Map<SubKey, Series>> = db.channelCache().observeSavedSeries().distinctUntilChanged().map { rows ->
        rows.mapNotNull { r -> runCatching { lenientJson.decodeFromString(Series.serializer(), r.json) }.getOrNull()?.let { SubKey(r.source, r.seriesId) to it } }.toMap()
    }.flowOn(defaultDispatcher)

    /** The strictest rating history holds for each saved work. */
    private fun historyRatings(): Flow<Map<SubKey, ContentRating>> = db.history().observeSavedRatings().distinctUntilChanged().map { rows ->
        rows.mapNotNull { r -> r.contentRating?.let { SubKey(r.source, r.seriesId) to it } }.groupBy({ it.first }, { it.second }).mapValues { (_, ratings) -> ratings.max() }
    }

    override fun work(source: String, seriesId: String): Flow<TrackedWork?> = db.tracked().observeOne(source, seriesId)

    override fun newWork(source: String, series: Series): TrackedWork {
        val now = clock()
        return TrackedWork(source, series.id, series.type, series.title, series.url, series.poster, total = series.totalEntries(), ongoing = series.ongoing, addedAtMillis = now, updatedAtMillis = now)
    }

    override suspend fun save(row: TrackedWork) = prefs.atOnce { put(db.tracked().get(row.source, row.seriesId), row) }

    /** Stores [row] in place of [old]; it runs in a transaction. */
    private suspend fun put(old: TrackedWork?, row: TrackedWork) {
        db.tracked().upsert(row.copy(progress = finishedEntries(row.source, row.seriesId), updatedAtMillis = clock()))
        keepEmptied(old?.tagList.orEmpty() - row.tagList.toSet())
    }

    /** How many entries of a work history has as finished; the one entry of a film is the film. */
    private suspend fun finishedEntries(source: String, seriesId: String): Int {
        val film = filmOf(seriesId) ?: return db.tracked().finishedEntries(source, seriesId)
        return if (db.history().get(source, film)?.finished == true) 1 else 0
    }

    override suspend fun saveFilm(item: PlayItem) {
        require(item.isFilm) { "Only a video of no series is a film" }
        prefs.atOnce {
            val id = filmId(item.itemId)
            val seen = db.history().get(item.source, item.itemId)
            // why: the list it is saved from may give no rating where history has one, which would go with the history
            raiseFacts(item.source, item.itemId, item.filmFacts.strictest(seen?.filmFacts))
            if (db.tracked().get(item.source, id) == null) db.tracked().upsert(newFilm(item, id, seen))
        }
    }

    /** A row for the film [item], as far as [seen], its row of history, says it was watched. */
    private fun newFilm(item: PlayItem, id: String, seen: HistoryEntry?): TrackedWork {
        val now = clock()
        val day = seen?.let { localDateOf(it.lastWatchedAtMillis, systemTimeZone()).toString() }
        val row = TrackedWork(item.source, id, item.type, item.title, item.url, item.thumbnail, total = 1, ongoing = false, addedAtMillis = now, updatedAtMillis = now)
        return when {
            seen?.finished == true -> row.copy(status = TrackStatus.COMPLETED, progress = 1, startedOn = day, finishedOn = day)
            seen?.resumes == true -> row.copy(status = TrackStatus.CURRENT, startedOn = day)
            else -> row
        }
    }

    // why: a rating the source drops or lowers later must not bring back what the gate hid, so what is kept only gets stricter
    private suspend fun raiseFacts(source: String, itemId: String, facts: FilmFacts) {
        val pref = filmFactsPref(source, itemId)
        val there = prefs.prefValue(pref)
        val next = facts.strictest(there)
        if (next != there) prefs.set(pref, next)
    }

    override suspend fun filmItem(work: TrackedWork): PlayItem? {
        val itemId = work.filmItemId ?: return null
        val seen = db.history().get(work.source, itemId)?.toPlayItem()
        val facts = prefs.prefValue(filmFactsPref(work.source, itemId)) ?: seen?.filmFacts ?: FilmFacts(ContentRating.PORNOGRAPHIC)
        val item = seen ?: PlayItem(work.source, itemId, work.type, work.title, work.url, facts.creatorId, facts.creatorName, work.poster, origin = ItemOrigin.ROW)
        return item.copy(contentRating = item.filmFacts.strictest(facts).rating)
    }

    // why: a list is a name on its works, and one that lost the last of them is still the user's until they delete it
    private suspend fun keepEmptied(left: List<String>) {
        if (left.isEmpty()) return
        val used = trackTags(db.tracked().list()).toSet()
        for (name in left - used) if (prefs.prefValue(listMarkPref(name)) == null) prefs.set(listMarkPref(name), ListMark(madeAtMillis = clock()))
    }

    override suspend fun setStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone) {
        val row = db.tracked().get(source, seriesId) ?: return
        db.tracked().upsert(row.withStatus(status, today(clock, zone)).copy(updatedAtMillis = clock()))
    }

    override suspend fun untrack(source: String, seriesId: String) {
        prefs.atOnce {
            val lists = db.tracked().get(source, seriesId)?.tagList.orEmpty()
            db.tracked().delete(source, seriesId)
            db.pendingProgress().deleteForWork(source, seriesId)
            db.trackerRecords().deleteForWork(source, seriesId)
            filmOf(seriesId)?.let { prefs.set(filmFactsPref(source, it), null) }
            keepEmptied(lists)
        }
    }

    override suspend fun renameTag(from: String, to: String) {
        val name = tagsText(listOf(to))
        if (name.isEmpty() || name == from) return
        prefs.atOnce {
            retag(from) { tags -> tags.map { if (it == from) name else it } }
            val mark = prefs.prefValue(listMarkPref(from))
            if (mark != null) {
                val there = prefs.prefValue(listMarkPref(name))
                prefs.set(listMarkPref(name), mark.copy(pinned = mark.pinned || there?.pinned == true))
                prefs.set(listMarkPref(from), null)
            }
        }
    }

    override suspend fun deleteTag(name: String) = prefs.atOnce {
        retag(name) { tags -> tags - name }
        prefs.set(listMarkPref(name), null)
    }

    override fun listMarks(): Flow<Map<String, ListMark>> = prefs.prefRows.filterNotNull().map { it.listMarks() }.distinctUntilChanged()

    override fun listNames(): Flow<List<String>> = combine(works(), listMarks()) { works, marks -> (trackTags(works) + marks.keys).distinct().sortedBy { it.lowercase() } }.distinctUntilChanged()

    override suspend fun createList(name: String): String {
        val wanted = tagsText(listOf(name))
        require(wanted.isNotEmpty()) { "A list needs a name" }
        return prefs.atOnce {
            val lists = trackTags(db.tracked().list()) + db.settings().list().associate { it.key to it.value }.listMarks().keys
            lists.firstOrNull { it == wanted } ?: lists.firstOrNull { it.equals(wanted, ignoreCase = true) }
                ?: wanted.also { prefs.set(listMarkPref(it), ListMark(madeAtMillis = clock())) }
        }
    }

    override suspend fun setInList(work: TrackedWork, list: String, inList: Boolean) = prefs.atOnce {
        val stored = db.tracked().get(work.source, work.seriesId)
        val row = stored ?: work.takeIf { inList }
        if (row != null && (list in row.tagList != inList || stored == null)) put(stored, row.withTags(if (inList) row.tagList + list else row.tagList - list))
    }

    override suspend fun pinList(name: String, pinned: Boolean) = prefs.atOnce {
        val mark = prefs.prefValue(listMarkPref(name)) ?: ListMark(madeAtMillis = clock())
        prefs.set(listMarkPref(name), mark.copy(pinned = pinned))
    }

    override fun pinnedRules(): Flow<Set<String>> = prefs.prefRows.filterNotNull().map { it.pinnedViews() }.distinctUntilChanged()

    override suspend fun pinRules(viewId: String, pinned: Boolean) = prefs.set(viewMarkPref(viewId), if (pinned) ListMark(pinned = true, madeAtMillis = clock()) else null)

    /** Changes the tags of every work that has [tag]; it runs in a transaction. */
    private suspend fun retag(tag: String, change: (List<String>) -> List<String>) {
        val now = clock()
        db.tracked().list().filter { tag in it.tagList }.forEach { db.tracked().upsert(it.withTags(change(it.tagList)).copy(updatedAtMillis = now)) }
    }

    override suspend fun seedOnce(zone: TimeZone) {
        if (prefs.prefValue(TrackingSeededPref)) return
        val now = clock()
        val sessions = db.watchSessions().list().groupBy { ItemKey(it.source, it.itemId) }
        val tracked = db.tracked().list().map { SubKey(it.source, it.seriesId) }.toSet()
        fun date(millis: Long) = localDateOf(millis, zone).toString()
        val watched = db.history().list().filter { it.entry != null }.groupBy { SubKey(it.source, checkNotNull(it.entry).seriesId) }
        for ((key, rows) in watched) {
            if (key in tracked || rows.none { it.finished }) continue
            val first = rows.minOf { r -> sessions[ItemKey(r.source, r.itemId)]?.minOf { it.startedAtMillis } ?: r.lastWatchedAtMillis }
            val last = rows.maxOf { it.lastWatchedAtMillis }
            val series = storedSeries(key.source, key.creatorId)
            val ref = checkNotNull(rows.first().entry)
            val fresh = series?.let { newWork(key.source, it) } ?: TrackedWork(key.source, key.creatorId, rows.first().type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
            val progress = rows.count { it.finished }
            val total = fresh.total
            val done = fresh.ongoing == false && total != null && progress >= total
            db.tracked().upsert(
                fresh.copy(
                    status = if (done) TrackStatus.COMPLETED else TrackStatus.CURRENT,
                    progress = progress,
                    startedOn = date(first),
                    finishedOn = if (done) date(last) else null,
                    addedAtMillis = now,
                    updatedAtMillis = now,
                ),
            )
        }
        prefs.set(TrackingSeededPref, true)
    }

    override suspend fun seedScoreScales() {
        val raw = db.settings().get(LegacyScoreScalePref.key) ?: return
        val legacy = LegacyScoreScalePref.decode(raw)
        if (legacy != null) {
            for (t in ScoreScaleTypes) if (db.settings().get(scoreScalePref(t).key) == null) prefs.set(scoreScalePref(t), legacy)
        }
        db.settings().delete(LegacyScoreScalePref.key)
    }

    override suspend fun searchTracker(service: TrackerService, query: String, comic: Boolean): List<TrackerMatch> {
        val account = checkNotNull(prefs.prefValue(trackerAccountPref(service))) { "Not signed in to $service" }
        return trackers[service].search(account, query, comic)
    }

    override suspend fun link(work: TrackedWork, service: TrackerService, id: String) {
        require(!work.isFilm) { "A film has no tracker" }
        setExternalId(LocalKeys.tracked(work.source, work.seriesId), service.scheme, id)
    }

    override suspend fun unlink(work: TrackedWork, service: TrackerService) {
        removeExternalId(LocalKeys.tracked(work.source, work.seriesId), service.scheme)
    }

    override fun links(source: String, seriesId: String): Flow<Map<TrackerService, String>> = externalIds(LocalKeys.tracked(source, seriesId)).map { rows -> trackerLinksOf(rows) }

    override fun externalIds(localKey: String): Flow<List<ExternalId>> = db.externalIds().observe(localKey)

    override suspend fun setExternalId(localKey: String, scheme: String, id: String) {
        val s = scheme.trim().lowercase()
        val i = id.trim()
        require(s.isNotEmpty() && i.isNotEmpty()) { "Scheme and id must not be blank" }
        db.externalIds().put(ExternalId(localKey, s, i, ExternalIdOrigin.USER, confirmed = true, updatedAtMillis = clock()))
    }

    override suspend fun removeExternalId(localKey: String, scheme: String) {
        db.externalIds().delete(localKey, scheme)
    }

    override suspend fun trackAfterHistory(items: List<PlayItem>, finishedNow: Boolean, zone: TimeZone) {
        val item = items.firstOrNull() ?: return
        val ref = item.entry ?: return trackFilm(item, finishedNow, zone)
        val row = db.tracked().get(item.source, ref.seriesId)
        if (row == null && !finishedNow) return
        val series = storedSeries(item.source, ref.seriesId)
        val now = clock()
        val fresh = series?.let { newWork(item.source, it) }
            ?: TrackedWork(item.source, ref.seriesId, item.type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
        val progress = finishedEntries(item.source, ref.seriesId)
        val finishedLast = series != null && items.any { i -> i.entry?.let { series.isLast(it) } == true }
        val next = nextTracked(row, fresh, progress, finishedNow, finishedLast, prefs.prefValue(TrackSeriesPref), today(clock, zone), now) ?: return
        if (next != row) db.tracked().upsert(next)
    }

    private suspend fun trackFilm(item: PlayItem, finishedNow: Boolean, zone: TimeZone) {
        if (!item.isFilm) return
        val row = db.tracked().get(item.source, filmId(item.itemId)) ?: return
        raiseFacts(item.source, item.itemId, item.filmFacts)
        val today = today(clock, zone)
        // why: a film has no first episode to finish, so one that was planned is in progress once there is a place to go on from
        val begun = !finishedNow && row.status == TrackStatus.PLANNED && db.history().get(item.source, item.itemId)?.resumes == true
        val base = if (begun) row.withStatus(TrackStatus.CURRENT, today).copy(updatedAtMillis = clock()) else row
        val next = nextTracked(base, base.copy(total = 1, ongoing = false), finishedEntries(row.source, row.seriesId), finishedNow, finishedLast = true, autoTrack = false, today, clock()) ?: return
        if (next != row) db.tracked().upsert(next)
    }

    override suspend fun recountTracked(source: String, seriesId: String) {
        val row = db.tracked().get(source, seriesId) ?: return
        val progress = finishedEntries(source, seriesId)
        if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress, updatedAtMillis = clock()))
    }
}

private fun trackerLinksOf(rows: List<ExternalId>): Map<TrackerService, String> = TrackerService.entries.mapNotNull { s -> rows.firstOrNull { it.scheme == s.scheme }?.let { s to it.id } }.toMap()
