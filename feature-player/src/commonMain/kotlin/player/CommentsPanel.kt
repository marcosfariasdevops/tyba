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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComment
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.chat_latest
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_none
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_overlay
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_panel
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.comments_seek
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentSurfaces
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.TimedCommentsTrack
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** Everything the player needs about comments for the item: what it offers, the device's mode, and the live sources. */
class CommentsUi(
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

/** What the player draws for [n] from the ViewModel's [comments] (docs/player.md); chat and the track are there only while the mode is not Off. */
fun commentsUi(n: NowPlaying?, comments: PlayerComments, mode: CommentsMode, order: CommentOrder, onOrder: (CommentOrder) -> Unit): CommentsUi {
    val known = comments.surfaces
    val surfaces = known ?: CommentSurfaces()
    val chatOn = surfaces.chat.on
    val belowOn = surfaces.below.on
    return CommentsUi(
        chatOn, surfaces.timed.on, mode, comments.chat.takeIf { chatOn }, comments.track, comments.below,
        order = order, onOrder = onOrder, offered = comments.sorts.orEmpty(),
        belowPending = n != null && (known == null || (belowOn && comments.sorts == null)),
        belowOff = known?.below?.off,
    )
}

/** Loads [track] for the playing part (or item) as the position moves by 5 s or more or jumps. */
@Composable
fun LoadTimedComments(track: TimedCommentsTrack?, positionMillis: Long) {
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
}

/** The comment's colour when it reads on [surface] (contrast 3:1), else null for the default text colour. */
fun readableColor(hex: String?, surface: Color): Color? = parseChatColor(hex)?.takeIf {
    val a = it.luminance() + 0.05f
    val b = surface.luminance() + 0.05f
    maxOf(a, b) / minOf(a, b) >= 3f
}

/** Side panel list for VOD: comments up to [positionMillis], newest at the bottom, tap to seek. */
@Composable
fun CommentsList(track: TimedCommentsTrack?, positionMillis: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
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
    val seek = stringResource(PlayerRes.string.comments_seek)
    Box(modifier) {
        if (comments.isEmpty()) {
            Text(
                stringResource(if (track?.failed == true) PlayerRes.string.comments_failed else PlayerRes.string.comments_none),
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
            ) { Text(stringResource(PlayerRes.string.chat_latest)) }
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

fun commentsModeLabel(m: CommentsMode) = when (m) {
    CommentsMode.OFF -> PlayerRes.string.comments_off
    CommentsMode.PANEL -> PlayerRes.string.comments_panel
    CommentsMode.OVERLAY -> PlayerRes.string.comments_overlay
}

/** The comments below the item for the seek bar's heat; their first page loads with the player, not only once the page scrolls to them. */
@Composable
fun rememberTimedBelow(comments: CommentsUi): List<Comment> {
    val state by (comments.below?.state ?: remember { MutableStateFlow(CommentsState()) }).collectAsStateWithLifecycle()
    DisposableEffect(comments.below) {
        comments.below?.nearEnd()
        onDispose {}
    }
    return remember(state) { state.threads.flatMap { listOf(it.comment) + it.replies } }
}
