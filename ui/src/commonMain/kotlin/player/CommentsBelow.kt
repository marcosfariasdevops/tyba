@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.ui.player

import io.gitlab.marcosfariasdev.tyba.core.library.ListEnd
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.CommentThread
import io.gitlab.marcosfariasdev.tyba.core.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.ui.Avatar
import io.gitlab.marcosfariasdev.tyba.core.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.ui.LinkedText
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.compactCount
import io.gitlab.marcosfariasdev.tyba.ui.relativeTime
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val COLLAPSED_LINES = 6
private val PREFETCH_DISTANCE = 600.dp

/** The comments under the video's description, in the page's own scroll ([page]): pages load as the page nears its end, replies when a thread is expanded. */
@Composable
internal fun CommentsBelow(threads: CommentThreads, item: PlayItem, onSeek: (Long) -> Unit, page: ScrollState,
    modifier: Modifier = Modifier,
    sorts: List<CommentSort> = emptyList(),
    sort: CommentSort? = null,
    onSort: (CommentSort) -> Unit = {},
) {
    val state by threads.state.collectAsState()
    val scope = rememberCoroutineScope()
    val prefetch = with(LocalDensity.current) { PREFETCH_DISTANCE.roundToPx() }
    val end by threads.end.collectAsState()
    val nearEnd by remember(page) { derivedStateOf { page.maxValue - page.value <= prefetch } }
    // why: restarting on every page and every change of the end re-tells a list whose end stays in view, so a short page cannot stall it
    LaunchedEffect(threads, state.threads.size, end) {
        snapshotFlow { nearEnd }.filter { it }.collect { threads.nearEnd() }
    }
    val context = LinkContext(item.source, item.sourceId)
    Column(modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(stringResource(Res.string.player_comments_below), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (sorts.size > 1) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                sorts.forEachIndexed { i, s ->
                    SegmentedButton(s == sort, { onSort(s) }, SegmentedButtonDefaults.itemShape(i, sorts.size)) { Text(stringResource(sortName(s))) }
                }
            }
        }
        state.threads.forEach { t ->
            key(t.comment.id) {
                ThreadView(t, context, item, onSeek, onToggle = { scope.launch { threads.toggleReplies(t.comment.id) } }, onMore = { scope.launch { threads.moreReplies(t.comment.id) } })
            }
        }
        Footer(
            loading = state.loading,
            failed = state.failed,
            empty = state.end && state.threads.isEmpty(),
            more = end == ListEnd.BUTTON || end == ListEnd.BUSY,
            paused = end == ListEnd.BUSY,
            onRetry = threads::loadMore,
        )
    }
}

private fun sortName(s: CommentSort) = when (s) {
    CommentSort.TOP -> Res.string.comments_sort_top
    CommentSort.NEWEST -> Res.string.comments_sort_newest
}

@Composable
private fun Footer(loading: Boolean, failed: Boolean, empty: Boolean, more: Boolean, paused: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(Spacing.sm), contentAlignment = Alignment.Center) {
        when {
            loading -> LoadingIndicator()
            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(Res.string.comments_below_failed), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onRetry) { Text(stringResource(Res.string.player_retry)) }
            }
            empty -> Text(stringResource(Res.string.comments_below_none), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            more -> TextButton(onRetry) { Text(stringResource(if (paused) Res.string.autoload_busy else Res.string.comments_load_more)) }
        }
    }
}

@Composable
private fun ThreadView(t: CommentThread, context: LinkContext, item: PlayItem, onSeek: (Long) -> Unit, onToggle: () -> Unit, onMore: () -> Unit) {
    Column {
        CommentView(t.comment, context, item, onSeek)
        val count = t.comment.replies
        if (t.comment.repliesCursor != null) {
            TextButton(onToggle, Modifier.padding(start = Spacing.xl)) {
                Text(
                    if (t.expanded) stringResource(Res.string.comments_hide_replies)
                    else if (count == null) stringResource(Res.string.comments_more_replies)
                    else pluralStringResource(Res.plurals.comments_replies, count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(), compactCount(count)),
                )
            }
        }
        if (t.expanded) {
            Column(Modifier.padding(start = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                t.replies.forEach { CommentView(it, context, item, onSeek, reply = true) }
                when {
                    t.loadingReplies -> LoadingIndicator(Modifier.size(32.dp))
                    t.repliesFailed -> TextButton(onMore) { Text(stringResource(Res.string.player_retry)) }
                    t.repliesNext != null -> TextButton(onMore) { Text(stringResource(Res.string.comments_more_replies)) }
                }
            }
        }
    }
}

@Composable
private fun CommentView(c: Comment, context: LinkContext, item: PlayItem, onSeek: (Long) -> Unit, reply: Boolean = false) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        val name = c.author?.name.orEmpty()
        Avatar(name, c.author?.avatar, if (reply) 24.dp else 32.dp)
        Column(Modifier.weight(1f)) {
            if (c.pinned) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Icon(Icons.Outlined.PushPin, null, Modifier.size(14.dp), tint = muted)
                    Text(stringResource(Res.string.comments_pinned), style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (c.byCreator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (c.byCreator) Text(stringResource(Res.string.comments_by_creator), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                c.publishedAtMillis?.let { Text(relativeTime(it), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1) }
            }
            var expanded by remember(c.id) { mutableStateOf(false) }
            var overflow by remember(c.id) { mutableStateOf(false) }
            LinkedText(
                c.text, context, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES, overflow = TextOverflow.Ellipsis,
                current = item, onSeek = onSeek,
                onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
            )
            if (overflow && !expanded) TextButton({ expanded = true }) { Text(stringResource(Res.string.comments_read_more)) }
            Row(Modifier.padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                c.likes?.let { likes ->
                    val label = stringResource(Res.string.channel_post_likes, compactCount(likes))
                    VotePill(Modifier.clearAndSetSemantics { contentDescription = label }) {
                        Icon(Icons.Default.ThumbUp, null, Modifier.size(14.dp))
                        Text(compactCount(likes), style = MaterialTheme.typography.labelMedium)
                    }
                    // why: sources give no dislike count and the app has no login, so this pill only completes the pair and is hidden from accessibility
                    VotePill(Modifier.clearAndSetSemantics {}) { Icon(Icons.Default.ThumbDown, null, Modifier.size(14.dp)) }
                }
                if (c.hearted) Icon(Icons.Default.Favorite, stringResource(Res.string.comments_hearted), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** A filled tonal pill for a comment's votes; not clickable, since votes are display only. */
@Composable
private fun VotePill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
