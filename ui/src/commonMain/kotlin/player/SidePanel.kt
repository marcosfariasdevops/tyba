package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.observePartProgress
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.playFromQueue
import io.gitlab.marcosfariasdev.tyba.ui.LocalQueueFeedback
import io.gitlab.marcosfariasdev.tyba.ui.queueBounce
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.ui.MediaRow
import io.gitlab.marcosfariasdev.tyba.ui.Sizes
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.Thumbnail
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class PanelTab { CHAT, PARTS, CHAPTERS, COMMENTS, UP_NEXT, QUEUE }

/** Tabs with content, in display order; QUEUE alone when nothing has content. The others show disabled; CHAT (chat or time-synced comments) is only listed when [chat], COMMENTS (below the video) when [comments]. */
internal fun panelTabs(chapters: Boolean, related: Boolean, queue: Boolean, chat: Boolean = false, parts: Boolean = false, comments: Boolean = false): List<PanelTab> =
    listOfNotNull(
        PanelTab.CHAT.takeIf { chat },
        PanelTab.PARTS.takeIf { parts },
        PanelTab.CHAPTERS.takeIf { chapters },
        PanelTab.COMMENTS.takeIf { comments },
        PanelTab.UP_NEXT.takeIf { related },
        PanelTab.QUEUE.takeIf { queue },
    ).ifEmpty { listOf(PanelTab.QUEUE) }

/** The tab to show: [picked] while visible, else CHAT if visible, else QUEUE, else UP_NEXT, else the first. */
internal fun shownTab(tabs: List<PanelTab>, picked: PanelTab?): PanelTab =
    picked?.takeIf { it in tabs }
        ?: listOf(PanelTab.CHAT, PanelTab.PARTS, PanelTab.QUEUE, PanelTab.UP_NEXT).firstOrNull { it in tabs }
        ?: tabs.first()

