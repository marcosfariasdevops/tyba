package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_about
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_close_queue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_more_like_this
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_more_queued
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_next
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_open_queue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_play_video
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_playing_from
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.music_queue_count
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_collapse
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_loop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_mute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_next
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_unmute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchStartOverflow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastLarge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenPlay
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_up_next
import org.jetbrains.compose.resources.stringResource

private val OnArt = Color.White

// why: the music page draws white ink over the blurred artwork in both themes, so the art's placeholder is a fixed dark tone
private val ArtPlaceholder = Color(0xFF222428)
private val SheetPeek = 76.dp
private const val SHEET_FULL_FRACTION = 0.9f

// why: below this drag (px) a release snaps the sheet back, so a tap or jitter never toggles it
private const val SHEET_DRAG_THRESHOLD = 40f

@Composable
fun MusicPlayer(player: PlayerUi, n: NowPlaying, es: EngineState, queue: PlayerQueue, onCollapse: () -> Unit) {
    val c = player.controller.controls.collectAsStateWithLifecycle().value ?: controlState(n, es)
    // why: the player fills the window, so the window class is its own width: the queue sits beside it from expanded, the About card and volume slider join from large
    val window = LocalShell.current.window
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        Backdrop(n)
        CompositionLocalProvider(LocalContentColor provides OnArt) {
            if (!window.atLeastExpanded) {
                PhoneMusicPlayer(player, n, es, c, queue, onCollapse, maxHeight * SHEET_FULL_FRACTION)
            } else {
                WideMusicPlayer(player, n, es, c, queue, onCollapse, roomy = window.atLeastLarge)
            }
        }
    }
}

@Composable
private fun BoxScope.Backdrop(n: NowPlaying) {
    val context = LocalPlatformContext.current
    AsyncImage(rememberBranded(n.item).thumbnail?.let { sourceImageModel(context, it, n.item.source) }, null, Modifier.matchParentSize().blur(60.dp).mediaCorrection(), contentScale = ContentScale.Crop)
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.75f)))))
}

