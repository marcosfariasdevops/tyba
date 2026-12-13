package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.math.roundToInt

/** Which list a tracked work is in (docs/library.md); one to one with AniList's statuses. */
public enum class TrackStatus { CURRENT, PLANNED, COMPLETED, PAUSED, DROPPED, REPEATING }

/**
 * A series (or comic) in the user's tracking lists (docs/library.md), keyed like its subscription. [score] is 0-100, null when not rated.
 * [progress]: finished entries in history. [total] and [ongoing] are cached from the series. [startedOn] and [finishedOn] are ISO dates.
 * [tags]: the user's own tags (docs/backup.md), one per line ([tagList]).
 */
@Entity(tableName = "tracked", primaryKeys = ["source", "seriesId"])
public data class TrackedWork(
    val source: String,
    val seriesId: String,
    val type: ContentType,
    val title: String,
    val url: String = "",
    val poster: String? = null,
    val status: TrackStatus = TrackStatus.PLANNED,
    val score: Int? = null,
    val progress: Int = 0,
    val total: Int? = null,
    val ongoing: Boolean? = null,
    val repeats: Int = 0,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String = "",
    val addedAtMillis: Long,
    val updatedAtMillis: Long,
    @ColumnInfo(defaultValue = "") val tags: String = "",
)

/** [TrackedWork.tags] as a list. */
public val TrackedWork.tagList: List<String> get() = tags.split('\n').filter { it.isNotBlank() }

/** This work with [tags], trimmed, blank and repeated ones dropped. */
public fun TrackedWork.withTags(tags: List<String>): TrackedWork = copy(tags = tagsText(tags.map { it.trim() }.distinct()))

/** Every tag on [rows], each once, sorted ignoring case (docs/backup.md). A tag exists while a work has it. */
public fun trackTags(rows: List<TrackedWork>): List<String> = rows.flatMap { it.tagList }.distinct().sortedBy { it.lowercase() }

/** Renames tag [from] on every work that has it; a work that has [to] already keeps it once. */
public suspend fun Library.renameTrackTag(from: String, to: String) {
    val name = to.trim()
    if (name.isEmpty() || name == from) return
    retagTracked(from) { tags -> tags.map { if (it == from) name else it } }
}

/** Takes tag [name] off every work. */
public suspend fun Library.deleteTrackTag(name: String) {
    retagTracked(name) { tags -> tags - name }
}

private suspend fun Library.retagTracked(tag: String, change: (List<String>) -> List<String>) {
    val now = clock()
    db.tracked().list().filter { tag in it.tagList }.forEach { db.tracked().upsert(it.withTags(change(it.tagList)).copy(updatedAtMillis = now)) }
}

@Dao
public interface TrackedDao {
    @Query("SELECT * FROM tracked ORDER BY updatedAtMillis DESC")
    public fun observe(): Flow<List<TrackedWork>>

    @Query("SELECT * FROM tracked")
    public suspend fun list(): List<TrackedWork>

    @Query("SELECT * FROM tracked WHERE source = :source AND seriesId = :seriesId")
    public fun observeOne(source: String, seriesId: String): Flow<TrackedWork?>

    @Query("SELECT * FROM tracked WHERE source = :source AND seriesId = :seriesId")
    public suspend fun get(source: String, seriesId: String): TrackedWork?

    @Upsert public suspend fun upsert(row: TrackedWork)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertAll(rows: List<TrackedWork>)

    @Query("DELETE FROM tracked WHERE source = :source AND seriesId = :seriesId")
    public suspend fun delete(source: String, seriesId: String)

    @Query("DELETE FROM tracked")
    public suspend fun deleteAll()

    // why: the episode column holds EntryRef as JSON; keep '$.seriesId' in step with its field name. Imported reads count before they are applied (docs/backup.md)
    @Query("SELECT (SELECT COUNT(*) FROM history WHERE source = :source AND finished = 1 AND json_extract(episode, '$.seriesId') = :seriesId) + (SELECT COUNT(*) FROM pending_progress WHERE source = :source AND seriesId = :seriesId AND finished = 1)")
    public suspend fun finishedEntries(source: String, seriesId: String): Int

