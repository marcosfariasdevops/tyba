package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_player_hint
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_player_hint_title
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_player_show
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_player_toolbar
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_player_tuck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HintTip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayingCovered
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playingMasked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPlayingNames
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_pause
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_open_player
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What plays while a reader is open, as a floating toolbar over the page (docs/player.md): the cover in a progress ring (a tap opens the player),
 * play or pause, and next. Dragged sideways past [TUCK_DRAG] it tucks into half a cover bubble on that edge, which brings it back on a tap.
 * It sits above the reader's bottom bar while the bars show, and above the page chip while they are hidden. [tuckPref] holds where it is tucked
 * ([ReaderPlayerTuckPref]).
 */
@Composable
fun BoxScope.ReaderPlayer(player: PlayerUi, tuckPref: PrefState<ReaderPlayerTuck>, chrome: Boolean, teach: Boolean = true) {
    val np = player.controller.nowPlaying.collectAsStateWithLifecycle().value ?: return
    val tuck = tuckPref.value
    val named = rememberPlayingNames(np)
    val masked = playingMasked(np)
    val cover = Cover(named.thumbnail, np.item.source, masked)
    val label = stringResource(ReaderRes.string.reader_player_toolbar, if (masked) stringResource(CoreRes.string.sfw_blurred) else listOfNotNull(named.title, creatorLine(named)).joinToString(" · "))
    val lift = if (chrome) bottomBarSpace() + Spacing.sm else CHIP_CLEARANCE
    val align = if (tuck == ReaderPlayerTuck.START) Alignment.BottomStart else Alignment.BottomEnd
    Box(Modifier.matchParentSize().windowInsetsPadding(WindowInsets.systemBars)) {
        if (tuck == ReaderPlayerTuck.SHOWN) {
            // why: the tooltip box takes its child's place, so the alignment from the reader goes on a box around it
            Box(Modifier.align(Alignment.BottomEnd).padding(end = Spacing.lg, bottom = lift)) {
                HintTip(Hint.READER_PLAYER, stringResource(ReaderRes.string.reader_player_hint_title), stringResource(ReaderRes.string.reader_player_hint), position = TooltipAnchorPosition.Above, enabled = teach) {
                    Toolbar(player, cover, label) { tuckPref.set(it) }
                }
            }
        } else {
            TuckedHandle(player, cover, tuck, { tuckPref.set(ReaderPlayerTuck.SHOWN) }, Modifier.align(align).padding(bottom = lift))
        }
    }
}

/** The picture of what plays: its [url] from [source], or none while the content gate has it [masked]. */
private class Cover(val url: String?, val source: String, val masked: Boolean)

@Composable
private fun Toolbar(player: PlayerUi, cover: Cover, label: String, onTuck: (ReaderPlayerTuck) -> Unit) {
    var dx by remember { mutableFloatStateOf(0f) }
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val tuckLabel = stringResource(ReaderRes.string.reader_player_tuck)
    val open = stringResource(CoreRes.string.shell_open_player)
    Surface(
        Modifier
            .offset { IntOffset(dx.roundToInt(), 0) }
            .testTag("reader-player")
            .semantics {
                isTraversalGroup = true
                customActions = listOf(
                    CustomAccessibilityAction(tuckLabel) {
                        onTuck(ReaderPlayerTuck.END)
                        true
                    },
                )
            }
            .pointerInput(ltr) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        // why: the drag's direction picks the edge, so a toolbar thrown left waits on the left
                        if (abs(dx) > TUCK_DRAG.toPx()) onTuck(if ((dx > 0) == ltr) ReaderPlayerTuck.END else ReaderPlayerTuck.START)
                        dx = 0f
                    },
                    onDragCancel = { dx = 0f },
                ) { change, delta ->
                    change.consume()
                    dx += delta
                }
            },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Tip(label) {
                CoverRing(player, cover, COVER_RING, Modifier.clip(CircleShape).clickable(onClickLabel = open) { player.expanded = true }.semantics { contentDescription = label })
            }
            PlayToggle(player)
            IconAction(Icons.Default.SkipNext, stringResource(CoreRes.string.miniplayer_next), { player.controller.perform(PlayerAction.Next) })
        }
    }
}