@Composable
private fun TopBar(n: NowPlaying, controller: PlayerController, onCollapse: () -> Unit) {
    val together = LocalPlayerActions.current.together()
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Tip(stringResource(PlayerRes.string.player_collapse)) { IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, stringResource(PlayerRes.string.player_collapse)) } }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(PlayerRes.string.music_playing_from).uppercase(), style = MaterialTheme.typography.labelSmall, color = OnArt.copy(alpha = 0.7f))
                Text(rememberBranded(n.item).creatorName.orEmpty(), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            together.start(n.item, position = { controller.engine.state.value.positionMillis })?.let { WatchStartOverflow(it) }
            Tip(stringResource(PlayerRes.string.music_play_video)) { IconButton({ controller.setAudioOnly(false) }) { Icon(Icons.Default.Videocam, stringResource(PlayerRes.string.music_play_video)) } }
        }
        WatchSessionChip(together, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun Cover(n: NowPlaying, modifier: Modifier) {
    Surface(modifier.aspectRatio(CardShape.SQUARE.aspect), shape = MaterialTheme.shapes.large, color = ArtPlaceholder, shadowElevation = 12.dp) {
        val context = LocalPlatformContext.current
        AsyncImage(rememberBranded(n.item).thumbnail?.let { sourceImageModel(context, it, n.item.source) }, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun TrackTitle(n: NowPlaying, large: Boolean) {
    val item = rememberBranded(n.item)
    Column {
        Text(
            item.title,
            Modifier.semantics { heading() },
            style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            item.creatorName.orEmpty(),
            style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = LocalContentColor.current.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Progress(es: EngineState, n: NowPlaying, controller: PlayerController, timesBeside: Boolean) {
    val dim = LocalContentColor.current.copy(alpha = 0.7f)
    val bar: @Composable (Modifier) -> Unit = { m -> SeekBar(es.positionMillis, es.durationMillis, es.bufferedMillis, emptyList(), n.segments, controller::seekTo, m, compact = true, source = n.item.source) }
    if (timesBeside) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(es.positionMillis), style = MaterialTheme.typography.labelMedium, color = dim)
            bar(Modifier.weight(1f).padding(horizontal = Spacing.sm))
            Text(formatTime(es.durationMillis ?: 0), style = MaterialTheme.typography.labelMedium, color = dim)
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            bar(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs)) {
                Text(formatTime(es.positionMillis), style = MaterialTheme.typography.labelMedium, color = dim)
                Spacer(Modifier.weight(1f))
                Text(formatTime(es.durationMillis ?: 0), style = MaterialTheme.typography.labelMedium, color = dim)
            }
        }
    }
}

@Composable
private fun Transport(es: EngineState, c: ControlState, controller: PlayerController, large: Boolean) {
    val options = controller.options.collectAsStateWithLifecycle().value.orEmpty()
    val loopRow = options.filterIsInstance<OptionRow.Toggle>().firstOrNull { it.id == OptionId.LOOP }
    val speedRow = options.filterIsInstance<OptionRow.Menu>().firstOrNull { it.id == OptionId.SPEED }
    var speedMenu by remember { mutableStateOf(false) }
    val skip = if (large) 56.dp else 48.dp
    val skipIcon = if (large) 36.dp else 28.dp
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        if (loopRow != null) {
            Tip(stringResource(PlayerRes.string.player_loop)) {
                IconButton({ controller.perform(loopRow.command) }) {
                    Icon(if (loopRow.on) Icons.Default.RepeatOn else Icons.Default.Repeat, stringResource(PlayerRes.string.player_loop), tint = if (loopRow.on) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                }
            }
        }
        Tip(stringResource(PlayerRes.string.player_previous)) { IconButton({ controller.perform(PlayerAction.Previous) }, Modifier.size(skip)) { Icon(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous), Modifier.size(skipIcon)) } }
        Tip(stringResource(if (es.playing) PlayerRes.string.player_pause else CoreRes.string.player_play)) {
            FilledIconButton({ controller.togglePlay() }, Modifier.size(if (large) 72.dp else 52.dp)) {
                Icon(
                    if (es.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    stringResource(if (es.playing) PlayerRes.string.player_pause else CoreRes.string.player_play),
                    Modifier.size(if (large) 40.dp else 28.dp),
                )
            }
        }
        Tip(stringResource(PlayerRes.string.player_next)) { IconButton({ controller.perform(PlayerAction.Next) }, Modifier.size(skip)) { Icon(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next), Modifier.size(skipIcon)) } }
        if (speedRow != null) {
            Box {
                val label = stringResource(PlayerRes.string.player_speed)
                TextButton({ speedMenu = true }, Modifier.semantics { contentDescription = label }) {
                    Text(c.speedLabel, color = LocalContentColor.current, style = MaterialTheme.typography.labelLarge)
                }
                SpeedMenu(speedMenu, { speedMenu = false }, speedRow) {
                    controller.perform(it)
                    speedMenu = false
                }
            }
        }
    }
}

@Composable
private fun Volume(c: ControlState, controller: PlayerController, modifier: Modifier) {
    val label = stringResource(PlayerRes.string.player_volume)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Tip(stringResource(if (c.muted) PlayerRes.string.player_unmute else PlayerRes.string.player_mute)) {
            IconButton(controller::toggleMute) {
                if (c.muted) {
                    Icon(Icons.AutoMirrored.Filled.VolumeOff, stringResource(PlayerRes.string.player_unmute))
                } else {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(PlayerRes.string.player_mute))
                }
            }
        }
        Slider(c.volume, controller::setVolume, Modifier.weight(1f).semantics { contentDescription = label })
    }
}

private class Queued(val entry: QueueEntry, val item: PlayItem)

@Composable
private fun rememberQueued(queue: PlayerQueue): List<Queued> = remember(queue.entries) { queue.entries.upNext().map { Queued(it, it.toPlayItem()) } }

@Composable
private fun TrackRow(item: PlayItem, number: Int?, onClick: () -> Unit) {
    val context = LocalPlatformContext.current
    val dim = LocalContentColor.current.copy(alpha = 0.65f)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Spacing.md, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (number != null) Text("$number", Modifier.width(24.dp), style = MaterialTheme.typography.labelLarge, color = dim)
        AsyncImage(item.thumbnail?.let { sourceImageModel(context, it, item.source) }, null, Modifier.size(48.dp).clip(MaterialTheme.shapes.extraSmall).background(ArtPlaceholder).mediaCorrection(), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.creatorName.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        item.durationSeconds?.let { Text(formatTime(it * 1000), style = MaterialTheme.typography.labelMedium, color = dim) }
    }
}

