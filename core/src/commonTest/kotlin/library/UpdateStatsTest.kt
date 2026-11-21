package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.core.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class UpdateStatsTest {
    private val now = 400 * DAY_MILLIS

    private suspend fun library(): Library {
        val l = testLibrary(now = now)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "watched", "W"), Subscription("a", "idle", "I"), Subscription("b", "x", "X")))
        l.db.history().upsert(HistoryEntry("a", "v1", ContentType.VIDEO, "v1", "https://x/v1", creatorId = "watched", lastWatchedAtMillis = now - DAY_MILLIS))
        l.db.feed().upsertAll((0..3).map { FeedItem("a", "u$it", "watched", "W", ContentType.VIDEO, "u$it", "https://x/u$it", publishedAtMillis = now - it * 7 * DAY_MILLIS, fetchedAtMillis = now) })
        return l
    }

    @Test fun overviewCountsTiersPerSource() = runBlocking<Unit> {
        val l = library()
        l.set(sourceStatsPref("a"), SourceStats().withCalls(CallCount(12, 2), now))
        val all = l.updateOverview().first().associateBy { it.source }
        val a = all.getValue("a")
        assertEquals(2, a.subscriptions)
        assertEquals(mapOf(WatchTier.FREQUENT to 1, WatchTier.RARE to 1), a.tiers)
        assertEquals(CallCount(12, 2), a.calls24h)
        assertEquals(RateLimit.Auto, a.limit)
        assertFalse(a.heavy)
        assertEquals(1, all.getValue("b").subscriptions)
        assertEquals("a", l.updateOverview().first().first().source)
        l.set(sourceStatsPref("b"), SourceStats(heavy = true))
        assertEquals(l.isHeavyLoad("b"), l.updateOverview().first().first { it.source == "b" }.heavy)
    }

    @Test fun channelLinesCarryCadenceAndNextCheck() = runBlocking<Unit> {
        val l = library()
        l.db.subscriptions().setRefreshed("a", "watched", now, null)
        val lines = l.channelUpdates("a")
        assertEquals(listOf("watched", "idle"), lines.map { it.sub.creatorId })
        val watched = lines.first()
        assertEquals(7 * DAY_MILLIS, watched.cadence?.typicalGapMillis)
        assertEquals(now + 7 * DAY_MILLIS * 2 / 3, watched.nextCheckAt)
        assertNull(lines.last().cadence)
        assertEquals(0L, lines.last().nextCheckAt)
    }

    @Test fun tierCadencesAreEditable() = runBlocking<Unit> {
        val l = testLibrary()
        assertEquals(TierCadences(), l.tierCadences().first())
        l.set(tierCadencePref(WatchTier.RARE), 3 * DAY_MILLIS)
        assertEquals(3 * DAY_MILLIS, l.tierCadences().first().rare)
        assertFalse(tierCadencePref(WatchTier.RARE).deviceOnly)
        assertFalse(SmartUpdatesPref.deviceOnly)
    }
}
