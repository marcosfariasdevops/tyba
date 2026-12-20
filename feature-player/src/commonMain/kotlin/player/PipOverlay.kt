package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_next
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pip_exit
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Desktop PiP: the video, dragged by any point, with the controls on any mouse move or while paused. Double-click goes back too: the desktop's toggleMaximize leaves PiP. */
@Composable
fun PipOverlay(player: PlayerUi, window: WindowControls?, modifier: Modifier = Modifier) {
    val platform = player.platform
    val controller = player.controller
    val es by platform.engine.state.collectAsStateWithLifecycle()
    val np by controller.nowPlaying.collectAsStateWithLifecycle()
    var visible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    LaunchedEffect(interaction, es.playing) {
        visible = true
        if (es.playing) {
            delay(2500)
            visible = false
        }
    }
    val content = @Composable {
        // why: hover enter/exit is unreliable on the always-on-top XWayland window; every pointer event, seen before the drag area takes it, shows the controls
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        interaction++
                    }
                }
            },
        ) {
            platform.VideoSurface(Modifier.fillMaxSize().mediaCorrection())
            AnimatedVisibility(visible || !es.playing, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000))) {
                    Box(Modifier.align(Alignment.TopEnd)) {
                        Tip(stringResource(PlayerRes.string.player_pip_exit)) {
                            IconButton(platform.windowMode::exitPictureInPicture) {
                                Icon(Icons.Default.OpenInFull, stringResource(PlayerRes.string.player_pip_exit), tint = Color.White)
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        Tip(stringResource(PlayerRes.string.player_previous)) {
                            IconButton({ controller.perform(PlayerAction.Previous) }) {
                                Icon(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous), tint = Color.White)
                            }
                        }
                        Tip(stringResource(if (es.playing) PlayerRes.string.player_pause else CoreRes.string.player_play)) {
                            IconButton({ controller.togglePlay() }) {
                                if (es.playing) {
                                    Icon(Icons.Default.Pause, stringResource(PlayerRes.string.player_pause), tint = Color.White)
                                } else {
                                    Icon(Icons.Default.PlayArrow, stringResource(CoreRes.string.player_play), tint = Color.White)
                                }
                            }
                        }
                        Tip(stringResource(PlayerRes.string.player_next)) {
                            IconButton({ controller.perform(PlayerAction.Next) }) {
                                Icon(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next), tint = Color.White)
                            }
                        }
                    }
                    SeekBar(
                        es.positionMillis, es.durationMillis, es.bufferedMillis, emptyList(), np?.segments.orEmpty(),
                        onSeek = controller::seekTo, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp),
                        seekableStartMillis = es.seekableStartMillis, compact = true, source = np?.item?.source,
                    )
                }
            }
        }
    }
    if (window != null) window.DragArea(modifier.fillMaxSize(), content) else Box(modifier) { content() }
}
