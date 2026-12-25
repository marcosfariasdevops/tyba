package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_up_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_see_all
import org.jetbrains.compose.resources.stringResource

/** How many rows the page shows of what plays next; the panel has them all. */
private const val NEXT_ROWS = 10

/**
 * What plays next, under the details of a page with no room for the panel beside it (docs/player.md): the parts after the one playing, else the queue, else
 * the entries after this one, as autoplay picks them, else what the source relates to the item. [onAll] opens the panel on the tab
 * that lists them.
 */
@Composable
fun UpNextBelow(player: PlayerUi, n: NowPlaying, queue: PlayerQueue, done: PartsDone, inset: Dp, onAll: (PanelTab) -> Unit) {
    val host = LocalPlayerActions.current
    val related = host.upNext()
    val parts = if (partPosition(n) == null) emptyList() else n.parts.indices.drop((n.partIndex ?: -1) + 1)
    val queued = remember(queue.entries) { queue.entries.upNext() }
    val entries = if (showsEntries(n)) n.entries.drop((n.entryIndex ?: -1) + 1) else emptyList()
    val rows: List<Pair<Any, @Composable () -> Unit>> = when {
        parts.isNotEmpty() -> parts.take(NEXT_ROWS).map { i -> n.parts[i].id to { PartRow(n, i, done.parts[n.parts[i].id], { player.controller.playPart(i) }, Sizes.rowThumbnail) } }

        queued.isNotEmpty() -> queued.take(NEXT_ROWS).map { e -> e.id to { MediaRow(MediaItemUi(remember(e) { e.toPlayItem() }), host.menu, { queue.onPlay(e) }, queueActions = false) } }

        entries.isNotEmpty() -> entries.take(NEXT_ROWS).map { e ->
            e.id to { EntryRow(n, e, done.entries[e.id], { player.open(e.toPlayItem(n.item.source, n.item.sourceId)) }, Sizes.rowThumbnail, menu = host.menu) }
        }

        related.hidden -> emptyList()

        else -> related.items.take(NEXT_ROWS).map { item ->
            item.id to {
                val play = remember(item, n.item.source, n.item.sourceId) { item.toPlayItem(n.item.source, n.item.sourceId) }
                MediaRow(MediaItemUi(play), host.menu, { player.open(play) })
            }
        }
    }
    if (rows.isEmpty()) return
    val tab = when {
        parts.isNotEmpty() -> PanelTab.PARTS
        queued.isNotEmpty() -> PanelTab.QUEUE
        entries.isNotEmpty() -> PanelTab.PARTS
        else -> PanelTab.UP_NEXT
    }
    val ownRows = parts.isNotEmpty() || (queued.isEmpty() && entries.isNotEmpty())
    Column(Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("up-next-below")) {
        Row(Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget).padding(start = inset, end = inset - Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(CoreRes.string.queue_up_next), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            TextButton({ onAll(tab) }) { Text(stringResource(CoreRes.string.series_see_all)) }
        }
        CompositionLocalProvider(LocalGridMargin provides inset) {
            // why: a row of the panel is inset on its own, so its picture lines up with the page's text
            Column(if (ownRows) Modifier.padding(horizontal = inset - Spacing.sm) else Modifier) { rows.forEach { (id, row) -> key(id) { row() } } }
        }
    }
}

/** The comments in the page's bottom sheet, in a scroll of their own. */
@Composable
fun CommentsSheet(
    n: NowPlaying,
    comments: CommentsUi,
    onSeek: (Long) -> Unit,
    onUseChapters: (String, String, List<Chapter>) -> Unit,
    onStopChapters: () -> Unit,
    scroll: ScrollState = rememberScrollState(),
) = Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Spacing.lg).testTag("comments-sheet")) {
    PageComments(n, comments, onSeek, onUseChapters, onStopChapters, scroll)
}
