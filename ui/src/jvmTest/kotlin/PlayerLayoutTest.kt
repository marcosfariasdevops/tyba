package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.ui.player.playerVideoSize
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerLayoutTest {
    private fun check(w: Float, h: Float, size: DpSize) {
        assertEquals(w, size.width.value, 0.5f)
        assertEquals(h, size.height.value, 0.5f)
    }

    @Test fun cappedAtSeventyPercentOfHeight() = check(1120f, 630f, playerVideoSize(1600.dp, 900.dp))
    @Test fun phonePortraitIsWidthBound() = check(400f, 225f, playerVideoSize(400.dp, 900.dp))
    @Test fun notCappedWhenShortEnough() = check(1240f, 697.5f, playerVideoSize(1240.dp, 1000.dp))
    @Test fun zeroGivesZero() {
        assertEquals(DpSize.Zero, playerVideoSize(0.dp, 0.dp))
        assertEquals(DpSize.Zero, playerVideoSize(-5.dp, 100.dp))
    }
}
