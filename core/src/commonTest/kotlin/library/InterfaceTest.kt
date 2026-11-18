package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InterfaceTest {
    @Test fun defaults() = runTest {
        val lib = testLibrary()
        assertEquals(UiLayout.AUTO, lib.uiLayout().first())
        val g = lib.gestures().first()
        assertTrue(Gesture.entries.all(g::on))
    }

    @Test fun layoutRoundTrip() = runTest {
        val lib = testLibrary()
        lib.setUiLayout(UiLayout.TABLET)
        assertEquals(UiLayout.TABLET, lib.uiLayout().first())
        lib.db.settings().put(Setting(UI_LAYOUT_SETTING, "MOBILE"))
        assertEquals(UiLayout.PHONE, lib.uiLayout().first())
        lib.setUiLayout(UiLayout.AUTO)
        assertNull(lib.db.settings().observe(UI_LAYOUT_SETTING).first())
        lib.db.settings().put(Setting(UI_LAYOUT_SETTING, "bogus"))
        assertEquals(UiLayout.AUTO, lib.uiLayout().first())
    }

    @Test fun oneGestureOff() = runTest {
        val lib = testLibrary()
        lib.setGestureEnabled(Gesture.DRAG_VOLUME, false)
        val g = lib.gestures().first()
        assertFalse(g.on(Gesture.DRAG_VOLUME))
        assertTrue(g.on(Gesture.SWIPE_UP_FULLSCREEN))
        lib.setGestureEnabled(Gesture.DRAG_VOLUME, true)
        assertNull(lib.db.settings().observe(GESTURE_SETTING_PREFIX + Gesture.DRAG_VOLUME.name).first())
    }

    @Test fun masterSwitchTurnsAllOffAndKeepsTheRest() = runTest {
        val lib = testLibrary()
        lib.setGestureEnabled(Gesture.DRAG_VOLUME, false)
        lib.setGesturesEnabled(false)
        assertTrue(Gesture.entries.none(lib.gestures().first()::on))
        lib.setGesturesEnabled(true)
        val g = lib.gestures().first()
        assertFalse(g.on(Gesture.DRAG_VOLUME))
        assertTrue(g.on(Gesture.SWIPE_UP_FULLSCREEN))
    }

    @Test fun keysAreDeviceLocal() {
        assertTrue(UI_LAYOUT_SETTING.startsWith("device."))
        assertTrue(GESTURES_SETTING.startsWith("device."))
        assertTrue(GESTURE_SETTING_PREFIX.startsWith("device."))
    }
}
