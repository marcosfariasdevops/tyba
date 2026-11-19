package io.gitlab.marcosfariasdev.tyba.ui.player

import io.gitlab.marcosfariasdev.tyba.ui.itemMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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

@Composable
fun QueuePanel(library: Library, onPlay: (QueueEntry) -> Unit, modifier: Modifier = Modifier, thumbnail: Dp = Sizes.rowThumbnail) {
    val entries by library.queue().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.End, Alignment.CenterVertically) {
            TextButton({ scope.launch { library.clearQueue() } }, enabled = entries.isNotEmpty()) {
                Text(stringResource(Res.string.common_clear))
            }
        }
        if (entries.isEmpty()) {
            Text(stringResource(Res.string.queue_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    val item = remember(e) { e.toPlayItem() }
                    MediaRow(
                        item, { onPlay(e) }, itemMotion(),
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
