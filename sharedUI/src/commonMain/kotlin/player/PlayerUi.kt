package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkResolver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.UnplayableSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition

class PlayerUi(val library: Library, val controller: PlayerController, val platform: PlayerPlatform, val downloads: DownloadManager) {
    var expanded by mutableStateOf(false)

    /** How far the app's snackbar rises to clear the floating mini-player. */
    var floatingLift by mutableStateOf(0.dp)

    /** The comic chapter open in the reader, which covers the app while it is set (docs/reader.md). */
    var reading by mutableStateOf<PlayItem?>(null)

    /** The page the open comic chapter starts on: from a bookmark (docs/reader.md), or its last page when the reader went back past the first page of the next chapter (docs/player.md); null starts where history left it. */
    var readingStartPage by mutableStateOf<Int?>(null)

    /** The book entry open in the book reader, which covers the app while it is set (docs/reader.md). */
    var readingBook by mutableStateOf<PlayItem?>(null)

    /** The text offset the open book starts at: from a bookmark (docs/reader.md); null starts where history left it. */
    var readingBookStart by mutableStateOf<Int?>(null)
    internal var readingBookWatchStart by mutableStateOf<ReaderPosition?>(null)

    /** Shows a series' page; the app wires it to its navigation, which a [PlayerUi] does not know. */
    var showSeries: (Opening.SeriesPage) -> Unit = {}

    /** The last entry an open was refused for because its source lists it unavailable; the app tells why and clears it. */
    var blocked: PlayItem? by mutableStateOf(null)
    init {
        // why: a queue or a handoff that reaches a comic in core comes back here, so the reader opens the same way as from a tap
        controller.unplayable = UnplayableSink { open(it) }
    }

    /** The one way anything opens, as [Opening] decides: a chapter in the reader, a series card on its page, anything else in the player. */
    fun open(item: PlayItem, startMillis: Long? = null) {
        when (val opening = Opening.of(item)) {
            Opening.Play -> {
                controller.open(item, startMillis)
                expanded = true
            }

            // why: docs/player.md, what plays keeps playing under the reader (a video as audio only, ReaderAudio) and its toolbar floats over the page
            Opening.Read -> {
                expanded = false
                readingBook = null
                readingStartPage = startMillis?.toInt()
                reading = item
            }

            // why: the book reader covers the app like the comic reader, and only one reader is ever open
            Opening.ReadBook -> {
                expanded = false
                reading = null
                readingBookStart = startMillis?.toInt()
                readingBookWatchStart = null
                readingBook = item
            }

            is Opening.SeriesPage -> showSeries(opening)

            Opening.Unavailable -> blocked = item
        }
    }

    /** Claimed links, cached for the session (ADR 0003). */
    val links: LinkResolver by lazy { LinkResolver(library) }
}

val LocalPlayerUi = staticCompositionLocalOf<PlayerUi> { error("PlayerUi not provided") }
