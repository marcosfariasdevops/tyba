package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.player.playerVideoHeight
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerLayoutTest {
    @Test fun cappedAtEightyFivePercentOfHeight() = assertEquals(765f, playerVideoHeight(1600.dp, 900.dp).value, 0.5f)

    @Test fun theaterMayFillTheHeight() = assertEquals(900f, playerVideoHeight(1600.dp, 900.dp, theater = true).value, 0.5f)

    @Test fun phonePortraitIsWidthBound() = assertEquals(225f, playerVideoHeight(400.dp, 900.dp).value, 0.5f)

    @Test fun zeroGivesZero() {
        assertEquals(0f, playerVideoHeight(0.dp, 0.dp).value)
        assertEquals(0f, playerVideoHeight(-5.dp, 100.dp).value)
    }
}
