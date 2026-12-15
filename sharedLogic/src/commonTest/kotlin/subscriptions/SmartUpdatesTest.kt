package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelSignals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HOUR_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MAX_UNCHECKED_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UNWATCHED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadCadence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Watch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nextCheckAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.planRound
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceLimitError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.uploadCadence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.watchTiers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 400 * DAY_MILLIS

private fun view(creator: String, at: Long, id: String = "$creator-$at") = HistoryEntry("a", id, ContentType.VIDEO, id, "https://x/$id", creatorId = creator, lastWatchedAtMillis = at)

private fun sub(creator: String, lastCheck: Long? = null, added: Long = 0, error: String? = null) = Subscription("a", creator, creator, addedAtMillis = added, lastRefreshMillis = lastCheck, lastError = error)

class SmartUpdatesTest {
    @Test fun tiersComeFromTheNewestView() {
        val w = watchTiers(
            listOf(view("f", NOW - 2 * DAY_MILLIS), view("o", NOW - 90 * DAY_MILLIS), view("r", NOW - 200 * DAY_MILLIS), view("o", NOW - 300 * DAY_MILLIS)),
            NOW,
        )
        assertEquals(WatchTier.FREQUENT, w.getValue(SubKey("a", "f")).tier)
        assertEquals(WatchTier.OCCASIONAL, w.getValue(SubKey("a", "o")).tier)
        assertEquals(WatchTier.RARE, w.getValue(SubKey("a", "r")).tier)
        assertNull(w[SubKey("a", "fresh-import")])
    }

    @Test fun recentViewsWeighMore() {
        val w = watchTiers(listOf(view("today", NOW), view("lastMonth", NOW - 28 * DAY_MILLIS, "1"), view("lastMonth", NOW - 28 * DAY_MILLIS + 1, "2")), NOW)
        assertTrue(w.getValue(SubKey("a", "today")).score > w.getValue(SubKey("a", "lastMonth")).score)
    }

    @Test fun cadenceIsTheMedianGap() {
        val c = uploadCadence(listOf(0L, 10L, 20L, 50L, 50L))!!
        assertEquals(10L, c.typicalGapMillis)
        assertEquals(50L, c.lastUploadMillis)
        assertEquals(15L, uploadCadence(listOf(0L, 10L, 30L))!!.typicalGapMillis)
    }

    @Test fun fewerThanThreeUploadsHaveNoCadence() {
        assertNull(uploadCadence(listOf(1L, 2L)))
        assertNull(uploadCadence(listOf(5L, 5L, 5L)))
    }

    @Test fun monthlyChannelWaitsTwoThirdsOfItsGapThenDaily() {
        val monthly = UploadCadence(30 * DAY_MILLIS, lastUploadMillis = NOW)
        assertEquals(NOW + 20 * DAY_MILLIS, nextCheckAt(NOW, monthly))
        assertEquals(NOW + 20 * DAY_MILLIS, nextCheckAt(NOW + 19 * DAY_MILLIS, monthly))
        assertEquals(NOW + 21 * DAY_MILLIS, nextCheckAt(NOW + 20 * DAY_MILLIS, monthly))
    }

    @Test fun busyChannelIsCheckedOftenWhateverItsWatchTier() {
        val hourly = UploadCadence(4 * HOUR_MILLIS, lastUploadMillis = NOW - 3 * HOUR_MILLIS)
        assertEquals(NOW + HOUR_MILLIS, nextCheckAt(NOW, hourly))
        val signals = mapOf(SubKey("a", "busy") to ChannelSignals(UNWATCHED, hourly))
        val plan = planRound(listOf(sub("busy", NOW - 2 * HOUR_MILLIS)), signals, NOW, RefreshMode.SMART, smart = true)
        assertEquals(listOf("busy"), plan.due.map { it.creatorId })
    }

    @Test fun watchedChannelWaitsForItsUploadCadence() {
        val weekly = UploadCadence(7 * DAY_MILLIS, lastUploadMillis = NOW - DAY_MILLIS)
        val signals = mapOf(SubKey("a", "fav") to ChannelSignals(Watch(WatchTier.FREQUENT, 9.0), weekly))
        val plan = planRound(listOf(sub("fav", NOW - HOUR_MILLIS)), signals, NOW, RefreshMode.SMART, smart = true)
        assertEquals(listOf(SubKey("a", "fav")), plan.skippedByCadence)
    }

    @Test fun neverMoreThanThirtyDaysUnchecked() {
        val yearly = UploadCadence(365 * DAY_MILLIS, lastUploadMillis = NOW)
        assertEquals(NOW + MAX_UNCHECKED_MILLIS, nextCheckAt(NOW, yearly))
    }

    @Test fun withoutCadenceItIsCheckedDaily() {
        assertEquals(0L, nextCheckAt(null, null))
        assertEquals(NOW + DAY_MILLIS, nextCheckAt(NOW, null))
    }

    @Test fun roundWalksTiersMostWatchedFirstAndKeepsImportOrder() {
        val subs = listOf(sub("rare2", added = 2), sub("occ"), sub("rare1", added = 1), sub("freq"), sub("freqMore"))
        val signals = mapOf(
            SubKey("a", "freq") to ChannelSignals(Watch(WatchTier.FREQUENT, 1.0)),
            SubKey("a", "freqMore") to ChannelSignals(Watch(WatchTier.FREQUENT, 3.0)),
            SubKey("a", "occ") to ChannelSignals(Watch(WatchTier.OCCASIONAL, 0.1)),
        )
        val plan = planRound(subs, signals, NOW, RefreshMode.SMART, smart = true)
        assertEquals(listOf("freqMore", "freq", "occ", "rare1", "rare2"), plan.due.map { it.creatorId })
    }

    @Test fun roundSkipsWhatIsNotDueAndCountsWhy() {
        val justChecked = NOW - HOUR_MILLIS
        val subs = listOf(
            sub("freq", justChecked),
            sub("rare", justChecked),
            sub("monthly", justChecked),
            sub("failed", justChecked, error = "boom"),
            sub("limited", justChecked, error = sourceLimitError(NOW - 1)),
            sub("limitedLater", justChecked, error = sourceLimitError(NOW + HOUR_MILLIS)),
        )
        val signals = mapOf(
            SubKey("a", "freq") to ChannelSignals(Watch(WatchTier.FREQUENT, 1.0)),
            SubKey("a", "monthly") to ChannelSignals(Watch(WatchTier.FREQUENT, 1.0), UploadCadence(30 * DAY_MILLIS, NOW - DAY_MILLIS)),
        )
        val plan = planRound(subs, signals, NOW, RefreshMode.SMART, smart = true)
        assertEquals(setOf("failed", "limited"), plan.due.map { it.creatorId }.toSet())
        assertEquals(setOf("freq", "rare", "monthly"), plan.skippedByCadence.map { it.creatorId }.toSet())
    }

    @Test fun refreshAllAndSmartOffTakeEverything() {
        val subs = listOf(sub("b", NOW), sub("a", NOW))
        assertEquals(2, planRound(subs, emptyMap(), NOW, RefreshMode.ALL, smart = true).due.size)
        assertEquals(subs, planRound(subs, emptyMap(), NOW, RefreshMode.SMART, smart = false).due)
    }

    @Test fun sourceLimitIsNotAFailure() {
        val limited = sub("x", error = sourceLimitError(1234))
        assertEquals(1234L, limited.sourceLimitRetryAt())
        assertTrue(!limited.failed)
        assertTrue(sub("y", error = "boom").failed)
        assertNull(sub("z").sourceLimitRetryAt())
    }
}
