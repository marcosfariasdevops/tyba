package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagsText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.math.roundToInt

/** This work with [tags], trimmed, blank and repeated ones dropped. */
public fun TrackedWork.withTags(tags: List<String>): TrackedWork = copy(tags = tagsText(tags.map { it.trim() }.distinct()))

/** Every tag on [rows], each once, sorted ignoring case (docs/backup.md). A tag exists while a work has it. */
public fun trackTags(rows: List<TrackedWork>): List<String> = rows.flatMap { it.tagList }.distinct().sortedBy { it.lowercase() }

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

// why: the user-wide scale before #250; read once by TrackingRepository.seedOnce, then deleted
internal val LegacyScoreScalePref: Pref<ScoreScale> = enumPref("tracking.scoreScale", PrefScope.SYNCED, ScoreScale.POINT_10)

internal val TrackingSeededPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}tracking.seeded", PrefScope.DEVICE, false)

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

/** Today in [zone] by [clock], as an ISO date. */
internal fun today(clock: () -> Long, zone: TimeZone): String = localDateOf(clock(), zone).toString()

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

/** The year of the finish date; null with none, or one that is no date. */
public val TrackedWork.finishedYear: Int? get() = finishedOn?.let { LocalDate.Formats.ISO.parseOrNull(it) }?.year

/** What Statistics shows of the lists (docs/library.md). [scores]: how many works have each score, by tens (10..100). [completedByYear]: works finished per year. */
public data class TrackingStats(
    val byStatus: Map<TrackStatus, Int>,
    val entries: Int,
    val meanScore: Double?,
    val scores: Map<Int, Int>,
    val completedByYear: Map<Int, Int>,
)

public fun trackingStats(rows: List<TrackedWork>): TrackingStats {
    val scored = rows.mapNotNull { it.score }
    return TrackingStats(
        byStatus = TrackStatus.entries.associateWith { s -> rows.count { it.status == s } },
        entries = rows.sumOf { it.progress },
        meanScore = if (scored.isEmpty()) null else scored.average(),
        scores = scored.groupingBy { ((it + 9) / 10 * 10).coerceIn(10, 100) }.eachCount(),
        completedByYear = rows.mapNotNull { w -> w.finishedYear.takeIf { w.status == TrackStatus.COMPLETED } }
            .groupingBy { it }.eachCount().toList().sortedBy { it.first }.toMap(),
    )
}
