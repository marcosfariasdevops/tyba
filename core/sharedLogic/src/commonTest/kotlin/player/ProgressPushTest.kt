package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgressPushTest {
    @Test fun theFirstSaveIsPushed() {
        assertTrue(ProgressPush(60_000).due(0, force = false))
    }

    @Test fun savesWhilePlayingArePushedAtThePace() {
        val p = ProgressPush(60_000)
        p.due(0, force = false)
        assertFalse(p.due(59_999, force = false))
        assertTrue(p.due(60_000, force = false))
        assertFalse(p.due(60_001, force = false))
    }

    @Test fun aPauseOrAChaptersEndAlwaysPushesAndRestartsTheWait() {
        val p = ProgressPush(60_000)
        p.due(0, force = false)
        assertTrue(p.due(10_000, force = true))
        assertFalse(p.due(69_999, force = false))
        assertTrue(p.due(70_000, force = false))
    }
}
