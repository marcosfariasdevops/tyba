package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedui.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBranded
import kotlin.math.abs
import kotlin.math.roundToInt

// PROTOTYPE (#503): three takes on the player card over the reader, switched by the bar at the top. Not for merge.
internal object ProtoVariant {
    var v by mutableStateOf("A")
    var collapsed by mutableStateOf(false)
    var atStart by mutableStateOf(false)
}

@Composable
internal fun ProtoSwitcher(modifier: Modifier = Modifier) {
    Surface(modifier.padding(top = 76.dp), shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 6.dp) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton({ ProtoVariant.collapsed = !ProtoVariant.collapsed }) { Text("Tuck", color = MaterialTheme.colorScheme.inverseOnSurface) }
            listOf("A", "B", "C").forEach { v ->
                if (ProtoVariant.v == v) {
                    FilledTonalButton({}) { Text("Variant $v") }
                } else {
                    TextButton({ ProtoVariant.v = v }) { Text("Variant $v", color = MaterialTheme.colorScheme.inverseOnSurface) }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.ReaderPlayerCard(player: PlayerUi, chrome: Boolean) {
    val np = player.controller.nowPlaying.collectAsState().value ?: return
    val st by player.platform.engine.state.collectAsState()
    val branded = rememberBranded(np.item)
    val duration = st.durationMillis ?: 0L
    val progress = if (duration > 0) (st.positionMillis.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val toggle: () -> Unit = { player.controller.togglePlay() }
    val next: () -> Unit = { player.controller.perform(PlayerAction.Next) }
    val open: () -> Unit = { player.expanded = true }
    val v = ProtoVariant.v
    // why: the bottom bar is 64dp plus insets; with it hidden the card clears the page chip
    val lift: Dp = if (chrome) 80.dp else 48.dp
    val align = if (ProtoVariant.atStart) Alignment.BottomStart else Alignment.BottomEnd
    Box(Modifier.matchParentSize().windowInsetsPadding(WindowInsets.systemBars)) {
        if (ProtoVariant.collapsed) {
            Box(Modifier.align(align).padding(bottom = lift + 16.dp)) { Handle(v, branded.thumbnail, progress, ProtoVariant.atStart) { ProtoVariant.collapsed = false } }
        } else {
            val cover = branded.thumbnail
            val title = branded.title
            val creator = creatorLine(np.item)
            val dock = v == "C" && chrome
            Box(
                Modifier.align(if (dock) Alignment.BottomCenter else align)
                    .padding(bottom = if (dock) 72.dp else lift, start = 16.dp, end = 16.dp)
                    .collapseDrag(),
            ) {
                when {
                    v == "A" -> CardA(cover, title, creator, st.playing, progress, toggle, next, open)
                    v == "B" -> PillB(cover, st.playing, progress, toggle, next, open)
                    dock -> DockC(cover, title, creator, st.playing, progress, toggle, next, open)
                    else -> BubbleC(cover, st.playing, progress, toggle)
                }
            }
        }
    }
}

/** Dragging the card sideways far enough tucks it into a handle on that edge. */
@Composable
private fun Modifier.collapseDrag(): Modifier {
    var dx by remember { mutableFloatStateOf(0f) }
    return this
        .offset { IntOffset(dx.roundToInt(), 0) }
        .testTag("reader-player-card")
        .semantics { customActions = listOf(CustomAccessibilityAction("Hide player") { ProtoVariant.collapsed = true; true }) }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (abs(dx) > 96.dp.toPx()) {
                        ProtoVariant.atStart = dx < 0
                        ProtoVariant.collapsed = true
                    }
                    dx = 0f
                },
                onDragCancel = { dx = 0f },
            ) { change, d ->
                change.consume()
                dx += d
            }
        }
}

@Composable
private fun PlayPause(playing: Boolean, toggle: () -> Unit, filled: Boolean = true) {
    val icon = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow
    val label = if (playing) "Pause" else "Play"
    if (filled) FilledIconButton(toggle) { Icon(icon, label) } else IconButton(toggle) { Icon(icon, label) }
}

@Composable
private fun Cover(url: String?, size: Dp, shape: androidx.compose.ui.graphics.Shape) {
    AsyncImage(url, null, Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
}

/** A: a compact card, cover, two lines, play and next, the progress along its foot. */
@Composable
private fun CardA(cover: String?, title: String, creator: String?, playing: Boolean, progress: Float, toggle: () -> Unit, next: () -> Unit, open: () -> Unit) {
    Surface(Modifier.width(320.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 8.dp) {
        Column(Modifier.clickable(onClickLabel = "Open the player", onClick = open)) {
            Row(Modifier.padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(cover, 48.dp, MaterialTheme.shapes.medium)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    creator?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                PlayPause(playing, toggle)
                IconButton(next) { Icon(Icons.Default.SkipNext, "Next") }
            }
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().height(3.dp), drawStopIndicator = {}, gapSize = 0.dp)
        }
    }
}

/** B: a pill with no text, the cover in a progress ring. */
@Composable
private fun PillB(cover: String?, playing: Boolean, progress: Float, toggle: () -> Unit, next: () -> Unit, open: () -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 8.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Open the player", onClick = open), contentAlignment = Alignment.Center) {
                Cover(cover, 40.dp, CircleShape)
                CircularProgressIndicator({ progress }, Modifier.size(48.dp), strokeWidth = 3.dp, gapSize = 0.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            }
            PlayPause(playing, toggle)
            IconButton(next) { Icon(Icons.Default.SkipNext, "Next") }
        }
    }
}

