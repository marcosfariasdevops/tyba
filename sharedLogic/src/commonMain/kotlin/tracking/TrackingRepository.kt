package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone

/**
 * Tracking (docs/library.md): the works saved in the library with their statuses, scores and tags, the first-run seeding from history, and the links
 * of a work to the external trackers (AniList, MyAnimeList) with the search that finds them. Saving a work never follows it, and following never saves it.
 */
public interface TrackingRepository {
    /** Every tracked work, last updated first; one with several sources is there once, under its home (ADR 0030). */
    public fun works(): Flow<List<TrackedWork>>

    /** The collection: every saved work with what its source and history tell of it, and what to continue. */
    public fun savedWorks(): Flow<SavedWorks>

    /** The tracked work that [source]/[seriesId] is a source of, null while it is not tracked. */
    public fun work(source: String, seriesId: String): Flow<TrackedWork?>

    /** A new row for [series], not stored: the series page's dialog edits it before [save]. */
    public fun newWork(source: String, series: Series): TrackedWork

    /** Stores the user's edit, with the progress counted from history and the update time set; under the home of the work when [row] is of another source. */
    public suspend fun save(row: TrackedWork)

    /** Moves a tracked work to [status] from a list's menu, with the dates [withStatus] sets. */
    public suspend fun setStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone = TimeZone.currentSystemDefault())

    /** Drops the tracked row of the work of [source]/[seriesId] with its imported progress and tracker records, those kept of each of its sources included. */
    public suspend fun untrack(source: String, seriesId: String)

    /** Renames tag [from] on every work that has it; a work that has [to] already keeps it once. */
    public suspend fun renameTag(from: String, to: String)

    /** Takes tag [name] off every work. */
    public suspend fun deleteTag(name: String)

    /**
     * Once per device (docs/library.md): series with finished episodes become In progress (Completed when every entry of an ended series is finished),
     * started on their earliest watch. Rows already tracked stay as they are.
     */
    public suspend fun seedOnce(zone: TimeZone = TimeZone.currentSystemDefault())

    /** At every start: copies a stored user-wide score scale from before #250 onto every type without its own, then deletes it. Does nothing without the old row. */
    public suspend fun seedScoreScales()

    /** Searches [service] for [query] (ADR 0006: only when the user asks, with the text they confirmed); [comic] picks manga over anime. */
    public suspend fun searchTracker(service: TrackerService, query: String, comic: Boolean): List<TrackerMatch>

    /** Links [work] to [id] on [service], as the user's confirmed choice; the push (ADR 0005) sends it. */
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
     * just became finished. No-op for anything but episodes.
     */
    public suspend fun trackAfterHistory(items: List<PlayItem>, finishedNow: Boolean, zone: TimeZone = TimeZone.currentSystemDefault())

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

    override fun savedWorks(): Flow<SavedWorks> = combine(combine(works(), db.workSources().observeLinks(), ::Pair), savedSeries(), historyRatings(), db.history().observeLastOpened(), db.history().observeUnsavedListening()) { (rows, links), series, seen, opened, listening ->
        val sources = links.groupBy({ SubKey(it.homeSource, it.homeSeriesId) }, { SubKey(it.source, it.seriesId) }).filterValues { it.size > 1 }
        val works = rows.map { w ->
            val home = SubKey(w.source, w.seriesId)
            // why: the progress counts the entries of every source, so the work is as long as the source that lists the most
            val totals = sources[home].orEmpty().filter { it != home }.mapNotNull { series[it]?.totalEntries() }
            w.copy(total = (totals + listOfNotNull(series[home]?.totalEntries() ?: w.total)).maxOrNull())
        }
        val homes = works.associateBy { SubKey(it.source, it.seriesId) }
        SavedWorks(
            works,
            seen + series.mapNotNull { (key, s) -> s.contentRating?.let { key to it } },
            continueItems(works, opened, listening),
            opened.associate { SubKey(it.workSource, it.workSeriesId) to it.entry },
            homes + links.mapNotNull { l -> homes[SubKey(l.homeSource, l.homeSeriesId)]?.let { SubKey(l.source, l.seriesId) to it } },
            sources.mapValues { it.value.size },
        )
    }.flowOn(defaultDispatcher)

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

    override suspend fun save(row: TrackedWork) {
        val home = homeOf(row.source, row.seriesId)
        db.tracked().upsert(row.under(home).copy(progress = finishedEntries(db, home), updatedAtMillis = clock()))
    }

    private suspend fun homeOf(source: String, seriesId: String): WorkKey = db.workSources().homeKey(source, seriesId)

    /** This row, made from any source of a work, as the one of its [home], with the entries that one lists: another source may be behind it. */
    private suspend fun TrackedWork.under(home: WorkKey): TrackedWork {
        if (source == home.source && seriesId == home.seriesId) return this
        val listed = storedSeries(home.source, home.seriesId)
        val moved = db.workSources().get(home.source, home.seriesId)?.let { movedTo(it) } ?: copy(source = home.source, seriesId = home.seriesId)
        return moved.copy(total = listed?.totalEntries(), ongoing = listed?.ongoing)
    }

    override suspend fun setStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone) {
        val home = homeOf(source, seriesId)
        val row = db.tracked().get(home.source, home.seriesId) ?: return
        db.tracked().upsert(row.withStatus(status, today(clock, zone)).copy(updatedAtMillis = clock()))
    }

    override suspend fun untrack(source: String, seriesId: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val home = homeOf(source, seriesId)
                val sources = db.workSources().linksOf(home.source, home.seriesId).map { WorkKey(it.source, it.seriesId) }
                for (key in (sources + home).distinct()) {
                    db.tracked().delete(key.source, key.seriesId)
                    db.pendingProgress().deleteForWork(key.source, key.seriesId)
                    db.trackerRecords().deleteForWork(key.source, key.seriesId)
                }
            }
        }
    }

    override suspend fun renameTag(from: String, to: String) {
        val name = to.trim()
        if (name.isEmpty() || name == from) return
        retag(from) { tags -> tags.map { if (it == from) name else it } }
    }

    override suspend fun deleteTag(name: String) {
        retag(name) { tags -> tags - name }
    }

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
        val ref = item.entry ?: return
        val home = homeOf(item.source, ref.seriesId)
        val atHome = home == WorkKey(item.source, ref.seriesId)
        val row = db.tracked().get(home.source, home.seriesId)
        if (row == null && !finishedNow) return
        val series = storedSeries(item.source, ref.seriesId)
        val now = clock()
        val listed = series?.let { newWork(item.source, it) }
            ?: TrackedWork(item.source, ref.seriesId, item.type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
        val fresh = listed.under(home)
        val progress = finishedEntries(db, home)
        val reachesEnd = atHome || (listed.total != null && listed.total == (fresh.total ?: row?.total))
        val finishedLast = series != null && reachesEnd && items.any { i -> i.entry?.let { series.isLast(it) } == true }
        val next = nextTracked(row, fresh, progress, finishedNow, finishedLast, prefs.prefValue(TrackSeriesPref), today(clock, zone), now) ?: return
        if (next != row) db.tracked().upsert(next)
    }

    override suspend fun recountTracked(source: String, seriesId: String) {
        val home = homeOf(source, seriesId)
        val row = db.tracked().get(home.source, home.seriesId) ?: return
        val progress = finishedEntries(db, home)
        if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress, updatedAtMillis = clock()))
    }
}

private fun trackerLinksOf(rows: List<ExternalId>): Map<TrackerService, String> = TrackerService.entries.mapNotNull { s -> rows.firstOrNull { it.scheme == s.scheme }?.let { s to it.id } }.toMap()
