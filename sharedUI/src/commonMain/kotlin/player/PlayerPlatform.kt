package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine

/** What each app module provides to the shared player UI. One instance per process. */
interface PlayerPlatform {
    val engine: PlayerEngine

    /** Draws the current video, letterboxed to its aspect ratio. Keep at most one on screen. */
    @Composable
    fun VideoSurface(modifier: Modifier)

    val windowMode: WindowMode
    val screenshots: Screenshots

    /** What the brightness and volume drags change. */
    val levels: Levels
}
