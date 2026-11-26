package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComment
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComments
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimedCommentsTest {
    private var now = 0L
    private val asked = mutableListOf<Double>()
    private var fail = false
    private var windowLen: Double? = 60.0

    private fun c(id: String, at: Double) = TimedComment(id, id, at)

    private fun track(maxComments: Int = 20_000) = TimedCommentsTrack({ from ->
        asked += from
        if (fail) error("boom")
        val until = windowLen?.let { from + it }
        TimedComments((0 until 600 step 10).map { c("c$it", it.toDouble()) }.filter { it.atSeconds >= from && (until == null || it.atSeconds < until) }, until)
    }, { now }, maxComments = maxComments)

    @Test fun firstEnsureAsksFromZeroAndPrefetchesNearEnd() = runTest {
        val t = track()
        t.ensure(0.0)
        assertEquals(listOf(0.0), asked)
        t.ensure(10.0)
        assertEquals(listOf(0.0), asked)
        t.ensure(35.0)
        assertEquals(listOf(0.0, 60.0), asked)
        t.ensure(36.0)
        assertEquals(2, asked.size)
    }

    @Test fun seekAsksFromThereAndKeepsOldWindow() = runTest {
        val t = track()
        t.ensure(0.0)
        t.ensure(400.0)
        assertEquals(listOf(0.0, 400.0), asked)
        assertEquals(listOf("c0", "c10"), t.between(0.0, 20.0).map { it.id })
        assertEquals(listOf("c400"), t.between(400.0, 410.0).map { it.id })
    }

    @Test fun nullUntilStopsFetching() = runTest {
        windowLen = null
        val t = track()
        t.ensure(0.0)
        t.ensure(500.0)
        assertEquals(listOf(0.0), asked)
    }

    @Test fun failureIsRetriedOnlyAfterDelay() = runTest {
        fail = true
        val t = track()
        t.ensure(0.0)
        assertTrue(t.failed)
        now = 9_999
        t.ensure(0.0)
        assertEquals(1, asked.size)
        fail = false
        now = 10_000
        t.ensure(0.0)
        assertEquals(2, asked.size)
        assertFalse(t.failed)
    }

    @Test fun betweenAndUpToOrderAndBounds() = runTest {
        val t = track()
        t.ensure(0.0)
        assertEquals(listOf("c10", "c20"), t.between(10.0, 30.0).map { it.id })
        assertEquals(listOf("c20", "c30"), t.upTo(30.0, max = 2).map { it.id })
        assertEquals(listOf("c0"), t.upTo(5.0).map { it.id })
    }

    @Test fun duplicateIdsKeptOnce() = runTest {
        val t = TimedCommentsTrack({ TimedComments(listOf(c("a", 1.0), c("a", 1.0), c("b", 1.0)), 60.0) }, { now })
        t.ensure(0.0)
        assertEquals(listOf("a", "b"), t.between(0.0, 60.0).map { it.id })
    }

    @Test fun overCapDropsFarthestWindow() = runTest {
        val t = track(maxComments = 8)
        t.ensure(0.0)   // 6 comments
        t.ensure(300.0) // 6 more: over the cap, the window at 0 is farthest
        assertTrue(t.between(0.0, 60.0).isEmpty())
        assertEquals(6, t.between(300.0, 360.0).size)
    }

    @Test fun commentsModeDefaultsToPanelAndRoundTrips() = runTest {
        val lib = testLibrary()
        assertEquals(CommentsMode.PANEL, lib.pref(CommentsModePref).first())
        lib.set(CommentsModePref, CommentsMode.OVERLAY)
        assertEquals(CommentsMode.OVERLAY, lib.pref(CommentsModePref).first())
    }
}