    /** Finished entries per series of [source], counted like [finishedEntries]; series with none are absent. */
    @Query("SELECT seriesId, SUM(n) AS n FROM (SELECT json_extract(episode, '\$.seriesId') AS seriesId, COUNT(*) AS n FROM history WHERE source = :source AND finished = 1 GROUP BY 1 UNION ALL SELECT seriesId, COUNT(*) AS n FROM pending_progress WHERE source = :source AND finished = 1 GROUP BY seriesId) WHERE seriesId IS NOT NULL GROUP BY seriesId")
    public suspend fun finishedEntriesBySeries(source: String): List<SeriesCount>
}

/** The finished entries [n] of one series, from [TrackedDao.finishedEntriesBySeries]. */
public data class SeriesCount(val seriesId: String, val n: Int)

/** Adds a series the user finishes an episode of to the lists, as In progress (docs/library.md). */
public val TrackSeriesPref: Pref<Boolean> = boolPref("tracking.auto", PrefScope.SYNCED, true)

/** How scores show and are entered; stored scores are 0-100 whatever the scale. */
public enum class ScoreScale(public val steps: List<Int>) {
    POINT_10((1..10).map { it * 10 }),
    POINT_10_DECIMAL((1..100).toList()),
    POINT_100((1..100).toList()),
    STARS_5((1..5).map { it * 20 }),

    // why: the scores AniList stores for its three faces
    FACES_3(listOf(35, 60, 85)),
    ;

    /** The stored score as this scale writes it: "7", "7.5", "75", "4", or 1-3 for the faces. */
    public fun format(score: Int): String = when (this) {
        POINT_10 -> (score / 10.0).roundToInt().coerceIn(1, 10).toString()

        POINT_10_DECIMAL -> (score / 10.0).let { if (score % 10 == 0) it.toInt().toString() else it.toString() }

        POINT_100 -> score.toString()

        STARS_5 -> (score / 20.0).roundToInt().coerceIn(1, 5).toString()

        FACES_3 -> (
            when {
                score < 48 -> 1
                score < 73 -> 2
                else -> 3
            }
            ).toString()
    }

    /** The nearest step of this scale to a stored score, so an edit starts from what is shown. */
    public fun snap(score: Int): Int = steps.minBy { kotlin.math.abs(it - score) }
}

/** The kinds of media that have a score scale of their own, in Settings order (#250). LIVE shares VIDEO's, AUDIOBOOK shares BOOK's. */
public val ScoreScaleTypes: List<ContentType> = listOf(ContentType.VIDEO, ContentType.PODCAST, ContentType.MUSIC, ContentType.COMIC, ContentType.BOOK)

/** How scores of [type] show and are entered; stored scores are 0-100 whatever the scale. Comics default to 5 stars, the rest to 10 points. */
public fun scoreScalePref(type: ContentType): Pref<ScoreScale> = when (type) {
    ContentType.VIDEO, ContentType.LIVE -> enumPref("tracking.scoreScale.video", PrefScope.SYNCED, ScoreScale.POINT_10)
    ContentType.PODCAST -> enumPref("tracking.scoreScale.podcast", PrefScope.SYNCED, ScoreScale.POINT_10)
    ContentType.MUSIC -> enumPref("tracking.scoreScale.music", PrefScope.SYNCED, ScoreScale.POINT_10)
    ContentType.COMIC -> enumPref("tracking.scoreScale.comic", PrefScope.SYNCED, ScoreScale.STARS_5)
    ContentType.BOOK, ContentType.AUDIOBOOK -> enumPref("tracking.scoreScale.book", PrefScope.SYNCED, ScoreScale.STARS_5)
}

// why: the user-wide scale before #250; read once by seedScoreScales, then deleted
internal val LegacyScoreScalePref: Pref<ScoreScale> = enumPref("tracking.scoreScale", PrefScope.SYNCED, ScoreScale.POINT_10)

// why: copies a stored legacy scale onto every type without its own, then deletes it; runs at every start and does nothing without the old row
internal suspend fun Library.seedScoreScales() {
    val raw = db.settings().get(LegacyScoreScalePref.key) ?: return
    val legacy = LegacyScoreScalePref.decode(raw)
    if (legacy != null) {
        for (t in ScoreScaleTypes) if (db.settings().get(scoreScalePref(t).key) == null) set(scoreScalePref(t), legacy)
    }
    db.settings().delete(LegacyScoreScalePref.key)
}

internal val TrackingSeededPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}tracking.seeded", PrefScope.DEVICE, false)

public fun Library.trackedWorks(): Flow<List<TrackedWork>> = db.tracked().observe()

