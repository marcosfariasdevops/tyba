@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_below_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_below_none
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_chapter_numbered
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_chapters_from
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_copy_text
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_hearted
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_hide_replies
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_jump_to
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_load
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_load_more
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_more_replies
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_order_hearted
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_order_hearted_none
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_order_liked
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_order_recent
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_pinned
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_read_more
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_replies
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_stop_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_use_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_use_chapters_none
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_use_n_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_comments
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_retry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThread
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.chaptersInComment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.commentTimes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.orderThreads
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_busy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_post_likes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val COLLAPSED_LINES = 6
private val PREFETCH_DISTANCE = 600.dp

/** Replies start where the text of the comment they answer does: past its picture and the gap. */
private val REPLY_INDENT = 36.dp + Spacing.md

/** What the links in comments do (ADR 0003): [links] resolves and opens them, a claimed video's menu does what [menu] says, and [onPlay] plays it. */
@Stable
class CommentLinks(val links: LinkEvents, val menu: ItemMenuEvents, val onPlay: (PlayItem) -> Unit)

/** The comments under the video's description, in the page's own scroll ([page]): pages load as the page nears its end, replies when a thread is expanded. */
@Composable
fun CommentsBelow(
    threads: CommentThreads,
    item: PlayItem,
    onSeek: (Long) -> Unit,
    page: ScrollState,
    /** What a link in a comment does, a claimed video's menu, and what plays it. */
    links: CommentLinks,
    modifier: Modifier = Modifier,
    order: CommentOrder = CommentOrder.LIKED,
    offered: List<CommentSort> = emptyList(),
    /** The comment whose chapters stand in for the item's, if any; [onUseChapters] puts a comment's chapters in, [onStopChapters] takes them out. */
    chapters: CommentChapters? = null,
    onUseChapters: (Comment, List<Chapter>) -> Unit = { _, _ -> },
    onStopChapters: () -> Unit = {},
    /** What the comments are translated by. */
    language: CommentLanguage = rememberCommentLanguage(item, null),
) {
    val seekNow by rememberUpdatedState(onSeek)
    val useNow by rememberUpdatedState(onUseChapters)
    val stopNow by rememberUpdatedState(onStopChapters)
    // why: the page recomposes on every tick of the position, and a new object here would compose every loaded comment again
    val seek = remember { { millis: Long -> seekNow(millis) } }
    val use = remember(chapters) { ChaptersUse(chapters, { c, list -> useNow(c, list) }, { stopNow() }) }
    val state by threads.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val prefetch = with(LocalDensity.current) { PREFETCH_DISTANCE.roundToPx() }
    val end by threads.end.collectAsStateWithLifecycle()
    val nearEnd by remember(page) { derivedStateOf { page.maxValue - page.value <= prefetch } }
    // why: restarting on every page and every change of the end re-tells a list whose end stays in view, so a short page cannot stall it
    LaunchedEffect(threads, state.threads.size, end) {
        snapshotFlow { nearEnd }.filter { it }.collect { threads.nearEnd() }
    }
    val context = remember(item.source, item.sourceId) { LinkContext(item.source, item.sourceId) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        if (chapters != null) ChaptersBanner(chapters, onStopChapters)
        // why: the page recomposes on every tick of the position, and the sort is over every loaded comment
        val shown = remember(state.threads, order, offered) { orderThreads(state.threads, order, offered) }
        shown.forEach { t ->
            key(t.comment.id) {
                ThreadView(t, context, links, language, seek, use, onToggle = { scope.launch { threads.toggleReplies(t.comment.id) } }, onMore = { scope.launch { threads.moreReplies(t.comment.id) } })
            }
        }
        Footer(
            loading = state.loading,
            failed = state.failed,
            empty = state.end && state.threads.isEmpty(),
            noneHearted = state.end && order == CommentOrder.HEARTED && state.threads.isNotEmpty() && shown.isEmpty(),
            more = end == ListEnd.BUTTON || end == ListEnd.BUSY,
            paused = end == ListEnd.BUSY,
            onRetry = threads::loadMore,
        )
    }
}

/** The Comments heading; with [onOrder] the menu that picks their [order] ends its row. */
@Composable
fun CommentsHeading(order: CommentOrder, onOrder: ((CommentOrder) -> Unit)?, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(PlayerRes.string.player_comments), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    if (onOrder != null) OrderMenu(order, onOrder)
}

