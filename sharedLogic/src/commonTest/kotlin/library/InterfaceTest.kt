package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InterfaceTest {
    @Test fun oneGestureOff() = runTest {
        val lib = testLibrary()
        lib.set(gesturePref(Gesture.DRAG_VOLUME), false)
        val g = lib.gestures().first()
        assertFalse(g.on(Gesture.DRAG_VOLUME))
        assertTrue(g.on(Gesture.SWIPE_UP_FULLSCREEN))
    }
}
