package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.QueueOutcome
import io.gitlab.marcosfariasdev.tyba.core.library.QueueResult
import io.gitlab.marcosfariasdev.tyba.core.library.enqueue
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.undoQueue
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.getString

/** Pulses the places the queue lives: the Library nav item, or the Queue tab inside the expanded player. */
internal class QueueFeedback {
    var navPulse by mutableIntStateOf(0)
        private set
    var tabPulse by mutableIntStateOf(0)
        private set
    var plusOnes by mutableIntStateOf(0)
        private set

    fun pulse(inPlayer: Boolean, plusOne: Boolean) {
        if (inPlayer) tabPulse++ else navPulse++
        if (plusOne && !inPlayer) plusOnes++
    }
}

internal val LocalQueueFeedback = staticCompositionLocalOf { QueueFeedback() }

/** One bounce (1 to 1.15 to 1, about 250 ms) each time [pulse] changes; none under reduce motion. */
@Composable
internal fun Modifier.queueBounce(pulse: Int): Modifier {
    val reduce = reduceMotion()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pulse) {
        if (pulse > 0 && !reduce) {
            scale.animateTo(1.15f, tween(125))
            scale.animateTo(1f, tween(125))
        }
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Says what [result] did to [item]: a snackbar with Undo (or Play next when it was already queued), and a bounce when the queue changed. */
internal suspend fun announceQueue(
    library: Library, notices: Notices, feedback: QueueFeedback, inPlayer: Boolean,
    item: PlayItem, result: QueueResult, wasPlayNext: Boolean,
) {
    val undo = getString(Res.string.player_undo)
    val undoAction = { suspend { library.undoQueue(item, result) } }
    when (result.outcome) {
        QueueOutcome.Added -> {
            val text = if (wasPlayNext && !result.upNextWasEmpty) Res.string.feed_playing_next else Res.string.feed_added_to_queue
            notices.showSuspending(getString(text), undo, undoAction())
            feedback.pulse(inPlayer, plusOne = true)
        }
        QueueOutcome.MovedNext -> {
            notices.showSuspending(getString(Res.string.queue_moved_next), undo, undoAction())
            feedback.pulse(inPlayer, plusOne = false)
        }
        QueueOutcome.AlreadyQueued -> notices.showSuspending(getString(Res.string.queue_already), getString(Res.string.feed_play_next)) {
            announceQueue(library, notices, feedback, inPlayer, item, library.playNext(item), wasPlayNext = true)
        }
        QueueOutcome.AlreadyNext -> notices.show(getString(Res.string.queue_already_next))
    }
}

internal suspend fun Library.enqueueAndAnnounce(notices: Notices, feedback: QueueFeedback, inPlayer: Boolean, item: PlayItem) =
    announceQueue(this, notices, feedback, inPlayer, item, enqueue(item), wasPlayNext = false)

internal suspend fun Library.playNextAndAnnounce(notices: Notices, feedback: QueueFeedback, inPlayer: Boolean, item: PlayItem) =
    announceQueue(this, notices, feedback, inPlayer, item, playNext(item), wasPlayNext = true)
