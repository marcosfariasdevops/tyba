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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.finishedEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.movedTo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone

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

    override fun savedWorks(): Flow<SavedWorks> = combine(combine(works(), db.workSources().observeLinks(), ::Pair), savedSeries(), historyRatings(), opened(), prefs.prefRows.filterNotNull().map { rows -> rows.filterKeys(::isFilmFactsKey) }.distinctUntilChanged()) { (rows, links), series, seen, (opened, listening, films), facts ->
        val sources = links.groupBy({ SubKey(it.homeSource, it.homeSeriesId) }, { SubKey(it.source, it.seriesId) }).filterValues { it.size > 1 }
        val works = rows.map { w ->
            val home = SubKey(w.source, w.seriesId)
            val others = sources[home].orEmpty().filter { it != home }
            if (others.isEmpty()) {
                w.copy(total = series[home]?.totalEntries() ?: w.total)
            } else {
                w.copy(total = joinedTotal(others.map { series[it]?.totalEntries() } + (series[home]?.totalEntries() ?: w.total), w.progress))
            }
        }
        val homes = works.associateBy { SubKey(it.source, it.seriesId) }
        SavedWorks(
            works,
            seen + series.mapNotNull { (key, s) -> s.contentRating?.let { key to it } },
            continueItems(works, opened, listening, films),
            opened.associate { SubKey(it.workSource, it.workSeriesId) to it.entry } + readingFilms(works, films),
            homes + links.mapNotNull { l -> homes[SubKey(l.homeSource, l.homeSeriesId)]?.let { SubKey(l.source, l.seriesId) to it } },
            genresOf(works, series, sources),
            localDateOf(clock(), systemTimeZone()),
            sources.mapValues { it.value.size },
            filmFacts(works, facts, films),
        )
    }.flowOn(defaultDispatcher)

    /**
     * The length of a work of several sources, by the [counts] each gives: the largest, since [progress] counts the entries of all of them. Null when the work is
     * longer than that, or may be: each source has entries the others lack, or one that gives no count could list more.
     */
    private fun joinedTotal(counts: List<Int?>, progress: Int): Int? {
        val most = counts.filterNotNull().maxOrNull() ?: return null
        return most.takeIf { progress < most || (progress == most && null !in counts) }
    }

    // why: the sources of a work name its genres each in their own way, so one of them speaks for it: the home, else the first that says any

    /** The genres of each of [works], or the tags where its source lists none, for the works with some; [sources] has those of a work with several. */
    private fun genresOf(works: List<TrackedWork>, series: Map<SubKey, Series>, sources: Map<SubKey, List<SubKey>>): Map<SubKey, List<String>> = works.mapNotNull { w ->
        val home = SubKey(w.source, w.seriesId)
        val listed = (listOf(home) + sources[home].orEmpty()).firstNotNullOfOrNull { key -> series[key]?.run { genres.ifEmpty { tags.map { it.name } } }?.ifEmpty { null } }
        listed?.let { home to it }
    }.toMap()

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

    override fun work(source: String, seriesId: String): Flow<TrackedWork?> = db.tracked().observeWork(source, seriesId)

    override fun newWork(source: String, series: Series): TrackedWork {
        val now = clock()
        return TrackedWork(source, series.id, series.type, series.title, series.url, series.poster, total = series.totalEntries(), ongoing = series.ongoing, addedAtMillis = now, updatedAtMillis = now)
    }

    override suspend fun save(row: TrackedWork) = prefs.atOnce {
        val home = homeOf(row.source, row.seriesId)
        put(home, db.tracked().get(home.source, home.seriesId), row)
    }

    /** Stores [row], made from any source of the work of [home], in place of [old], the row there; it runs in a transaction. */
    private suspend fun put(home: WorkKey, old: TrackedWork?, row: TrackedWork) {
        db.tracked().upsert(row.under(home).copy(progress = finishedEntries(home), updatedAtMillis = clock()))
        keepEmptied(old?.tagList.orEmpty() - row.tagList.toSet())
    }

    private suspend fun homeOf(source: String, seriesId: String): WorkKey = db.workSources().homeKey(source, seriesId)

    /** This row, made from any source of a work, as the one of its [home], with the entries that one lists: another source may be behind it. */
    private suspend fun TrackedWork.under(home: WorkKey): TrackedWork {
        if (source == home.source && seriesId == home.seriesId) return this
        val listed = storedSeries(home.source, home.seriesId)
        val moved = db.workSources().get(home.source, home.seriesId)?.let { movedTo(it) } ?: copy(source = home.source, seriesId = home.seriesId)
        return moved.copy(total = listed?.totalEntries(), ongoing = listed?.ongoing)
    }

    /** How many entries history has as finished of the work saved under [home], over all its sources; the one entry of a film is the film. */
    private suspend fun finishedEntries(home: WorkKey): Int {
        val film = filmOf(home.seriesId) ?: return finishedEntries(db, home)
        return if (db.history().get(home.source, film)?.finished == true) 1 else 0
    }

    override suspend fun newFilm(item: PlayItem): TrackedWork = newFilm(item, filmId(item.itemId), db.history().get(item.source, item.itemId))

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

    override suspend fun rateFilm(item: PlayItem): Unit = prefs.atOnce {
        if (item.isFilm && db.tracked().get(item.source, filmId(item.itemId)) != null) raiseFacts(item.source, item.itemId, item.filmFacts)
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
        val used = trackTags(db.tracked().works()).toSet()
        for (name in left - used) if (prefs.prefValue(listMarkPref(name)) == null) prefs.set(listMarkPref(name), ListMark(madeAtMillis = clock()))
    }

    override suspend fun setStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone) {
        val home = homeOf(source, seriesId)
        val row = db.tracked().get(home.source, home.seriesId) ?: return
        db.tracked().upsert(row.withStatus(status, today(clock, zone)).copy(updatedAtMillis = clock()))
    }

    override suspend fun untrack(source: String, seriesId: String) {
        prefs.atOnce {
            val home = homeOf(source, seriesId)
            val lists = db.tracked().get(home.source, home.seriesId)?.tagList.orEmpty()
            val sources = db.workSources().linksOf(home.source, home.seriesId).map { WorkKey(it.source, it.seriesId) }
            for (key in (sources + home).distinct()) {
                db.tracked().delete(key.source, key.seriesId)
                db.pendingProgress().deleteForWork(key.source, key.seriesId)
                db.trackerRecords().deleteForWork(key.source, key.seriesId)
            }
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
            val lists = trackTags(db.tracked().works()) + db.settings().list().associate { it.key to it.value }.listMarks().keys
            lists.firstOrNull { it == wanted } ?: lists.firstOrNull { it.equals(wanted, ignoreCase = true) }
                ?: wanted.also { prefs.set(listMarkPref(it), ListMark(madeAtMillis = clock())) }
        }
    }

    override suspend fun setInList(work: TrackedWork, list: String, inList: Boolean) = prefs.atOnce {
        val home = homeOf(work.source, work.seriesId)
        val stored = db.tracked().get(home.source, home.seriesId)
        val row = stored ?: work.takeIf { inList }
        if (row != null && (list in row.tagList != inList || stored == null)) put(home, stored, row.withTags(if (inList) row.tagList + list else row.tagList - list))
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
        val homes = db.workSources().links().associate { SubKey(it.source, it.seriesId) to SubKey(it.homeSource, it.homeSeriesId) }
        val watched = db.history().list().filter { it.entry != null }.groupBy { h -> SubKey(h.source, checkNotNull(h.entry).seriesId).let { homes[it] ?: it } }
        for ((key, rows) in watched) {
            if (key in tracked || rows.none { it.finished }) continue
            val first = rows.minOf { r -> sessions[ItemKey(r.source, r.itemId)]?.minOf { it.startedAtMillis } ?: r.lastWatchedAtMillis }
            val last = rows.maxOf { it.lastWatchedAtMillis }
            val series = storedSeries(key.source, key.creatorId)
            val ref = checkNotNull(rows.first().entry)
            val fresh = series?.let { newWork(key.source, it) } ?: TrackedWork(key.source, key.creatorId, rows.first().type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
            val home = WorkKey(key.source, key.creatorId)
            val progress = if (key in homes) finishedEntries(db, home) else rows.count { it.finished }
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
        setExternalId(trackedKey(work), service.scheme, id)
    }

    override suspend fun unlink(work: TrackedWork, service: TrackerService) {
        removeExternalId(trackedKey(work), service.scheme)
    }

    private suspend fun trackedKey(work: TrackedWork): String = homeOf(work.source, work.seriesId).let { LocalKeys.tracked(it.source, it.seriesId) }

    override fun links(source: String, seriesId: String): Flow<Map<TrackerService, String>> = db.externalIds().observeWork(source, seriesId).map { rows -> trackerLinksOf(rows) }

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
        val home = homeOf(item.source, ref.seriesId)
        val atHome = home == WorkKey(item.source, ref.seriesId)
        val row = db.tracked().get(home.source, home.seriesId)
        if (row == null && !finishedNow) return
        val series = storedSeries(item.source, ref.seriesId)
        val now = clock()
        val listed = series?.let { newWork(item.source, it) }
            ?: TrackedWork(item.source, ref.seriesId, item.type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
        val fresh = listed.under(home)
        val progress = finishedEntries(home)
        val reachesEnd = atHome || (listed.total != null && listed.total == (fresh.total ?: row?.total))
        val finishedLast = series != null && reachesEnd && items.any { i -> i.entry?.let { series.isLast(it) } == true }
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
        val next = nextTracked(base, base.copy(total = 1, ongoing = false), finishedEntries(WorkKey(row.source, row.seriesId)), finishedNow, finishedLast = true, autoTrack = false, today, clock()) ?: return
        if (next != row) db.tracked().upsert(next)
    }

    override suspend fun recountTracked(source: String, seriesId: String) {
        val home = homeOf(source, seriesId)
        val row = db.tracked().get(home.source, home.seriesId) ?: return
        val progress = finishedEntries(home)
        if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress, updatedAtMillis = clock()))
    }
}

private fun trackerLinksOf(rows: List<ExternalId>): Map<TrackerService, String> = TrackerService.entries.mapNotNull { s -> rows.firstOrNull { it.scheme == s.scheme }?.let { s to it.id } }.toMap()
