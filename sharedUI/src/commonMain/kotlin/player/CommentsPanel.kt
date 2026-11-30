package io.gitlab.marcosfariasdev.tyba.sharedui.player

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.commentSorts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.commentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.commentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isLive
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.sourceSortFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.timedComments
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chat_latest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_overlay
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_panel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comments_seek
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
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
    /** The order the list is shown in, and the sorts the source offers (what [order] can ask of it). */
    val order: CommentOrder = CommentOrder.LIKED,
    val onOrder: (CommentOrder) -> Unit = {},
    val offered: List<CommentSort> = emptyList(),
    /** True while it is not yet known whether the item has comments below, or their orders are still loading. */
    val belowPending: Boolean = false,
    /** Why there are no comments below, once known: the source has none, the item is live, or a switch turned them off; null while they show or are pending. */
    val belowOff: SurfaceOff? = null,
) {
    /** The control on the bar: only for items with chat or time-synced comments. */
    val available get() = chatOn || timedOn

    /** The side panel's comments tab. */
    val tab get() = available && mode == CommentsMode.PANEL
}

/** Computed once per item in the player; chat and the track collect only while the mode is not Off. */
@Composable
internal fun rememberCommentsUi(library: Library, n: NowPlaying?, mode: CommentsMode, positionMillis: Long): CommentsUi {
    val source = n?.item?.source
    val sourceId = n?.item?.sourceId
    val live = n != null && isLive(n)
    val known by remember(library, source, sourceId, live) { source?.let { library.commentSurfaces(it, sourceId, live) } ?: flowOf(CommentSurfaces()) }.collectAsState(null)
    val surfaces = known ?: CommentSurfaces()
    val chatOn = surfaces.chat.on
    val timedOn = surfaces.timed.on
    val belowOn = surfaces.below.on
    val chat = n?.let { rememberChatState(library, it.item, chatOn && mode != CommentsMode.OFF) }
    val track = n?.let { rememberTimedComments(library, it, timedOn && mode != CommentsMode.OFF, positionMillis) }
    val sorts by produceState<List<CommentSort>?>(null, library, source, sourceId, belowOn) {
        value = if (source != null && belowOn) library.commentSorts(source, sourceId) else emptyList()
    }
    val order by remember(library) { library.pref(CommentOrderPref) }.collectAsState(CommentOrder.LIKED)
    val offered = sorts.orEmpty()
    val sort = sourceSortFor(order, offered)
    val setScope = rememberCoroutineScope()
    // why: each item's threads get their own scope, so their autoload collector stops when the item changes; a new order starts a new list at the first page, and the list waits for the orders so it loads once
    val below = n?.item?.takeIf { belowOn && sorts != null }?.let { i ->
        key(i.source, i.sourceId, i.itemId, sort) {
            val scope = rememberCoroutineScope()
            remember { library.commentThreads(scope, i.source, i.sourceId, i.itemId, sort) }
        }
    }
    return CommentsUi(
        chatOn, timedOn, mode, chat.takeIf { chatOn }, track, below,
        order = order, onOrder = { o -> setScope.launch { library.set(CommentOrderPref, o) } }, offered = offered,
        belowPending = n != null && (known == null || (belowOn && sorts == null)),
        belowOff = known?.below?.off,
    )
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
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        style = MaterialTheme.typography.bodyMedium,
        color = readableColor(c.color, surface) ?: MaterialTheme.colorScheme.onSurface,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Remembers the mode on this device (applies to chat and time-synced comments). */
internal fun saveCommentsMode(scope: CoroutineScope, library: Library, mode: CommentsMode) {
    scope.launch { library.set(CommentsModePref, mode) }
}

internal fun commentsModeLabel(m: CommentsMode) = when (m) {
    CommentsMode.OFF -> Res.string.comments_off
    CommentsMode.PANEL -> Res.string.comments_panel
    CommentsMode.OVERLAY -> Res.string.comments_overlay
}
