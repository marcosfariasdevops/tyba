package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Records calls and lets tests drive [state] and [events]; follows the [EngineContract] rules. */
public class FakeEngine(
    /** true: a load starts at once (what the controller tests want); false: [begin] starts it. */
    private val autoStart: Boolean = true,
    /** Replaces the state a load produces (UiShots shows a fixed position, tracks and heights). */
    private val loadedState: ((MediaSource) -> EngineState)? = null,
) : PlayerEngine {
    override val state: MutableStateFlow<EngineState> = MutableStateFlow(EngineState())
    override val events: MutableSharedFlow<EngineEvent> = MutableSharedFlow(extraBufferCapacity = 16)
    public val loaded: MutableList<MediaSource> = mutableListOf()
    public val seeks: MutableList<Long> = mutableListOf()

    /** The captions [addSubtitles] received for the loaded source. */
    public val added: MutableList<Subtitle> = mutableListOf()
    public val frameSteps: MutableList<Boolean> = mutableListOf()
    public var cap: Int? = null

    /** The lines of each of [added] by its address, as they are now. */
    public val shownLines: MutableMap<String, List<TranscriptCue>> = mutableMapOf()
    private val silenceSkippedState = MutableStateFlow(false)
    private val volumeNormalizedState = MutableStateFlow(false)
    private val subtitleAppearanceState = MutableStateFlow(SubtitleAppearance())
    private val navigationState = MutableStateFlow(false to false)
    private val loadCountState = MutableStateFlow(0)

    /** The last [setSubtitleAppearance] value; [subtitleAppearanceFlow] lets a test wait for a change. */
    public val lastSubtitleAppearance: SubtitleAppearance get() = subtitleAppearanceState.value
    public val subtitleAppearanceFlow: StateFlow<SubtitleAppearance> get() = subtitleAppearanceState

    /** The last [setSkipSilence] value; [silenceSkippedFlow] lets a test wait for a change. */
    public val silenceSkipped: Boolean get() = silenceSkippedState.value
    public val silenceSkippedFlow: StateFlow<Boolean> get() = silenceSkippedState

    /** The last [setNormalizeVolume] value; [volumeNormalizedFlow] lets a test wait for a change. */
    public val volumeNormalized: Boolean get() = volumeNormalizedState.value
    public val volumeNormalizedFlow: StateFlow<Boolean> get() = volumeNormalizedState

    /** The last [setQueueNavigation] pair (has previous, has next); [navigationFlow] lets a test wait for a change. */
    public val navigation: Pair<Boolean, Boolean> get() = navigationState.value
    public val navigationFlow: StateFlow<Pair<Boolean, Boolean>> get() = navigationState

    /** How many sources [load] received; [loaded] holds them. */
    public val loadCount: StateFlow<Int> get() = loadCountState
    private var endedSent = false

    override fun load(source: MediaSource) {
        loaded += source
        loadCountState.value = loaded.size
        endedSent = false
        added.clear()
        shownLines.clear()
        val old = state.value
        state.value = (loadedState?.invoke(source) ?: EngineState(loaded = true, positionMillis = source.startMillis, live = source.live))
            .copy(started = autoStart, rendered = autoStart, volume = old.volume, muted = old.muted)
    }

    /** Playback really begins: frames advance. */
    public fun begin() = state.update { it.copy(started = true, rendered = true, playing = true) }

    /** The source reaches its end; [EngineEvent.Ended] fires once per load. */
    public fun finish() {
        state.update { it.copy(ended = true, playing = false) }
        if (!endedSent) {
            endedSent = true
            events.tryEmit(EngineEvent.Ended)
        }
    }
    override fun play() = state.update { it.copy(playing = true) }
    override fun pause() = state.update { it.copy(playing = false) }
    override fun stop() {
        state.value = state.value.let { EngineState(volume = it.volume, muted = it.muted) }
    }
    override fun seekTo(millis: Long) {
        seeks += millis
        state.update { it.copy(positionMillis = millis, ended = false) }
    }
    override fun seekToLiveEdge() = state.update { it.copy(atLiveEdge = true) }
    override fun setSpeed(speed: Float) = state.update { it.copy(speed = speed) }
    override fun setVolume(volume: Float) = state.update { it.copy(volume = volume, muted = false) }
    override fun setMuted(muted: Boolean) = state.update { it.copy(muted = muted) }
    override fun setSkipSilence(enabled: Boolean) {
        silenceSkippedState.value = enabled
    }
    override fun setNormalizeVolume(enabled: Boolean) {
        volumeNormalizedState.value = enabled
    }
    override fun setMaxHeight(height: Int?) {
        cap = height
    }
    override fun selectAudio(trackId: String) = state.update { it.copy(selectedAudio = trackId) }
    override fun selectSubtitle(trackId: String?) = state.update { it.copy(selectedSubtitle = trackId) }
    override fun addSubtitles(track: Subtitle, lines: List<TranscriptCue>) {
        added += track
        shownLines[track.url] = lines
        state.update { it.copy(subtitleTracks = it.subtitleTracks + Track(track.url, track.label, track.language)) }
    }
    override fun updateSubtitles(track: Subtitle, lines: List<TranscriptCue>) {
        shownLines[track.url] = lines
    }
    override fun frameStep(forward: Boolean) {
        frameSteps += forward
    }
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {
        navigationState.value = hasPrevious to hasNext
    }
    override fun setVideoScaleMode(mode: VideoScaleMode) = state.update { it.copy(videoScaleMode = mode) }
    override fun setVolumeBoost(boost: Float) = state.update { it.copy(volumeBoost = boost) }
    override fun setSubtitleDelay(delayMillis: Long) = state.update { it.copy(subtitleDelayMillis = delayMillis) }
    override fun setSubtitleAppearance(appearance: SubtitleAppearance) {
        subtitleAppearanceState.value = appearance
    }
    override fun release() {}
}
