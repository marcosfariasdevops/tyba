package io.gitlab.marcosfariasdev.tyba.player

import android.content.pm.ActivityInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientation
import kotlin.test.Test
import kotlin.test.assertEquals

class RequestedOrientationTest {
    @Test fun withNeitherTheDeviceRotatesFreely() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, requestedOrientation(playerFullscreen = false, reader = null))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, requestedOrientation(playerFullscreen = false, reader = ReaderOrientation.SYSTEM))
    }

    @Test fun theReaderLocksPortraitOrLandscape() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, requestedOrientation(playerFullscreen = false, reader = ReaderOrientation.PORTRAIT))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, requestedOrientation(playerFullscreen = false, reader = ReaderOrientation.LANDSCAPE))
    }

    @Test fun thePlayersFullscreenWinsOverTheReader() {
        for (reader in listOf(null) + ReaderOrientation.entries) {
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, requestedOrientation(playerFullscreen = true, reader = reader))
        }
    }

    @Test fun leavingThePlayersFullscreenGivesTheReaderBackItsLock() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, requestedOrientation(playerFullscreen = false, reader = ReaderOrientation.PORTRAIT))
    }
}
