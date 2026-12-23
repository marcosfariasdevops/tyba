package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

/**
 * What the player has ([item], null once it ended) and whether it is [running], for a list that marks it and has a play button of its own per row.
 * `App` provides it as [LocalPlayingNow]; without a [play] a row's button opens its item as a tap on the row does.
 */
@Immutable
class PlayingNow(val item: PlayItem? = null, val running: Boolean = false, private val toggle: () -> Unit = {}, private val play: ((PlayItem) -> Unit)? = null) {
    fun holds(other: PlayItem): Boolean = item != null && item.source == other.source && item.itemId == other.itemId

    /** Pauses or goes on with [target] where the player has it, else plays it with the page still in view. */
    fun press(target: PlayItem, open: (PlayItem) -> Unit) = when {
        holds(target) -> toggle()
        play != null -> play(target)
        else -> open(target)
    }
}

val LocalPlayingNow = compositionLocalOf { PlayingNow() }
