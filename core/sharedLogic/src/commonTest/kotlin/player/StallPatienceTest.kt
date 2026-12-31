package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertEquals

class StallPatienceTest {
    private fun limit(vararg waits: Long) = stallLimit(waits.toList(), floor = 20_000, ceiling = 60_000)

    @Test fun aSourceWithNoHistoryOrAQuickOneHasTheShortestLimit() {
        assertEquals(20_000, limit())
        assertEquals(20_000, limit(800, 2_000, 9_000))
    }

    @Test fun aSlowOneGetsTwiceItsWorstWaitUpToTheLongestLimit() {
        assertEquals(36_000, limit(2_000, 18_000, 3_000))
        assertEquals(60_000, limit(45_000))
    }
}
