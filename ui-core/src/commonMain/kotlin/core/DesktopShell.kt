package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerArea
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerSpot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.nearest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.snackbarLift
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.spot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_move_bottom_left
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_move_bottom_right
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_move_middle_left
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_move_middle_right
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_move_top_left
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_move_top_right
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_pause
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_maximize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_minimize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_name_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_name_meaning
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_name_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_open_player
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_wordmark
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** The undecorated desktop window's frame controls; null on Android and when the window keeps its system frame. */
interface WindowControls {
    /** Compose state: reading it recomposes when the window is maximized or restored. */
    val maximized: Boolean
    fun minimize()
    fun toggleMaximize()
    fun close()

    /** Drag moves the window, double-click toggles maximize; children that consume the press (buttons, fields) keep working. */
    @Composable fun DragArea(modifier: Modifier, content: @Composable () -> Unit)
}

/** What only a desktop entry point can provide; null on Android. */
data class DesktopUi(
    val window: WindowControls? = null,
    val tray: Boolean = false,
    val openFeed: Flow<Unit>? = null,
    val openDevices: Flow<DevicesRequest>? = null,
    val watchQuit: MutableStateFlow<ActiveWatch.Hosting?>? = null,
    val confirmWatchQuit: ((ActiveWatch.Hosting) -> Unit)? = null,
    val notifications: DesktopNotifications = DesktopNotifications.SERVICE,
)

val LocalWindowControls = staticCompositionLocalOf<WindowControls?> { null }

/** The desktop window's minimize, maximize and close, for a bar at the top of the window. */
@Composable
fun WindowButtons(controls: WindowControls) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    IconAction(Icons.Default.Remove, stringResource(CoreRes.string.shell_minimize), controls::minimize, tint = tint)
    if (controls.maximized) {
        IconAction(Icons.Default.FilterNone, stringResource(CoreRes.string.shell_restore), controls::toggleMaximize, tint = tint)
    } else {
        IconAction(Icons.Default.CropSquare, stringResource(CoreRes.string.shell_maximize), controls::toggleMaximize, tint = tint)
    }
    IconAction(Icons.Default.Close, stringResource(CoreRes.string.shell_close), controls::close, tint = tint)
}

/** The desktop window's title bar over the bottom-bar layout and over the expanded player's side panel. */
@Composable
fun WindowTitleBar(modifier: Modifier = Modifier, onHome: (() -> Unit)? = null) {
    val controls = LocalWindowControls.current ?: return
    val c = MaterialTheme.colorScheme
    controls.DragArea(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(40.dp).background(c.surfaceContainer).padding(horizontal = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark(MaterialTheme.typography.titleMedium, onHome)
            Spacer(Modifier.weight(1f))
            WindowButtons(controls)
        }
    }
}

/** The rail layout's top margin on desktop: only the window buttons and a drag area, on the chrome colour, so it reads as the card's frame. */
@Composable
fun WindowButtonStrip() {
    val controls = LocalWindowControls.current ?: return
    controls.DragArea(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            WindowButtons(controls)
        }
    }
}

private const val NAME_TAPS = 5
private val NAME_TAP_GAP = 600.milliseconds

/** The tyba wordmark: a tap goes home, [NAME_TAPS] quick taps tell where the name comes from. */
@Composable
fun Wordmark(style: TextStyle, onHome: (() -> Unit)?) {
    val text = @Composable { m: Modifier -> Text(stringResource(CoreRes.string.shell_wordmark), m, style = style, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary) }
    if (onHome == null) return text(Modifier)
    var taps by remember { mutableIntStateOf(0) }
    var last by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }
    var meaning by remember { mutableStateOf(false) }
    text(
        Modifier.clickable(onClickLabel = stringResource(CoreRes.string.nav_feed), role = Role.Button) {
            taps = if (last.elapsedNow() <= NAME_TAP_GAP) taps + 1 else 1
            last = TimeSource.Monotonic.markNow()
            if (taps == 1) onHome()
            if (taps >= NAME_TAPS) {
                taps = 0
                meaning = true
            }
        },
    )
    if (meaning) {
        AlertDialog(
            onDismissRequest = { meaning = false },
            confirmButton = { ConfirmButton(stringResource(CoreRes.string.shell_name_close), Icons.Default.Close, { meaning = false }) },
            title = { Text(stringResource(CoreRes.string.shell_name_title)) },
            text = { Text(stringResource(CoreRes.string.shell_name_meaning)) },
        )
    }
}

