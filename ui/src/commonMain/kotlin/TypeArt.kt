package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

private val Vinyl = Color(0xFF141416)
private const val RecordLabelFraction = 0.5f
private const val Grooves = 9
private val WaveHeights = listOf(0.35f, 0.7f, 0.5f, 0.95f, 0.6f, 0.8f, 0.4f, 0.65f, 1f, 0.55f, 0.75f, 0.45f, 0.6f, 0.3f)

@Composable
internal fun VinylWithCoverLabel(url: String, modifier: Modifier, alpha: Float, onError: () -> Unit) =
    Surface(modifier.clearAndSetSemantics {}.aspectRatio(1f).alpha(alpha), shape = CircleShape, color = Vinyl, shadowElevation = 8.dp) { Box {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            for (k in 0 until Grooves) drawCircle(Color.White.copy(alpha = 0.06f), r * (RecordLabelFraction + 0.06f + k * (0.9f - RecordLabelFraction) / Grooves), center, style = Stroke(1f))
            drawCircle(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent), Offset.Zero, Offset(size.width, size.height)), r, center)
        }
        AsyncImage(url, null, Modifier.fillMaxSize(RecordLabelFraction).align(Alignment.Center).clip(CircleShape).mediaCorrection(), contentScale = ContentScale.Crop, onError = { onError() })
        Box(Modifier.fillMaxSize(0.05f).align(Alignment.Center).clip(CircleShape).background(Vinyl))
    } }

@Composable
internal fun CoverBesideWaveform(url: String, modifier: Modifier, alpha: Float, onError: () -> Unit) =
    Row(modifier.clearAndSetSemantics {}.aspectRatio(2.1f).alpha(alpha), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        val shape = MaterialTheme.shapes.medium
        Surface(Modifier.fillMaxHeight().aspectRatio(1f), shape = shape, shadowElevation = 6.dp) {
            AsyncImage(url, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop, onError = { onError() })
        }
        Canvas(Modifier.fillMaxHeight(0.6f).weight(1f)) {
            val w = size.width / (WaveHeights.size * 2 - 1)
            WaveHeights.forEachIndexed { i, f ->
                val h = size.height * f
                drawRoundRect(OnScrim.copy(alpha = 0.85f), Offset(i * 2 * w, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
            }
        }
    }

@Composable
internal fun PulsingLiveDot() {
    val pulse = if (reduceMotion()) 1f else rememberInfiniteTransition().animateFloat(1f, 0.3f, infiniteRepeatable(tween(900), RepeatMode.Reverse)).value
    Box(Modifier.clearAndSetSemantics {}.size(6.dp).alpha(pulse).background(OnScrim, CircleShape))
}
