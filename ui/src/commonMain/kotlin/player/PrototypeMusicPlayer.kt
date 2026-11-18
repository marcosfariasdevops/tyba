// why: PROTOTYPE on proto/music-player, never merged. Round 2: three takes on variant C (immersive + dock); round 1 (A/B/C) is commit d18e863. Switch: floating bar or -Dtyba.music=C1|C2|C3
package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.EngineState
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.rememberBranded
import kotlinx.coroutines.launch

object ProtoMusic {
    val variants = listOf("C1" to "Lista no puxador", "C2" to "Barra mínima", "C3" to "Carrossel")
    var variant by mutableStateOf(System.getProperty("tyba.music") ?: "C1")
    var sheetOpen by mutableStateOf(false)
    fun step(d: Int) { val i = variants.indexOfFirst { it.first == variant }; variant = variants[(i + d + variants.size) % variants.size].first }
}

internal fun protoIsMusic(n: NowPlaying): Boolean =
    n.audioOnly && (n.item.type == ContentType.MUSIC || n.detail?.item?.type == ContentType.MUSIC || n.detail?.category.equals("Music", ignoreCase = true))

private val OnDark = Color.White

@Composable
internal fun ProtoMusicPlayer(player: PlayerUi, n: NowPlaying, es: EngineState, onCollapse: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        Backdrop(n)
        val wide = maxWidth >= 720.dp
        val desktop = maxWidth >= 1200.dp
        when {
            !wide -> PhonePlayer(player, n, es, onCollapse, maxHeight)
            ProtoMusic.variant == "C1" -> WideC1(player, n, es, onCollapse, desktop)
            ProtoMusic.variant == "C2" -> WideC2(player, n, es, onCollapse, desktop)
            else -> WideC3(player, n, es, onCollapse, desktop)
        }
        ProtoSwitcher(top = !wide)
    }
}

@Composable
private fun BoxScope.Backdrop(n: NowPlaying) {
    AsyncImage(rememberBranded(n.item).thumbnail, null, Modifier.matchParentSize().blur(60.dp), contentScale = ContentScale.Crop)
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.75f)))))
}

@Composable
private fun TopBar(n: NowPlaying, onCollapse: () -> Unit) {
    val controller = LocalPlayerUi.current.controller
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, "Collapse player", tint = OnDark) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PLAYING FROM", style = MaterialTheme.typography.labelSmall, color = OnDark.copy(alpha = 0.7f))
            Text(n.item.creatorName ?: "", style = MaterialTheme.typography.labelLarge, color = OnDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton({ controller.setAudioOnly(false) }) { Icon(Icons.Default.Videocam, "Play video", tint = OnDark) }
    }
}

