// why: PROTOTYPE on proto/media-types, never merged; three ways for a card to show music/podcast/live/video (switch: floating bar or -Dtyba.cards=A|B|C)
package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

object ProtoCards {
    val variants = listOf("A" to "Capa + disco", "B" to "Etiqueta de tipo", "C" to "Objeto")
    var variant by mutableStateOf(System.getProperty("tyba.cards") ?: "A")
    fun step(d: Int) { val i = variants.indexOfFirst { it.first == variant }; variant = variants[(i + d + variants.size) % variants.size].first }
}

private val MusicTint = Color(0xFF8E6CEF)
private val PodcastTint = Color(0xFF2E9E8F)
private val Vinyl = Color(0xFF141416)

@Composable
internal fun BoxScope.protoArtDrawn(url: String?, type: ContentType, watched: Boolean): Boolean {
    if (url == null) return false
    val a = if (watched) 0.4f else 1f
    when (ProtoCards.variant) {
        "A" -> when (type) {
            ContentType.MUSIC -> { Blurred(url, watched); SleeveAndDisc(url, Modifier.align(Alignment.Center).fillMaxHeight(0.8f).alpha(a)) }
            ContentType.PODCAST -> { Blurred(url, watched); Cover(url, Modifier.align(Alignment.Center).fillMaxHeight(0.8f).alpha(a), MaterialTheme.shapes.large) }
            else -> return false
        }
        "B" -> when (type) {
            ContentType.MUSIC, ContentType.PODCAST -> { Blurred(url, watched); AsyncImage(url, null, Modifier.fillMaxSize().alpha(a), contentScale = ContentScale.Fit) }
            else -> return false
        }
        else -> when (type) {
            ContentType.MUSIC -> { Blurred(url, watched); Disc(url, Modifier.align(Alignment.Center).fillMaxHeight(0.88f).aspectRatio(1f).alpha(a), label = 0.5f) }
            ContentType.PODCAST -> { Blurred(url, watched); CoverAndWave(url, Modifier.align(Alignment.Center).fillMaxHeight(0.78f).alpha(a)) }
            else -> return false
        }
    }
    return true
}

@Composable
internal fun BoxScope.protoMarksDrewLiveCorner(type: ContentType, liveLabel: String, typeLabel: String): Boolean {
    when (ProtoCards.variant) {
        "A" -> when (type) {
            ContentType.MUSIC -> Corner(Alignment.BottomStart) { Chip(Icons.Default.MusicNote, null) }
            ContentType.PODCAST -> Corner(Alignment.BottomStart) { Chip(Icons.Default.Mic, null) }
            ContentType.LIVE -> { Corner(Alignment.BottomEnd) { LivePill(liveLabel) }; return true }
            else -> {}
        }
        "B" -> {
            val (icon, tint) = when (type) {
                ContentType.MUSIC -> Icons.Default.MusicNote to MusicTint
                ContentType.PODCAST -> Icons.Default.Mic to PodcastTint
                ContentType.LIVE -> Icons.Default.Sensors to LiveRed
                ContentType.VIDEO -> return false
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(tint))
            Corner(Alignment.BottomStart, bottom = 9.dp) { Chip(icon, if (type == ContentType.LIVE) liveLabel else typeLabel, tint) }
            if (type == ContentType.LIVE) return true
        }
        else -> when (type) {
            ContentType.MUSIC -> Corner(Alignment.BottomStart) { Chip(Icons.Default.MusicNote, typeLabel) }
            ContentType.PODCAST -> Corner(Alignment.BottomStart) { Chip(Icons.Default.Mic, typeLabel) }
            ContentType.LIVE -> {
                Box(Modifier.fillMaxWidth().height(36.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(LiveRed.copy(alpha = 0.55f), Color.Transparent))))
                Corner(Alignment.TopEnd) { LivePill(liveLabel) }
                return true
            }
            else -> {}
        }
    }
    return false
}

internal fun Modifier.protoLiveOutline(type: ContentType, shape: Shape): Modifier =
    if (type == ContentType.LIVE && ProtoCards.variant != "B") border(2.dp, LiveRed, shape) else this

@Composable
private fun BoxScope.Blurred(url: String, watched: Boolean) =
    AsyncImage(url, null, Modifier.fillMaxSize().blur(Spacing.lg), contentScale = ContentScale.Crop, alpha = if (watched) 0.15f else 0.35f)

@Composable
private fun Cover(url: String, modifier: Modifier, shape: Shape) =
    AsyncImage(url, null, modifier.aspectRatio(1f).shadow(6.dp, shape).clip(shape), contentScale = ContentScale.Crop)

@Composable
private fun SleeveAndDisc(url: String, modifier: Modifier) = BoxWithConstraints(modifier.aspectRatio(1.5f)) {
    val side = maxHeight
    Disc(url, Modifier.size(side * 0.94f).align(Alignment.CenterEnd), label = 0.36f)
    Cover(url, Modifier.size(side).align(Alignment.CenterStart), RoundedCornerShape(4.dp))
}

@Composable
private fun Disc(url: String, modifier: Modifier, label: Float) = Box(modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(Vinyl)) {
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2
        for (k in 0 until 9) drawCircle(Color.White.copy(alpha = 0.06f), r * (label + 0.06f + k * (0.9f - label) / 9), center, style = Stroke(1f))
        drawCircle(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent), Offset.Zero, Offset(size.width, size.height)), r, center)
    }
    AsyncImage(url, null, Modifier.fillMaxSize(label).align(Alignment.Center).clip(CircleShape), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize(0.05f).align(Alignment.Center).clip(CircleShape).background(Vinyl))
}

private val WaveHeights = listOf(0.35f, 0.7f, 0.5f, 0.95f, 0.6f, 0.8f, 0.4f, 0.65f, 1f, 0.55f, 0.75f, 0.45f, 0.6f, 0.3f)

@Composable
private fun CoverAndWave(url: String, modifier: Modifier) = Row(modifier.aspectRatio(2.1f), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
    Cover(url, Modifier.fillMaxHeight(), MaterialTheme.shapes.medium)
    Canvas(Modifier.fillMaxHeight(0.6f).weight(1f)) {
        val w = size.width / (WaveHeights.size * 2 - 1)
        WaveHeights.forEachIndexed { i, f ->
            val h = size.height * f
            drawRoundRect(OnScrim.copy(alpha = 0.85f), Offset(i * 2 * w, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
private fun BoxScope.Corner(alignment: Alignment, bottom: Dp = 6.dp, content: @Composable () -> Unit) =
    Box(Modifier.align(alignment).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = bottom)) { content() }

@Composable
private fun Chip(icon: ImageVector, text: String?, color: Color = Scrim) = Row(
    Modifier.background(color, MaterialTheme.shapes.extraSmall).padding(horizontal = 5.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, text, Modifier.size(14.dp), tint = OnScrim)
    if (text != null) Text(text, style = MaterialTheme.typography.labelSmall, color = OnScrim)
}

@Composable
private fun LivePill(label: String) {
    val pulse by rememberInfiniteTransition().animateFloat(1f, 0.3f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    Row(
        Modifier.background(LiveRed, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).alpha(pulse).background(OnScrim, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = OnScrim)
    }
}

@Composable
fun BoxScope.ProtoSwitcher() {
    Surface(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp), shape = CircleShape,
        color = Color(0xFFFFD60A), contentColor = Color.Black, shadowElevation = 8.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ ProtoCards.step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("${ProtoCards.variant} (${ProtoCards.variants.first { it.first == ProtoCards.variant }.second})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            IconButton({ ProtoCards.step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}
