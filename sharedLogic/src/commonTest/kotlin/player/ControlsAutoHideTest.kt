package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ControlsAutoHideTest {
    private val playing = ControlsAutoHide().inputs(playing = true, menuOpen = false, focused = false, now = 1000)

    @Test fun playingWithNothingOpenHidesAfterTheTimeout() {
        assertEquals(1000 + CONTROLS_HIDE_AFTER_MS, playing.hideAt)
        assertTrue(playing.tick(1000 + CONTROLS_HIDE_AFTER_MS - 1).shown)
        assertFalse(playing.tick(1000 + CONTROLS_HIDE_AFTER_MS).shown)
    }

    @Test fun pausedStaysVisible() {
        val paused = playing.inputs(playing = false, menuOpen = false, focused = false, now = 2000)
        assertNull(paused.hideAt)
        assertTrue(paused.tick(60_000).shown)
    }

    @Test fun pausingShowsHiddenControls() {
        val hidden = playing.tick(10_000)
        assertFalse(hidden.shown)
        assertTrue(hidden.inputs(playing = false, menuOpen = false, focused = false, now = 11_000).shown)
    }

    @Test fun menuOpenStaysVisible() {
        val menu = playing.inputs(playing = true, menuOpen = true, focused = false, now = 2000)
        assertNull(menu.hideAt)
        assertTrue(menu.tick(60_000).shown)
    }

    @Test fun focusInsideStaysVisible() {
        val focused = playing.inputs(playing = true, menuOpen = false, focused = true, now = 2000)
        assertNull(focused.hideAt)
        assertTrue(focused.tick(60_000).shown)
    }

    @Test fun interactionResetsTheTimer() {
        val poked = playing.interact(3000)
        assertEquals(3000 + CONTROLS_HIDE_AFTER_MS, poked.hideAt)
        assertTrue(poked.tick(1000 + CONTROLS_HIDE_AFTER_MS).shown)
        assertFalse(poked.tick(3000 + CONTROLS_HIDE_AFTER_MS).shown)
    }

    @Test fun interactionShowsHiddenControls() {
        val shown = playing.tick(10_000).interact(11_000)
        assertTrue(shown.shown)
        assertEquals(11_000 + CONTROLS_HIDE_AFTER_MS, shown.hideAt)
    }

    @Test fun touchTapTogglesDuringPlaybackAndShowsWhilePaused() {
        val hidden = playing.tap(playingNow = true, now = 2000)
        assertFalse(hidden.shown)
        assertNull(hidden.hideAt)
        val back = hidden.tap(playingNow = true, now = 2500)
        assertTrue(back.shown)
        assertEquals(2500 + CONTROLS_HIDE_AFTER_MS, back.hideAt)
        assertTrue(playing.tap(playingNow = false, now = 2000).shown)
    }

    @Test fun touchPressLeavesHiddenControlsForTheTapToShow() {
        val hidden = playing.tick(10_000)
        val pressed = hidden.press(11_000)
        assertFalse(pressed.shown)
        assertTrue(pressed.tap(playingNow = true, now = 11_300).shown)
    }

    @Test fun touchPressKeepsShownControlsAlive() {
        val pressed = playing.press(3000)
        assertEquals(3000 + CONTROLS_HIDE_AFTER_MS, pressed.hideAt)
    }

    @Test fun timeoutIsInjected() {
        val quick = ControlsAutoHide(hideAfterMillis = 100).inputs(playing = true, menuOpen = false, focused = false, now = 0)
        assertFalse(quick.tick(100).shown)
    }
}
