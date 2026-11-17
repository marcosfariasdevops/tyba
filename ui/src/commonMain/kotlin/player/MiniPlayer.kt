package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.ui.resources.Res
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_stub_play_pause
import org.jetbrains.compose.resources.stringResource

/** Stub; 004.3 builds the real mini-player with this signature. */
@Composable
fun MiniPlayer(player: PlayerUi, modifier: Modifier = Modifier) {
    val np by player.controller.nowPlaying.collectAsState()
    ListItem(
        headlineContent = { Text(np?.item?.title.orEmpty()) },
        trailingContent = {
            IconButton({ player.controller.togglePlay() }) { Icon(Icons.Default.PlayArrow, stringResource(Res.string.miniplayer_stub_play_pause)) }
        },
        modifier = modifier.clickable { player.expanded = true },
    )
}
