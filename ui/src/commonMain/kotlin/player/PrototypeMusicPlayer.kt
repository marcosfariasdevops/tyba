// why: PROTOTYPE on proto/music-player, never merged. Three music players for audio-only music (switch: floating bar or -Dtyba.music=A|B|C)
package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.EngineState
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.Sizes
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.VinylWithCoverLabel
import io.gitlab.marcosfariasdev.tyba.ui.reduceMotion
import io.gitlab.marcosfariasdev.tyba.ui.rememberBranded
import kotlinx.coroutines.launch

object ProtoMusic {
    val variants = listOf("A" to "Capa quadrada", "B" to "Disco", "C" to "Imersivo + dock")
    var variant by mutableStateOf(System.getProperty("tyba.music") ?: "A")
    fun step(d: Int) { val i = variants.indexOfFirst { it.first == variant }; variant = variants[(i + d + variants.size) % variants.size].first }
}

internal fun protoIsMusic(n: NowPlaying): Boolean =
    n.audioOnly && (n.item.type == ContentType.MUSIC || n.detail?.item?.type == ContentType.MUSIC || n.detail?.category.equals("Music", ignoreCase = true))

@Composable
internal fun ProtoMusicPlayer(player: PlayerUi, n: NowPlaying, es: EngineState, onCollapse: () -> Unit) {
    var queueOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val wide = maxWidth >= 720.dp
        when (ProtoMusic.variant) {
            "A" -> VariantA(player, n, es, wide, onCollapse) { queueOpen = true }
            "B" -> VariantB(player, n, es, wide, onCollapse) { queueOpen = true }
            else -> VariantC(player, n, es, wide, onCollapse)
        }
        if (queueOpen && !wide) QueueSheet(player) { queueOpen = false }
        ProtoSwitcher()
    }
}

@Composable
private fun TopBar(n: NowPlaying, onCollapse: () -> Unit, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val controller = LocalPlayerUi.current.controller
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, "Collapse player", tint = tint) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PLAYING FROM", style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = 0.7f))
            Text(n.item.creatorName ?: "", style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton({ controller.setAudioOnly(false) }) { Icon(Icons.Default.Videocam, "Play video", tint = tint) }
    }
}

@Composable
private fun TitleBlock(n: NowPlaying, center: Boolean, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val item = rememberBranded(n.item)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        Text(
            item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = tint,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (center) TextAlign.Center else TextAlign.Start,
        )
        Text(item.creatorName ?: "", style = MaterialTheme.typography.titleMedium, color = tint.copy(alpha = 0.7f), maxLines = 1)
    }
}

@Composable
private fun Seek(es: EngineState, n: NowPlaying, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val controller = LocalPlayerUi.current.controller
    Column(Modifier.fillMaxWidth()) {
        SeekBar(es.positionMillis, es.durationMillis, es.bufferedMillis, emptyList(), n.segments, controller::seekTo, compact = true)
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs)) {
            Text(formatTime(es.positionMillis), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text(formatTime(es.durationMillis ?: 0), style = MaterialTheme.typography.labelMedium, color = tint.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun Transport(es: EngineState, onQueue: (() -> Unit)?, big: Boolean = true, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val controller = LocalPlayerUi.current.controller
    val scope = rememberCoroutineScope()
    val loop by controller.loop.collectAsState()
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        IconButton({ controller.setLoop(!loop) }) { Icon(if (loop) Icons.Default.RepeatOn else Icons.Default.Repeat, "Loop", tint = if (loop) MaterialTheme.colorScheme.primary else tint) }
        IconButton({ scope.launch { controller.previous() } }, Modifier.size(56.dp)) { Icon(Icons.Default.SkipPrevious, "Previous", Modifier.size(36.dp), tint = tint) }
        FilledIconButton({ controller.togglePlay() }, Modifier.size(if (big) 72.dp else 56.dp)) {
            Icon(if (es.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (es.playing) "Pause" else "Play", Modifier.size(if (big) 40.dp else 32.dp))
        }
        IconButton({ scope.launch { controller.next() } }, Modifier.size(56.dp)) { Icon(Icons.Default.SkipNext, "Next", Modifier.size(36.dp), tint = tint) }
        if (onQueue != null) IconButton(onQueue) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "Up next", tint = tint) }
        else Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun Cover(n: NowPlaying, modifier: Modifier) {
    AsyncImage(
        rememberBranded(n.item).thumbnail, null,
        modifier.aspectRatio(1f).shadow(16.dp, MaterialTheme.shapes.large).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun SpinningDisc(n: NowPlaying, playing: Boolean, modifier: Modifier) {
    val angle = if (playing && !reduceMotion()) {
        rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart)).value
    } else 0f
    val url = rememberBranded(n.item).thumbnail
    if (url != null) VinylWithCoverLabel(url, modifier.rotate(angle), 1f) {}
}

@Composable
private fun UpNext(player: PlayerUi, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    Column(modifier) {
        Text("Up next", Modifier.padding(start = Spacing.md, top = Spacing.md), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        QueuePanel(
            player.library,
            onPlay = { scope.launch { player.library.removeFromQueue(it.id); player.controller.open(it.toPlayItem()) } },
            Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun TrackInfo(n: NowPlaying, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier) {
        Text("About this track", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val meta = listOfNotNull(n.item.creatorName, n.detail?.category, n.detail?.views?.let { "$it plays" }).joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PlayerActions(n, compact = true)
        n.detail?.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, Modifier.padding(top = Spacing.sm), maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            TextButton({ expanded = !expanded }) { Text(if (expanded) "Show less" else "Show more") }
        }
    }
}

@Composable
private fun BoxScope.QueueSheet(player: PlayerUi, onClose: () -> Unit) {
    Box(Modifier.matchParentSize().background(Color(0x66000000)))
    Surface(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.65f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), tonalElevation = 3.dp, shadowElevation = 8.dp,
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(end = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                IconButton(onClose) { Icon(Icons.Default.KeyboardArrowDown, "Close") }
            }
            UpNext(player, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun VariantA(player: PlayerUi, n: NowPlaying, es: EngineState, wide: Boolean, onCollapse: () -> Unit, onQueue: () -> Unit) {
    if (!wide) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            TopBar(n, onCollapse)
            Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Cover(n, Modifier.fillMaxWidth().padding(top = Spacing.md))
                TitleBlock(n, center = false)
                Seek(es, n)
                Transport(es, onQueue)
                HorizontalDivider()
                TrackInfo(n, Modifier.padding(bottom = 96.dp))
            }
        }
    } else Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
            TopBar(n, onCollapse)
            Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 520.dp).padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Cover(n, Modifier.fillMaxWidth(0.8f).align(Alignment.CenterHorizontally))
                TitleBlock(n, center = true)
                Seek(es, n)
                Transport(es, null)
            }
            HorizontalDivider(Modifier.padding(top = Spacing.lg))
            TrackInfo(n, Modifier.padding(Spacing.lg).padding(bottom = 64.dp))
        }
        Surface(Modifier.width(Sizes.sidePanel).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            UpNext(player, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun BoxScope.Backdrop(n: NowPlaying, dim: Float) {
    AsyncImage(rememberBranded(n.item).thumbnail, null, Modifier.matchParentSize().blur(60.dp), contentScale = ContentScale.Crop)
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = dim - 0.2f), Color.Black.copy(alpha = dim)))))
}

