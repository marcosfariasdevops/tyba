package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TypeCount

/**
 * How often a subscription uploads, from the median gap between its known uploads; the feed filters by it.
 * The buckets depend on the subscription's media family ([uploadFrequency]).
 */
public enum class UploadFrequency { DAILY, FEW_PER_WEEK, WEEKLY, BIWEEKLY, MONTHLY, RARELY }

internal const val DAILY_MAX_GAP_MILLIS: Long = 36 * HOUR_MILLIS
internal const val FEW_PER_WEEK_MAX_GAP_MILLIS: Long = 4 * DAY_MILLIS
internal const val WEEKLY_MAX_GAP_MILLIS: Long = 10 * DAY_MILLIS
internal const val BIWEEKLY_MAX_GAP_MILLIS: Long = 20 * DAY_MILLIS
internal const val VIDEO_RARE_AFTER_MILLIS: Long = 14 * DAY_MILLIS
internal const val OTHER_RARE_AFTER_MILLIS: Long = 45 * DAY_MILLIS
internal const val MUSIC_RARE_AFTER_MILLIS: Long = 120 * DAY_MILLIS

// why: null family is a row from before the column was filled (or a subscription without items): it keeps the videos thresholds until the next round
private fun rareAfterMillis(family: ContentType?, kind: SubscriptionKind): Long = when {
    family?.feedKind() == FeedKind.MUSIC -> MUSIC_RARE_AFTER_MILLIS
    family == null || family.feedKind() == FeedKind.VIDEOS ->
        if (kind == SubscriptionKind.SERIES) OTHER_RARE_AFTER_MILLIS else VIDEO_RARE_AFTER_MILLIS

    else -> OTHER_RARE_AFTER_MILLIS
}

/**
 * The upload frequency of a subscription with [gapMillis] as its median upload gap and [family] as the content type most of its feed
 * items have (null = a row before the family was stored, which keeps the videos thresholds), of [kind]. A missing gap counts as
 * [UploadFrequency.RARELY]. Videos have Daily, Few a week, Weekly (up to 2 weeks) and Rarely; comics and the other family add Biweekly
 * and Monthly (up to 45 days), music Monthly up to 4 months; a series of videos uses the 45-day rare threshold.
 */
public fun uploadFrequency(gapMillis: Long?, family: ContentType? = null, kind: SubscriptionKind = SubscriptionKind.CHANNEL): UploadFrequency {
    if (gapMillis == null) return UploadFrequency.RARELY
    val rareAfter = rareAfterMillis(family, kind)
    if (gapMillis > rareAfter) return UploadFrequency.RARELY
    val videos = family == null || family.feedKind() == FeedKind.VIDEOS
    return when {
        gapMillis <= DAILY_MAX_GAP_MILLIS -> UploadFrequency.DAILY
        gapMillis <= FEW_PER_WEEK_MAX_GAP_MILLIS -> UploadFrequency.FEW_PER_WEEK
        gapMillis <= WEEKLY_MAX_GAP_MILLIS -> UploadFrequency.WEEKLY
        // why: a video channel has no biweekly or monthly bucket, so its Weekly covers the whole gap below the 14-day rare threshold
        videos && kind != SubscriptionKind.SERIES -> UploadFrequency.WEEKLY
        gapMillis <= BIWEEKLY_MAX_GAP_MILLIS -> UploadFrequency.BIWEEKLY
        else -> UploadFrequency.MONTHLY
    }
}

internal fun Subscription.frequency(): UploadFrequency = uploadFrequency(uploadGapMillis?.takeIf { it > 0 }, familyType(), kind)

internal const val PAUSED_GAP_MULTIPLE: Long = 3

/**
 * The content type most of the subscription's feed items have; ties go to the type of its newest item. Null when it has no feed items.
 */
internal fun dominantType(rows: List<TypeCount>): ContentType? =
    rows.maxWithOrNull(compareBy<TypeCount> { it.items }.thenBy { it.newestMillis })?.type

internal fun dominantSubscriptionType(rows: List<SubscriptionTypeCount>): ContentType? =
    rows.maxWithOrNull(compareBy<SubscriptionTypeCount> { it.items }.thenBy { it.newestMillis })?.type

