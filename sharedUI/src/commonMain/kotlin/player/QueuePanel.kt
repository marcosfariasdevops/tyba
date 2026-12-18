package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PLAYED_ALPHA
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwipeToRemove
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.slots
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_clear_played
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_now_playing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_removed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_up_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_remove
import org.jetbrains.compose.resources.stringResource

/** Removes [entry] (shown at [index]) from [queue] and offers to put it back where it was. */
private fun removeWithUndo(queue: PlayerQueue, notices: Notices, entry: QueueEntry, index: Int, message: String, undo: String) {
    queue.onRemove(entry.id)
    notices.showSuspending(message, undo) { queue.onRestore(entry, index) }
}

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
    val undo = stringResource(CoreRes.string.player_undo)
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
                                actions = listOf(ItemAction(stringResource(CoreRes.string.queue_remove), Icons.Default.Close) { queue.onRemove(e.id) }),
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
