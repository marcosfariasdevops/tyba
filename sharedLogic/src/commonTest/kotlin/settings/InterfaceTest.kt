package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.gesturePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.gestures
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InterfaceTest {
    @Test fun oneGestureOff() = runTest {
        val lib = testGraph()
        lib.prefs.set(gesturePref(Gesture.DRAG_VOLUME), false)
        val g = lib.prefs.gestures().first()
        assertFalse(g.on(Gesture.DRAG_VOLUME))
        assertTrue(g.on(Gesture.SWIPE_UP_FULLSCREEN))
        assertTrue(g.on(Gesture.HOLD_SPEED))
        assertTrue(g.on(Gesture.PINCH_ZOOM))
    }

    @Test fun holdSpeedAndPinchZoomCanBeSwitchedOff() = runTest {
        val lib = testGraph()
        lib.prefs.set(gesturePref(Gesture.HOLD_SPEED), false)
        lib.prefs.set(gesturePref(Gesture.PINCH_ZOOM), false)
        val g = lib.prefs.gestures().first()
        assertFalse(g.on(Gesture.HOLD_SPEED))
        assertFalse(g.on(Gesture.PINCH_ZOOM))
    }
}
