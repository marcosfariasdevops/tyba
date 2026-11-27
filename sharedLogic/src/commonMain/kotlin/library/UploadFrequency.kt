package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

/** How often a channel uploads, from the median gap between its known uploads; the feed filters by it. */
public enum class UploadFrequency { DAILY, FEW_PER_WEEK, WEEKLY, RARELY }

internal const val DAILY_MAX_GAP_MILLIS: Long = 36 * HOUR_MILLIS
internal const val FEW_PER_WEEK_MAX_GAP_MILLIS: Long = 4 * DAY_MILLIS
internal const val WEEKLY_MAX_GAP_MILLIS: Long = 14 * DAY_MILLIS

/** A channel with no known gap (under 3 known uploads) counts as [UploadFrequency.RARELY]: those are the channels that get buried. */
public fun uploadFrequency(gapMillis: Long?): UploadFrequency = when {
    gapMillis == null || gapMillis > WEEKLY_MAX_GAP_MILLIS -> UploadFrequency.RARELY
    gapMillis <= DAILY_MAX_GAP_MILLIS -> UploadFrequency.DAILY
    gapMillis <= FEW_PER_WEEK_MAX_GAP_MILLIS -> UploadFrequency.FEW_PER_WEEK
    else -> UploadFrequency.WEEKLY
}

// why: the same buckets as [uploadFrequency], in SQL, so the feed filter runs in the query with the others
internal const val FREQUENCY_OF_GAP: String = "CASE WHEN s.uploadGapMillis IS NULL OR s.uploadGapMillis > $WEEKLY_MAX_GAP_MILLIS THEN 'RARELY' " +
    "WHEN s.uploadGapMillis <= $DAILY_MAX_GAP_MILLIS THEN 'DAILY' WHEN s.uploadGapMillis <= $FEW_PER_WEEK_MAX_GAP_MILLIS THEN 'FEW_PER_WEEK' ELSE 'WEEKLY' END"

/** Stores the upload gap of each subscribed channel in [keys] from its known uploads; call after writing its feed items. */
internal suspend fun Library.storeUploadGaps(keys: Collection<SubKey>) {
    for (k in keys.distinct()) {
        db.subscriptions().setUploadGap(k.source, k.creatorId, uploadCadence(db.feed().publishedTimesOf(k.source, k.creatorId))?.typicalGapMillis)
    }
}

// why: after a round every gap is recomputed from the feed, which fills the column after the upgrade and follows items the round pruned
internal suspend fun Library.storeAllUploadGaps() {
    val times = db.feed().publishedTimes().groupBy({ SubKey(it.source, it.creatorId) }, { it.publishedAtMillis })
    val changed = db.subscriptions().list().mapNotNull { sub ->
        val gap = times[sub.key]?.let(::uploadCadence)?.typicalGapMillis
        if (gap != sub.uploadGapMillis) sub.key to gap else null
    }
    if (changed.isEmpty()) return
    db.useWriterConnection { tx ->
        tx.immediateTransaction { for ((k, gap) in changed) db.subscriptions().setUploadGap(k.source, k.creatorId, gap) }
    }
}
