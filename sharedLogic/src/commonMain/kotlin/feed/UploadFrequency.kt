package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionTypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TypeCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key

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

/**
 * The upload frequency of a subscription with [gapMillis] as its median upload gap, [family] as the content type most of its feed
 * items have and [kind]. A missing gap counts as [UploadFrequency.RARELY]. Videos (and a missing or unrecognised family, which keeps
 * the videos thresholds) have Daily up to 36 h, Few a week up to 4 days, Weekly up to 14 days and Rarely above. Comics, podcasts,
 * books, audiobooks and video series (a [SubscriptionKind.SERIES] of videos or lives) fold shorter gaps into their first bucket: Weekly
 * up to 10 days, Biweekly up to 20 days, Monthly up to 45 days and Rarely above. Music folds shorter gaps into Monthly up to 120 days
 * and Rarely above.
 */
public fun uploadFrequency(gapMillis: Long?, family: ContentType? = null, kind: SubscriptionKind = SubscriptionKind.CHANNEL): UploadFrequency {
    if (gapMillis == null) return UploadFrequency.RARELY
    return when (family) {
        ContentType.MUSIC -> if (gapMillis <= MUSIC_RARE_AFTER_MILLIS) UploadFrequency.MONTHLY else UploadFrequency.RARELY

        ContentType.VIDEO, ContentType.LIVE ->
            if (kind == SubscriptionKind.SERIES) comicsFrequency(gapMillis) else videoFrequency(gapMillis)

        ContentType.COMIC, ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK -> comicsFrequency(gapMillis)

        null -> videoFrequency(gapMillis)
    }
}

private fun videoFrequency(gapMillis: Long): UploadFrequency = when {
    gapMillis <= DAILY_MAX_GAP_MILLIS -> UploadFrequency.DAILY
    gapMillis <= FEW_PER_WEEK_MAX_GAP_MILLIS -> UploadFrequency.FEW_PER_WEEK
    gapMillis <= VIDEO_RARE_AFTER_MILLIS -> UploadFrequency.WEEKLY
    else -> UploadFrequency.RARELY
}

private fun comicsFrequency(gapMillis: Long): UploadFrequency = when {
    gapMillis <= WEEKLY_MAX_GAP_MILLIS -> UploadFrequency.WEEKLY
    gapMillis <= BIWEEKLY_MAX_GAP_MILLIS -> UploadFrequency.BIWEEKLY
    gapMillis <= OTHER_RARE_AFTER_MILLIS -> UploadFrequency.MONTHLY
    else -> UploadFrequency.RARELY
}

internal fun Subscription.frequency(): UploadFrequency = uploadFrequency(uploadGapMillis?.takeIf { it > 0 }, familyType(), kind)

internal const val PAUSED_GAP_MULTIPLE: Long = 3

/**
 * The content type most of [rows] have; ties go to the type of the newest item. Null when there are no rows.
 */
internal fun <T> dominantType(rows: List<T>, type: (T) -> ContentType, items: (T) -> Int, newest: (T) -> Long): ContentType? = rows.maxWithOrNull(compareBy<T> { items(it) }.thenBy { newest(it) })?.let(type)

internal fun dominantType(rows: List<TypeCount>): ContentType? = dominantType(rows, { it.type }, { it.items }, { it.newestMillis })

internal fun dominantSubscriptionType(rows: List<SubscriptionTypeCount>): ContentType? = dominantType(rows, { it.type }, { it.items }, { it.newestMillis })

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
public fun isPaused(gapMillis: Long?, newestMillis: Long?, nowMillis: Long): Boolean = gapMillis != null && gapMillis > 0 && newestMillis != null && nowMillis - newestMillis > PAUSED_GAP_MULTIPLE * gapMillis

/** The content type named [name] in [Subscription.family][io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription.family]; null when absent or unknown. */
internal fun contentTypeOf(name: String?): ContentType? = name?.let { n -> ContentType.entries.firstOrNull { it.name == n } }