@Composable
private fun VariantB(player: PlayerUi, n: NowPlaying, es: EngineState, wide: Boolean, onCollapse: () -> Unit, onQueue: () -> Unit) {
    val onDark = Color.White
    Box(Modifier.fillMaxSize()) {
        Backdrop(n, 0.75f)
        if (!wide) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            TopBar(n, onCollapse, onDark)
            Column(Modifier.padding(horizontal = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
                SpinningDisc(n, es.playing, Modifier.fillMaxWidth(0.92f).padding(top = Spacing.lg))
                TitleBlock(n, center = true, tint = onDark)
                Seek(es, n, onDark)
                Transport(es, onQueue, tint = onDark)
            }
        } else Column(Modifier.fillMaxSize()) {
            TopBar(n, onCollapse, onDark)
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg)) {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                    SpinningDisc(n, es.playing, Modifier.weight(1f, fill = false).padding(Spacing.md))
                    Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        TitleBlock(n, center = true, tint = onDark)
                        Seek(es, n, onDark)
                        Transport(es, null, tint = onDark)
                    }
                }
                Surface(
                    Modifier.width(Sizes.sidePanel).fillMaxHeight().padding(bottom = Spacing.md),
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) { UpNext(player, Modifier.fillMaxSize()) }
            }
            Surface(Modifier.fillMaxWidth().height(190.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)) {
                TrackInfo(n, Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md).padding(bottom = 48.dp).verticalScroll(rememberScrollState()))
            }
        }
    }
}

@Composable
private fun VariantC(player: PlayerUi, n: NowPlaying, es: EngineState, wide: Boolean, onCollapse: () -> Unit) {
    val onDark = Color.White
    Box(Modifier.fillMaxSize()) {
        Backdrop(n, 0.6f)
        if (!wide) Column(Modifier.fillMaxSize()) {
            TopBar(n, onCollapse, onDark)
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                Cover(n, Modifier.width(140.dp))
                Column(Modifier.padding(start = Spacing.md)) { TitleBlock(n, center = false, tint = onDark) }
            }
            Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md)) {
                Seek(es, n, onDark)
                Transport(es, null, big = false, tint = onDark)
            }
            Surface(
                Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = MaterialTheme.colorScheme.surface,
            ) { UpNext(player, Modifier.fillMaxSize().padding(bottom = 64.dp)) }
        } else Column(Modifier.fillMaxSize()) {
            TopBar(n, onCollapse, onDark)
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.lg)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Cover(n, Modifier.padding(Spacing.xl))
                }
                Surface(
                    Modifier.width(Sizes.sidePanel).fillMaxHeight().padding(bottom = Spacing.md),
                    shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) { UpNext(player, Modifier.fillMaxSize()) }
            }
            Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
                Row(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm).padding(bottom = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(rememberBranded(n.item).thumbnail, null, Modifier.size(64.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                        Text(rememberBranded(n.item).title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(n.item.creatorName, n.detail?.category).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        PlayerActions(n, compact = true)
                    }
                    Column(Modifier.weight(1.4f)) {
                        Transport(es, null, big = false)
                        Seek(es, n)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.ProtoSwitcher() {
    Surface(
        Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.sm),
        shape = RoundedCornerShape(50), color = Color(0xFFFFEB3B), contentColor = Color.Black, shadowElevation = 8.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ ProtoMusic.step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("${ProtoMusic.variant} (${ProtoMusic.variants.first { it.first == ProtoMusic.variant }.second})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            IconButton({ ProtoMusic.step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}
