package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** How far the player is with its item. While it is [LOADING] or has [FAILED] the engine still holds the media before it. */
enum class PlayingState { LOADING, PLAYING, PAUSED, FAILED }

/**
 * What the player has ([item], null once it ended) and how far it is with it ([state]), for a list that marks it and has a play button of its own per row.
 * `App` provides it as [LocalPlayingNow] from [playingNow]; without a [play] a row's button opens its item as a tap on the row does.
 */
@Immutable
class PlayingNow(
    val item: PlayItem? = null,
    val state: PlayingState = PlayingState.PAUSED,
    private val toggle: () -> Unit = {},
    private val retry: () -> Unit = {},
    private val play: ((PlayItem) -> Unit)? = null,
) {
    fun holds(other: PlayItem): Boolean = item != null && item.source == other.source && item.itemId == other.itemId

    /** Pauses or goes on with [target] where the player has it, and starts it again where it failed; else plays it with the page still in view. */
    fun press(target: PlayItem, open: (PlayItem) -> Unit) = when {
        !holds(target) -> (play ?: open)(target)

        // why: there is nothing to pause yet, and the engine would go on with the item before it
        state == PlayingState.LOADING -> Unit

        state == PlayingState.FAILED -> retry()

        else -> toggle()
    }
}

val LocalPlayingNow = compositionLocalOf { PlayingNow() }

/** What this player's lists mark and what their play buttons do, again each time either changes. */
fun PlayerUi.playingNow(): Flow<PlayingNow> {
    // why: the engine's state changes with every tick of the position, and the lists only need to know whether it runs
    val held = combine(controller.nowPlaying, controller.engine.state) { np, engine -> np?.let { n -> n.state(engine)?.let { n.item to it } } }.distinctUntilChanged()
    return combine(held, watch.session.map { it != null }.distinctUntilChanged()) { h, together ->
        // why: in a session the others may decide what plays, and an episode or an audiobook is never sent, so the button does what a tap does and the player comes up
        val play: ((PlayItem) -> Unit)? = if (together) null else ({ open(it, expand = false) })
        PlayingNow(h?.first, h?.second ?: PlayingState.PAUSED, controller::togglePlay, ::reopen, play)
    }
}

/** Null once the item ended: its row starts it anew. */
private fun NowPlaying.state(engine: EngineState): PlayingState? = when {
    loading -> PlayingState.LOADING
    error != null -> PlayingState.FAILED
    engine.ended -> null
    engine.playing -> PlayingState.PLAYING
    else -> PlayingState.PAUSED
}

/** Starts the item that failed again, as the player's own error does. */
private fun PlayerUi.reopen() {
    val np = controller.nowPlaying.value ?: return
    val cause = np.errorCause
    if (cause != null) controller.retry(cause) else open(np.item, expand = false)
}
