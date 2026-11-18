package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.player.PlaybackStats
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private fun Double.fixed(digits: Int): String {
    val scale = if (digits == 2) 100.0 else 10.0
    val r = (this * scale).roundToInt()
    val frac = (r % scale.toInt()).toString().padStart(digits, '0')
    return "${r / scale.toInt()}.$frac"
}

@Composable
fun StatsOverlay(stats: PlaybackStats, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}.background(Color(0xB3000000), RoundedCornerShape(8.dp)).padding(8.dp)) {
        val style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = Color.White)
        @Composable fun line(text: String) = Text(text, style = style)
        if (stats.width != null && stats.height != null) line(stringResource(Res.string.stats_resolution, "${stats.width}×${stats.height}"))
        stats.videoCodec?.let { line(stringResource(Res.string.stats_video_codec, it)) }
        stats.audioCodec?.let { line(stringResource(Res.string.stats_audio_codec, it)) }
        stats.fps?.let { line(stringResource(Res.string.stats_fps, it.fixed(2))) }
        stats.droppedFrames?.let { line(stringResource(Res.string.stats_dropped, it.toString())) }
        stats.bufferMillis?.let { line(stringResource(Res.string.stats_buffer, (it / 1000.0).fixed(1))) }
        stats.bitrate?.let { line(stringResource(Res.string.stats_bitrate, (it / 1_000_000.0).fixed(1))) }
        stats.streamKind?.let { line(stringResource(Res.string.stats_stream, it)) }
    }
}
