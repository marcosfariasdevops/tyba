package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WEEK: Long = 7 * DAY_MILLIS

private fun channel(id: String, gap: Long?, kind: SubscriptionKind = SubscriptionKind.CHANNEL, family: String? = null) = Subscription("s", id, id, uploadGapMillis = gap, family = family, kind = kind)

private fun sharesOf(vararg subs: Subscription): Map<SubKey, FeedShare> = feedShares(subs.toList())

class FeedShareTest {
    @Test fun noSubscriptionsHaveNoShares() {
        assertTrue(feedShares(emptyList()).isEmpty())
    }

    @Test fun aSubscriptionAloneIsNeverDrowned() {
        assertEquals(FeedShare(24.0, 1.0, drowned = false), sharesOf(channel("hourly", HOUR_MILLIS)).getValue(SubKey("s", "hourly")))
        assertEquals(FeedShare(0.0, 0.0, drowned = false), sharesOf(channel("unknown", null)).getValue(SubKey("s", "unknown")))
    }

    @Test fun aChannelWithoutAGapHasNoVolumeAndNoShare() {
        val shares = sharesOf(channel("known", DAY_MILLIS), channel("unknown", null))
        val unknown = shares.getValue(SubKey("s", "unknown"))
        assertEquals(0.0, unknown.itemsPerDay)
        assertEquals(0.0, unknown.share)
        assertEquals(1.0, shares.getValue(SubKey("s", "known")).share)
    }

    @Test fun aSubscriptionWithoutAGapIsDrownedNextToAnother() {
        val shares = sharesOf(channel("busy", HOUR_MILLIS), channel("new", null), channel("unwalked", null, SubscriptionKind.SERIES))
        assertTrue(shares.getValue(channel("new", null).key).drowned)
        assertTrue(shares.getValue(channel("unwalked", null).key).drowned)
    }

    @Test fun aZeroOrNegativeGapCountsAsNoGap() {
        val shares = sharesOf(channel("zero", 0L), channel("negative", -DAY_MILLIS))
        assertTrue(shares.values.all { it.itemsPerDay == 0.0 && it.share == 0.0 })
    }

    @Test fun noVolumeGivesEverySubscriptionNoShare() {
        val shares = sharesOf(channel("a", null), channel("b", null))
        assertTrue(shares.values.all { it.share == 0.0 })
    }

    @Test fun aDailyChannelWithMostOfTheVolumeIsNotDrowned() {
        val daily = sharesOf(channel("hourly", HOUR_MILLIS), channel("weekly", WEEK)).getValue(SubKey("s", "hourly"))
        assertTrue(daily.share > 0.9)
        assertFalse(daily.drowned)
    }

    @Test fun aWeeklyChannelUnderTwoPercentIsDrowned() {
        val weekly = sharesOf(channel("hourly", HOUR_MILLIS), channel("weekly", WEEK)).getValue(SubKey("s", "weekly"))
        assertTrue(weekly.share < DROWNED_CHANNEL_SHARE, "share was ${weekly.share}")
        assertTrue(weekly.drowned)
    }

    @Test fun aWeeklyChannelOverTwoPercentIsNotDrowned() {
        // why: 1/7 of a day against 1/3 gives the weekly channel 30% of the Feed
        val weekly = sharesOf(channel("weekly", WEEK), channel("few", 3 * DAY_MILLIS)).getValue(SubKey("s", "weekly"))
        assertTrue(weekly.share >= DROWNED_CHANNEL_SHARE, "share was ${weekly.share}")
        assertFalse(weekly.drowned)
    }

    @Test fun aRarelyChannelUnderTwoPercentIsDrowned() {
        val monthly = sharesOf(channel("hourly", HOUR_MILLIS), channel("monthly", 30 * DAY_MILLIS)).getValue(SubKey("s", "monthly"))
        assertTrue(monthly.share < DROWNED_CHANNEL_SHARE, "share was ${monthly.share}")
        assertTrue(monthly.drowned)
    }

