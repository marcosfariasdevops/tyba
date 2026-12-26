package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientation
import kotlinx.coroutines.flow.StateFlow

/** How the player's window shows. Desktop: the window's fullscreen placement. Android: landscape immersive, and picture-in-picture. */
interface WindowMode {
    val fullscreen: StateFlow<Boolean>
    fun setFullscreen(on: Boolean)

    /** What the comic reader's fullscreen does (docs/reader.md): the player's fullscreen, unless the platform has a gentler one. Android hides the system bars and leaves the orientation alone. */
    fun setImmersive(on: Boolean) = setFullscreen(on)

    /** Android: holds the reader's orientation while a chapter is open; null gives the device its rotation back. The player's fullscreen still wins while it is on. Desktop: nothing. */
    fun setReaderOrientation(orientation: ReaderOrientation?) {}

    /** Android: the system picture-in-picture. Desktop: the window shrunk to an always-on-top corner player. iOS: always false, since the system window leaves the app its own screens. */
    val inPictureInPicture: StateFlow<Boolean>
    fun enterPictureInPicture()

    /** Desktop only: Android leaves picture-in-picture through the system's own controls. */
    fun exitPictureInPicture() {}
}

/** The widest a [Screenshots.picture] is, in pixels. */
const val PICTURE_WIDTH: Int = 640

/** Saves the current video frame. */
fun interface Screenshots {
    /** Where the file went (shown to the user), or null on failure. */
    suspend fun save(): String?

    /** The frame as a small JPEG, no wider than [PICTURE_WIDTH], for the app itself; null when there is none. */
    suspend fun picture(): ByteArray? = null
}