@Composable
private fun OrderMenu(order: CommentOrder, onOrder: (CommentOrder) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, Modifier.testTag("comments-order"), contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
        Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(orderName(order)), maxLines = 1)
    }
    DropdownMenu(open, { open = false }) {
        CommentOrder.entries.forEach { o ->
            DropdownMenuItem(
                { Text(stringResource(orderName(o))) },
                {
                    open = false
                    onOrder(o)
                },
                Modifier.semantics { selected = o == order },
                trailingIcon = if (o == order) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
    }
}

/**
 * The comments where the page has no room for them (docs/player.md): a card with the start of the first one, or what became of them, that opens the
 * list with [onOpen]. An item with none has nothing to open.
 */
@Composable
fun CommentsCard(comments: CommentsUi, language: CommentLanguage, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val threads = comments.below
    val state = threads?.state?.collectAsStateWithLifecycle()?.value
    // why: the list that loads its pages is not drawn here, so the card asks for the first one
    SideEffect(threads) { threads?.takeIf { it.loaded.value == 0 }?.nearEnd() }
    val waiting = threads?.end?.collectAsStateWithLifecycle()?.value == ListEnd.BUTTON
    val loaded = state?.threads.orEmpty()
    // why: the page recomposes on every tick of the position, and the sort is over every loaded comment
    val first = remember(loaded, comments.order, comments.offered) {
        orderThreads(loaded, comments.order, comments.offered).firstOrNull { it.comment.text.isNotBlank() }?.comment
    }
    val start = first?.let { rememberCommentField(it, language)?.shown ?: it.text }?.lineSequence()?.firstOrNull { it.isNotBlank() }
    val none = state != null && state.end && loaded.isEmpty()
    val noneHearted = state != null && state.end && comments.order == CommentOrder.HEARTED && loaded.none { it.comment.hearted }
    val line = when {
        start != null -> start
        none -> stringResource(PlayerRes.string.comments_below_none)
        noneHearted -> stringResource(PlayerRes.string.comments_order_hearted_none)
        state?.failed == true -> stringResource(PlayerRes.string.comments_below_failed)
        waiting && loaded.isEmpty() -> stringResource(PlayerRes.string.comments_load)
        else -> null
    }
    // why: comments that are in but give no line (none hearted so far, only blank ones) are not still loading
    val loading = line == null && loaded.isEmpty()
    val opens = threads != null && !none
    Surface(modifier.fillMaxWidth().testTag("comments-card"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            (if (opens) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier).padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(PlayerRes.string.player_comments), style = MaterialTheme.typography.titleSmall)
                // why: a blank line keeps the card's height while the first page loads, so nothing under it moves when it is in
                if (line != null || loading) Text(line.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (loading) {
                LoadingIndicator(Modifier.size(Spacing.xl))
            } else if (opens) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun orderName(o: CommentOrder) = when (o) {
    CommentOrder.LIKED -> PlayerRes.string.comments_order_liked
    CommentOrder.RECENT -> PlayerRes.string.comments_order_recent
    CommentOrder.HEARTED -> PlayerRes.string.comments_order_hearted
}

@Composable
private fun Footer(loading: Boolean, failed: Boolean, empty: Boolean, noneHearted: Boolean, more: Boolean, paused: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(Spacing.sm), contentAlignment = Alignment.Center) {
        when {
            loading -> LoadingIndicator()

            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(PlayerRes.string.comments_below_failed), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onRetry) { Text(stringResource(PlayerRes.string.player_retry)) }
            }

            empty -> Text(stringResource(PlayerRes.string.comments_below_none), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            noneHearted && !more -> Text(stringResource(PlayerRes.string.comments_order_hearted_none), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            more -> TextButton(onRetry) { Text(stringResource(if (paused) CoreRes.string.autoload_busy else PlayerRes.string.comments_load_more)) }
        }
    }
}

@Composable
private fun ThreadView(t: CommentThread, context: LinkContext, links: CommentLinks, about: CommentLanguage, onSeek: (Long) -> Unit, use: ChaptersUse, onToggle: () -> Unit, onMore: () -> Unit) {
    Column {
        CommentView(t.comment, context, links, about, onSeek, use)
        val count = t.comment.replies
        if (t.comment.repliesCursor != null) {
            TextButton(onToggle, Modifier.padding(start = REPLY_INDENT)) {
                Text(
                    if (t.expanded) {
                        stringResource(PlayerRes.string.comments_hide_replies)
                    } else if (count == null) {
                        stringResource(PlayerRes.string.comments_more_replies)
                    } else {
                        pluralStringResource(PlayerRes.plurals.comments_replies, count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(), compactCount(count))
                    },
                )
            }
        }
        if (t.expanded) {
            Column(Modifier.padding(start = REPLY_INDENT), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                t.replies.forEach { CommentView(it, context, links, about, onSeek, use, reply = true) }
                when {
                    t.loadingReplies -> LoadingIndicator(Modifier.size(32.dp))
                    t.repliesFailed -> TextButton(onMore) { Text(stringResource(PlayerRes.string.player_retry)) }
                    t.repliesNext != null -> TextButton(onMore) { Text(stringResource(PlayerRes.string.comments_more_replies)) }
                }
            }
        }
    }
}

@Composable
private fun CommentView(c: Comment, context: LinkContext, links: CommentLinks, about: CommentLanguage, onSeek: (Long) -> Unit, use: ChaptersUse, reply: Boolean = false) {
    val item = about.item
    val ai = rememberCommentField(c, about)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val author = c.author
    val name = author?.name.orEmpty()
    val shell = LocalShell.current
    val openAuthor = author?.takeIf { it.id.isNotBlank() }?.let { a ->
        { shell.nav.openChannel(ChannelRoute(item.source, a.id, a.name, a.avatar)) }
    }
    val openLabel = stringResource(CoreRes.string.channel_open)
    val avatarName = if (openAuthor == null) Modifier else Modifier.semantics { contentDescription = name.ifBlank { openLabel } }
    val listed = remember(c.text) { chaptersInComment(c.text) }
    val chapters = listed?.mapIndexed { i, ch -> if (ch.title.isBlank()) ch.copy(title = stringResource(PlayerRes.string.comments_chapter_numbered, i + 1)) else ch }
    val using = use.current?.commentId == c.id
    CommentMenuArea(c, chapters, using, use, onSeek) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(Modifier.testTag("comment-avatar-${c.id}").clip(CircleShape).then(avatarName).opensAuthor(openLabel, openAuthor)) {
                Avatar(name, author?.avatar, size = if (reply) 28.dp else 36.dp, source = item.source)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    AuthorName(name, c.byCreator, openLabel, openAuthor, Modifier.weight(1f, fill = false))
                    if (c.pinned) Icon(Icons.Outlined.PushPin, stringResource(PlayerRes.string.comments_pinned), Modifier.size(14.dp), tint = muted)
                    c.publishedAtMillis?.let { Text(relativeTime(it), style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1) }
                }
                var expanded by remember(c.id) { mutableStateOf(false) }
                var overflow by remember(c.id) { mutableStateOf(false) }
                LinkedText(
                    ai?.shown ?: c.text,
                    context,
                    links.links,
                    links.menu,
                    links.onPlay,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
                    overflow = TextOverflow.Ellipsis,
                    current = item,
                    onSeek = onSeek,
                    onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
                )
                if (overflow && !expanded) TextButton({ expanded = true }) { Text(stringResource(PlayerRes.string.comments_read_more)) }
                if (ai != null) CommentTranslation(ai, about)
                if (c.likes != null || c.hearted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        c.likes?.let { Text(stringResource(CoreRes.string.channel_post_likes, compactCount(it)), style = MaterialTheme.typography.bodySmall, color = muted) }
                        if (c.hearted) Icon(Icons.Default.Favorite, stringResource(PlayerRes.string.comments_hearted), Modifier.size(12.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
                if (chapters != null) {
                    if (using) {
                        FilledTonalButton(use.onStop) { Text(stringResource(PlayerRes.string.comments_stop_chapters)) }
                    } else {
                        OutlinedButton({ use.onUse(c, chapters) }) { Text(pluralStringResource(PlayerRes.plurals.comments_use_n_chapters, chapters.size, chapters.size)) }
                    }
                }
            }
        }
    }
}

/** Opens the author's channel on a click. */
// why: an author with no id has no channel page ([onOpen] null), so avatar and name keep plain non-interactive semantics and cursor
private fun Modifier.opensAuthor(label: String, onOpen: (() -> Unit)?): Modifier = if (onOpen == null) this else pointerHoverIcon(PointerIcon.Hand).clickable(onClickLabel = label, role = Role.Button, onClick = onOpen)

/** Who wrote a comment, whose channel [onOpen] opens; the item's own creator ([byCreator]) is on a ground of its own colour. */
@Composable
private fun AuthorName(name: String, byCreator: Boolean, openLabel: String, onOpen: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Text(
        name,
        modifier.clip(MaterialTheme.shapes.extraSmall).then(if (byCreator) Modifier.background(colors.primaryContainer) else Modifier).opensAuthor(openLabel, onOpen.takeIf { name.isNotBlank() })
            .then(if (byCreator) Modifier.padding(horizontal = 6.dp, vertical = 2.dp) else Modifier),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (byCreator) colors.onPrimaryContainer else colors.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** What the comments below do with chapters: which comment's are in use, and how to put a comment's in or take them out. */
private class ChaptersUse(val current: CommentChapters?, val onUse: (Comment, List<Chapter>) -> Unit, val onStop: () -> Unit)

@Composable
private fun ChaptersBanner(using: CommentChapters, onStop: () -> Unit) {
    Surface(Modifier.fillMaxWidth().testTag("chapters-banner"), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
        Row(Modifier.padding(start = Spacing.md, end = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.List, null, Modifier.size(18.dp))
            Text(
                pluralStringResource(PlayerRes.plurals.comments_chapters_from, using.chapters.size, using.chapters.size, using.author),
                Modifier.weight(1f).padding(start = Spacing.sm),
                style = MaterialTheme.typography.labelLarge,
            )
            TextButton(onStop) { Text(stringResource(CoreRes.string.player_undo)) }
        }
    }
}

/** Right-click (desktop) or long-press on [c] opens a menu at the pointer: use its [chapters] (or stop), jump to the times it names, copy its text. */
@Composable
private fun CommentMenuArea(c: Comment, chapters: List<Chapter>?, using: Boolean, use: ChaptersUse, onSeek: (Long) -> Unit, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(Offset.Zero) }
    val copyText = rememberTextCopier()
    val times = remember(c.text) { commentTimes(c.text).take(MENU_TIMES) }
    Box(
        Modifier
            // why: the comment opens its menu on a right click or a long press only; a plain click selects nothing, so the arrow stays
            .pointerHoverIcon(PointerIcon.Default)
            .pointerInput(c.id) {
                awaitEachGesture {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                        e.changes.forEach { it.consume() }
                        at = e.changes.first().position
                        open = true
                    }
                }
            }
            .pointerInput(c.id) {
                detectTapGestures(onLongPress = {
                    at = it
                    open = true
                })
            },
    ) {
        content()
        // why: a 1 px anchor at the pointer, so the menu opens where the click was and flips around that point, not around the whole comment
        Box(Modifier.offset { IntOffset(at.x.toInt(), at.y.toInt()) }.size(1.dp)) {
            DropdownMenu(open, { open = false }) {
                if (using) {
                    DropdownMenuItem({ Text(stringResource(PlayerRes.string.comments_stop_chapters)) }, {
                        open = false
                        use.onStop()
                    }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null) })
                } else {
                    DropdownMenuItem(
                        { Text(if (chapters == null) stringResource(PlayerRes.string.comments_use_chapters_none) else stringResource(PlayerRes.string.comments_use_chapters, chapters.size)) },
                        {
                            open = false
                            chapters?.let { use.onUse(c, it) }
                        },
                        enabled = chapters != null,
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                    )
                }
                times.forEach { s ->
                    DropdownMenuItem({ Text(stringResource(PlayerRes.string.comments_jump_to, formatTime(s * 1000))) }, {
                        open = false
                        onSeek(s * 1000)
                    }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) })
                }
                DropdownMenuItem({ Text(stringResource(PlayerRes.string.comments_copy_text)) }, {
                    open = false
                    copyText(c.text)
                }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) })
            }
        }
    }
}

private const val MENU_TIMES = 3