/** C, bars shown: a strip docked above the bottom bar, as wide as a sheet. */
@Composable
private fun DockC(cover: String?, title: String, creator: String?, playing: Boolean, progress: Float, toggle: () -> Unit, next: () -> Unit, open: () -> Unit) {
    Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp) {
        Column(Modifier.clickable(onClickLabel = "Open the player", onClick = open)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(cover, 40.dp, MaterialTheme.shapes.small)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    creator?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                PlayPause(playing, toggle, filled = false)
                IconButton(next) { Icon(Icons.Default.SkipNext, "Next") }
            }
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().height(2.dp), drawStopIndicator = {}, gapSize = 0.dp)
        }
    }
}

/** C, bars hidden: only the cover in its progress ring; a tap plays or pauses. */
@Composable
private fun BubbleC(cover: String?, playing: Boolean, progress: Float, toggle: () -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 8.dp) {
        Box(Modifier.size(56.dp).clickable(onClickLabel = if (playing) "Pause" else "Play", onClick = toggle), contentAlignment = Alignment.Center) {
            Cover(cover, 44.dp, CircleShape)
            CircularProgressIndicator({ progress }, Modifier.size(56.dp), strokeWidth = 3.dp, gapSize = 0.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(20.dp).background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f), CircleShape).padding(2.dp), tint = MaterialTheme.colorScheme.inverseOnSurface)
        }
    }
}

/** Where a tucked card waits: A a tab with the cover, B half a cover bubble, C a bare drag handle. */
@Composable
private fun Handle(v: String, cover: String?, progress: Float, atStart: Boolean, show: () -> Unit) {
    val mod = Modifier.semantics { contentDescription = "Show player" }.clickable(onClickLabel = "Show player", onClick = show)
    when (v) {
        "A" -> {
            val shape = if (atStart) RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp) else RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
            Surface(mod, shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 6.dp) {
                Box(Modifier.padding(start = if (atStart) 6.dp else 8.dp, end = if (atStart) 8.dp else 6.dp, top = 8.dp, bottom = 8.dp)) { Cover(cover, 36.dp, MaterialTheme.shapes.small) }
            }
        }
        "B" -> Box(Modifier.offset(x = if (atStart) (-22).dp else 22.dp)) {
            Surface(mod, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 6.dp) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    Cover(cover, 42.dp, CircleShape)
                    CircularProgressIndicator({ progress }, Modifier.size(52.dp), strokeWidth = 3.dp, gapSize = 0.dp, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
        else -> Box(mod.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Box(Modifier.width(6.dp).height(56.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), CircleShape))
        }
    }
}
