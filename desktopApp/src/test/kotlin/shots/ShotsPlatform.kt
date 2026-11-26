package io.gitlab.marcosfariasdev.tyba.desktop.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.player.WindowMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A playing 1080p engine with two audio tracks and captions; [position] is where it sits once an item loads. */
internal class ShotsPlatform : PlayerPlatform {
    var position = 754_000L
    override val engine: PlayerEngine = FakeEngine(loadedState = {
        EngineState(
            loaded = true, positionMillis = position, durationMillis = 1_822_000, bufferedMillis = 1_100_000, playing = true,
            videoHeights = listOf(360, 720, 1080), audioTracks = listOf(Track("a1", "English", "en"), Track("a2", "Portuguese", "pt")),
            selectedAudio = "a1", subtitleTracks = listOf(Track("s1", "English", "en")),
        )
    })

    @Composable override fun VideoSurface(modifier: Modifier) {
        Box(modifier.background(Color(0xFF101014)))
    }
    override val windowMode = object : WindowMode {
        override val fullscreen: StateFlow<Boolean> = MutableStateFlow(false)
        override fun setFullscreen(on: Boolean) {}
        override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false)
        override fun enterPictureInPicture() {}
    }
    override val screenshots = Screenshots { null }
    override val levels = VideoDim()
}
