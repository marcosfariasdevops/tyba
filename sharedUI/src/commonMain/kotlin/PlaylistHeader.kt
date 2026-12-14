package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.Mosaic

internal enum class HeaderButtonStyle { PRIMARY, TONAL, OUTLINED }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaylistHeader(
    title: String,
    thumbnails: List<String?>,
    lines: List<String>,
    inset: Dp,
    width: Dp,
    emptyIcon: ImageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
    chips: (@Composable () -> Unit)? = null,
    actions: @Composable FlowRowScope.() -> Unit,
) {
    // why: a pane narrower than its window is one that can't take the buttons beside the mosaic, whatever the window class says
    val wide = paneSizeClass(width).atLeastMedium
    val buttons = @Composable { modifier: Modifier ->
        FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = actions)
    }
    Column(Modifier.padding(horizontal = inset, vertical = Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(if (wide) Sizes.playlistCard else width * 0.4f).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large)) {
                Mosaic(thumbnails, emptyIcon, Modifier.matchParentSize())
            }
            Column(Modifier.weight(1f).padding(start = Spacing.lg)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                chips?.let { Box(Modifier.padding(top = Spacing.sm)) { it() } }
                if (wide) buttons(Modifier.padding(top = Spacing.md))
            }
        }
        // why: beside a phone-width mosaic the buttons would wrap one per line, so they get the full width below it
        if (!wide) buttons(Modifier.padding(top = Spacing.md))
    }
}

@Composable
internal fun HeaderButton(icon: ImageVector, label: String, onClick: () -> Unit, style: HeaderButtonStyle = HeaderButtonStyle.OUTLINED, enabled: Boolean = true) {
    val content: @Composable () -> Unit = {
        Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(label, maxLines = 1)
    }
    when (style) {
        HeaderButtonStyle.PRIMARY -> Button(onClick, enabled = enabled) { content() }
        HeaderButtonStyle.TONAL -> FilledTonalButton(onClick, enabled = enabled) { content() }
        HeaderButtonStyle.OUTLINED -> OutlinedButton(onClick, enabled = enabled) { content() }
    }
}

/** [playAll] through the player's own queue; a screen on a ViewModel takes the form with the queue's Play next. */
internal suspend fun playAll(player: PlayerUi, items: List<PlayItem>) = playAll(items, { player.library.queueRepository.playNext(it) }, player::open)

/** Plays [items] in order: [open]s the first and puts the rest up next with [playNext] (a ViewModel's `QueueRepository.playNext`). */
// why: the rest go to Play next in reverse, so they end up queued in playlist order behind the first
internal suspend fun playAll(items: List<PlayItem>, playNext: suspend (PlayItem) -> Unit, open: (PlayItem) -> Unit) {
    if (items.isEmpty()) return
    items.drop(1).asReversed().forEach { playNext(it) }
    open(items.first())
}