    @Test fun aWeeklyOtherFamilyChannelUnderTwoPercentIsNotDrowned() {
        val weekly = sharesOf(channel("hourly", HOUR_MILLIS), channel("weekly", WEEK, family = "PODCAST")).getValue(SubKey("s", "weekly"))
        assertTrue(weekly.share < DROWNED_CHANNEL_SHARE, "share was ${weekly.share}")
        assertFalse(weekly.drowned)
    }

    @Test fun aMonthlyMusicChannelUnderTwoPercentIsNotDrowned() {
        val monthly = sharesOf(channel("hourly", HOUR_MILLIS), channel("monthly", 60 * DAY_MILLIS, family = "MUSIC")).getValue(SubKey("s", "monthly"))
        assertTrue(monthly.share < DROWNED_CHANNEL_SHARE, "share was ${monthly.share}")
        assertFalse(monthly.drowned)
    }

    @Test fun aRarelyOtherFamilyChannelUnderTwoPercentIsDrowned() {
        val rare = sharesOf(channel("hourly", HOUR_MILLIS), channel("rare", 50 * DAY_MILLIS, family = "PODCAST")).getValue(SubKey("s", "rare"))
        assertTrue(rare.share < DROWNED_CHANNEL_SHARE, "share was ${rare.share}")
        assertTrue(rare.drowned)
    }

    @Test fun aWeeklyVideoChannelUnderTwoPercentIsDrowned() {
        val weekly = sharesOf(channel("hourly", HOUR_MILLIS), channel("weekly", WEEK, family = "VIDEO")).getValue(SubKey("s", "weekly"))
        assertTrue(weekly.share < DROWNED_CHANNEL_SHARE, "share was ${weekly.share}")
        assertTrue(weekly.drowned)
    }

    @Test fun aSeriesUnderTenPercentIsDrowned() {
        val series = sharesOf(
            channel("hourly", HOUR_MILLIS),
            channel("also-hourly", HOUR_MILLIS),
            channel("series", 30 * DAY_MILLIS, SubscriptionKind.SERIES),
        ).getValue(SubKey("s", "series"))
        assertTrue(series.share < DROWNED_SERIES_SHARE, "share was ${series.share}")
        assertTrue(series.drowned)
    }

    @Test fun aSeriesOverTenPercentIsNotDrowned() {
        val series = sharesOf(
            channel("series", DAY_MILLIS, SubscriptionKind.SERIES),
            channel("monthly", 30 * DAY_MILLIS),
        ).getValue(SubKey("s", "series"))
        assertTrue(series.share >= DROWNED_SERIES_SHARE, "share was ${series.share}")
        assertFalse(series.drowned)
    }

    @Test fun sharesSumToOneWhenTheFeedHasVolume() {
        val shares = sharesOf(
            channel("hourly", HOUR_MILLIS),
            channel("weekly", WEEK),
            channel("series", 30 * DAY_MILLIS, SubscriptionKind.SERIES),
            channel("unknown", null),
        )
        assertEquals(1.0, shares.values.sumOf { it.share }, 1e-9)
    }

    @Test fun sharesRecomputeWhenARoundEndsAndNotWhileItRuns() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(channel("hourly", HOUR_MILLIS))
        val state = l.get<RefreshState>()
        l.get<FeedShares>().shares().test {
            assertEquals(setOf(SubKey("s", "hourly")), awaitItem().keys)
            state.updates.value = UpdatesState(running = true)
            l.db.subscriptions().upsert(channel("weekly", WEEK))
            // why: the row must be in the database before the check, or its write could reach the flow after it and read as the round's end
            assertEquals(2, l.db.subscriptions().observe().first { it.size == 2 }.size)
            expectNoEvents()
            state.updates.value = UpdatesState()
            // why: the write's own emission was dropped while the round ran, so the end of the round reads it whenever the two arrive either way
            var after = awaitItem()
            while (after.size != 2) after = awaitItem()
            assertEquals(setOf(SubKey("s", "hourly"), SubKey("s", "weekly")), after.keys)
            assertTrue(after.getValue(SubKey("s", "weekly")).drowned)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
