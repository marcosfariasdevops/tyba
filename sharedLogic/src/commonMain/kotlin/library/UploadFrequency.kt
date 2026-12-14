package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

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
