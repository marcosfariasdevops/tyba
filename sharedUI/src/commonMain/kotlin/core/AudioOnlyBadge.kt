package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_only
import org.jetbrains.compose.resources.stringResource

/** A "headphones · Audio only" chip, shown wherever the player draws the cover instead of the video. */
@Composable
internal fun AudioOnlyBadge(modifier: Modifier = Modifier, label: Boolean = true) {
    Row(
        modifier.clip(CircleShape).background(Scrim).padding(horizontal = if (label) 12.dp else 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val text = stringResource(Res.string.player_audio_only)
        Icon(Icons.Default.Headphones, if (label) null else text, Modifier.size(if (label) 18.dp else 14.dp), tint = OnScrim)
        if (label) Text(text, color = OnScrim, style = MaterialTheme.typography.labelLarge)
    }
}