/**
 * The mini-player as a card over the content: the rail layouts. It snaps to one of six anchors; drag it, or use the screen reader actions.
 * [anchor] is where it sits, and [onMove] keeps the one it was moved to.
 */
@Composable
fun FloatingPlayer(player: PlayerUi, anchor: MiniPlayerAnchor, onMove: (MiniPlayerAnchor) -> Unit, modifier: Modifier = Modifier) {
    // why: at most one place draws the video, and a clip only plays in its viewer
    if (player.expanded || player.viewing != null) return
    val np = player.controller.nowPlaying.collectAsStateWithLifecycle().value?.takeUnless { it.clip } ?: return
    val scope = rememberCoroutineScope()
    val shape = MaterialTheme.shapes.extraLarge
    val reduce = reduceMotion()
    val density = LocalDensity.current
    DisposableEffect(Unit) { onDispose { player.floatingLift = 0.dp } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        var card by remember { mutableStateOf(IntSize.Zero) }
        val area = MiniPlayerArea(
            constraints.maxWidth,
            constraints.maxHeight,
            card.width,
            card.height,
            with(density) { Spacing.xl.roundToPx() },
            with(density) { TopAppBarDefaults.TopAppBarExpandedHeight.roundToPx() },
        )
        val target = area.spot(anchor)
        val position = remember { Animatable(Offset(target.x.toFloat(), target.y.toFloat()), Offset.VectorConverter) }
        var dragging by remember { mutableStateOf(false) }
        suspend fun settle(s: MiniPlayerSpot) {
            val to = Offset(s.x.toFloat(), s.y.toFloat())
            if (reduce || card == IntSize.Zero) position.snapTo(to) else position.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow))
        }
        LaunchedEffect(target, card) { if (!dragging) settle(target) }
        DisposableEffect(anchor, area) {
            player.floatingLift = with(density) { area.snackbarLift(anchor, Sizes.snackbarMax.roundToPx().coerceAtMost(area.width)).toDp() }
            onDispose {}
        }
        val labels = MiniPlayerAnchor.entries.map { it to stringResource(it.moveLabel()) }
        val open = stringResource(CoreRes.string.shell_open_player)
        Surface(
            Modifier
                .offset { position.value.round() }
                .graphicsLayer { alpha = if (card == IntSize.Zero) 0f else 1f }
                .onSizeChanged { card = it }
                .semantics {
                    isTraversalGroup = true
                    customActions = labels.map { (a, label) ->
                        CustomAccessibilityAction(label) {
                            onMove(a)
                            true
                        }
                    }
                }
                .width(Sizes.floatingPlayer),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = if (dragging) 24.dp else 12.dp,
        ) {
            // why: mpv's video is a heavyweight GL canvas that takes every pointer event over it, so on desktop only the title row and the rest of the card start a drag, and a tap there opens the player
            Column(
                Modifier
                    .pointerInput(area, reduce) {
                        detectDragGestures(
                            onDragStart = { dragging = true },
                            onDrag = { change, delta ->
                                change.consume()
                                scope.launch { position.snapTo(position.value + Offset(delta.x, delta.y)) }
                            },
                            onDragEnd = {
                                val to = area.nearest(position.value.x, position.value.y)
                                onMove(to)
                                scope.launch {
                                    settle(area.spot(to))
                                    dragging = false
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    settle(area.spot(anchor))
                                    dragging = false
                                }
                            },
                        )
                    }
                    .clickable(onClickLabel = open) { player.expanded = true },
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                    // why: the desktop renderer needs a composed surface to keep drawing video
                    if (!np.audioOnly) {
                        player.platform.VideoSurface(Modifier.matchParentSize())
                    } else {
                        AsyncImage(rememberBranded(np.item).thumbnail?.let { sourceImageModel(LocalPlatformContext.current, it, np.item.source) }, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Crop)
                    }
                    // fixed scrim so the white controls read on bright frames; the audio badge has its own Scrim background
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(56.dp).testTag("floating-player-scrim").background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))))
                    if (np.audioOnly) AudioOnlyBadge(Modifier.align(Alignment.BottomStart).padding(Spacing.sm))
                    ScrimIcon(Icons.Default.Close, stringResource(CoreRes.string.miniplayer_close), { scope.launch { player.controller.close() } }, Modifier.align(Alignment.TopEnd))
                }
                if (!np.live) FloatingSeekBar(player)
                Row(Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        val named = rememberPlayingNames(np)
                        Text(named.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        creatorLine(named)?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    FloatingPlayToggle(player)
                    IconAction(Icons.Default.SkipNext, stringResource(CoreRes.string.miniplayer_next), { player.controller.perform(PlayerAction.Next) })
                    IconAction(Icons.Default.KeyboardArrowUp, open, { player.expanded = true })
                }
            }
        }
    }
}

