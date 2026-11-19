package io.gitlab.marcosfariasdev.tyba.core.player

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Records calls and lets tests drive [state] and [events]. */
internal class FakeEngine : PlayerEngine {
    override val state = MutableStateFlow(EngineState())
    override val events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 16)
    val loaded = mutableListOf<MediaSource>()
    val seeks = mutableListOf<Long>()
    var cap: Int? = null
    var navigation: Pair<Boolean, Boolean> = false to false

    override fun load(source: MediaSource) {
        loaded += source
        state.value = EngineState(loaded = true, started = true, positionMillis = source.startMillis, live = source.live)
    }
    override fun play() = state.update { it.copy(playing = true) }
    override fun pause() = state.update { it.copy(playing = false) }
    override fun stop() { state.value = EngineState() }
    override fun seekTo(millis: Long) { seeks += millis; state.update { it.copy(positionMillis = millis) } }
    override fun seekToLiveEdge() = state.update { it.copy(atLiveEdge = true) }
    override fun setSpeed(speed: Float) = state.update { it.copy(speed = speed) }
    override fun setVolume(volume: Float) = state.update { it.copy(volume = volume) }
    override fun setMuted(muted: Boolean) = state.update { it.copy(muted = muted) }
    override fun setMaxHeight(height: Int?) { cap = height }
    override fun selectAudio(trackId: String) = state.update { it.copy(selectedAudio = trackId) }
    override fun selectSubtitle(trackId: String?) = state.update { it.copy(selectedSubtitle = trackId) }
    override fun frameStep(forward: Boolean) {}
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) { navigation = hasPrevious to hasNext }
    override fun release() {}
}
