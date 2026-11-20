package io.gitlab.marcosfariasdev.tyba.ui.player

import io.gitlab.marcosfariasdev.tyba.core.library.sourceBusy
import androidx.compose.runtime.rememberUpdatedState
import io.gitlab.marcosfariasdev.tyba.ui.autoload
import io.gitlab.marcosfariasdev.tyba.core.library.AutoloadList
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
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.CommentThread
import io.gitlab.marcosfariasdev.tyba.core.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.ui.Avatar
import io.gitlab.marcosfariasdev.tyba.core.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.ui.LinkedText
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.compactCount
import io.gitlab.marcosfariasdev.tyba.ui.relativeTime
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val COLLAPSED_LINES = 6
private val PREFETCH_DISTANCE = 600.dp

/** The comments under the video's description, in the page's own scroll ([page]): pages load as the page nears its end, replies when a thread is expanded. */
@Composable
internal fun CommentsBelow(threads: CommentThreads, item: PlayItem, onSeek: (Long) -> Unit, page: ScrollState, modifier: Modifier = Modifier) {
    val state by threads.state.collectAsState()
    val scope = rememberCoroutineScope()
    val prefetch = with(LocalDensity.current) { PREFETCH_DISTANCE.roundToPx() }
    val library = LocalPlayerUi.current.library
    // why: a source under load would only refuse more calls, so autoload stops at the button until a page arrives
    var paused by remember(threads, state.threads.size) { mutableStateOf(false) }
    val auto = autoload(AutoloadList.COMMENTS) && !paused
    val nearEnd by remember(page) { derivedStateOf { page.maxValue - page.value <= prefetch } }
    // why: with autoload off only the first page loads by itself; the next ones wait for the button
    val wanted by rememberUpdatedState(auto || state.threads.isEmpty())
    LaunchedEffect(threads) {
        snapshotFlow { nearEnd && wanted }.distinctUntilChanged().filter { it }.collect {
            if (state.threads.isNotEmpty() && library.sourceBusy(item.source)) paused = true else threads.more()
        }
    }
    // why: a page appended while the end stays in view must pull the next one too, or a short page stalls the list
    LaunchedEffect(threads, state.threads.size) {
        if (auto && nearEnd && !state.failed) { if (library.sourceBusy(item.source)) paused = true else threads.more() }
    }
    val context = LinkContext(item.source, item.sourceId)
    Column(modifier.padding(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(stringResource(Res.string.player_comments_below), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        state.threads.forEach { t ->
            key(t.comment.id) {
                ThreadView(t, context, item, onSeek, onToggle = { scope.launch { threads.toggleReplies(t.comment.id) } }, onMore = { scope.launch { threads.moreReplies(t.comment.id) } })
            }
        }
        Footer(
            loading = state.loading,
            failed = state.failed,
            empty = state.end && state.threads.isEmpty(),
            more = !auto && !state.end && state.threads.isNotEmpty(),
            paused = paused,
            onRetry = { scope.launch { threads.more() } },
        )
    }
}

@Composable
private fun Footer(loading: Boolean, failed: Boolean, empty: Boolean, more: Boolean, paused: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(Spacing.sm), contentAlignment = Alignment.Center) {
        when {
            loading -> CircularProgressIndicator(Modifier.size(24.dp))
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
                    else stringResource(Res.string.comments_replies, count?.let(::compactCount) ?: "…"),
                )
            }
        }
        if (t.expanded) {
            Column(Modifier.padding(start = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                t.replies.forEach { CommentView(it, context, item, onSeek, reply = true) }
                when {
                    t.loadingReplies -> CircularProgressIndicator(Modifier.size(20.dp).padding(Spacing.xs))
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                c.likes?.let { likes ->
                    val label = stringResource(Res.string.channel_post_likes, compactCount(likes))
                    Row(Modifier.clearAndSetSemantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Icon(Icons.Outlined.ThumbUp, null, Modifier.size(14.dp), tint = muted)
                        Text(compactCount(likes), style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
                if (c.hearted) Icon(Icons.Default.Favorite, stringResource(Res.string.comments_hearted), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