// why: the position ticks several times a second; only this child reads it, so the card around it stays still
@Composable
private fun FloatingSeekBar(player: PlayerUi) {
    val st by player.platform.engine.state.collectAsStateWithLifecycle()
    val np = player.controller.nowPlaying.collectAsStateWithLifecycle().value
    SeekBar(st.positionMillis, st.durationMillis, st.bufferedMillis, emptyList(), emptyList(), player.controller::seekTo, compact = true, source = np?.item?.source)
}

@Composable
private fun FloatingPlayToggle(player: PlayerUi) {
    val st by player.platform.engine.state.collectAsStateWithLifecycle()
    // why: the position ticks every frame; derivedStateOf recomposes the button only when buffering or playing changes
    val state by remember { derivedStateOf { st.buffering to st.playing } }
    val loading = stringResource(CoreRes.string.a11y_sr_loading)
    Tip(stringResource(if (state.second) CoreRes.string.miniplayer_pause else CoreRes.string.miniplayer_play)) {
        FilledIconButton({ player.controller.togglePlay() }) {
            if (state.first) {
                LoadingIndicator(Modifier.size(24.dp).semantics { contentDescription = loading })
            } else if (state.second) {
                Icon(Icons.Default.Pause, stringResource(CoreRes.string.miniplayer_pause))
            } else {
                Icon(Icons.Default.PlayArrow, stringResource(CoreRes.string.miniplayer_play))
            }
        }
    }
}

private fun MiniPlayerAnchor.moveLabel(): StringResource = when (this) {
    MiniPlayerAnchor.TOP_LEFT -> CoreRes.string.miniplayer_move_top_left
    MiniPlayerAnchor.TOP_RIGHT -> CoreRes.string.miniplayer_move_top_right
    MiniPlayerAnchor.MIDDLE_LEFT -> CoreRes.string.miniplayer_move_middle_left
    MiniPlayerAnchor.MIDDLE_RIGHT -> CoreRes.string.miniplayer_move_middle_right
    MiniPlayerAnchor.BOTTOM_LEFT -> CoreRes.string.miniplayer_move_bottom_left
    MiniPlayerAnchor.BOTTOM_RIGHT -> CoreRes.string.miniplayer_move_bottom_right
}

/** White icon button with a soft dark shadow copy beneath it, for controls drawn over the picture. */
@Composable
private fun ScrimIcon(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        Icon(icon, null, Modifier.align(Alignment.Center).offset(1.dp, 1.dp).clearAndSetSemantics {}, tint = Color.Black.copy(alpha = 0.5f))
        IconAction(icon, label, onClick, tint = OnScrim)
    }
}
