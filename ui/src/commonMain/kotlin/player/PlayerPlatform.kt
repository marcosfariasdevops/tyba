package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerEngine
import kotlinx.coroutines.flow.StateFlow

/** What each app module provides to the shared player UI. One instance per process. */
interface PlayerPlatform {
    val engine: PlayerEngine

    /** Draws the current video, letterboxed to its aspect ratio. Keep at most one on screen. */
    @Composable
    fun VideoSurface(modifier: Modifier)

    /** Desktop: the window's fullscreen placement. Android: landscape immersive. */
    val fullscreen: StateFlow<Boolean>
    fun setFullscreen(on: Boolean)

    /** Always false on desktop. */
    val inPictureInPicture: StateFlow<Boolean>

    /** Saves the current video frame; returns where it went (shown to the user) or null on failure. */
    suspend fun screenshot(): String?
}