@Composable
private fun TuckedHandle(player: PlayerUi, cover: Cover, tuck: ReaderPlayerTuck, onShow: () -> Unit, modifier: Modifier) {
    val show = stringResource(ReaderRes.string.reader_player_show)
    // why: half the bubble hangs past the edge, so it marks where the toolbar went and covers as little of the page as a handle can
    val past = if (tuck == ReaderPlayerTuck.START) -COVER_RING / 2 else COVER_RING / 2
    // why: the tooltip box takes its child's place, so the alignment from the reader goes on a box around it, not on the bubble
    Box(modifier.offset(x = past)) {
        Tip(show) {
            Surface(
                Modifier.testTag("reader-player-handle").semantics { contentDescription = show }.clickable(onClickLabel = show, onClick = onShow),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 6.dp,
            ) {
                CoverRing(player, cover, COVER_RING + Spacing.sm, Modifier.padding(Spacing.xs))
            }
        }
    }
}

/** The cover inside a ring that fills with the position; only this reads the position, which ticks several times a second. */
@Composable
private fun CoverRing(player: PlayerUi, cover: Cover, size: Dp, modifier: Modifier = Modifier) {
    val st by player.platform.engine.state.collectAsStateWithLifecycle()
    val duration = st.durationMillis ?: 0L
    val progress = if (duration > 0) (st.positionMillis.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val art = Modifier.size(size - RING_GAP).clip(CircleShape)
        if (cover.masked) {
            PlayingCovered(art)
        } else {
            AsyncImage(sourceImageModel(LocalPlatformContext.current, cover.url.orEmpty(), cover.source), null, art.background(MaterialTheme.colorScheme.surfaceVariant).mediaCorrection(), contentScale = ContentScale.Crop)
        }
        CircularProgressIndicator({ progress }, Modifier.size(size), strokeWidth = 3.dp, gapSize = 0.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
    }
}

@Composable
private fun PlayToggle(player: PlayerUi) {
    val st by player.platform.engine.state.collectAsStateWithLifecycle()
    // why: the position ticks every frame; derivedStateOf recomposes the button only when buffering or playing changes
    val state by remember { derivedStateOf { st.buffering to st.playing } }
    val label = stringResource(if (state.second) CoreRes.string.miniplayer_pause else CoreRes.string.miniplayer_play)
    val loading = stringResource(CoreRes.string.a11y_sr_loading)
    Tip(label) {
        FilledIconButton({ player.controller.togglePlay() }) {
            when {
                state.first -> LoadingIndicator(Modifier.size(24.dp).semantics { contentDescription = loading })
                state.second -> Icon(Icons.Default.Pause, label)
                else -> Icon(Icons.Default.PlayArrow, label)
            }
        }
    }
}

/**
 * While a reader covers the app, a video plays as audio only, and gets its picture back when the reader closes or the full player opens over it
 * (docs/player.md). An item already audio only stays so, and the switch is not remembered for the items after it.
 */
@Composable
fun ReaderAudio(player: PlayerUi) {
    val np by player.controller.nowPlaying.collectAsStateWithLifecycle()
    val covered = (player.reading != null || player.readingBook != null) && !player.expanded
    val item = np?.item
    DisposableEffect(covered, item) {
        val switched = covered && np?.audioOnly == false
        if (switched) player.controller.setAudioOnly(true, remember = false)
        onDispose { if (switched && player.controller.nowPlaying.value?.item == item) player.controller.setAudioOnly(false, remember = false) }
    }
}

/** Above the page chip that shows while the bars are hidden. */
private val CHIP_CLEARANCE = 48.dp

private val COVER_RING = 48.dp
private val RING_GAP = 8.dp

/** How far a sideways drag goes before the toolbar tucks away. */
private val TUCK_DRAG = 96.dp
