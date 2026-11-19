package io.gitlab.marcosfariasdev.tyba.ui.player

import io.gitlab.marcosfariasdev.tyba.ui.itemMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.alpha
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.clearPlayed
import io.gitlab.marcosfariasdev.tyba.core.library.pointerIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.core.library.clearQueue
import io.gitlab.marcosfariasdev.tyba.core.library.moveInQueue
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.ui.ItemAction
import io.gitlab.marcosfariasdev.tyba.ui.MediaRow
import io.gitlab.marcosfariasdev.tyba.ui.ReorderButtons
import io.gitlab.marcosfariasdev.tyba.ui.Sizes
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Swipe a row either way to remove it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { if (it == SwipeToDismissBoxValue.Settled) false else { onRemove(); true } })
    SwipeToDismissBox(state, backgroundContent = {}) { content() }
}

internal const val PLAYED_ALPHA = 0.6f

@Composable
fun QueuePanel(
    library: Library,
    onPlay: (QueueEntry) -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: Dp = Sizes.rowThumbnail,
    playing: PlayItem? = null,
) {
    val entries by library.queue().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val pointer = entries.pointerIndex()
    val listState = rememberLazyListState()
    LaunchedEffect(entries.isNotEmpty()) { if (entries.isNotEmpty()) listState.scrollToItem(pointer.coerceAtLeast(0)) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.End, Alignment.CenterVertically) {
            TextButton({ scope.launch { library.clearPlayed() } }, enabled = pointer > 0) {
                Text(stringResource(Res.string.queue_clear_played))
            }
            TextButton({ scope.launch { library.clearQueue() } }, enabled = entries.isNotEmpty()) {
                Text(stringResource(Res.string.common_clear))
            }
        }
        if (entries.isEmpty()) {
            Text(stringResource(Res.string.queue_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.weight(1f, fill = false), listState) {
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    val item = remember(e) { e.toPlayItem() }
                    val isNow = e.current && playing != null && e.itemId == playing.itemId && e.source == playing.source
                    SwipeToRemove({ scope.launch { library.removeFromQueue(e.id) } }) {
                        MediaRow(
                            item, { onPlay(e) }, itemMotion().then(if (i <= pointer && !isNow) Modifier.alpha(PLAYED_ALPHA) else Modifier),
                            status = if (isNow) stringResource(Res.string.queue_now_playing) else if (i == pointer + 1 && pointer >= 0) stringResource(Res.string.queue_up_next) else null,
                            statusColor = MaterialTheme.colorScheme.primary,
                            actions = listOf(ItemAction(stringResource(Res.string.queue_remove), Icons.Default.Close) { scope.launch { library.removeFromQueue(e.id) } }),
                            queueActions = false,
                            thumbnail = thumbnail,
                            trailing = {
                                ReorderButtons(
                                    canUp = i > 0, canDown = i < entries.lastIndex,
                                    onUp = { scope.launch { library.moveInQueue(e.id, i - 1) } },
                                    onDown = { scope.launch { library.moveInQueue(e.id, i + 1) } },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
