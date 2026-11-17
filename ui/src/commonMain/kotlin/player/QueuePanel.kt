package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.core.library.clearQueue
import io.gitlab.marcosfariasdev.tyba.core.library.moveInQueue
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun QueuePanel(library: Library, onPlay: (QueueEntry) -> Unit, modifier: Modifier = Modifier) {
    val entries by library.queue().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val downloads = LocalPlayerUi.current.downloads
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(Res.string.player_queue_title), style = MaterialTheme.typography.titleMedium)
            TextButton({ scope.launch { library.clearQueue() } }, enabled = entries.isNotEmpty()) {
                Text(stringResource(Res.string.player_queue_clear))
            }
        }
        if (entries.isEmpty()) {
            Text(stringResource(Res.string.player_queue_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    Row(Modifier.fillMaxWidth().clickable { onPlay(e) }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            e.creatorName?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        IconButton({ scope.launch { library.moveInQueue(e.id, i - 1) } }, enabled = i > 0) {
                            Icon(Icons.Default.KeyboardArrowUp, stringResource(Res.string.player_queue_up))
                        }
                        IconButton({ scope.launch { library.moveInQueue(e.id, i + 1) } }, enabled = i < entries.lastIndex) {
                            Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_queue_down))
                        }
                        IconButton({ scope.launch { downloads.download(e.toPlayItem()) } }, enabled = e.type != ContentType.LIVE) {
                            Icon(Icons.Default.Download, stringResource(Res.string.dlmenu_download))
                        }
                        IconButton({ scope.launch { library.removeFromQueue(e.id) } }) {
                            Icon(Icons.Default.Close, stringResource(Res.string.player_queue_remove))
                        }
                    }
                }
            }
        }
    }
}