@Composable
private fun Cover(n: NowPlaying, modifier: Modifier, corner: Dp = 16.dp) {
    AsyncImage(
        rememberBranded(n.item).thumbnail, null,
        modifier.aspectRatio(1f).shadow(20.dp, RoundedCornerShape(corner)).clip(RoundedCornerShape(corner)).background(Color(0xFF222428)),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun Title(n: NowPlaying, big: Boolean = true, tint: Color = OnDark) {
    val item = rememberBranded(n.item)
    Column {
        Text(item.title, style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.creatorName ?: "", style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, color = tint.copy(alpha = 0.7f), maxLines = 1)
    }
}

@Composable
private fun Seek(es: EngineState, n: NowPlaying, tint: Color = OnDark, inlineTimes: Boolean = false) {
    val controller = LocalPlayerUi.current.controller
    if (inlineTimes) Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(es.positionMillis), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
        SeekBar(es.positionMillis, es.durationMillis, es.bufferedMillis, emptyList(), n.segments, controller::seekTo, Modifier.weight(1f).padding(horizontal = Spacing.sm), compact = true)
        Text(formatTime(es.durationMillis ?: 0), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
    } else Column(Modifier.fillMaxWidth()) {
        SeekBar(es.positionMillis, es.durationMillis, es.bufferedMillis, emptyList(), n.segments, controller::seekTo, compact = true)
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs)) {
            Text(formatTime(es.positionMillis), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text(formatTime(es.durationMillis ?: 0), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun Transport(es: EngineState, big: Boolean, tint: Color = OnDark, modifier: Modifier = Modifier.fillMaxWidth()) {
    val controller = LocalPlayerUi.current.controller
    val scope = rememberCoroutineScope()
    val loop by controller.loop.collectAsState()
    Row(modifier, Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton({ controller.setLoop(!loop) }) { Icon(if (loop) Icons.Default.RepeatOn else Icons.Default.Repeat, "Loop", tint = if (loop) MaterialTheme.colorScheme.primary else tint) }
        IconButton({ scope.launch { controller.previous() } }, Modifier.size(if (big) 56.dp else 48.dp)) { Icon(Icons.Default.SkipPrevious, "Previous", Modifier.size(if (big) 36.dp else 28.dp), tint = tint) }
        FilledIconButton({ controller.togglePlay() }, Modifier.size(if (big) 72.dp else 52.dp)) {
            Icon(if (es.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (es.playing) "Pause" else "Play", Modifier.size(if (big) 40.dp else 28.dp))
        }
        IconButton({ scope.launch { controller.next() } }, Modifier.size(if (big) 56.dp else 48.dp)) { Icon(Icons.Default.SkipNext, "Next", Modifier.size(if (big) 36.dp else 28.dp), tint = tint) }
        TextButton({ controller.stepSpeed(true) }) { Text("${es.speed}×", color = tint, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun Volume(es: EngineState, modifier: Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val engine = LocalPlayerUi.current.platform.engine
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton({ engine.setMuted(!es.muted) }) { Icon(if (es.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, "Mute", tint = tint) }
        Slider(if (es.muted) 0f else es.volume, { engine.setMuted(false); engine.setVolume(it) }, Modifier.weight(1f))
    }
}

@Composable
private fun queueItems(): List<Pair<Long, PlayItem>> {
    val entries by LocalPlayerUi.current.library.queue().collectAsState(emptyList())
    return remember(entries) { entries.map { it.id to it.toPlayItem() } }
}

@Composable
private fun TrackRow(item: PlayItem, index: Int?, tint: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Spacing.md, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (index != null) Text("$index", Modifier.width(24.dp), style = MaterialTheme.typography.labelLarge, color = tint.copy(alpha = 0.6f))
        AsyncImage(item.thumbnail, null, Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.creatorName ?: "", style = MaterialTheme.typography.bodyMedium, color = tint.copy(alpha = 0.65f), maxLines = 1)
        }
        Text(item.durationSeconds?.let { formatTime(it * 1000) } ?: "", style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.65f))
    }
}

@Composable
private fun ColumnScope.QueueTabs(player: PlayerUi, n: NowPlaying, tint: Color) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    val queue = queueItems()
    val related = n.detail?.related.orEmpty().map { it.toPlayItem(n.item.source) }
    PrimaryTabRow(tab, containerColor = Color.Transparent, contentColor = tint) {
        listOf("Up next (${queue.size})", "Related", "About").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t, maxLines = 1) }) }
    }
    when (tab) {
        0 -> LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(queue, key = { _, e -> e.first }) { i, (id, item) ->
                TrackRow(item, i + 1, tint) { scope.launch { player.library.removeFromQueue(id); player.controller.open(item) } }
            }
        }
        1 -> LazyColumn(Modifier.weight(1f)) { items(related) { TrackRow(it, null, tint) { player.controller.open(it) } } }
        else -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Spacing.md)) { About(n, tint) }
    }
}

@Composable
private fun About(n: NowPlaying, tint: Color) {
    val meta = listOfNotNull(n.item.creatorName, n.detail?.category, n.detail?.views?.let { "$it plays" }).joinToString(" · ")
    Text(meta, style = MaterialTheme.typography.bodyMedium, color = tint.copy(alpha = 0.7f))
    n.detail?.description?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = tint) }
}

