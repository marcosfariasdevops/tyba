package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The feed's frequency filter compares the SQL buckets of `FREQUENCY_OF_GAP` with `uploadFrequency`. */
class FeedFrequencyFilterTest {
    private data class Case(val family: String?, val kind: SubscriptionKind, val gap: Long?, val expected: UploadFrequency)

    @Test fun theFrequencyFilterBucketsMatchUploadFrequency() = runBlocking<Unit> {
        val l = testGraph()
        val cases = mapOf(
            "comic-2d" to Case("COMIC", SubscriptionKind.CHANNEL, 2 * DAY_MILLIS, UploadFrequency.WEEKLY),
            "music-20d" to Case("MUSIC", SubscriptionKind.CHANNEL, 20 * DAY_MILLIS, UploadFrequency.MONTHLY),
            "music-100d" to Case("MUSIC", SubscriptionKind.CHANNEL, 100 * DAY_MILLIS, UploadFrequency.MONTHLY),
            "music-130d" to Case("MUSIC", SubscriptionKind.CHANNEL, 130 * DAY_MILLIS, UploadFrequency.RARELY),
            "series-30d" to Case("VIDEO", SubscriptionKind.SERIES, 30 * DAY_MILLIS, UploadFrequency.MONTHLY),
            "null-family-daily" to Case(null, SubscriptionKind.CHANNEL, DAY_MILLIS, UploadFrequency.DAILY),
            "null-family-weekly" to Case(null, SubscriptionKind.CHANNEL, 7 * DAY_MILLIS, UploadFrequency.WEEKLY),
            "null-family-rarely" to Case(null, SubscriptionKind.CHANNEL, 30 * DAY_MILLIS, UploadFrequency.RARELY),
            "unknown-family-weekly" to Case("UNKNOWN", SubscriptionKind.CHANNEL, 7 * DAY_MILLIS, UploadFrequency.WEEKLY),
            "unknown-family-rarely" to Case("UNKNOWN", SubscriptionKind.CHANNEL, 30 * DAY_MILLIS, UploadFrequency.RARELY),
            "no-gap" to Case("VIDEO", SubscriptionKind.CHANNEL, null, UploadFrequency.RARELY),
        )
        for ((id, c) in cases) {
            l.db.subscriptions().upsert(Subscription("a", id, id, uploadGapMillis = c.gap, family = c.family, kind = c.kind))
            l.db.feed().upsertAll(listOf(FeedItem("a", id, id, id, ContentType.VIDEO, id, "https://x/$id", publishedAtMillis = 1)))
            assertEquals(c.expected, uploadFrequency(c.gap, contentTypeOf(c.family), c.kind), id)
        }
        for (frequency in UploadFrequency.entries) {
            val got = l.feed.items(FeedFilter(frequencies = setOf(frequency))).first().map { it.itemId }.toSet()
            assertEquals(cases.filterValues { it.expected == frequency }.keys, got, frequency.name)
        }
    }
}
