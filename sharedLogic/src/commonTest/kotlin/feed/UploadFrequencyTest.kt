package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UploadFrequencyTest {
    private fun uploads(creator: String, gap: Long, n: Int = 4, type: ContentType = ContentType.VIDEO) = (0 until n).map { FeedItem("a", "$creator-$it", creator, creator, type, "t", "https://x/$creator/$it", publishedAtMillis = 1 + it * gap) }

    @Test fun bucketsFollowTheGap() {
        assertEquals(UploadFrequency.DAILY, uploadFrequency(DAY_MILLIS))
        assertEquals(UploadFrequency.DAILY, uploadFrequency(36 * HOUR_MILLIS))
        assertEquals(UploadFrequency.FEW_PER_WEEK, uploadFrequency(3 * DAY_MILLIS))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(7 * DAY_MILLIS))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(14 * DAY_MILLIS))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(30 * DAY_MILLIS))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(null))
    }

    @Test fun bucketsFollowTheMediaFamily() {
        // videos: weekly covers up to the 14-day rare threshold, with no biweekly or monthly
        assertEquals(UploadFrequency.DAILY, uploadFrequency(36 * HOUR_MILLIS, ContentType.VIDEO))
        assertEquals(UploadFrequency.FEW_PER_WEEK, uploadFrequency(4 * DAY_MILLIS, ContentType.VIDEO))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(10 * DAY_MILLIS, ContentType.VIDEO))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(14 * DAY_MILLIS, ContentType.VIDEO))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(14 * DAY_MILLIS + 1, ContentType.VIDEO))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(30 * DAY_MILLIS, ContentType.VIDEO))

        // comics and the other family fold shorter gaps into Weekly and share the 45-day buckets
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(2 * DAY_MILLIS, ContentType.COMIC))
        for (type in listOf(ContentType.COMIC, ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK)) {
            assertEquals(UploadFrequency.WEEKLY, uploadFrequency(2 * DAY_MILLIS, type))
            assertEquals(UploadFrequency.WEEKLY, uploadFrequency(10 * DAY_MILLIS, type))
            assertEquals(UploadFrequency.BIWEEKLY, uploadFrequency(10 * DAY_MILLIS + 1, type))
            assertEquals(UploadFrequency.BIWEEKLY, uploadFrequency(20 * DAY_MILLIS, type))
            assertEquals(UploadFrequency.MONTHLY, uploadFrequency(20 * DAY_MILLIS + 1, type))
            assertEquals(UploadFrequency.MONTHLY, uploadFrequency(45 * DAY_MILLIS, type))
            assertEquals(UploadFrequency.RARELY, uploadFrequency(45 * DAY_MILLIS + 1, type))
        }

        // music folds shorter gaps into Monthly up to 120 days
        assertEquals(UploadFrequency.MONTHLY, uploadFrequency(10 * DAY_MILLIS, ContentType.MUSIC))
        assertEquals(UploadFrequency.MONTHLY, uploadFrequency(20 * DAY_MILLIS, ContentType.MUSIC))
        assertEquals(UploadFrequency.MONTHLY, uploadFrequency(100 * DAY_MILLIS, ContentType.MUSIC))
        assertEquals(UploadFrequency.MONTHLY, uploadFrequency(120 * DAY_MILLIS, ContentType.MUSIC))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(120 * DAY_MILLIS + 1, ContentType.MUSIC))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(130 * DAY_MILLIS, ContentType.MUSIC))

        // a series of videos uses the comics/other buckets
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(2 * DAY_MILLIS, ContentType.VIDEO, SubscriptionKind.SERIES))
        assertEquals(UploadFrequency.BIWEEKLY, uploadFrequency(14 * DAY_MILLIS, ContentType.VIDEO, SubscriptionKind.SERIES))
        assertEquals(UploadFrequency.MONTHLY, uploadFrequency(30 * DAY_MILLIS, ContentType.VIDEO, SubscriptionKind.SERIES))
        assertEquals(UploadFrequency.MONTHLY, uploadFrequency(45 * DAY_MILLIS, ContentType.VIDEO, SubscriptionKind.SERIES))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(45 * DAY_MILLIS + 1, ContentType.VIDEO, SubscriptionKind.SERIES))
    }

    @Test fun nullFamilyUsesTheVideoThresholds() {
        assertEquals(UploadFrequency.DAILY, uploadFrequency(36 * HOUR_MILLIS, null))
        assertEquals(UploadFrequency.FEW_PER_WEEK, uploadFrequency(4 * DAY_MILLIS, null))
        assertEquals(UploadFrequency.WEEKLY, uploadFrequency(14 * DAY_MILLIS, null))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(14 * DAY_MILLIS + 1, null))
        assertEquals(UploadFrequency.RARELY, uploadFrequency(30 * DAY_MILLIS, null, SubscriptionKind.SERIES))
    }

    @Test fun pausedWhenThreeGapsPassWithoutAnUpload() {
        val gap = DAY_MILLIS
        val newest = 10 * DAY_MILLIS
        assertFalse(isPaused(gap, newest, newest + 3 * gap))
        assertTrue(isPaused(gap, newest, newest + 3 * gap + 1))
        assertFalse(isPaused(null, newest, newest + 10 * gap))
        assertFalse(isPaused(gap, null, newest + 10 * gap))
        assertFalse(isPaused(0, newest, newest + 10 * gap))
        assertFalse(isPaused(-gap, newest, newest + 10 * gap))
    }

    @Test fun offeredFrequenciesComeOnlyFromTheShownSubscriptions() {
        for (kind in FeedKind.entries) {
            assertEquals(emptyList(), offeredFrequencies(kind))
        }
        val subs = listOf(
            Subscription("a", "video-series", "video-series", uploadGapMillis = 14 * DAY_MILLIS, family = "VIDEO", kind = SubscriptionKind.SERIES),
            Subscription("a", "comic", "comic", uploadGapMillis = 2 * DAY_MILLIS, family = "COMIC"),
            Subscription("a", "music", "music", uploadGapMillis = 30 * DAY_MILLIS, family = "MUSIC"),
            Subscription("a", "podcast", "podcast", uploadGapMillis = 15 * DAY_MILLIS, family = "PODCAST"),
        )
        assertEquals(emptyList(), offeredFrequencies(FeedKind.VIDEOS, subs))
        assertEquals(listOf(UploadFrequency.BIWEEKLY), offeredFrequencies(FeedKind.SERIES, subs))
        assertEquals(listOf(UploadFrequency.WEEKLY), offeredFrequencies(FeedKind.COMICS, subs))
        assertEquals(listOf(UploadFrequency.MONTHLY), offeredFrequencies(FeedKind.MUSIC, subs))
        assertEquals(listOf(UploadFrequency.BIWEEKLY), offeredFrequencies(FeedKind.PODCASTS, subs))
        assertEquals(
            listOf(UploadFrequency.WEEKLY, UploadFrequency.BIWEEKLY, UploadFrequency.MONTHLY),
            offeredFrequencies(FeedKind.DYNAMIC, subs),
        )
        assertEquals(
            listOf(UploadFrequency.WEEKLY, UploadFrequency.BIWEEKLY, UploadFrequency.MONTHLY),
            offeredFrequencies(FeedKind.AUTOMATIC, subs),
        )
    }

    @Test fun everySubscriptionBucketIsOfferedByItsKindAndDynamic() {
        val gaps = listOf(null, 1 * DAY_MILLIS, 4 * DAY_MILLIS, 10 * DAY_MILLIS, 14 * DAY_MILLIS, 15 * DAY_MILLIS, 20 * DAY_MILLIS, 45 * DAY_MILLIS, 46 * DAY_MILLIS, 120 * DAY_MILLIS, 121 * DAY_MILLIS)
        for (family in ContentType.entries) {
            for (kind in SubscriptionKind.entries) {
                for (gap in gaps) {
                    val sub = Subscription("a", "sub", "sub", uploadGapMillis = gap, family = family.name, kind = kind)
                    val bucket = uploadFrequency(gap, family, kind)
                    val offered = offeredFrequencies(sub.feedKind(family), listOf(sub))
                    assertTrue(bucket in offered, "$family $kind gap $gap: $bucket not in $offered")
                    assertTrue(bucket in offeredFrequencies(FeedKind.DYNAMIC, listOf(sub)), "$family $kind gap $gap: $bucket not in Dynamic")
                }
            }
        }
    }

    @Test fun dynamicAndAutomaticOfferOnlyTheBucketsPresentAmongSubscriptions() {
        val subs = listOf(
            Subscription("a", "daily", "daily", uploadGapMillis = DAY_MILLIS, family = "VIDEO"),
            Subscription("a", "few", "few", uploadGapMillis = 3 * DAY_MILLIS, family = "VIDEO"),
            Subscription("a", "weekly", "weekly", uploadGapMillis = 2 * DAY_MILLIS, family = "COMIC"),
            Subscription("a", "biweekly", "biweekly", uploadGapMillis = 15 * DAY_MILLIS, family = "COMIC"),
            Subscription("a", "monthly", "monthly", uploadGapMillis = 100 * DAY_MILLIS, family = "MUSIC"),
            Subscription("a", "rarely", "rarely", family = "MUSIC"),
            Subscription("a", "missing-gap", "missing-gap", family = "VIDEO"),
        )
        for (kind in listOf(FeedKind.DYNAMIC, FeedKind.AUTOMATIC)) {
            assertEquals(UploadFrequency.entries, offeredFrequencies(kind, subs))
        }
        val partial = listOf(
            Subscription("a", "weekly", "weekly", uploadGapMillis = 2 * DAY_MILLIS, family = "COMIC"),
            Subscription("a", "rarely", "rarely", family = "MUSIC"),
            Subscription("a", "video", "video", uploadGapMillis = 7 * DAY_MILLIS),
        )
        assertEquals(listOf(UploadFrequency.WEEKLY, UploadFrequency.RARELY), offeredFrequencies(FeedKind.DYNAMIC, partial))
        assertEquals(listOf(UploadFrequency.WEEKLY, UploadFrequency.RARELY), offeredFrequencies(FeedKind.AUTOMATIC, partial))
    }

    @Test fun feedKeepsTheChosenFrequenciesAndStoresGapsOnWrite() = runBlocking<Unit> {
        val l = testGraph()
        val gaps = mapOf("daily" to DAY_MILLIS, "few" to 3 * DAY_MILLIS, "weekly" to 7 * DAY_MILLIS, "monthly" to 30 * DAY_MILLIS)
        l.db.subscriptions().insertIgnore((gaps.keys + "new").map { Subscription("a", it, it) })
        for ((c, gap) in gaps) l.feedWrites.store(uploads(c, gap))
        l.feedWrites.store(uploads("new", DAY_MILLIS, n = 2))
        assertEquals(30 * DAY_MILLIS, l.db.subscriptions().get("a", "monthly")?.uploadGapMillis)
        assertNull(l.db.subscriptions().get("a", "new")?.uploadGapMillis)
        assertEquals("VIDEO", l.db.subscriptions().get("a", "monthly")?.family)

        suspend fun creators(vararg f: UploadFrequency) = l.feed.items(FeedFilter(frequencies = f.toSet())).first().map { it.creatorId }.toSet()
        assertEquals(setOf("daily"), creators(UploadFrequency.DAILY))
        assertEquals(setOf("few", "weekly"), creators(UploadFrequency.FEW_PER_WEEK, UploadFrequency.WEEKLY))
        assertEquals(setOf("monthly", "new"), creators(UploadFrequency.RARELY))
        assertEquals(gaps.keys + "new", creators())
    }

    @Test fun musicGapsCountReleasesNotTracksAndStoreTheFamily() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "music", "music")))
        val days = listOf(0L, 0L, 0L, 10 * DAY_MILLIS, 10 * DAY_MILLIS, 20 * DAY_MILLIS)
        val items = days.mapIndexed { i, day ->
            FeedItem("a", "m$i", "music", "music", ContentType.MUSIC, "t", "u", publishedAtMillis = day + (i + 1) * HOUR_MILLIS, fetchedAtMillis = 1)
        }
        l.feedWrites.store(items)
        val sub = l.db.subscriptions().get("a", "music")
        assertEquals("MUSIC", sub?.family)
        assertEquals(10 * DAY_MILLIS, sub?.uploadGapMillis)
    }

    @Test fun theFamilyIsTheMostCommonTypeAndATieGoesToTheNewestItem() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "tie", "tie")))
        l.feedWrites.store(
            listOf(
                FeedItem("a", "v1", "tie", "tie", ContentType.VIDEO, "t", "u", publishedAtMillis = 1 * DAY_MILLIS, fetchedAtMillis = 1 * DAY_MILLIS),
                FeedItem("a", "v2", "tie", "tie", ContentType.VIDEO, "t", "u", publishedAtMillis = 2 * DAY_MILLIS, fetchedAtMillis = 2 * DAY_MILLIS),
                FeedItem("a", "c1", "tie", "tie", ContentType.COMIC, "t", "u", publishedAtMillis = 3 * DAY_MILLIS, fetchedAtMillis = 3 * DAY_MILLIS),
                FeedItem("a", "c2", "tie", "tie", ContentType.COMIC, "t", "u", publishedAtMillis = 4 * DAY_MILLIS, fetchedAtMillis = 4 * DAY_MILLIS),
            ),
        )
        assertEquals("COMIC", l.db.subscriptions().get("a", "tie")?.family)
        assertEquals(1 * DAY_MILLIS, l.db.subscriptions().get("a", "tie")?.uploadGapMillis)
    }

    @Test fun theFrequencyFilterUsesTheStoredFamily() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(
            listOf("video", "comic", "music", "pod").map { Subscription("a", it, it) },
        )
        // 30-day gaps: monthly for comics, music and podcasts, rarely for videos
        l.feedWrites.store(uploads("video", 30 * DAY_MILLIS, type = ContentType.VIDEO))
        l.feedWrites.store(uploads("comic", 30 * DAY_MILLIS, type = ContentType.COMIC))
        l.feedWrites.store(uploads("music", 30 * DAY_MILLIS, type = ContentType.MUSIC))
        l.feedWrites.store(uploads("pod", 30 * DAY_MILLIS, type = ContentType.PODCAST))

        suspend fun creators(vararg f: UploadFrequency) = l.feed.items(FeedFilter(frequencies = f.toSet())).first().map { it.creatorId }.toSet()
        assertEquals(setOf("comic", "music", "pod"), creators(UploadFrequency.MONTHLY))
        assertEquals(setOf("video"), creators(UploadFrequency.RARELY))
        assertEquals("COMIC", l.db.subscriptions().get("a", "comic")?.family)
        assertEquals("PODCAST", l.db.subscriptions().get("a", "pod")?.family)
    }

    @Test fun allGapsFollowTheFeed() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "c")))
        l.db.feed().upsertAll(uploads("c", 7 * DAY_MILLIS))
        l.feedWrites.storeAllUploadGaps()
        assertEquals(7 * DAY_MILLIS, l.db.subscriptions().get("a", "c")?.uploadGapMillis)
        assertEquals("VIDEO", l.db.subscriptions().get("a", "c")?.family)
    }
}
