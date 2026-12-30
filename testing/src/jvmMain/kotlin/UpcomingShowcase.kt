package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant

private const val SOURCE = "fake-tube"

/**
 * Follows with a release rhythm each, for Upcoming at [now] (docs/ui.md), with [thumbs] as their covers: a late comic, a premiere tonight, weekly, biweekly and monthly ones,
 * a rare book and three channels that post daily, with a finished, a started and a new release behind them.
 */
public fun upcomingShowcase(thumbs: Thumbs, now: Long): Scenario = Scenario { f ->
    val db = f.graph.db
    val today = localDateOf(now, systemTimeZone())
    fun at(daysAgo: Int, hour: Int) = LocalDateTime(today.minus(daysAgo, DateTimeUnit.DAY), LocalTime(hour, 0)).toInstant(systemTimeZone(), TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

    // why: each list is the days since its releases, oldest first, so the last one of a series is its newest entry
    suspend fun follow(id: String, name: String, type: ContentType, art: String, days: List<Int>, hour: Int = 12, series: Boolean = false, first: Int = 1, title: (Int) -> String): List<FeedItem> {
        val sub = Subscription(SOURCE, "up-$id", name, avatar = art, addedAtMillis = at(days.first(), 0), lastRefreshMillis = now, family = type.name, kind = if (series) SubscriptionKind.SERIES else SubscriptionKind.CHANNEL, ongoing = if (series) true else null)
        val items = days.mapIndexed { i, ago ->
            val n = first + i
            FeedItem(
                SOURCE, "up-$id-$n", sub.creatorId, name, type, title(n), "https://fake-tube.example.com/$id/$n",
                thumbnail = art, publishedAtMillis = at(ago, hour), fetchedAtMillis = minOf(at(ago, hour), now), entry = if (series) EntryRef(sub.creatorId, name, "s1", 1, n.toDouble()) else null,
            )
        }
        db.subscriptions().upsert(sub)
        db.feed().upsertAll(items)
        return items
    }
    follow("late", "Night Shift", ContentType.COMIC, thumbs.thumb(1), listOf(42, 32, 22, 12), series = true, first = 31) { "Chapter $it" }
    follow("live", "Chess After Dark", ContentType.VIDEO, thumbs.thumb(4), listOf(0), hour = 23) { "Late night coding" }
    follow("podcast", "Slow Software Stories", ContentType.PODCAST, thumbs.square(4), listOf(42, 35, 28, 21, 14, 7), hour = 18) { "Story $it" }
    val comic = follow("weekly", "Lantern Street", ContentType.COMIC, thumbs.thumb(5), listOf(41, 34, 27, 20, 13, 6), series = true, first = 12) { "Chapter $it" }
    val videos = follow("videos", "Mountain Daily", ContentType.VIDEO, thumbs.thumb(2), listOf(40, 33, 26, 19, 12, 5), hour = 17) { "Trail notes, part $it" }
    follow("biweekly", "Harbor Lights", ContentType.VIDEO, thumbs.thumb(6), listOf(48, 35, 20, 6), series = true) { "Episode $it: the long way to the pier" }
    follow("monthly", "Paper Moon Station", ContentType.VIDEO, thumbs.thumb(0), listOf(106, 77, 44, 14), series = true, first = 5) { "Episode $it: a ticket for two" }
    follow("rare", "The Harbor Almanac", ContentType.BOOK, thumbs.thumb(7), listOf(224, 163, 105, 44), series = true) { "Volume $it" }
    listOf("Morning Wire", "Market Minute", "Daily Puzzle").forEachIndexed { i, name -> follow("daily$i", name, ContentType.VIDEO, thumbs.thumb(i), (20 downTo 1).toList(), hour = 9 + i) { "Issue $it" } }
    db.releaseDates().upsertAll(db.releaseDates().inFeed(now))
    f.at(now) {
        history.markWatched(comic.last().toPlayItem())
        history.recordProgress(videos.last().toPlayItem(), 60_000, 600_000, live = false)
    }
}