public fun Library.trackedWork(source: String, seriesId: String): Flow<TrackedWork?> = db.tracked().observeOne(source, seriesId)

/** A new row for [series], not stored: the series page's dialog edits it before [saveTracked]. */
public fun Library.newTracked(source: String, series: Series): TrackedWork {
    val now = clock()
    return TrackedWork(source, series.id, series.type, series.title, series.url, series.poster, total = series.totalEntries(), ongoing = series.ongoing, addedAtMillis = now, updatedAtMillis = now)
}

/** Stores the user's edit, with the progress counted from history and the update time set. */
public suspend fun Library.saveTracked(row: TrackedWork) {
    db.tracked().upsert(row.copy(progress = db.tracked().finishedEntries(row.source, row.seriesId), updatedAtMillis = clock()))
}

/** Moves a tracked work to [status] from a list's menu, with the dates [withStatus] sets. */
public suspend fun Library.setTrackStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone = TimeZone.currentSystemDefault()) {
    val row = db.tracked().get(source, seriesId) ?: return
    db.tracked().upsert(row.withStatus(status, today(zone)).copy(updatedAtMillis = clock()))
}

public suspend fun Library.untrack(source: String, seriesId: String) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.tracked().delete(source, seriesId)
            db.pendingProgress().deleteForWork(source, seriesId)
            db.trackerRecords().deleteForWork(source, seriesId)
        }
    }
}

/** A status picked by hand: In progress sets the start date and Completed the finish date when they are empty; finishing again (from Again) counts a rewatch. */
public fun TrackedWork.withStatus(status: TrackStatus, today: String): TrackedWork = when (status) {
    TrackStatus.CURRENT, TrackStatus.REPEATING -> copy(status = status, startedOn = startedOn ?: today)

    TrackStatus.COMPLETED -> copy(
        status = status,
        startedOn = startedOn ?: today,
        finishedOn = if (this.status == TrackStatus.COMPLETED) finishedOn else today,
        repeats = if (this.status == TrackStatus.REPEATING) repeats + 1 else repeats,
    )

    else -> copy(status = status)
}

/** The number of entries of a series when every season says how many it has; null otherwise. */
public fun Series.totalEntries(): Int? {
    if (sections.isEmpty()) return null
    return sections.sumOf { it.entryCount ?: return null }
}

internal fun Series.isLast(ref: EntryRef): Boolean {
    val last = sections.lastOrNull() ?: return false
    val count = last.entryCount ?: return false
    return (ref.sectionId == null || ref.sectionId == last.id) && ref.number == count.toDouble()
}

internal fun Library.today(zone: TimeZone): String = localDateOf(clock(), zone).toString()

/**
 * What one change in history does to a tracked row (docs/library.md). [row]: the stored row, or [fresh] for an untracked series. [finishedNow]: an episode
 * just became finished; [finishedLast]: it is the series' final one. Null when nothing is stored (an untracked series and no reason to add it).
 */
internal fun nextTracked(row: TrackedWork?, fresh: TrackedWork, progress: Int, finishedNow: Boolean, finishedLast: Boolean, autoTrack: Boolean, today: String, now: Long): TrackedWork? {
    val base = row ?: if (finishedNow && autoTrack) fresh.copy(status = TrackStatus.CURRENT, startedOn = today, addedAtMillis = now) else return null
    var r = base.copy(progress = progress, total = fresh.total ?: base.total, ongoing = fresh.ongoing ?: base.ongoing)
    if (finishedNow) {
        if (r.status in setOf(TrackStatus.PLANNED, TrackStatus.PAUSED, TrackStatus.DROPPED)) r = r.copy(status = TrackStatus.CURRENT)
        if (r.status == TrackStatus.CURRENT && r.startedOn == null) r = r.copy(startedOn = today)
        val total = r.total
        val ended = r.ongoing == false && total != null
        if (r.status == TrackStatus.CURRENT && ended && progress >= total) r = r.withStatus(TrackStatus.COMPLETED, today)
        if (r.status == TrackStatus.REPEATING && ended && finishedLast) r = r.withStatus(TrackStatus.COMPLETED, today)
    }
    return if (r == row) row else r.copy(updatedAtMillis = now)
}