/**
 * The upload frequencies the chips offer in a feed of [kind] (docs/ui.md): the buckets present among the subscriptions the feed shows,
 * computed from each subscription's family and gap and in [UploadFrequency] order. Automatic and Dynamic count every subscription; a type
 * feed counts the subscriptions whose family belongs to that kind, video series included under [FeedKind.VIDEOS]; null is the "other"
 * family of podcasts, books and audiobooks.
 */
public fun offeredFrequencies(kind: FeedKind?, subscriptions: List<Subscription> = emptyList()): List<UploadFrequency> {
    val shown = when (kind) {
        FeedKind.AUTOMATIC, FeedKind.DYNAMIC -> subscriptions
        else -> subscriptions.filter { sub -> sub.familyType()?.let { it.feedKind() == kind } == true }
    }
    val present = shown.mapTo(HashSet()) { it.frequency() }
    return UploadFrequency.entries.filter { it in present }
}

/**
 * The sources the Feed's source filter chip offers in a feed of [kind] (docs/ui.md): the sources of the subscriptions the feed shows, in subscription
 * order. Automatic and All count every subscription; a type feed counts the subscriptions whose media family belongs to that kind, using each
 * subscription's dominant item type in [types] (the same one Automatic counts) and falling back to its stored family.
 */
public fun offeredSources(kind: FeedKind, subscriptions: List<Subscription> = emptyList(), types: Map<SubKey, ContentType?> = emptyMap()): List<String> {
    val shown = if (kind.types.isEmpty()) {
        subscriptions
    } else {
        subscriptions.filter { sub -> (types[sub.key] ?: sub.familyType())?.let { it.feedKind() == kind } == true }
    }
    return shown.map { it.source }.distinct()
}

// why: the same buckets as [uploadFrequency], in SQL, so the feed filter runs in the query with the others
internal const val FREQUENCY_OF_GAP: String = "CASE WHEN s.uploadGapMillis IS NULL THEN 'RARELY' " +
    "WHEN s.family = 'MUSIC' THEN CASE WHEN s.uploadGapMillis <= $MUSIC_RARE_AFTER_MILLIS THEN 'MONTHLY' ELSE 'RARELY' END " +
    "WHEN s.family IN ('VIDEO', 'LIVE') AND s.kind = 'SERIES' THEN " +
    "CASE WHEN s.uploadGapMillis <= $OTHER_RARE_AFTER_MILLIS THEN " +
    "CASE WHEN s.uploadGapMillis <= $WEEKLY_MAX_GAP_MILLIS THEN 'WEEKLY' " +
    "WHEN s.uploadGapMillis <= $BIWEEKLY_MAX_GAP_MILLIS THEN 'BIWEEKLY' ELSE 'MONTHLY' END ELSE 'RARELY' END " +
    "WHEN s.family IN ('COMIC', 'PODCAST', 'BOOK', 'AUDIOBOOK') THEN " +
    "CASE WHEN s.uploadGapMillis <= $OTHER_RARE_AFTER_MILLIS THEN " +
    "CASE WHEN s.uploadGapMillis <= $WEEKLY_MAX_GAP_MILLIS THEN 'WEEKLY' " +
    "WHEN s.uploadGapMillis <= $BIWEEKLY_MAX_GAP_MILLIS THEN 'BIWEEKLY' ELSE 'MONTHLY' END ELSE 'RARELY' END " +
    "ELSE CASE WHEN s.uploadGapMillis <= $DAILY_MAX_GAP_MILLIS THEN 'DAILY' " +
    "WHEN s.uploadGapMillis <= $FEW_PER_WEEK_MAX_GAP_MILLIS THEN 'FEW_PER_WEEK' " +
    "WHEN s.uploadGapMillis <= $VIDEO_RARE_AFTER_MILLIS THEN 'WEEKLY' ELSE 'RARELY' END END"
