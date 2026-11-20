package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.flowOf
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.core.library.CommentsBelowPref
import kotlinx.coroutines.flow.combine
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.hasChat
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.core.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.core.player.hasTimedComments
import io.gitlab.marcosfariasdev.tyba.core.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.core.player.commentThreads
import io.gitlab.marcosfariasdev.tyba.core.player.hasComments
import io.gitlab.marcosfariasdev.tyba.core.player.timedComments
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComment
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import io.gitlab.marcosfariasdev.tyba.core.player.setCommentsMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** Everything the player needs about comments for the item: what it offers, the device's mode, and the live sources. */
internal class CommentsUi(
    val chatOn: Boolean,
    val timedOn: Boolean,
    val mode: CommentsMode,
    val chat: ChatState?,
    val track: TimedCommentsTrack?,
    // why: comments below the video do not depend on [mode], which only picks how timed comments and chat are drawn
    val below: CommentThreads? = null,
) {
    /** The control on the bar: only for items with chat or time-synced comments. */
    val available get() = chatOn || timedOn
    /** The side panel's comments tab. */
    val tab get() = available && mode == CommentsMode.PANEL
}

internal fun isLive(n: NowPlaying) = n.live || n.item.type == ContentType.LIVE

/** Computed once per item in the player; chat and the track collect only while the mode is not Off. */
@Composable
internal fun rememberCommentsUi(library: Library, n: NowPlaying?, mode: CommentsMode, positionMillis: Long): CommentsUi {
    val source = n?.item?.source
    val sourceId = n?.item?.sourceId
    val live = n != null && isLive(n)
    val chatOn by produceState(false, source, sourceId, live) { value = live && source != null && library.hasChat(source, sourceId) }
    val timedOn by produceState(false, source, sourceId, live) { value = !live && source != null && library.hasTimedComments(source, sourceId) }
    val chat = n?.let { rememberChatState(library, it.item, chatOn && mode != CommentsMode.OFF) }
    val track = n?.let { rememberTimedComments(library, it, timedOn && mode != CommentsMode.OFF, positionMillis) }
    val shown by remember(source) { source?.let { library.pref(CommentsBelowPref).combine(library.pref(commentsPref(it))) { all, one -> all && one } } ?: flowOf(false) }.collectAsState(false)
    val belowOn by produceState(false, source, sourceId, live, shown) { value = shown && !live && source != null && library.hasComments(source, sourceId) }
    val below = remember(source, sourceId, n?.item?.itemId, belowOn) { if (belowOn && n != null) library.commentThreads(n.item.source, n.item.sourceId, n.item.itemId) else null }
    return CommentsUi(chatOn, timedOn, mode, chat.takeIf { chatOn }, track, below)
}

/** The track for the playing part (or item), loaded as the position moves by 5 s or more or jumps; null when [enabled] is false. */
@Composable
internal fun rememberTimedComments(library: Library, n: NowPlaying, enabled: Boolean, positionMillis: Long): TimedCommentsTrack? {
    val track = remember(n.item.source, n.item.sourceId, n.playId, enabled) {
        if (enabled) library.timedComments(n.item.source, n.playId, n.item.sourceId) else null
    }
    val position by rememberUpdatedState(positionMillis)
    LaunchedEffect(track) {
        track ?: return@LaunchedEffect
        var last = Long.MIN_VALUE
        // shortcut: a failed window is retried on the next 5 s move, not on a timer
        snapshotFlow { position }.filter { last == Long.MIN_VALUE || abs(it - last) >= 5_000 }.collect {
            last = it
            track.ensure(it / 1000.0)
        }
    }
    return track
}

/** The comment's colour when it reads on [surface] (contrast 3:1), else null for the default text colour. */
internal fun readableColor(hex: String?, surface: Color): Color? = parseChatColor(hex)?.takeIf {
    val a = it.luminance() + 0.05f
    val b = surface.luminance() + 0.05f
    maxOf(a, b) / minOf(a, b) >= 3f
}

/** Side panel list for VOD: comments up to [positionMillis], newest at the bottom, tap to seek. */
@Composable
internal fun CommentsList(track: TimedCommentsTrack?, positionMillis: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val comments = remember(track, positionMillis / 1000) { track?.upTo(positionMillis / 1000.0).orEmpty() }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val atBottom by remember {
        derivedStateOf {
            val info = list.layoutInfo
            info.totalItemsCount == 0 || (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(comments.lastOrNull()?.id) { if (atBottom && comments.isNotEmpty()) list.scrollToItem(comments.lastIndex) }
    val surface = MaterialTheme.colorScheme.surface
    val seek = stringResource(Res.string.comments_seek)
    Box(modifier) {
        if (comments.isEmpty()) {
            Text(
                stringResource(if (track?.failed == true) Res.string.comments_failed else Res.string.comments_none),
                Modifier.fillMaxWidth().padding(Spacing.sm),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(Spacing.sm)) {
                items(comments, key = { it.id }) { c -> CommentRow(c, surface, seek, onSeek) }
            }
        }
        if (!atBottom) {
            FilledTonalButton(
                onClick = { scope.launch { list.scrollToItem(comments.lastIndex) } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(Spacing.sm),
            ) { Text(stringResource(Res.string.chat_latest)) }
        }
    }
}

@Composable
private fun CommentRow(c: TimedComment, surface: Color, seekLabel: String, onSeek: (Long) -> Unit) {
    Text(
        formatTime((c.atSeconds * 1000).toLong()) + "  " + c.text,
        Modifier.fillMaxWidth().clickable(onClickLabel = seekLabel, role = Role.Button) { onSeek((c.atSeconds * 1000).toLong()) }.padding(vertical = 2.dp),
        style = MaterialTheme.typography.bodyMedium, color = readableColor(c.color, surface) ?: MaterialTheme.colorScheme.onSurface,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Remembers the mode on this device (applies to chat and time-synced comments). */
internal fun saveCommentsMode(scope: CoroutineScope, library: Library, mode: CommentsMode) {
    scope.launch { library.setCommentsMode(mode) }
}

@Composable
internal fun CommentsMenu(expanded: Boolean, onDismiss: () -> Unit, mode: CommentsMode, onPick: (CommentsMode) -> Unit) {
    DropdownMenu(expanded, onDismiss) {
        CommentsMode.entries.forEach { m ->
            DropdownMenuItem(
                text = { Text(stringResource(commentsModeLabel(m))) },
                onClick = { onPick(m); onDismiss() },
                leadingIcon = { RadioButton(mode == m, null) },
            )
        }
    }
}

private fun commentsModeLabel(m: CommentsMode) = when (m) {
    CommentsMode.OFF -> Res.string.comments_off
    CommentsMode.PANEL -> Res.string.comments_panel
    CommentsMode.OVERLAY -> Res.string.comments_overlay
}
