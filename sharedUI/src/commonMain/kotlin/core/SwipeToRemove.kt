package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val remove by rememberUpdatedState(onRemove)
    DisposableEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) remove()
        onDispose {}
    }
    val reduce = reduceMotion()
    SwipeToDismissBox(state, backgroundContent = {
        val past = state.targetValue != SwipeToDismissBoxValue.Settled
        val target = if (past) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.errorContainer
        val background = if (reduce) target else animateColorAsState(target).value
        val onBackground = if (past) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer
        val side = if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart
        // why: the row on top is transparent, so painting the whole box showed red under every row at rest; only the strip the swipe uncovers is painted
        Box(
            Modifier.fillMaxSize().drawBehind {
                val o = state.requireOffset()
                if (o > 0f) {
                    drawRect(background, size = Size(o, size.height))
                } else if (o < 0f) {
                    drawRect(background, Offset(size.width + o, 0f), Size(-o, size.height))
                }
            }.padding(horizontal = 20.dp),
            side,
        ) {
            if (state.dismissDirection != SwipeToDismissBoxValue.Settled) Icon(Icons.Default.Delete, null, tint = onBackground)
        }
    }) { content() }
}

/**
 * Runs [remove] in [scope], then tells [message] with an [undo] button that runs [restore]: a ViewModel's removal of a queue entry
 * (`QueueRepository.removeFromQueue`, and `restoreToQueue` at the index it was shown at).
 */
internal fun removeWithUndo(notices: Notices, scope: CoroutineScope, message: String, undo: String, remove: suspend () -> Unit, restore: suspend () -> Unit) {
    scope.launch {
        remove()
        notices.showSuspending(message, undo) { restore() }
    }
}

internal const val PLAYED_ALPHA = 0.6f