@Composable
private fun QueueList(queue: PlayerQueue, modifier: Modifier) {
    val upNext = rememberQueued(queue)
    if (upNext.isEmpty()) {
        Text(stringResource(CoreRes.string.queue_empty), modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium)
    } else {
        LazyColumn(modifier) { itemsIndexed(upNext, key = { _, q -> q.entry.id }) { i, q -> TrackRow(q.item, i + 1) { queue.onPlay(q.entry) } } }
    }
}

@Composable
private fun relatedOf(n: NowPlaying): Pair<List<PlayItem>, Boolean> = LocalPlayerActions.current.upNext().let { up -> remember(up, n.item.source) { up.items.map { it.toPlayItem(n.item.source) } }.withoutHiddenPlay() to up.hidden }

@Composable
private fun About(n: NowPlaying, controller: PlayerController) {
    rememberBranded(n.item).creatorName?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.7f)) }
    PlayerStats(n, Modifier.padding(top = Spacing.sm))
    val host = LocalPlayerActions.current
    n.detail?.let { withoutChapterLines(it.description.orEmpty(), it.chapters) }?.takeIf { it.isNotBlank() }?.let {
        LinkedText(it, LinkContext(n.item.source, n.item.sourceId), host.links, host.menu, host.open, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium, current = n.item, onSeek = controller::seekTo)
    }
}

@Composable
private fun ColumnScope.QueueTabs(player: PlayerUi, n: NowPlaying, queue: PlayerQueue) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val (related, upNextHidden) = relatedOf(n)
    val labels = listOf(stringResource(PlayerRes.string.music_queue_count, rememberQueued(queue).size), stringResource(CoreRes.string.queue_up_next), stringResource(PlayerRes.string.music_about))
    val shownTabs = listOfNotNull(0, 1.takeUnless { upNextHidden }, 2)
    if (tab !in shownTabs) tab = 0
    PrimaryTabRow(shownTabs.indexOf(tab), containerColor = Color.Transparent, contentColor = LocalContentColor.current) {
        shownTabs.forEach { i -> Tab(tab == i, { tab = i }, text = { Text(labels[i], maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
    }
    val body = Modifier.weight(1f).fillMaxWidth()
    when (tab) {
        0 -> QueueList(queue, body)
        1 -> LazyColumn(body) { items(related, key = { it.itemId }) { TrackRow(it, null) { player.open(it) } } }
        else -> Column(body.verticalScroll(rememberScrollState()).padding(Spacing.md)) { About(n, player.controller) }
    }
}

@Composable
private fun BoxScope.PhoneMusicPlayer(player: PlayerUi, n: NowPlaying, es: EngineState, c: ControlState, queue: PlayerQueue, onCollapse: () -> Unit, sheetMax: Dp) {
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(bottom = SheetPeek)) {
        TopBar(n, player.controller, onCollapse)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.sm), contentAlignment = Alignment.Center) { Cover(n, Modifier) }
        Column(Modifier.padding(horizontal = Spacing.lg).padding(bottom = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            TrackTitle(n, large = true)
            PlayerActions(n, compact = true)
            Progress(es, n, player.controller, timesBeside = false)
            Transport(es, c, player.controller, large = true)
        }
    }
    QueueSheet(queueOpen, { queueOpen = it }, sheetMax) { open ->
        if (open) QueueTabs(player, n, queue) else NextUpBar(queue) { queueOpen = true }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.QueueSheet(open: Boolean, setOpen: (Boolean) -> Unit, full: Dp, content: @Composable ColumnScope.(Boolean) -> Unit) {
    val reduce = reduceMotion()
    val height by animateDpAsState(if (open) full else SheetPeek, if (reduce) snap() else spring())
    var drag by remember { mutableFloatStateOf(0f) }
    if (open) Box(Modifier.matchParentSize().background(Color(0x66000000)).clickable(onClickLabel = stringResource(PlayerRes.string.music_close_queue)) { setOpen(false) })
    Surface(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height).draggable(
            rememberDraggableState { drag += it },
            Orientation.Vertical,
            onDragStopped = {
                if (drag < -SHEET_DRAG_THRESHOLD) {
                    setOpen(true)
                } else if (drag > SHEET_DRAG_THRESHOLD) {
                    setOpen(false)
                }
                drag = 0f
            },
        ),
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = BottomSheetDefaults.Elevation,
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth()
                    .clickable(onClickLabel = stringResource(if (open) PlayerRes.string.music_close_queue else PlayerRes.string.music_open_queue)) { setOpen(!open) }
                    .padding(top = Spacing.sm, bottom = Spacing.xs),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
            }
            content(open)
        }
    }
}

