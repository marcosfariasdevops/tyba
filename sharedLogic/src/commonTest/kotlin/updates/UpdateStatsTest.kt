package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deviceOnly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nextCheckAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withCalls
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UpdateStatsTest {
    private val now = 400 * DAY_MILLIS

    private suspend fun graph(): TestGraph {
        val l = testGraph(now = now)
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "watched", "W"), Subscription("a", "idle", "I"), Subscription("b", "x", "X")))
        l.db.history().upsert(HistoryEntry("a", "v1", ContentType.VIDEO, "v1", "https://x/v1", creatorId = "watched", lastWatchedAtMillis = now - DAY_MILLIS))
        l.db.feed().upsertAll((0..3).map { FeedItem("a", "u$it", "watched", "W", ContentType.VIDEO, "u$it", "https://x/u$it", publishedAtMillis = now - it * 7 * DAY_MILLIS, fetchedAtMillis = now) })
        return l
    }

    @Test fun overviewCountsTiersPerSource() = runBlocking<Unit> {
        val l = graph()
        l.prefs.set(sourceStatsPref("a"), SourceStats().withCalls(CallCount(12, 2), now))
        val all = l.feed.updateOverview().first().associateBy { it.source }
        val a = all.getValue("a")
        assertEquals(2, a.subscriptions)
        assertEquals(mapOf(WatchTier.FREQUENT to 1, WatchTier.RARE to 1), a.tiers)
        assertEquals(CallCount(12, 2), a.calls24h)
        assertEquals(RateLimit.Auto, a.limit)
        assertFalse(a.heavy)
        assertEquals(1, all.getValue("b").subscriptions)
        assertEquals("a", l.feed.updateOverview().first().first().source)
        l.prefs.set(sourceStatsPref("b"), SourceStats(heavy = true))
        assertEquals(l.networkPolicy.isHeavyLoad("b"), l.feed.updateOverview().first().first { it.source == "b" }.heavy)
    }

    @Test fun channelLinesCarryCadenceAndNextCheck() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().setRefreshed("a", "watched", now, null)
        val lines = l.feed.channelUpdates("a")
        assertEquals(listOf("watched", "idle"), lines.map { it.sub.creatorId })
        val watched = lines.first()
        assertEquals(7 * DAY_MILLIS, watched.cadence?.typicalGapMillis)
        // why: four weekly uploads at the same time make a weekly slot, which decides the next check instead of the gap
        assertNotNull(watched.slot)
        assertEquals(nextCheckAt(now, watched.cadence, watched.slot), watched.nextCheckAt)
        assertNull(lines.last().cadence)
        assertEquals(0L, lines.last().nextCheckAt)
    }

    @Test fun smartUpdatesIsSynced() = assertFalse(SmartUpdatesPref.deviceOnly)
}