/** Brings the series of [item] in step after its history row changed: progress recounted, status moved (docs/library.md). No-op for anything but an episode. */
internal suspend fun Library.trackAfterHistory(item: PlayItem, finishedNow: Boolean, zone: TimeZone = TimeZone.currentSystemDefault()) {
    val ref = item.entry ?: return
    val row = db.tracked().get(item.source, ref.seriesId)
    if (row == null && !finishedNow) return
    val series = read(CacheEntry.series(item.source, ref.seriesId))?.value
    val now = clock()
    val fresh = series?.let { newTracked(item.source, it) }
        ?: TrackedWork(item.source, ref.seriesId, item.type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
    val progress = db.tracked().finishedEntries(item.source, ref.seriesId)
    val next = nextTracked(row, fresh, progress, finishedNow, series?.isLast(ref) == true, prefValue(TrackSeriesPref), today(zone), now) ?: return
    if (next != row) db.tracked().upsert(next)
}

/** Recounts a tracked work's progress after an episode left history; its status stays. */
internal suspend fun Library.recountTracked(source: String, seriesId: String) {
    val row = db.tracked().get(source, seriesId) ?: return
    val progress = db.tracked().finishedEntries(source, seriesId)
    if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress, updatedAtMillis = clock()))
}

/**
 * Once per device (docs/library.md): series with finished episodes become In progress (Completed when every entry of an ended series is finished),
 * started on their earliest watch; followed series with nothing watched become Planned. Rows already tracked stay as they are.
 */
public suspend fun Library.seedTrackingOnce(zone: TimeZone = TimeZone.currentSystemDefault()) {
    if (prefValue(TrackingSeededPref)) return
    val now = clock()
    val sessions = db.watchSessions().list().groupBy { ItemKey(it.source, it.itemId) }
    val tracked = db.tracked().list().map { SubKey(it.source, it.seriesId) }.toSet()
    fun date(millis: Long) = localDateOf(millis, zone).toString()
    val watched = db.history().list().filter { it.entry != null }.groupBy { SubKey(it.source, checkNotNull(it.entry).seriesId) }
    for ((key, rows) in watched) {
        if (key in tracked || rows.none { it.finished }) continue
        val first = rows.minOf { r -> sessions[ItemKey(r.source, r.itemId)]?.minOf { it.startedAtMillis } ?: r.lastWatchedAtMillis }
        val last = rows.maxOf { it.lastWatchedAtMillis }
        val series = read(CacheEntry.series(key.source, key.creatorId))?.value
        val ref = checkNotNull(rows.first().entry)
        val fresh = series?.let { newTracked(key.source, it) } ?: TrackedWork(key.source, key.creatorId, rows.first().type, ref.seriesTitle, addedAtMillis = now, updatedAtMillis = now)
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
    for (s in db.subscriptions().list()) {
        val key = SubKey(s.source, s.creatorId)
        if (s.kind != SubscriptionKind.SERIES || key in tracked || key in watched) continue
        val series = read(CacheEntry.series(s.source, s.creatorId))?.value
        db.tracked().upsert(
            TrackedWork(
                s.source, s.creatorId, series?.type ?: ContentType.VIDEO, s.name, s.url.orEmpty(), s.avatar,
                total = series?.totalEntries(), ongoing = series?.ongoing, addedAtMillis = now, updatedAtMillis = now,
            ),
        )
    }
    set(TrackingSeededPref, true)
}

/** What Statistics shows of the lists (docs/library.md). [scores]: how many works have each score, by tens (10..100). [completedByYear]: works finished per year. */
public data class TrackingStats(
    val byStatus: Map<TrackStatus, Int>,
    val entries: Int,
    val meanScore: Double?,
    val scores: Map<Int, Int>,
    val completedByYear: Map<Int, Int>,
)

public fun trackingStats(rows: List<TrackedWork>, type: ContentType? = null): TrackingStats {
    val r = if (type == null) rows else rows.filter { it.type == type }
    val scored = r.mapNotNull { it.score }
    return TrackingStats(
        byStatus = TrackStatus.entries.associateWith { s -> r.count { it.status == s } },
        entries = r.sumOf { it.progress },
        meanScore = if (scored.isEmpty()) null else scored.average(),
        scores = scored.groupingBy { ((it + 9) / 10 * 10).coerceIn(10, 100) }.eachCount(),
        completedByYear = r.mapNotNull { w -> w.finishedOn?.takeIf { w.status == TrackStatus.COMPLETED }?.let { runCatching { LocalDate.parse(it).year }.getOrNull() } }
            .groupingBy { it }.eachCount().toSortedMap(),
    )
}