@Composable
private fun NextUpBar(queue: PlayerQueue, onOpen: () -> Unit) {
    val queued = rememberQueued(queue)
    val context = LocalPlatformContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(PlayerRes.string.music_open_queue), onClick = onOpen).padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val next = queued.firstOrNull()?.item
        if (next == null) {
            Text(stringResource(CoreRes.string.queue_empty), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            AsyncImage(next.thumbnail?.let { sourceImageModel(context, it, next.source) }, null, Modifier.size(40.dp).clip(MaterialTheme.shapes.extraSmall).background(ArtPlaceholder).mediaCorrection(), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(stringResource(PlayerRes.string.music_next).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(listOfNotNull(next.title, next.creatorName).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (queued.size > 1) Text(stringResource(PlayerRes.string.music_more_queued, queued.size - 1), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.KeyboardArrowUp, null)
    }
}

@Composable
private fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)) { Column(content = content) }
}

@Composable
private fun WideMusicPlayer(player: PlayerUi, n: NowPlaying, es: EngineState, c: ControlState, queue: PlayerQueue, onCollapse: () -> Unit, roomy: Boolean) {
    val (related) = relatedOf(n)
    val context = LocalPlatformContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar(n, player.controller, onCollapse)
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Cover(n, Modifier.weight(1f, fill = false))
                    if (roomy) {
                        Card(Modifier.weight(0.8f).fillMaxHeight(0.9f)) {
                            Column(Modifier.padding(Spacing.md).verticalScroll(rememberScrollState())) {
                                TrackTitle(n, large = true)
                                PlayerActions(n, compact = true)
                                HorizontalDivider(Modifier.padding(vertical = Spacing.sm))
                                Text(stringResource(PlayerRes.string.music_about), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                About(n, player.controller)
                            }
                        }
                    }
                }
                if (!roomy) {
                    Column {
                        TrackTitle(n, large = true)
                        PlayerActions(n, compact = true)
                    }
                }
                if (related.isNotEmpty()) {
                    Text(stringResource(PlayerRes.string.music_more_like_this), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val rowState = rememberLazyListState()
                    HorizontalScrollFrame(rowState) {
                        LazyRow(Modifier.padding(bottom = Spacing.md), rowState, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            items(related, key = { it.itemId }) { r ->
                                Column(Modifier.width(112.dp).clickable { player.open(r) }) {
                                    AsyncImage(r.thumbnail?.let { sourceImageModel(context, it, r.source) }, null, Modifier.size(112.dp).clip(MaterialTheme.shapes.medium).background(ArtPlaceholder).mediaCorrection(), contentScale = ContentScale.Crop)
                                    Text(r.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            Card(Modifier.width(Sizes.sidePanel).fillMaxHeight().padding(bottom = Spacing.md)) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    Text(stringResource(CoreRes.string.queue_title), Modifier.padding(Spacing.md), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    QueueList(queue, Modifier.weight(1f))
                }
            }
        }
        Dock(n, es, c, player.controller, roomy)
    }
}

@Composable
private fun Dock(n: NowPlaying, es: EngineState, c: ControlState, controller: PlayerController, roomy: Boolean) {
    val context = LocalPlatformContext.current
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(rememberBranded(n.item).thumbnail?.let { sourceImageModel(context, it, n.item.source) }, null, Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(ArtPlaceholder).mediaCorrection(), contentScale = ContentScale.Crop)
                Column(Modifier.padding(horizontal = Spacing.md)) { TrackTitle(n, large = false) }
            }
            Column(Modifier.weight(1.3f)) {
                Transport(es, c, controller, large = false)
                Progress(es, n, controller, timesBeside = true)
            }
            if (roomy) Volume(c, controller, Modifier.weight(0.7f).padding(start = Spacing.lg))
        }
    }
}
