package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GestureSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.player.DragKind
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.player.dimAlpha
import io.gitlab.marcosfariasdev.tyba.sharedui.player.dragKind
import io.gitlab.marcosfariasdev.tyba.sharedui.player.dragLevel
import io.gitlab.marcosfariasdev.tyba.sharedui.player.levelToSteps
import io.gitlab.marcosfariasdev.tyba.sharedui.player.stepsToLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerGesturesTest {
    private val all = GestureSettings()
    private fun full(g: GestureSettings, x: Float, dy: Float) = dragKind(g, fullscreen = true, x, 300f, dy)

    @Test
    fun outsideFullscreenUpEntersAndDownMinimizes() {
        assertEquals(DragKind.ENTER_FULLSCREEN, dragKind(all, fullscreen = false, 50f, 300f, -10f))
        assertEquals(DragKind.MINIMIZE, dragKind(all, fullscreen = false, 50f, 300f, 10f))
        assertEquals(DragKind.MINIMIZE, dragKind(all, fullscreen = false, 250f, 300f, 10f))
    }

    @Test
    fun minimizeOffLetsTheDownDragScroll() {
        val g = GestureSettings(off = setOf(Gesture.SWIPE_DOWN_MINIMIZE))
        assertNull(dragKind(g, fullscreen = false, 150f, 300f, 10f))
        assertEquals(DragKind.ENTER_FULLSCREEN, dragKind(g, fullscreen = false, 150f, 300f, -10f))
    }

    @Test
    fun fullscreenThirdsAreBrightnessSwipeDownAndVolume() {
        assertEquals(DragKind.BRIGHTNESS, full(all, 50f, 10f))
        assertEquals(DragKind.BRIGHTNESS, full(all, 50f, -10f))
        assertEquals(DragKind.EXIT_FULLSCREEN, full(all, 150f, 10f))
        assertNull(full(all, 150f, -10f))
        assertEquals(DragKind.VOLUME, full(all, 250f, 10f))
        assertEquals(DragKind.VOLUME, full(all, 250f, -10f))
    }

    @Test
    fun aThirdWhoseGestureIsOffDoesNothing() {
        val noBrightness = GestureSettings(off = setOf(Gesture.DRAG_BRIGHTNESS))
        assertNull(full(noBrightness, 50f, 10f))
        assertEquals(DragKind.EXIT_FULLSCREEN, full(noBrightness, 150f, 10f))
        val noVolume = GestureSettings(off = setOf(Gesture.DRAG_VOLUME))
        assertNull(full(noVolume, 250f, 10f))
        assertEquals(DragKind.BRIGHTNESS, full(noVolume, 50f, 10f))
        val noExit = GestureSettings(off = setOf(Gesture.SWIPE_DOWN_EXIT_FULLSCREEN))
        assertNull(full(noExit, 150f, 10f))
        assertEquals(DragKind.VOLUME, full(noExit, 250f, 10f))
    }

    @Test
    fun switchedOffGesturesDoNothing() {
        val none = GestureSettings(enabled = false)
        assertNull(dragKind(none, fullscreen = false, 100f, 300f, -10f))
        assertNull(dragKind(none, fullscreen = false, 100f, 300f, 10f))
        listOf(50f, 150f, 250f).forEach { assertNull(full(none, it, 10f)) }
        val noUp = GestureSettings(off = setOf(Gesture.SWIPE_UP_FULLSCREEN))
        assertNull(dragKind(noUp, fullscreen = false, 100f, 300f, -10f))
    }

    @Test
    fun dragLevelStaysInRange() {
        assertEquals(0.75f, dragLevel(0.5f, 0.25f))
        assertEquals(1f, dragLevel(0.9f, 0.5f))
        assertEquals(0f, dragLevel(0.1f, -0.5f))
    }

    @Test
    fun dimOnlyDarkens() {
        assertEquals(0f, dimAlpha(1f))
        assertEquals(0f, dimAlpha(1.5f))
        assertTrue(dimAlpha(0f) in 0.5f..0.95f)
        assertTrue(dimAlpha(0.25f) > dimAlpha(0.75f))
    }

    @Test
    fun videoDimKeepsItsLevel() {
        val dim = VideoDim()
        assertEquals(0f, dim.videoDim)
        dim.setBrightness(0.5f, system = true)
        assertEquals(0.5f, dim.brightness(system = false))
        assertEquals(dimAlpha(0.5f), dim.videoDim)
    }

    @Test
    fun levelsMapToSystemSteps() {
        assertEquals(0, levelToSteps(0f, 15))
        assertEquals(8, levelToSteps(0.5f, 15))
        assertEquals(15, levelToSteps(1f, 15))
        assertEquals(255, levelToSteps(2f, 255))
        assertEquals(0.5f, stepsToLevel(128, 256))
        assertEquals(1f, stepsToLevel(255, 255))
        assertEquals(0f, stepsToLevel(3, 0))
    }

    @Test
    fun holdSpeedAndPinchZoomRespectGestureSettings() {
        assertTrue(all.on(Gesture.HOLD_SPEED))
        assertTrue(all.on(Gesture.PINCH_ZOOM))
        val disabled = GestureSettings(enabled = false)
        assertEquals(false, disabled.on(Gesture.HOLD_SPEED))
        assertEquals(false, disabled.on(Gesture.PINCH_ZOOM))
        val customOff = GestureSettings(off = setOf(Gesture.HOLD_SPEED))
        assertEquals(false, customOff.on(Gesture.HOLD_SPEED))
        assertTrue(customOff.on(Gesture.PINCH_ZOOM))
    }
}
