package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deviceOnly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MiniPlayerAnchorTest {
    private val area = MiniPlayerArea(width = 1000, height = 800, cardWidth = 360, cardHeight = 280, margin = 24, topInset = 64)

    @Test fun spotsSitInsideTheMarginsAndBelowTheAppBar() {
        assertEquals(MiniPlayerSpot(24, 88), area.spot(MiniPlayerAnchor.TOP_LEFT))
        assertEquals(MiniPlayerSpot(616, 88), area.spot(MiniPlayerAnchor.TOP_RIGHT))
        assertEquals(MiniPlayerSpot(24, 496), area.spot(MiniPlayerAnchor.BOTTOM_LEFT))
        assertEquals(MiniPlayerSpot(616, 496), area.spot(MiniPlayerAnchor.BOTTOM_RIGHT))
        assertEquals(MiniPlayerSpot(24, 292), area.spot(MiniPlayerAnchor.MIDDLE_LEFT))
        assertEquals(MiniPlayerSpot(616, 292), area.spot(MiniPlayerAnchor.MIDDLE_RIGHT))
    }

    @Test fun anAreaTooSmallKeepsTheCardOnScreenAtTheTop() {
        val tiny = area.copy(width = 300, height = 200)
        for (a in MiniPlayerAnchor.entries) {
            val s = tiny.spot(a)
            assertTrue(s.x >= 24 && s.y >= 88, "$a $s")
        }
    }

    @Test fun releasingNearASpotPicksIt() {
        for (a in MiniPlayerAnchor.entries) {
            val s = area.spot(a)
            assertEquals(a, area.nearest(s.x + 20f, s.y - 15f))
        }
    }

    @Test fun releasingMidwayPicksTheHalfOfTheScreenItIsIn() {
        assertEquals(MiniPlayerAnchor.TOP_LEFT, area.nearest(300f, 0f))
        assertEquals(MiniPlayerAnchor.BOTTOM_RIGHT, area.nearest(400f, 900f))
        assertEquals(MiniPlayerAnchor.MIDDLE_RIGHT, area.nearest(700f, 300f))
    }

    @Test fun theSnackbarRisesOnlyWhenABottomCardIsUnderIt() {
        val wide = 600
        assertEquals(0, area.snackbarLift(MiniPlayerAnchor.BOTTOM_RIGHT, 200))
        assertEquals(0, area.snackbarLift(MiniPlayerAnchor.BOTTOM_LEFT, 200))
        val narrow = area.copy(width = 700)
        assertEquals(800 - 496, narrow.snackbarLift(MiniPlayerAnchor.BOTTOM_RIGHT, wide))
        assertEquals(800 - 496, narrow.snackbarLift(MiniPlayerAnchor.BOTTOM_LEFT, wide))
        assertEquals(0, narrow.snackbarLift(MiniPlayerAnchor.MIDDLE_RIGHT, wide))
        assertEquals(0, narrow.snackbarLift(MiniPlayerAnchor.TOP_LEFT, wide))
    }

    @Test fun theAnchorIsRememberedOnThisDeviceOnly() = runTest {
        assertTrue(MiniPlayerAnchorPref.deviceOnly)
        val lib = testLibrary()
        assertEquals(MiniPlayerAnchor.BOTTOM_RIGHT, lib.pref(MiniPlayerAnchorPref).first())
        lib.set(MiniPlayerAnchorPref, MiniPlayerAnchor.TOP_LEFT)
        assertEquals(MiniPlayerAnchor.TOP_LEFT, lib.pref(MiniPlayerAnchorPref).first())
        lib.set(MiniPlayerAnchorPref, MiniPlayerAnchor.BOTTOM_RIGHT)
        assertNull(lib.db.settings().get(MINI_PLAYER_ANCHOR_SETTING))
        lib.db.settings().put(Setting(MINI_PLAYER_ANCHOR_SETTING, "bogus"))
        assertEquals(MiniPlayerAnchor.BOTTOM_RIGHT, lib.pref(MiniPlayerAnchorPref).first())
    }
}
