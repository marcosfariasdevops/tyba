package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** One thing to play. Built by the controller from an item's streams; engines only play it. */
public data class MediaSource(
    /** Progressive file, HLS/DASH manifest, or the video-only stream when [audioUrl] is set. */
    val url: String,
    val kind: StreamKind,
    /** Separate audio stream joined with [url] (mpv: EDL, Media3: MergingMediaSource). */
    val audioUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    /** Side-loaded subtitles; the engine adds them as selectable tracks, none selected. */
    val subtitles: List<Subtitle> = emptyList(),
    val live: Boolean = false,
    /** Cap for adaptive (HLS/DASH) renditions; null = Auto. */
    val maxHeight: Int? = null,
    val maxAudioBitsPerSecond: Long? = null,
    /** Preferred audio language (BCP 47 primary tag) for manifests with several audio tracks. */
    val audioLanguage: String? = null,
    /** Play without video (the controller already picked an audio-only stream when there is one). */
    val audioOnly: Boolean = false,
    val startMillis: Long = 0,
    /** For the media notification and lock screen. */
    val title: String,
    val artist: String? = null,
    val artworkUrl: String? = null,
    /** What plays, with the rating the content gate judges it by before a media session names it; null: it is not known, so it is not named. */
    val item: PlayItem? = null,
    /** The paired device's loopback proxy this source loads through (ADR 0007); null: the app's network. */
    val relay: RelayProxy? = null,
    /**
     * The server that has the file at [url], which is then progressive; null for media on the web. The engine reads it without a proxy, a
     * cache or a time limit, and opens nothing else: the file may be a playlist that names an address (ADR 0009).
     */
    val servedBy: FileServer? = null,
)

/** An audio or subtitle track the engine can select. [id] is engine-specific. */
public data class Track(val id: String, val label: String?, val language: String?)

public data class PlaybackStats(
    val width: Int? = null,
    val height: Int? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val fps: Double? = null,
    val droppedFrames: Long? = null,
    val bufferMillis: Long? = null,
    val bitrate: Long? = null,
    /** e.g. "dash", "hls", "progressive", "video+audio". */
    val streamKind: String? = null,
)

/** How the video picture fits its viewport. */
public enum class VideoScaleMode { FIT, CROP, STRETCH }

/** Visual appearance of subtitles rendered by the player. */
public data class SubtitleAppearance(val scale: Float = 1f, val backgroundAlpha: Float = 0.65f)

/** Segment repeat bounds in milliseconds. */
public data class AbLoop(val startMillis: Long? = null, val endMillis: Long? = null) {
    public val active: Boolean get() = startMillis != null && endMillis != null && endMillis > startMillis
}

public data class EngineState(
    val loaded: Boolean = false,
    // why: an engine reports a position while it still opens the source (0, the requested start, or the previous source's); only after this does it follow the picture
    val started: Boolean = false,
    /** The loaded source's first video frame is on screen; false from [PlayerEngine.load] until then, so the surface can stay black instead of showing the previous item's last frame. */
    val rendered: Boolean = false,
    val positionMillis: Long = 0,
    /** For live: the end of the seekable window. */
    val durationMillis: Long? = null,
    val bufferedMillis: Long = 0,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val ended: Boolean = false,
    val error: String? = null,
    val speed: Float = 1f,
    /** 0..1 */
    val volume: Float = 1f,
    val muted: Boolean = false,
    val live: Boolean = false,
    /** Start of the seekable window for live (DVR); 0 for on-demand. */
    val seekableStartMillis: Long = 0,
    val atLiveEdge: Boolean = false,
    /** Heights of the adaptive renditions the engine found (empty for non-adaptive sources). */
    val videoHeights: List<Int> = emptyList(),
    val audioTracks: List<Track> = emptyList(),
    val selectedAudio: String? = null,
    val subtitleTracks: List<Track> = emptyList(),
    val selectedSubtitle: String? = null,
    val stats: PlaybackStats = PlaybackStats(),
    val videoScaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val volumeBoost: Float = 1f,
    val subtitleDelayMillis: Long = 0L,
    /** The source can play from its current position, including when prepared while paused. */
    val prepared: Boolean = false,
    /** Playback intent when [playing] only describes advancing frames, including during buffering. */
    val playWhenReady: Boolean? = null,
)

