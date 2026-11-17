package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.ui.resources.Res
import io.gitlab.marcosfariasdev.tyba.ui.resources.player_stub_collapse
import org.jetbrains.compose.resources.stringResource

/** Stub; 004.1 builds the real screen with this signature. */
@Composable
fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit) {
    val np by player.controller.nowPlaying.collectAsState()
    Column {
        IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_stub_collapse)) }
        player.platform.VideoSurface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Text(np?.item?.title.orEmpty())
    }
}
