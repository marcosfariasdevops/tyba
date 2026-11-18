package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import io.gitlab.marcosfariasdev.tyba.core.library.GestureSettings
import io.gitlab.marcosfariasdev.tyba.ui.player.DragKind
import io.gitlab.marcosfariasdev.tyba.ui.player.dragKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerGesturesTest {
    private val all = GestureSettings()

    @Test
    fun swipeUpEntersFullscreenAndDownScrolls() {
        assertEquals(DragKind.ENTER_FULLSCREEN, dragKind(all, fullscreen = false, 100f, 400f, -10f))
        assertNull(dragKind(all, fullscreen = false, 100f, 400f, 10f))
        assertNull(dragKind(all, fullscreen = false, 300f, 400f, 10f))
    }

    @Test
    fun fullscreenRightHalfIsVolumeLeftHalfSwipesDown() {
        assertEquals(DragKind.VOLUME, dragKind(all, fullscreen = true, 300f, 400f, 10f))
        assertEquals(DragKind.VOLUME, dragKind(all, fullscreen = true, 300f, 400f, -10f))
        assertEquals(DragKind.EXIT_FULLSCREEN, dragKind(all, fullscreen = true, 100f, 400f, 10f))
        assertNull(dragKind(all, fullscreen = true, 100f, 400f, -10f))
    }

    @Test
    fun volumeOffLetsTheRightHalfSwipeDown() {
        val g = GestureSettings(off = setOf(Gesture.DRAG_VOLUME))
        assertEquals(DragKind.EXIT_FULLSCREEN, dragKind(g, fullscreen = true, 300f, 400f, 10f))
    }

    @Test
    fun switchedOffGesturesDoNothing() {
        val none = GestureSettings(enabled = false)
        assertNull(dragKind(none, fullscreen = false, 100f, 400f, -10f))
        assertNull(dragKind(none, fullscreen = true, 300f, 400f, 10f))
        assertNull(dragKind(none, fullscreen = true, 100f, 400f, 10f))
        val noUp = GestureSettings(off = setOf(Gesture.SWIPE_UP_FULLSCREEN))
        assertNull(dragKind(noUp, fullscreen = false, 100f, 400f, -10f))
    }
}