@Composable
private fun BoxScope.PhonePlayer(player: PlayerUi, n: NowPlaying, es: EngineState, onCollapse: () -> Unit, maxH: Dp) {
    val peek = when (ProtoMusic.variant) { "C1" -> 196.dp; "C2" -> 76.dp; else -> 188.dp }
    Column(Modifier.fillMaxSize().padding(bottom = peek)) {
        TopBar(n, onCollapse)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.sm), contentAlignment = Alignment.Center) { Cover(n, Modifier) }
        Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Title(n)
            PlayerActions(n, compact = true)
            Seek(es, n)
            Transport(es, big = true)
        }
    }
    PullUpSheet(peek, maxH * 0.9f) { open ->
        if (open) QueueTabs(player, n, MaterialTheme.colorScheme.onSurface) else Peek()
    }
}

@Composable
private fun BoxScope.PullUpSheet(peek: Dp, full: Dp, content: @Composable ColumnScope.(Boolean) -> Unit) {
    var drag by remember { mutableFloatStateOf(0f) }
    val height by animateDpAsState(if (ProtoMusic.sheetOpen) full else peek)
    val draggable = Modifier.draggable(
        rememberDraggableState { drag += it }, Orientation.Vertical,
        onDragStopped = { v -> ProtoMusic.sheetOpen = drag + v / 10 < 0; drag = 0f },
    )
    if (ProtoMusic.sheetOpen) Box(Modifier.matchParentSize().background(Color(0x66000000)).clickable { ProtoMusic.sheetOpen = false })
    Surface(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height).then(draggable),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp,
    ) {
        Column {
            Box(Modifier.fillMaxWidth().clickable { ProtoMusic.sheetOpen = !ProtoMusic.sheetOpen }.padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
            }
            content(ProtoMusic.sheetOpen)
        }
    }
}

