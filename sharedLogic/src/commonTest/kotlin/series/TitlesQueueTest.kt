package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitlesQueue
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private fun k(source: String, id: String) = SubKey(source, id)

/** A [TitlesQueue] on the test clock that records each reload as "source/id@millis". */
private class QueueFx(val scope: TestScope, var blocked: Map<String, Long> = emptyMap(), val failing: Set<SubKey> = emptySet()) {
    val done = mutableListOf<String>()
    val queue = TitlesQueue(scope.backgroundScope, { scope.testScheduler.currentTime }, { blocked[it] ?: 0 }, restGapMillis = 5_000, shownGapMillis = 1_000) {
        done += "${it.source}/${it.creatorId}@${scope.testScheduler.currentTime}"
        if (it in failing) error("boom")
    }
}

class TitlesQueueTest {
    @Test fun eachSourceReloadsOneWorkPerGapAndSourcesRunSideBySide() = runTest {
        val f = QueueFx(this)
        f.queue.stale(listOf(k("a", "1"), k("a", "2"), k("b", "1"), k("a", "3")))
        advanceTimeBy(10_001)
        assertEquals(listOf("a/1@0", "b/1@0", "a/2@5000", "a/3@10000"), f.done)
        assertEquals(emptyList(), f.queue.pending())
    }

    @Test fun aWorkOnScreenGoesBeforeTheRestOnTheShorterGap() = runTest {
        val f = QueueFx(this)
        f.queue.stale(listOf(k("a", "1"), k("a", "2"), k("a", "3"), k("a", "4")))
        runCurrent()
        advanceTimeBy(200)
        f.queue.shown(listOf(k("a", "4"), k("a", "3")))
        assertEquals(listOf(k("a", "4"), k("a", "3"), k("a", "2")), f.queue.pending())
        advanceTimeBy(20_000)
        assertEquals(listOf("a/1@0", "a/4@1000", "a/3@2000", "a/2@7000"), f.done)
    }

    @Test fun aWorkNotWaitingStaysOutWhenItComesOnScreen() = runTest {
        val f = QueueFx(this)
        f.queue.shown(listOf(k("a", "1")))
        f.queue.stale(listOf(k("a", "2")))
        f.queue.shown(listOf(k("b", "9")))
        advanceTimeBy(10_000)
        assertEquals(listOf("a/2@0"), f.done)
    }

    @Test fun aSourceHeldBackByItsRateLimitWaitsAndTheOthersDoNot() = runTest {
        val f = QueueFx(this, blocked = mapOf("a" to 30_000))
        f.queue.stale(listOf(k("a", "1"), k("b", "1")))
        runCurrent()
        assertEquals(listOf("b/1@0"), f.done)
        f.blocked = emptyMap()
        advanceTimeBy(30_001)
        assertEquals(listOf("b/1@0", "a/1@30000"), f.done)
    }

    @Test fun aFailedReloadDoesNotStopTheRest() = runTest {
        val f = QueueFx(this, failing = setOf(k("a", "1")))
        f.queue.stale(listOf(k("a", "1"), k("a", "2")))
        advanceTimeBy(5_001)
        assertEquals(listOf("a/1@0", "a/2@5000"), f.done)
    }

    @Test fun theGapHoldsForWorksQueuedAfterTheLaneEmptied() = runTest {
        val f = QueueFx(this)
        f.queue.stale(listOf(k("a", "1")))
        advanceTimeBy(100)
        f.queue.stale(listOf(k("a", "2"), k("a", "2")))
        advanceTimeBy(10_000)
        assertEquals(listOf("a/1@0", "a/2@5000"), f.done)
    }
}