/**
 * The published times a median upload gap is computed from: for music, one per UTC calendar day (its start), since an album's tracks
 * release together and count as one release; every other type keeps each upload.
 */
internal fun uploadTimes(publishedAt: Collection<Long>, type: ContentType?): List<Long> {
    if (type != ContentType.MUSIC) return publishedAt.toList()
    return publishedAt.map { millis ->
        val day = millis / DAY_MILLIS
        val utcDay = if (millis < 0 && millis % DAY_MILLIS != 0L) day - 1 else day
        utcDay * DAY_MILLIS
    }.distinct()
}

internal fun Subscription.familyType(): ContentType? = contentTypeOf(family)

/**
 * Whether a subscription with median upload [gapMillis] whose newest upload was at [newestMillis] is paused: it has stopped posting for
 * more than three of its usual gaps ([nowMillis]). A missing or non-positive gap or newest time never counts as paused.
 */
public fun isPaused(gapMillis: Long?, newestMillis: Long?, nowMillis: Long): Boolean =
    gapMillis != null && gapMillis > 0 && newestMillis != null && nowMillis - newestMillis > PAUSED_GAP_MULTIPLE * gapMillis

/** The content type named [name] in [Subscription.family][io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription.family]; null when absent or unknown. */
internal fun contentTypeOf(name: String?): ContentType? = name?.let { n -> ContentType.entries.firstOrNull { it.name == n } }

/**
 * The upload frequencies the chips offer in a feed of [kind] (docs/ui.md): a type feed offers only its family's buckets, while
 * Dynamic and Automatic offer every bucket; null (the other family) offers the comics/other buckets.
 */
public fun offeredFrequencies(kind: FeedKind?): List<UploadFrequency> = when (kind) {
    FeedKind.VIDEOS -> listOf(UploadFrequency.DAILY, UploadFrequency.FEW_PER_WEEK, UploadFrequency.WEEKLY, UploadFrequency.RARELY)
    FeedKind.COMICS, null -> listOf(UploadFrequency.WEEKLY, UploadFrequency.BIWEEKLY, UploadFrequency.MONTHLY, UploadFrequency.RARELY)
    FeedKind.MUSIC -> listOf(UploadFrequency.MONTHLY, UploadFrequency.RARELY)
    FeedKind.AUTOMATIC, FeedKind.DYNAMIC -> UploadFrequency.entries
}

// why: the same buckets as [uploadFrequency], in SQL, so the feed filter runs in the query with the others
internal const val FREQUENCY_OF_GAP: String = "CASE WHEN s.uploadGapMillis IS NULL THEN 'RARELY' " +
    "WHEN s.uploadGapMillis <= $DAILY_MAX_GAP_MILLIS THEN 'DAILY' " +
    "WHEN s.uploadGapMillis <= $FEW_PER_WEEK_MAX_GAP_MILLIS THEN 'FEW_PER_WEEK' " +
    "WHEN s.uploadGapMillis <= $WEEKLY_MAX_GAP_MILLIS THEN 'WEEKLY' " +
    "WHEN (s.family IS NULL OR s.family IN ('VIDEO', 'LIVE')) AND s.kind != 'SERIES' THEN " +
    "CASE WHEN s.uploadGapMillis <= $VIDEO_RARE_AFTER_MILLIS THEN 'WEEKLY' ELSE 'RARELY' END " +
    "WHEN s.family = 'MUSIC' THEN CASE WHEN s.uploadGapMillis <= $MUSIC_RARE_AFTER_MILLIS THEN " +
    "CASE WHEN s.uploadGapMillis <= $BIWEEKLY_MAX_GAP_MILLIS THEN 'BIWEEKLY' ELSE 'MONTHLY' END ELSE 'RARELY' END " +
    "ELSE CASE WHEN s.uploadGapMillis <= $OTHER_RARE_AFTER_MILLIS THEN " +
    "CASE WHEN s.uploadGapMillis <= $BIWEEKLY_MAX_GAP_MILLIS THEN 'BIWEEKLY' ELSE 'MONTHLY' END ELSE 'RARELY' END END"
