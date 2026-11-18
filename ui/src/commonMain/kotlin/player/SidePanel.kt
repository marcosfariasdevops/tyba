package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.ui.MediaRow
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal enum class PanelTab { CHAPTERS, UP_NEXT, QUEUE }

/** Visible tabs in display order; QUEUE alone when nothing has content. */
internal fun panelTabs(chapters: Boolean, related: Boolean, queue: Boolean): List<PanelTab> =
    listOfNotNull(
        PanelTab.CHAPTERS.takeIf { chapters },
        PanelTab.UP_NEXT.takeIf { related },
        PanelTab.QUEUE.takeIf { queue },
    ).ifEmpty { listOf(PanelTab.QUEUE) }

/** The tab to show: [picked] while visible, else QUEUE if visible, else UP_NEXT, else the first. */
internal fun shownTab(tabs: List<PanelTab>, picked: PanelTab?): PanelTab =
    picked?.takeIf { it in tabs }
        ?: listOf(PanelTab.QUEUE, PanelTab.UP_NEXT).firstOrNull { it in tabs }
        ?: tabs.first()

@Composable
internal fun SidePanel(
    player: PlayerUi,
    n: NowPlaying,
    positionMillis: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries by player.library.queue().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val chapters = n.detail?.chapters.orEmpty()
    val related = n.detail?.related.orEmpty()
    val tabs = panelTabs(chapters.isNotEmpty(), related.isNotEmpty(), entries.isNotEmpty())
    var picked by rememberSaveable { mutableStateOf<PanelTab?>(null) }
    val shown = shownTab(tabs, picked)
    Column(modifier) {
        SecondaryTabRow(selectedTabIndex = tabs.indexOf(shown)) {
            tabs.forEach { tab ->
                Tab(shown == tab, { picked = tab }, text = {
                    Text(
                        stringResource(
                            when (tab) {
                                PanelTab.CHAPTERS -> Res.string.player_chapters
                                PanelTab.UP_NEXT -> Res.string.queue_up_next
                                PanelTab.QUEUE -> Res.string.queue_title
                            },
                        ),
                    )
                })
            }
        }
        val content = Modifier.weight(1f, fill = false)
        when (shown) {
            PanelTab.CHAPTERS -> {
                val current = chapterAt(positionMillis, chapters)
                LazyColumn(content.padding(horizontal = 16.dp)) {
                    items(chapters) { c ->
                        val color = if (c == current) MaterialTheme.colorScheme.primary else Color.Unspecified
                        Row(Modifier.fillMaxWidth().clickable { onSeek((c.startSeconds * 1000).toLong()) }.padding(vertical = 6.dp)) {
                            Text(formatTime((c.startSeconds * 1000).toLong()), Modifier.width(64.dp), color = color)
                            Text(c.title, color = color)
                        }
                    }
                }
            }
            PanelTab.UP_NEXT -> LazyColumn(content) {
                items(related, key = { it.id }) {
                    val play = remember(it, n.item.source) { it.toPlayItem(n.item.source) }
                    MediaRow(play, { player.controller.open(play) })
                }
            }
            PanelTab.QUEUE -> QueuePanel(
                player.library,
                onPlay = { scope.launch { player.library.removeFromQueue(it.id); player.controller.open(it.toPlayItem()) } },
                modifier = content,
            )
        }
    }
}