@Composable
internal fun SidePanel(
    player: PlayerUi,
    n: NowPlaying,
    comments: CommentsUi,
    positionMillis: Long,
    durationMillis: Long?,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: Dp = Sizes.rowThumbnail,
) {
    val entries by player.library.queue().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val queueFeedback = LocalQueueFeedback.current
    val chapters = n.detail?.chapters.orEmpty()
    val related = n.detail?.related.orEmpty()
    val tabs = panelTabs(chapters.isNotEmpty(), related.isNotEmpty(), entries.isNotEmpty(), comments.tab, partPosition(n) != null, comments.below != null)
    var picked by rememberSaveable { mutableStateOf<PanelTab?>(null) }
    val shown = shownTab(tabs, picked)
    Column(modifier.semantics { isTraversalGroup = true }) {
        // why: every tab stays in place, greyed out when this item has none (CHAT is drawn only for chat-capable live items), so the panel looks the same from video to video
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) {
            val row = PanelTab.entries.filter { (it != PanelTab.CHAT || comments.tab) && (it != PanelTab.PARTS || partPosition(n) != null) && (it != PanelTab.COMMENTS || comments.below != null) }
            row.forEachIndexed { i, tab ->
                SegmentedButton(
                    selected = shown == tab,
                    onClick = { picked = tab },
                    enabled = tab in tabs,
                    shape = SegmentedButtonDefaults.itemShape(i, row.size),
                    icon = {
                        SegmentedButtonDefaults.Icon(shown == tab) {
                            Icon(
                                when (tab) {
                                    PanelTab.CHAT -> Icons.AutoMirrored.Filled.Chat
                                    PanelTab.PARTS -> if (n.detail?.partsKind == PartsKind.EPISODES) Icons.Default.VideoLibrary else Icons.AutoMirrored.Filled.List
                                    PanelTab.CHAPTERS -> Icons.AutoMirrored.Filled.List
                                    PanelTab.COMMENTS -> Icons.Default.Forum
                                    PanelTab.UP_NEXT -> Icons.AutoMirrored.Filled.PlaylistPlay
                                    PanelTab.QUEUE -> Icons.AutoMirrored.Filled.QueueMusic
                                },
                                null, Modifier.size(SegmentedButtonDefaults.IconSize),
                            )
                        }
                    },
                    label = { Text(stringResource(tabLabel(tab, n)), Modifier.then(if (tab == PanelTab.QUEUE) Modifier.queueBounce(queueFeedback.tabPulse) else Modifier), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        val content = Modifier.weight(1f, fill = false)
        when (shown) {
            PanelTab.CHAT -> if (comments.chat != null) ChatPanel(comments.chat, content) else CommentsList(comments.track, positionMillis, onSeek, content)
            PanelTab.PARTS -> {
                val progress by remember(n.item) { player.library.observePartProgress(n.item.source, n.item.itemId) }.collectAsState(emptyMap())
                PartsList(n, progress, player.controller::playPart, content)
            }
            PanelTab.COMMENTS -> comments.below?.let { CommentsBelowList(it, n.item, onSeek, content) }
            PanelTab.CHAPTERS -> ChapterList(chapters, n.item.thumbnail, positionMillis, durationMillis, onSeek, content)
            PanelTab.UP_NEXT -> LazyColumn(content) {
                items(related, key = { it.id }) {
                    val play = remember(it, n.item.source) { it.toPlayItem(n.item.source) }
                    MediaRow(play, { player.controller.open(play) }, thumbnail = thumbnail)
                }
            }
            PanelTab.QUEUE -> QueuePanel(
                player.library,
                playing = n.item,
                onPlay = { scope.launch { player.library.playFromQueue(it.id)?.let(player.controller::open) } },
                modifier = content,
                thumbnail = thumbnail,
            )
        }
    }
}

private fun tabLabel(tab: PanelTab, n: NowPlaying): StringResource = when (tab) {
    PanelTab.PARTS -> if (n.detail?.partsKind == PartsKind.EPISODES) Res.string.player_episodes else Res.string.player_parts
    PanelTab.CHAT -> if (isLive(n)) Res.string.player_chat else Res.string.player_comments
    PanelTab.CHAPTERS -> Res.string.player_chapters
    PanelTab.COMMENTS -> Res.string.player_comments_below
    PanelTab.UP_NEXT -> Res.string.queue_up_next
    PanelTab.QUEUE -> Res.string.queue_title
}

/** End of chapter [i] in ms: the next chapter's start, else [durationMillis], else null. */
internal fun chapterEndMillis(chapters: List<Chapter>, i: Int, durationMillis: Long?): Long? =
    chapters.getOrNull(i + 1)?.let { (it.startSeconds * 1000).toLong() } ?: durationMillis

@Composable
private fun ChapterList(
    chapters: List<Chapter>,
    fallbackThumbnail: String?,
    positionMillis: Long,
    durationMillis: Long?,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
) {
    val current = chapterAt(positionMillis, chapters)
    val seekLabel = stringResource(Res.string.a11y_sr_chapter_go)
    val currentIndex = chapters.indexOf(current)
    val list = rememberLazyListState()
    // why: opening the tab mid-video lands on the chapter playing now, not the first one
    LaunchedEffect(Unit) { if (currentIndex > 0) list.scrollToItem(currentIndex) }
    LazyColumn(modifier, list, contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
        itemsIndexed(chapters) { i, c ->
            val start = (c.startSeconds * 1000).toLong()
            val end = chapterEndMillis(chapters, i, durationMillis)
            val playing = c == current
            val progress = if (playing && end != null && end > start) ((positionMillis - start).toFloat() / (end - start)).coerceIn(0f, 1f) else null
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(if (playing) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable(onClickLabel = seekLabel, role = Role.Button) { onSeek(start) }
                    .semantics { selected = playing }
                    .padding(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumbnail(
                    c.thumbnail ?: fallbackThumbnail, ContentType.VIDEO, Modifier.width(Sizes.chapterThumbnail),
                    durationSeconds = end?.let { (it - start) / 1000 }, progress = progress, shape = MaterialTheme.shapes.small,
                )
                Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                    Text(
                        c.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (playing) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        formatTime(start), Modifier.padding(top = Spacing.xs).clip(MaterialTheme.shapes.extraSmall)
                            .background(if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (playing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
