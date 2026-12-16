package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes

internal const val PLAYER_MAX_HEIGHT_FRACTION = 0.85f

/** A side panel's list artwork grows with the panel, like a media list's. */
internal fun panelThumbnail(panelWidth: Dp): Dp = (panelWidth * 0.4f).coerceIn(Sizes.rowThumbnail, Sizes.rowThumbnailMax)

/**
 * Height of the full-width video band in a player [width] by [height]: 16:9 of the width, but never taller than 85% of [height]
 * so the title shows below it; in [theater] it may fill the whole height. A wider band than 16:9 letterboxes the video in black.
 */
internal fun playerVideoHeight(width: Dp, height: Dp, theater: Boolean = false): Dp {
    if (width <= 0.dp || height <= 0.dp) return 0.dp
    return minOf(width * 9f / 16f, if (theater) height else height * PLAYER_MAX_HEIGHT_FRACTION)
}

/** The window is under Material's medium height (480dp): a phone in landscape. The player page then drops its frame so the video can use the whole width (#399). */
internal val WindowAdaptiveInfo.compactHeight: Boolean get() = !windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)

/** The window is under Material's medium width (600dp): a phone in portrait. The player page then drops its frame so the video fills the width edge to edge (#445). */
internal val WindowAdaptiveInfo.compactWidth: Boolean get() = !windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
