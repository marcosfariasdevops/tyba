package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi

/** A surface drawn over the whole app (docs/ui.md): the expanded player, the comic reader and the book reader. */
internal interface Overlay {
    val isOpen: Boolean
    fun close()

    /** Whether [reopen] can bring back what [close] hid, which the mouse's forward button uses. */
    val reopenable: Boolean get() = false
    fun reopen() {}
}

/** The overlays in drawing order, so the app asks one question, "which overlay is open", and the [Navigator] closes them all on navigation. */
internal class Overlays(private vararg val all: Overlay) {
    /** The open overlay, or null while the app itself is showing. */
    val open: Overlay? get() = all.firstOrNull { it.isOpen }
    val anyOpen: Boolean get() = open != null
    fun closeAll() = all.forEach { if (it.isOpen) it.close() }

    /** The player and the reader of [player], as the app wires them. */
    constructor(player: PlayerUi) : this(PlayerOverlay(player), ReaderOverlay(player), BookReaderOverlay(player))
}

internal class PlayerOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.expanded
    override fun close() {
        player.expanded = false
    }
    override val reopenable get() = true
    override fun reopen() {
        player.expanded = true
    }
}

internal class ReaderOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.reading != null
    override fun close() {
        player.reading = null
    }
}

internal class BookReaderOverlay(private val player: PlayerUi) : Overlay {
    override val isOpen get() = player.readingBook != null
    override fun close() {
        player.readingBook = null
    }
}
