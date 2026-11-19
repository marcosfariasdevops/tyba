package io.gitlab.marcosfariasdev.tyba.ui.player

import kotlinx.coroutines.flow.StateFlow

/** How the player's window shows. Desktop: the window's fullscreen placement. Android: landscape immersive, and picture-in-picture. */
interface WindowMode {
    val fullscreen: StateFlow<Boolean>
    fun setFullscreen(on: Boolean)

    /** Always false on desktop. */
    val inPictureInPicture: StateFlow<Boolean>
}

/** Saves the current video frame. */
fun interface Screenshots {
    /** Where the file went (shown to the user), or null on failure. */
    suspend fun save(): String?
}
