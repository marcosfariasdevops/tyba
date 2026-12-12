package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReadAloud
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.PageActions

/** What each app module provides to the shared player UI. One instance per process. */
interface PlayerPlatform {
    val engine: PlayerEngine

    val bookReadAloud: BookReadAloud? get() = null

    /** Draws the current video, letterboxed to its aspect ratio. Keep at most one on screen. */
    @Composable
    fun VideoSurface(modifier: Modifier)

    val windowMode: WindowMode
    val screenshots: Screenshots

    /** What the brightness and volume drags change. */
    val levels: Levels

    /** Small frames of the loaded source, decoded from what the engine already buffered, for the seek bar's preview; null where the platform has none. */
    val frames: FrameGrabber<ImageBitmap>? get() = null

    /** What the comic reader can do with a page image: save, share, copy (docs/reader.md). */
    val pageActions: PageActions get() = PageActions.None
}
