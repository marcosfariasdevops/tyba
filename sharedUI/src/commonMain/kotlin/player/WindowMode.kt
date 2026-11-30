package io.gitlab.marcosfariasdev.tyba.sharedui.player

import kotlinx.coroutines.flow.StateFlow

/** How the player's window shows. Desktop: the window's fullscreen placement. Android: landscape immersive, and picture-in-picture. */
interface WindowMode {
    val fullscreen: StateFlow<Boolean>
    fun setFullscreen(on: Boolean)

    /** What the comic reader's fullscreen does (ADR 0132): the player's fullscreen, unless the platform has a gentler one. Android hides the system bars and leaves the orientation alone. */
    fun setImmersive(on: Boolean) = setFullscreen(on)

    /** Android: the system picture-in-picture. Desktop: the window shrunk to an always-on-top corner player. */
    val inPictureInPicture: StateFlow<Boolean>
    fun enterPictureInPicture()

    /** Desktop only: Android leaves picture-in-picture through the system's own controls. */
    fun exitPictureInPicture() {}
}

/** Saves the current video frame. */
fun interface Screenshots {
    /** Where the file went (shown to the user), or null on failure. */
    suspend fun save(): String?
}
