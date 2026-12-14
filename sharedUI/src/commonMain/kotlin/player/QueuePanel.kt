package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.itemMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.reorderHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear_played
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_now_playing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_removed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_up_next
import io.gitlab.marcosfariasdev.tyba.sharedui.slots
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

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

/** Removes [entry] (shown at [index]) and offers to put it back where it was. */
internal fun removeWithUndo(library: Library, notices: Notices, scope: CoroutineScope, entry: QueueEntry, index: Int, message: String, undo: String) = removeWithUndo(notices, scope, message, undo, { library.queueRepository.removeFromQueue(entry.id) }, { library.queueRepository.restoreToQueue(entry, index) })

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

/** Removes [entry] (shown at [index]) from [queue] and offers to put it back where it was. */
private fun removeWithUndo(queue: PlayerQueue, notices: Notices, entry: QueueEntry, index: Int, message: String, undo: String) {
    queue.onRemove(entry.id)
    notices.showSuspending(message, undo) { queue.onRestore(entry, index) }
}

internal const val PLAYED_ALPHA = 0.6f

@Composable
internal fun QueuePanel(
    queue: PlayerQueue,
    menu: ItemMenuEvents,
    modifier: Modifier = Modifier,
    thumbnail: Dp = Sizes.rowThumbnail,
    playing: PlayItem? = null,
) {
    val entries = queue.entries
    val notices = LocalNotices.current
    val removed = stringResource(Res.string.queue_removed)
    val undo = stringResource(Res.string.player_undo)
    val pointer = entries.pointerIndex()
    val listState = rememberLazyListState()
    LaunchedEffect(entries.isNotEmpty()) { if (entries.isNotEmpty()) listState.scrollToItem(pointer.coerceAtLeast(0)) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.End, Alignment.CenterVertically) {
            TextButton(queue.onClearPlayed, enabled = pointer > 0) {
                Text(stringResource(Res.string.queue_clear_played))
            }
            TextButton(queue.onClear, enabled = entries.isNotEmpty()) {
                Text(stringResource(Res.string.common_clear))
            }
        }
        if (entries.isEmpty()) {
            Text(stringResource(Res.string.queue_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            val indexOf = remember(entries) { entries.withIndex().associate { (i, e) -> e.id to i } }
            val reorder = rememberLazyReorder(listState::slots) { from, onto ->
                indexOf[onto]?.let { to -> queue.onMove(from as Long, to) }
            }
            LazyColumn(Modifier.weight(1f, fill = false), listState) {
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    val item = remember(e) { e.toPlayItem() }
                    val move: (Int) -> Unit = { by -> queue.onMove(e.id, i + by) }
                    val isNow = e.current && playing != null && e.itemId == playing.itemId && e.source == playing.source
                    Box(Modifier.reorderShift(reorder, e.id)) {
                        SwipeToRemove({ removeWithUndo(queue, notices, e, i, removed, undo) }) {
                            MediaRow(
                                MediaItemUi(item),
                                menu,
                                { queue.onPlay(e) }, Modifier.itemMotion(this@itemsIndexed).moveKeys(i > 0, i < entries.lastIndex, move).then(if (i <= pointer && !isNow) Modifier.alpha(PLAYED_ALPHA) else Modifier),
                                status = if (isNow) {
                                    stringResource(Res.string.queue_now_playing)
                                } else if (i == pointer + 1 && pointer >= 0) {
                                    stringResource(Res.string.queue_up_next)
                                } else {
                                    null
                                },
                                statusColor = MaterialTheme.colorScheme.primary,
                                actions = listOf(ItemAction(stringResource(Res.string.queue_remove), Icons.Default.Close) { queue.onRemove(e.id) }),
                                queueActions = false,
                                thumbnail = thumbnail,
                                trailing = { DragGrip(reorder.dragged == e.id, Modifier.reorderHandle(reorder, e.id, lockX = true)) },
                                moveActions = moveActions(i > 0, i < entries.lastIndex, move),
                            )
                        }
                    }
                }
            }
        }
    }
}
