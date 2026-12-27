package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AudioOnlyBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPlayingNames
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_pause
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shell_open_player
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// material-icons-extended is not a dependency; these are the Material "pause" and "skip_next" paths.

@Composable
fun MiniPlayer(player: PlayerUi, modifier: Modifier = Modifier) {
    val np = player.controller.nowPlaying.collectAsStateWithLifecycle().value ?: return
    val context = LocalPlatformContext.current
    val st by player.platform.engine.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val loading = stringResource(CoreRes.string.a11y_sr_loading)
    Surface(modifier.semantics { isTraversalGroup = true }, tonalElevation = 3.dp) {
        Column {
            if (!np.live) SeekBar(st.positionMillis, st.durationMillis, st.bufferedMillis, emptyList(), emptyList(), onSeek = {}, compact = true, source = np.item.source)
            Row(Modifier.fillMaxWidth().height(64.dp).clickable(onClickLabel = stringResource(CoreRes.string.shell_open_player), role = Role.Button) { player.expanded = true }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(112.dp).aspectRatio(16f / 9f)) {
                    // The desktop renderer needs a composed surface to keep drawing video.
                    if (!np.audioOnly) {
                        player.platform.VideoSurface(Modifier.matchParentSize())
                    } else {
                        AsyncImage(rememberBranded(np.item).thumbnail?.let { sourceImageModel(context, it, np.item.source) }, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Crop)
                    }
                    if (np.audioOnly) AudioOnlyBadge(Modifier.align(Alignment.BottomStart).padding(4.dp), label = false)
                }
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    val named = rememberPlayingNames(np)
                    Text(named.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    creatorLine(named)?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
                }
                Tip(stringResource(if (st.playing) CoreRes.string.miniplayer_pause else CoreRes.string.miniplayer_play)) {
                    IconButton({ player.controller.togglePlay() }) {
                        if (st.buffering) {
                            LoadingIndicator(Modifier.size(24.dp).semantics { contentDescription = loading })
                        } else if (st.playing) {
                            Icon(Icons.Default.Pause, stringResource(CoreRes.string.miniplayer_pause))
                        } else {
                            Icon(Icons.Default.PlayArrow, stringResource(CoreRes.string.miniplayer_play))
                        }
                    }
                }
                Tip(stringResource(CoreRes.string.miniplayer_next)) { IconButton({ player.controller.perform(PlayerAction.Next) }) { Icon(Icons.Default.SkipNext, stringResource(CoreRes.string.miniplayer_next)) } }
                Tip(stringResource(CoreRes.string.miniplayer_close)) { IconButton({ scope.launch { player.controller.close() } }) { Icon(Icons.Default.Close, stringResource(CoreRes.string.miniplayer_close)) } }
            }
        }
    }
}
