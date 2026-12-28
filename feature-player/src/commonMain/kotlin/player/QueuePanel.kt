package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_time_left
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.pointerIndex
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAccessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PLAYED_ALPHA
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwipeToRemove
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderHandle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.slots
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_autoplay
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_clear_played
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_now_playing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_removed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_up_next
import org.jetbrains.compose.resources.stringResource

/** Removes [entry] (shown at [index]) from [queue] and offers to put it back where it was. */
private fun removeWithUndo(queue: PlayerQueue, notices: Notices, entry: QueueEntry, index: Int, message: String, undo: String) {
    queue.onRemove(entry.id)
    notices.showSuspending(message, undo) { queue.onRestore(entry, index) }
}

/**
 * How the audio page lists the queue (docs/player.md): small square covers, each row's length after its creator, and [leftSeconds] for the one playing.
 * Keep one for as long as the page shows: only the row playing reads the time, so the others stay as they are while it runs.
 */
@Stable
class CoverRows(val leftSeconds: State<Long?>)

/**
 * The queue; [covers] sets the audio page's rows, whose Clear played and Clear are under the list instead of over it. The row of what is [playing] goes by the
 * stricter of its own rating and its page's, as the mini player does (docs/ui.md).
 */
@Composable
fun QueuePanel(
    queue: PlayerQueue,
    menu: ItemMenuEvents,
    modifier: Modifier = Modifier,
    thumbnail: Dp = Sizes.rowThumbnail,
    playing: NowPlaying? = null,
    covers: CoverRows? = null,
) {
    val entries = queue.entries
    val rated = remember(playing?.item, playing?.detail) { playing?.rated() }
    val notices = LocalNotices.current
    val removed = stringResource(CoreRes.string.queue_removed)
    val undo = stringResource(CoreRes.string.player_undo)
    val pointer = entries.pointerIndex()
    val listState = rememberLazyListState()
    LaunchedEffect(entries.isNotEmpty()) { if (entries.isNotEmpty()) listState.scrollToItem(pointer.coerceAtLeast(0)) }
    Column(modifier) {
        AutoplayRow(queue.autoplay)
        if (covers == null) ClearButtons(queue, pointer > 0)
        if (entries.isEmpty()) {
            Text(stringResource(CoreRes.string.queue_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        } else {
            val indexOf = remember(entries) { entries.withIndex().associate { (i, e) -> e.id to i } }
            val reorder = rememberLazyReorder(listState::slots) { from, onto ->
                indexOf[onto]?.let { to -> queue.onMove(from as Long, to) }
            }
            LazyColumn(Modifier.weight(1f, fill = false), listState) {
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    val move: (Int) -> Unit = { by -> queue.onMove(e.id, i + by) }
                    val now = rated?.takeIf { e.current && e.itemId == it.itemId && e.source == it.source }
                    val isNow = now != null
                    val item = remember(e, now?.contentRating) { e.toPlayItem().let { row -> row.copy(contentRating = listOfNotNull(row.contentRating, now?.contentRating).maxOrNull()) } }
                    val rowModifier = Modifier.itemMotion(this@itemsIndexed).moveKeys(i > 0, i < entries.lastIndex, move).then(if (i <= pointer && !isNow) Modifier.alpha(PLAYED_ALPHA) else Modifier)
                    val remove = listOf(ItemAction(stringResource(CoreRes.string.queue_remove), Icons.Default.Close) { queue.onRemove(e.id) })
                    val moves = moveActions(i > 0, i < entries.lastIndex, move)
                    val grip: @Composable RowScope.() -> Unit = { DragGrip(reorder.dragged == e.id, Modifier.reorderHandle(reorder, e.id, lockX = true)) }
                    Box(Modifier.reorderShift(reorder, e.id)) {
                        SwipeToRemove({ removeWithUndo(queue, notices, e, i, removed, undo) }) {
                            if (covers != null) {
                                CoverRow(item, menu, { queue.onPlay(e) }, isNow, { covers.leftSeconds.value }, rowModifier, remove, moves, grip)
                            } else {
                                MediaRow(
                                    MediaItemUi(item),
                                    menu,
                                    { queue.onPlay(e) },
                                    rowModifier,
                                    status = if (isNow) {
                                        stringResource(CoreRes.string.queue_now_playing)
                                    } else if (i == pointer + 1 && pointer >= 0) {
                                        stringResource(CoreRes.string.queue_up_next)
                                    } else {
                                        null
                                    },
                                    statusColor = MaterialTheme.colorScheme.primary,
                                    actions = remove,
                                    queueActions = false,
                                    thumbnail = thumbnail,
                                    trailing = grip,
                                    moveActions = moves,
                                )
                            }
                        }
                    }
                }
            }
            if (covers != null) ClearButtons(queue, pointer > 0)
        }
    }
}

/** Autoplay's switch over a list whose next item it starts, in line with the panel's chips; nothing without an [autoplay]. */
@Composable
internal fun AutoplayRow(autoplay: AutoplaySwitch?) {
    if (autoplay == null) return
    Row(
        Modifier.fillMaxWidth().toggleable(autoplay.on, role = Role.Switch, onValueChange = autoplay.onChange).heightIn(min = Sizes.touchTarget).padding(horizontal = Spacing.lg).testTag("panel-autoplay"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(CoreRes.string.playback_autoplay), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Switch(autoplay.on, null)
    }
}

@Composable
private fun ClearButtons(queue: PlayerQueue, played: Boolean) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.End, Alignment.CenterVertically) {
    TextButton(queue.onClearPlayed, enabled = played) { Text(stringResource(CoreRes.string.queue_clear_played)) }
    TextButton(queue.onClear, enabled = queue.entries.isNotEmpty()) { Text(stringResource(CoreRes.string.common_clear)) }
}

private val COVER = 48.dp

/** A row of the audio page's queue; the one playing ([now]) is on a ground of its own and shows [leftSeconds]. */
@Composable
private fun CoverRow(
    item: PlayItem,
    menu: ItemMenuEvents,
    onPlay: () -> Unit,
    now: Boolean,
    leftSeconds: () -> Long?,
    modifier: Modifier,
    actions: List<ItemAction>,
    moves: List<CustomAccessibilityAction>,
    trailing: @Composable RowScope.() -> Unit,
) {
    val left = if (now) leftSeconds() else null
    val time = if (left != null) stringResource(PlayerRes.string.audio_time_left, formatTime(left * 1000)) else item.durationSeconds?.let(::duration)
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    // why: the row writes in the surface's colours, which cannot be read on the high contrast theme's container
    val ground = if (LocalAccessibility.current.highContrast) Modifier.background(scheme.surfaceContainerHighest).contrastOutline(shape) else Modifier.background(scheme.secondaryContainer)
    MediaRow(
        MediaItemUi(item),
        menu,
        onPlay,
        modifier.padding(horizontal = Spacing.sm).clip(shape).then(if (now) ground else Modifier),
        meta = listOfNotNull(creatorLine(item), time).joinToString(" · ").ifEmpty { null },
        actions = actions,
        queueActions = false,
        note = if (now) stringResource(CoreRes.string.queue_now_playing) else null,
        leading = {
            Thumbnail(
                rememberThumbnailCandidates(item, CardShape.SQUARE),
                item.type,
                Modifier.size(COVER).testTag("queue-cover"),
                shape = MaterialTheme.shapes.small,
                aspect = CardShape.SQUARE.aspect,
                itemSource = item.source,
                decorative = true,
                blurred = rememberVisibility(item) == ContentVisibility.BLUR,
                typeBadge = false,
            )
        },
        trailing = trailing,
        moveActions = moves,
    )
}
