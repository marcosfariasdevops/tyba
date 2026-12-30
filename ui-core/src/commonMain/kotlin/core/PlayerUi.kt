package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.opensFilmPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.UnplayableSink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether

/**
 * What the viewer goes through: the pictures and videos of [list], which the page it covers holds and shows, narrowed to the [search] in use there.
 * It opens on the [piece] of [post] and keeps there where it has come to, for when something else had the whole window. [creator] is whose media it
 * is, null for that of several. [ads] is what the service behind it has shown at its end.
 */
class MediaViewing(val source: String, val creator: CreatorRef?, val list: ChannelMedia, var post: String, var piece: String, val search: String = "", val ads: AdPlace? = null)

/**
 * The player's shell state, one per app (Koin's single): what plays ([controller]) on which [platform], the downloads it offers, and what covers the
 * app (the expanded player, the readers). `App` hands it, or the parts a screen needs, down as parameters; [watch] decides whether a reader opens
 * on its own or follows a Watch together session.
 */
class PlayerUi(internal val watch: WatchTogether, val controller: PlayerController, val platform: PlayerPlatform, val downloads: DownloadManager) {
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
    var readingBookWatchStart by mutableStateOf<ReaderPosition?>(null)

    private var viewed by mutableStateOf<MediaViewing?>(null)

    /** The media of a channel open in the viewer, which covers the app while it is set (docs/ui.md); a clip ends with it, wherever it is closed from. */
    var viewing: MediaViewing?
        get() = viewed
        set(value) {
            viewed = value
            if (value == null) controller.closeClip()
        }

    /** Shows a series' page; the app wires it to its navigation, which a [PlayerUi] does not know. */
    var showSeries: (Opening.SeriesPage) -> Unit = {}

    /** Shows a film's page; wired as [showSeries] is. */
    var showFilm: (PlayItem) -> Unit = {}

    /** The last entry an open was refused for because its source lists it unavailable; the app tells why and clears it. */
    var blocked: PlayItem? by mutableStateOf(null)
    init {
        // why: a queue or a handoff that reaches a comic in core comes back here, so the reader opens the same way as from a tap
        controller.unplayable = UnplayableSink { open(it) }
    }

    /**
     * The one way anything opens, as [Opening] decides: a chapter in the reader, a series card on its page, anything else in the player,
     * which covers the page unless [expand] is off.
     */
    fun open(item: PlayItem, startMillis: Long? = null, expand: Boolean = true) {
        when (val opening = Opening.of(item)) {
            Opening.Play -> {
                controller.open(item, startMillis)
                if (expand) expanded = true
            }

            Opening.Read, Opening.ReadBook -> {
                val session = watch.session.value
                val snapshot = session?.state?.value
                val current = snapshot?.item
                when {
                    session == null -> openReader(item, startMillis?.toInt())
                    snapshot != null && current?.source == item.source && current.itemId == item.itemId && current.type == item.type -> openSessionReader(item, snapshot)
                    else -> controller.open(item, startMillis)
                }
            }

            is Opening.SeriesPage -> showSeries(opening)

            Opening.Unavailable -> blocked = item
        }
    }

    /** What a tap on the card of [item] does: a film its source marked as a whole work shows its page, from which it plays, and anything else opens as [open] says. */
    fun openCard(item: PlayItem) = if (item.opensFilmPage) showFilm(item) else open(item)

    /** Shows what plays over the app; a clip leaves its viewer for it and is then as anything else that plays. */
    fun expand() {
        controller.keepClip()
        expanded = true
    }

    // why: watch navigation applies an authoritative item here without proposing another command
    fun openSessionReader(item: PlayItem, state: SessionState) {
        val start = if (item.type == ContentType.COMIC) state.reader?.section else state.positionMillis.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        openReader(item, start, state.reader)
    }

    private fun openReader(item: PlayItem, start: Int?, watchStart: ReaderPosition? = null) {
        expanded = false
        if (item.type == ContentType.COMIC) {
            readingBook = null
            readingStartPage = start
            reading = item
        } else {
            reading = null
            readingBookStart = start
            readingBookWatchStart = watchStart
            readingBook = item
        }
    }
}
