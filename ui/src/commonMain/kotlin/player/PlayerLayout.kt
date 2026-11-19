package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.ui.Sizes

internal const val PLAYER_MAX_HEIGHT_FRACTION = 0.7f

/** A side panel's list artwork grows with the panel, like a media list's. */
internal fun panelThumbnail(panelWidth: Dp): Dp = (panelWidth * 0.4f).coerceIn(Sizes.rowThumbnail, Sizes.rowThumbnailMax)

/** The 16:9 video box for a column [width] wide in a player [height] tall: as wide as the column, but never taller than 70% of [height]. */
internal fun playerVideoSize(width: Dp, height: Dp): DpSize {
    if (width <= 0.dp || height <= 0.dp) return DpSize.Zero
    val w = minOf(width, height * PLAYER_MAX_HEIGHT_FRACTION * 16f / 9f)
    return DpSize(w, w * 9f / 16f)
}
