package io.gitlab.marcosfariasdev.tyba.player

import android.content.pm.ActivityInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientation

/**
 * The orientation the activity asks for: the player's fullscreen is landscape and wins; otherwise the reader's lock ([reader] null or
 * [ReaderOrientation.SYSTEM] follows the device). Both ends write through here, so leaving one never drops the other's request.
 */
internal fun requestedOrientation(playerFullscreen: Boolean, reader: ReaderOrientation?): Int = when {
    playerFullscreen -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    reader == ReaderOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    reader == ReaderOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}
