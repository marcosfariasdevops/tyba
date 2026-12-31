package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/** The source of every follow of [UpcomingSeed]. */
internal const val UPCOMING_SOURCE = "rss"

/** The millis of [hour] on [date], in the zone the app reads. */
internal fun millisAt(date: LocalDate, hour: Int = 12): Long = LocalDateTime(date, LocalTime(hour, 0)).toInstant(systemTimeZone(), TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

/** Follows of [graph] with a release rhythm each, for Upcoming's tests at [now]. */
internal class UpcomingSeed(private val graph: TestGraph, private val now: Long) {
    val today: LocalDate = localDateOf(now, systemTimeZone())

    fun ago(days: Int): LocalDate = today.minus(days, DateTimeUnit.DAY)

    fun ahead(days: Int): LocalDate = today.plus(days, DateTimeUnit.DAY)

    /** [millisAt] for a release that came out: never after [now], so one of today is out whatever the time of the run. */
    private fun outAt(date: LocalDate, hour: Int = 12): Long = minOf(millisAt(date, hour), now)

    private suspend fun store(follow: Subscription, items: List<FeedItem>) {
        graph.db.subscriptions().upsert(follow)
        graph.db.feed().upsertAll(items)
        graph.db.releaseDates().upsertAll(graph.db.releaseDates().inFeed(now).filter { it.creatorId == follow.creatorId })
    }

    private fun item(id: String, follow: Subscription, type: ContentType, title: String, at: Long, entry: EntryRef? = null, rating: ContentRating? = null) = FeedItem(
        follow.source, id, follow.creatorId, follow.name, type, title, "https://h/$id",
        publishedAtMillis = at, fetchedAtMillis = minOf(at, now), entry = entry, contentRating = rating,
    )

    /** A comic with four chapters 30 days apart, the last one [last] days ago: the next is 30 days after it. */
    suspend fun monthly(id: String = "monthly", name: String = "Lantern Street", last: Int = 10, rating: ContentRating? = null, type: ContentType = ContentType.COMIC) {
        val follow = Subscription(UPCOMING_SOURCE, id, name, kind = SubscriptionKind.SERIES, family = type.name)
        store(follow, (1..4).map { item("$id$it", follow, type, "Part $it", outAt(ago(last + 30 * (4 - it))), EntryRef(id, name, "s", null, it.toDouble()), rating) })
    }

    /** A channel that uploaded a video at noon every seventh day, the last one [last] days ago. */
    suspend fun weekly(id: String = "weekly", name: String = "Slow Code", last: Int = 5) {
        val follow = Subscription(UPCOMING_SOURCE, id, name)
        store(follow, (0..5).map { item("$id$it", follow, ContentType.VIDEO, "Video $it", outAt(ago(last + 7 * it))) })
    }

    /** A channel that uploaded at 9 on each of the last 20 days, and today too when [out], but never on a [free] weekday. */
    suspend fun daily(id: String = "daily", name: String = "Night Desk", out: Boolean = false, free: DayOfWeek? = null) {
        val follow = Subscription(UPCOMING_SOURCE, id, name)
        store(follow, ((if (out) 0 else 1)..20).filter { ago(it).dayOfWeek != free }.map { item("$id$it", follow, ContentType.VIDEO, "News $it", outAt(ago(it), 9)) })
    }

    /** A channel whose source announced a video for 21:00, [days] from now. */
    suspend fun premiere(id: String = "live", name: String = "Harbor", days: Int = 3) {
        val follow = Subscription(UPCOMING_SOURCE, id, name)
        store(follow, listOf(item("premiere", follow, ContentType.VIDEO, "The premiere", millisAt(ahead(days), 21))))
    }
}
