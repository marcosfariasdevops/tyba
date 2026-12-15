package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HEAVY_SUBSCRIPTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HOUR_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HourCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.currentImagePrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deviceOnly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.heavyLoad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.last24h
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceLimitError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.thumbnailQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.thumbnailQualityNow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.underHeavyLoad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withCalls
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeavyLoadTest {
    @Test fun sizeTriggersHeavyLoad() {
        assertFalse(heavyLoad(300, 0, 300, 0))
        assertTrue(heavyLoad(301, 0, 0, 0))
    }

    @Test fun repeatedRefusalsTriggerHeavyLoad() {
        assertFalse(heavyLoad(10, 2, 10, 0))
        assertTrue(heavyLoad(10, 3, 10, 0))
    }

    @Test fun moreThanATenthFailingTriggersHeavyLoad() {
        assertFalse(heavyLoad(100, 0, 100, 10))
        assertTrue(heavyLoad(100, 0, 100, 11))
        assertFalse(heavyLoad(100, 0, 0, 0))
    }

    @Test fun thumbnailsDropOneStepAndNeverBelowLow() {
        assertEquals(ImageQuality.LOW, ImagePrefs().underHeavyLoad()[ImageKind.THUMBNAIL])
        assertEquals(ImageQuality.MEDIUM, ImagePrefs(mapOf(ImageKind.THUMBNAIL to ImageQuality.HIGH)).underHeavyLoad()[ImageKind.THUMBNAIL])
        assertEquals(ImageQuality.LOW, ImagePrefs(mapOf(ImageKind.THUMBNAIL to ImageQuality.LOW)).underHeavyLoad()[ImageKind.THUMBNAIL])
        assertEquals(ImageQuality.MEDIUM, ImagePrefs().underHeavyLoad()[ImageKind.AVATAR])
    }

    @Test fun dataSaverStaysTheCeiling() = runBlocking<Unit> {
        val l = testGraph()
        l.prefs.set(meteredImagePref(ImageKind.THUMBNAIL), ImageQuality.MEDIUM)
        l.prefs.set(imageQualityPref(ImageKind.THUMBNAIL), ImageQuality.HIGH)
        l.device.metered.value = true
        assertEquals(ImageQuality.LOW, l.prefs.currentImagePrefs(l.device.metered.value).underHeavyLoad()[ImageKind.THUMBNAIL])
        l.device.metered.value = false
        assertEquals(ImageQuality.MEDIUM, l.prefs.currentImagePrefs(l.device.metered.value).underHeavyLoad()[ImageKind.THUMBNAIL])
    }

    @Test fun callsMergeIntoHoursAndAgeOut() {
        val h = HOUR_MILLIS
        val s = SourceStats().withCalls(CallCount(5, 1), 10 * h + 5).withCalls(CallCount(2, 0), 10 * h + 50).withCalls(CallCount(1, 1), 11 * h)
        assertEquals(listOf(HourCount(10 * h, 7, 1), HourCount(11 * h, 1, 1)), s.hours)
        assertEquals(CallCount(8, 2), s.last24h(11 * h))
        assertEquals(CallCount(1, 1), s.last24h(10 * h + DAY_MILLIS + 1))
        assertEquals(listOf(HourCount(11 * h, 1, 1)), s.withCalls(CallCount(), 10 * h + DAY_MILLIS).hours)
    }

    @Test fun sizeAloneMarksASourceHeavy() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore((0..HEAVY_SUBSCRIPTIONS).map { Subscription("big", "c$it", "c$it") })
        l.db.subscriptions().insertIgnore(listOf(Subscription("small", "c", "c"), Subscription(RSS_SOURCE, "https://h/x", "x")))
        assertTrue(l.networkPolicy.isHeavyLoad("big"))
        assertFalse(l.networkPolicy.isHeavyLoad("small"))
        assertFalse(l.networkPolicy.isHeavyLoad(RSS_SOURCE))
        l.prefs.set(sourceStatsPref("small"), SourceStats(heavy = true))
        assertTrue(l.networkPolicy.isHeavyLoad("small"))
        assertTrue(sourceStatsPref("small").deviceOnly)
    }

    @Test fun roundStoresStatsAndClearsHeavyLoadBelowTriggers() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "c1")))
        l.prefs.set(sourceStatsPref("a"), SourceStats(heavy = true))
        l.feed.refresh()
        val stats = l.sourceCalls.sourceStats("a").first()
        assertFalse(stats.heavy)
        assertEquals(1_000_000L, stats.lastRoundMillis)
        assertEquals(1_000_000L, stats.lastFullRefreshMillis)
    }

    @Test fun sourceLimitedChannelsAreNotListedAsFailed() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "c1", lastError = sourceLimitError(5)), Subscription("a", "c2", "c2", lastError = "boom")))
        assertEquals(listOf("c2"), l.subscriptions.failed().first().map { it.creatorId })
    }

    // why: the quality reads the settings held in memory, which follow a write a moment later
    private suspend fun <T> TestGraph.setAndWait(p: Pref<T>, v: T) {
        prefs.set(p, v)
        withTimeout(5_000) { prefs.prefState(p).first { it == v } }
    }

    @Test fun thumbnailQualityStepsDownUnderHeavyLoad() = runBlocking<Unit> {
        val l = testGraph()
        l.setAndWait(imageQualityPref(ImageKind.THUMBNAIL), ImageQuality.HIGH)
        assertEquals(ImageQuality.HIGH, l.prefs.thumbnailQuality("ext", l.device.metered).first())
        assertEquals(ImageQuality.HIGH, l.prefs.thumbnailQualityNow("ext", l.device.metered.value))
        l.setAndWait(sourceStatsPref("ext"), SourceStats(heavy = true))
        assertEquals(ImageQuality.MEDIUM, l.prefs.thumbnailQuality("ext", l.device.metered).first())
        assertEquals(ImageQuality.MEDIUM, l.prefs.thumbnailQualityNow("ext", l.device.metered.value))
        l.setAndWait(sourceStatsPref(RSS_SOURCE), SourceStats(heavy = true))
        assertEquals(ImageQuality.HIGH, l.prefs.thumbnailQuality(RSS_SOURCE, l.device.metered).first())
    }

    @Test fun thumbnailQualityUsesSaverWhenMetered() = runBlocking<Unit> {
        val l = testGraph()
        l.setAndWait(imageQualityPref(ImageKind.THUMBNAIL), ImageQuality.HIGH)
        l.setAndWait(meteredImagePref(ImageKind.THUMBNAIL), ImageQuality.LOW)
        l.device.metered.value = true
        assertEquals(ImageQuality.LOW, l.prefs.thumbnailQuality("ext", l.device.metered).first())
        l.device.metered.value = false
        assertEquals(ImageQuality.HIGH, l.prefs.thumbnailQuality("ext", l.device.metered).first())
    }

    @Test fun sparesImagesOnSourceLimit() = runBlocking<Unit> {
        val l = testGraph()
        assertFalse(l.networkPolicy.sparesImages("a"))
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "c1", lastError = sourceLimitError(l.clock() + 60_000))))
        assertTrue(l.networkPolicy.sparesImages("a"))
        l.db.subscriptions().setRefreshed("a", "c1", 0, sourceLimitError(l.clock() - 1))
        assertFalse(l.networkPolicy.sparesImages("a"))
        l.prefs.set(sourceStatsPref("a"), SourceStats(heavy = true))
        assertTrue(l.networkPolicy.sparesImages("a"))
    }
}
