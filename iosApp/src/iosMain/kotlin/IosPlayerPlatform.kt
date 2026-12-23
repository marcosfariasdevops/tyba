package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update

/** iOS's half of the player UI, over a [NoPlayerEngine]. */
internal class IosPlayerPlatform : PlayerPlatform {
    override val engine: PlayerEngine = NoPlayerEngine()

    @Composable
    override fun VideoSurface(modifier: Modifier) = Box(modifier.background(Color.Black))

    override val windowMode: WindowMode = OneWindow()

    override val screenshots = Screenshots { null }

    override val levels: Levels = VideoDim()
}

/** The one window an iPhone app has: the player's fullscreen is only its own layout, and there is no picture-in-picture without a player. */
private class OneWindow : WindowMode {
    private val _fullscreen = MutableStateFlow(false)
    override val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()

    override fun setFullscreen(on: Boolean) {
        _fullscreen.value = on
    }

    override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    override fun enterPictureInPicture() = Unit
}

private const val NO_PLAYER = "Tyba has no player on iOS yet"

/** Plays nothing: every source it is given ends in an error that says so. AVPlayer will take its place. */
private class NoPlayerEngine : PlayerEngine {
    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()
    override val events: Flow<EngineEvent> = emptyFlow()

    override fun load(source: MediaSource) {
        _state.update { EngineState(error = NO_PLAYER, volume = it.volume, muted = it.muted) }
    }

    override fun play() = Unit

    override fun pause() = Unit

    override fun stop() {
        _state.value = EngineState()
    }

    override fun seekTo(millis: Long) = Unit

    override fun seekToLiveEdge() = Unit

    override fun setSpeed(speed: Float) = _state.update { it.copy(speed = speed) }

    override fun setVolume(volume: Float) = _state.update { it.copy(volume = volume, muted = false) }

    override fun setMuted(muted: Boolean) = _state.update { it.copy(muted = muted) }

    override fun setSkipSilence(enabled: Boolean) = Unit

    override fun setNormalizeVolume(enabled: Boolean) = Unit

    override fun setMaxHeight(height: Int?) = Unit

    override fun selectAudio(trackId: String) = Unit

    override fun selectSubtitle(trackId: String?) = Unit

    override fun frameStep(forward: Boolean) = Unit

    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) = Unit

    override fun release() = Unit
}