public sealed interface EngineEvent {
    /** Playback reached the end of an on-demand source. */
    public data object Ended : EngineEvent

    /** Next/previous pressed outside the app (notification, lock screen, media keys). */
    public data object NextRequested : EngineEvent
    public data object PreviousRequested : EngineEvent
}

/**
 * The platform player: Media3 on Android, libmpv on desktop. All calls are made from the main thread.
 * Every engine follows the same rules (checked by EngineContract): [setVolume] unmutes; mute and volume carry over
 * to the next [load]; [EngineEvent.Ended] fires once per source; [EngineState.started] stays false until frames advance; [EngineState.rendered] is false after each [load] until the first frame is drawn.
 */
public interface PlayerEngine {
    public val state: StateFlow<EngineState>
    public val events: Flow<EngineEvent>

    /** Subtitle formats this engine reads; the controller converts the rest to WebVTT before [load]. */
    public val subtitleFormats: Set<SubtitleFormat> get() = setOf(SubtitleFormat.VTT)
    public fun load(source: MediaSource)
    public fun play()
    public fun pause()

    /** Unloads the source; state goes back to `EngineState()`. */
    public fun stop()
    public fun seekTo(millis: Long)
    public fun seekToLiveEdge()
    public fun setSpeed(speed: Float)
    public fun setVolume(volume: Float)
    public fun setMuted(muted: Boolean)

    /** Whether [setSkipSilence] and [setNormalizeVolume] do anything; the UI offers neither when not. */
    public val audioFilters: Boolean get() = true

    /** Skips quiet stretches; stays set across [load]. */
    public fun setSkipSilence(enabled: Boolean)

    /** Evens out loudness; stays set across [load]. */
    public fun setNormalizeVolume(enabled: Boolean)

    /** Changes the adaptive cap without reloading; null = Auto. */
    public fun setMaxHeight(height: Int?)
    public fun selectAudio(trackId: String)

    /** null turns subtitles off. */
    public fun selectSubtitle(trackId: String?)

    /**
     * Adds [track], a WebVTT file on this device that holds [lines], to the subtitles of the loaded source, none selected: what plays goes on, at its
     * position. The next [load] drops it, unless its [MediaSource.subtitles] has it. Nothing happens with nothing loaded.
     */
    public fun addSubtitles(track: Subtitle, lines: List<TranscriptCue>)

    /**
     * Shows [lines] in [track], which [addSubtitles] added, from now on; the file was written anew with them. What plays goes on, with the subtitles that are selected.
     * Nothing happens for a track the loaded source does not have.
     */
    public fun updateSubtitles(track: Subtitle, lines: List<TranscriptCue>)

    /** One frame forward or back; only while paused. */
    public fun frameStep(forward: Boolean)

    /** Range of supported subtitle delays in milliseconds. */
    public val subtitleDelayRange: LongRange get() = -10_000L..10_000L

    /** Sets how the video picture scales inside its viewport. */
    public fun setVideoScaleMode(mode: VideoScaleMode) {}

    /** Multiplies output loudness above 100 % (`1f..2f`). */
    public fun setVolumeBoost(boost: Float) {}

    /** Shifts subtitle display relative to audio in milliseconds. */
    public fun setSubtitleDelay(delayMillis: Long) {}

    /** Applies subtitle text scale and background opacity. */
    public fun setSubtitleAppearance(appearance: SubtitleAppearance) {}

    /** Enables the notification's next/previous buttons. */
    public fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean)
    public fun release()
}