@Composable
private fun Peek() {
    val queue = queueItems()
    val tint = MaterialTheme.colorScheme.onSurface
    val open = { ProtoMusic.sheetOpen = true }
    when (ProtoMusic.variant) {
        "C1" -> Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                Text("Up next", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${queue.size} tracks", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            queue.take(2).forEachIndexed { i, (_, item) -> TrackRow(item, i + 1, tint, open) }
        }
        "C2" -> Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = Spacing.md, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            queue.firstOrNull()?.second?.let { next ->
                AsyncImage(next.thumbnail, null, Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                    Text("NEXT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("${next.title} · ${next.creatorName}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("+${(queue.size - 1).coerceAtLeast(0)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.KeyboardArrowUp, "Open queue")
        }
        else -> Column {
            Text("Up next", Modifier.padding(horizontal = Spacing.md), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                queue.take(3).forEach { (_, item) ->
                    Column(Modifier.weight(1f).clickable(onClick = open)) {
                        AsyncImage(item.thumbnail, null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                        Text(item.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.creatorName ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun Dock(n: NowPlaying, es: EngineState, desktop: Boolean, showTitle: Boolean = true) {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm).padding(bottom = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showTitle) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(rememberBranded(n.item).thumbnail, null, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                Column(Modifier.padding(horizontal = Spacing.md)) { Title(n, big = false, tint = MaterialTheme.colorScheme.onSurface) }
            }
            Column(Modifier.weight(if (showTitle) 1.3f else 2f)) {
                Transport(es, big = false, tint = MaterialTheme.colorScheme.onSurface)
                Seek(es, n, MaterialTheme.colorScheme.onSurface, inlineTimes = true)
            }
            if (desktop || !showTitle) Volume(es, Modifier.weight(0.7f).padding(start = Spacing.lg))
        }
    }
}

@Composable
private fun SidePanelCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)) { Column(content = content) }
}

@Composable
private fun WideC1(player: PlayerUi, n: NowPlaying, es: EngineState, onCollapse: () -> Unit, desktop: Boolean) {
    Column(Modifier.fillMaxSize()) {
        TopBar(n, onCollapse)
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    Cover(n, Modifier.weight(1f, fill = false).widthIn(max = 460.dp))
                    if (desktop) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Icon(Icons.Default.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                        Text(rememberBranded(n.item).title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = OnDark, maxLines = 2)
                        Text(n.item.creatorName ?: "", style = MaterialTheme.typography.titleLarge, color = OnDark.copy(alpha = 0.75f))
                        PlayerActions(n, compact = false)
                    }
                }
                if (!desktop) Column(Modifier.padding(top = Spacing.md)) { Title(n); PlayerActions(n, compact = true) }
            }
            SidePanelCard(Modifier.width(if (desktop) 400.dp else 340.dp).fillMaxHeight().padding(bottom = Spacing.md)) {
                QueueTabs(player, n, MaterialTheme.colorScheme.onSurface)
            }
        }
        Dock(n, es, desktop)
    }
}

@Composable
private fun WideC2(player: PlayerUi, n: NowPlaying, es: EngineState, onCollapse: () -> Unit, desktop: Boolean) {
    val scope = rememberCoroutineScope()
    val queue = queueItems()
    Column(Modifier.fillMaxSize()) {
        TopBar(n, onCollapse)
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Cover(n, Modifier.weight(1f, fill = false))
                    if (desktop) SidePanelCard(Modifier.weight(0.8f).fillMaxHeight(0.9f)) {
                        Column(Modifier.padding(Spacing.md).verticalScroll(rememberScrollState())) {
                            Title(n, tint = MaterialTheme.colorScheme.onSurface)
                            PlayerActions(n, compact = true)
                            HorizontalDivider(Modifier.padding(vertical = Spacing.sm))
                            Text("About", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            About(n, MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                if (!desktop) Column { Title(n); PlayerActions(n, compact = true) }
                val related = n.detail?.related.orEmpty().map { it.toPlayItem(n.item.source) }
                if (related.isNotEmpty()) {
                    Text("More like this", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = OnDark)
                    Row(Modifier.padding(bottom = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        related.take(if (desktop) 6 else 3).forEach { r ->
                            Column(Modifier.width(112.dp).clickable { player.controller.open(r) }) {
                                AsyncImage(r.thumbnail, null, Modifier.size(112.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF222428)), contentScale = ContentScale.Crop)
                                Text(r.title, style = MaterialTheme.typography.labelLarge, color = OnDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            SidePanelCard(Modifier.width(if (desktop) 380.dp else 320.dp).fillMaxHeight().padding(bottom = Spacing.md)) {
                Text("Up next", Modifier.padding(Spacing.md), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(queue, key = { _, e -> e.first }) { i, (id, item) ->
                        TrackRow(item, i + 1, MaterialTheme.colorScheme.onSurface) { scope.launch { player.library.removeFromQueue(id); player.controller.open(item) } }
                    }
                }
            }
        }
        Dock(n, es, desktop)
    }
}

@Composable
private fun WideC3(player: PlayerUi, n: NowPlaying, es: EngineState, onCollapse: () -> Unit, desktop: Boolean) {
    Column(Modifier.fillMaxSize()) {
        TopBar(n, onCollapse)
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            if (desktop) SidePanelCard(Modifier.width(300.dp).fillMaxHeight().padding(bottom = Spacing.md)) {
                Column(Modifier.padding(Spacing.md).verticalScroll(rememberScrollState())) {
                    Text("About this track", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    About(n, MaterialTheme.colorScheme.onSurface)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                Cover(n, Modifier.weight(1f, fill = false).padding(Spacing.sm))
                Column(Modifier.widthIn(max = 520.dp).padding(top = Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
                    Title(n)
                    PlayerActions(n, compact = true)
                }
            }
            SidePanelCard(Modifier.width(if (desktop) 380.dp else 320.dp).fillMaxHeight().padding(bottom = Spacing.md)) {
                QueueTabs(player, n, MaterialTheme.colorScheme.onSurface)
            }
        }
        Dock(n, es, desktop, showTitle = false)
    }
}

@Composable
private fun BoxScope.ProtoSwitcher(top: Boolean) {
    Surface(
        Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).padding(top = if (top) 52.dp else 0.dp, bottom = Spacing.sm),
        shape = RoundedCornerShape(50), color = Color(0xFFFFEB3B), contentColor = Color.Black, shadowElevation = 8.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ ProtoMusic.step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("${ProtoMusic.variant} (${ProtoMusic.variants.first { it.first == ProtoMusic.variant }.second})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            IconButton({ ProtoMusic.step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}
