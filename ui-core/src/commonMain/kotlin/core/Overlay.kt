package io.gitlab.marcosfariasdev.tyba.sharedui.core

/** A surface drawn over the whole app (docs/ui.md): the expanded player, the comic reader, the book reader and the viewer of a channel's media. */
interface Overlay {
    val isOpen: Boolean
    fun close()

    /** Whether [reopen] can bring back what [close] hid, which the mouse's forward button uses. */
    val reopenable: Boolean get() = false
    fun reopen() {}
}

/** The overlays in drawing order, so the app asks one question, "which overlay is open", and the [Navigator] closes them all on navigation. */
class Overlays(private vararg val all: Overlay) {
    /** The open overlay, or null while the app itself is showing. */
    val open: Overlay? get() = all.firstOrNull { it.isOpen }
    val anyOpen: Boolean get() = open != null
    fun closeAll() = all.forEach { if (it.isOpen) it.close() }

    /** The player, the readers and the media viewer of [player], as the app wires them. */
    constructor(player: PlayerUi) : this(PlayerOverlay(player), ReaderOverlay(player), BookReaderOverlay(player), MediaViewerOverlay(player))
}

class PlayerOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.expanded
    override fun close() {
        player.expanded = false
    }
    override val reopenable get() = true
    override fun reopen() {
        player.expanded = true
    }
}

class ReaderOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.reading != null
    override fun close() {
        player.reading = null
    }
}

class BookReaderOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.readingBook != null
    override fun close() {
        player.readingBook = null
    }
}

class MediaViewerOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.viewing != null
    override fun close() {
        player.viewing = null
    }
}
