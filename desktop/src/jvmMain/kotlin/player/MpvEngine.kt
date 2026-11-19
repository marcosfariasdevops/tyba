package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.core.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.core.player.EngineState
import io.gitlab.marcosfariasdev.tyba.core.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.core.player.PlaybackStats
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.core.player.Track
import io.gitlab.marcosfariasdev.tyba.core.subtitle.SubtitleFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** libmpv engine. mpv_kmp keeps a process-wide singleton: create one per process. */
class MpvEngine internal constructor(private val scope: CoroutineScope, private val port: MpvPort, autoPoll: Boolean) : PlayerEngine {
    constructor(scope: CoroutineScope) : this(scope, LibMpvPort(scope), true)

    internal val renderer get() = (port as LibMpvPort).renderer

    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 8)
    override val events = _events.asSharedFlow()
    override val subtitleFormats = setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS)

    @Volatile private var source: MediaSource? = null
    @Volatile private var maxHeight: Int? = null
    @Volatile private var endedEmitted = false
    @Volatile private var capApplied = false
    // why: poll runs off the main thread; a poll that began before load() must not publish the previous file's position over the new one
    private val stateLock = Any()
    @Volatile private var loadGeneration = 0
    @Volatile private var started = false
    @Volatile private var loadedAtNanos = 0L
    // why: mpv handles loadfile on its own thread, so for a moment after load() it still reports the previous file
    @Volatile private var loadedPath: String? = null

    init {
        if (autoPoll) scope.launch(Dispatchers.Default) {
            while (true) {
                delay(250)
                if (source != null) runCatching { poll() }
            }
        }
    }

    private fun prop(name: String) = port.get(name)
    private fun cmd(c: String) = port.command(c)
    private fun set(name: String, value: String) = port.set(name, value)

    override fun load(source: MediaSource) {
        synchronized(stateLock) {
            loadGeneration++
            started = false
            loadedAtNanos = System.nanoTime()
            loadedPath = null
            _state.value = EngineState(loaded = true, live = source.live, buffering = true, volume = volumeOf(), muted = prop("mute") == "yes")
        }
        trace("load start=${source.startMillis}ms live=${source.live} kind=${source.kind} separateAudio=${source.audioUrl != null}")
        this.source = source
        maxHeight = source.maxHeight
        endedEmitted = false
        capApplied = false
        val (ua, others) = headerArgs(source.headers)
        set("user-agent", ua ?: "")
        cmd("change-list http-header-fields clr \"\"")
        others.forEach { cmd("change-list http-header-fields append ${quoted(it)}") }
        set("alang", source.audioLanguage ?: "")
        set("sid", "no")
        set("vid", if (source.audioOnly) "no" else "auto")
        cmd("change-list sub-files clr \"\"")
        source.subtitles.forEach { cmd("change-list sub-files append ${quoted(it.url)}") }
        set("start", if (source.startMillis > 0 && !source.live) "+${source.startMillis / 1000.0}" else "")
        val path = if (source.audioUrl != null) edlOf(source.url, source.audioUrl!!) else source.url
        loadedPath = path
        port.load(path)
    }

    internal fun poll() {
        val generation = loadGeneration
        val src = source ?: return
        if (prop("path") != loadedPath) return
        val tracks = parseTracks(::prop)
        if (!capApplied && tracks.any { it.type == "video" || it.type == "audio" }) {
            capApplied = true
            src.maxAudioBitsPerSecond?.let { cap -> pickAudioTrack(tracks, src.audioLanguage, cap)?.let { set("aid", it) } }
            applyCap(tracks)
        }
        val rawPos = secs("time-pos")
        val posMs = rawPos ?: 0L
        // why: mpv reports pause=no from the moment a file is asked to play; core-idle=no is when frames actually advance
        val running = rawPos != null && prop("core-idle") == "no" && prop("seeking") != "yes"
        val durMs = secs("duration")
        val eof = prop("eof-reached") == "yes"
        val duration = if (src.live) maxOf(durMs ?: 0, posMs) else durMs
        fun tracksOf(type: String) = tracks.filter { it.type == type }
        fun sub(t: MpvTrack) = src.subtitles.firstOrNull { it.url == t.externalFilename }
        fun label(t: MpvTrack) = t.title ?: sub(t)?.let { it.label ?: it.language }
        val v = tracksOf("video")
        val cacheAhead = secs("demuxer-cache-duration")
        val stats = PlaybackStats(
            width = prop("video-params/w")?.toIntOrNull(),
            height = prop("video-params/h")?.toIntOrNull(),
            videoCodec = prop("video-codec"),
            audioCodec = prop("audio-codec-name"),
            fps = prop("estimated-vf-fps")?.toDoubleOrNull(),
            droppedFrames = prop("frame-drop-count")?.toLongOrNull(),
            bufferMillis = cacheAhead,
            bitrate = prop("video-bitrate")?.toDoubleOrNull()?.toLong(),
            streamKind = if (src.audioUrl != null) "video+audio" else src.kind.name.lowercase(),
        )
        synchronized(stateLock) {
        if (generation != loadGeneration) return
        if (!started && running) {
            started = true
            trace("started after ${(System.nanoTime() - loadedAtNanos) / 1_000_000}ms at ${posMs}ms")
        }
        _state.value = EngineState(
            loaded = true,
            started = started,
            positionMillis = if (started) posMs else src.startMillis,
            durationMillis = duration,
            // why: demuxer-cache-duration is seconds cached ahead of the playhead, not an absolute position
            bufferedMillis = (if (started) posMs else src.startMillis) + (cacheAhead ?: 0),
            playing = prop("pause") == "no" && !eof,
            // why: paused-for-cache stays "no" while mpv opens the file and while it seeks, which is most of the wait on a remote stream
            buffering = prop("paused-for-cache") == "yes" || prop("seeking") == "yes" ||
                (prop("pause") == "no" && prop("core-idle") == "yes" && !eof),
            ended = eof && !src.live,
            speed = prop("speed")?.toFloatOrNull() ?: 1f,
            volume = volumeOf(),
            muted = prop("mute") == "yes",
            live = src.live,
            atLiveEdge = src.live && (duration ?: 0) - posMs < 10_000,
            videoHeights = v.mapNotNull { it.height }.distinct().sortedDescending(),
            audioTracks = tracksOf("audio").map { Track(it.id, it.title, it.lang) },
            selectedAudio = prop("aid")?.takeIf { it != "no" },
            subtitleTracks = tracksOf("sub").map { Track(it.id, label(it), it.lang ?: sub(it)?.language) },
            selectedSubtitle = prop("sid")?.takeIf { it != "no" },
            stats = stats,
        )
        }
        if (!eof) endedEmitted = false // a seek back from the end (loop) arms Ended again
        if (eof && !src.live && !endedEmitted) {
            endedEmitted = true
            _events.tryEmit(EngineEvent.Ended)
        }
    }

    private fun secs(name: String): Long? = prop(name)?.toDoubleOrNull()?.let { (it * 1000).toLong() }

    // shortcut: mpv has no ABR, so "Auto" pins the highest video track; upgrade if adaptive switching is needed.
    private fun applyCap(tracks: List<MpvTrack>) {
        if (tracks.count { it.type == "video" } < 2) return
        pickVideoTrack(tracks, maxHeight)?.let { set("vid", it) }
    }

    override fun play() = set("pause", "no")
    override fun pause() = set("pause", "yes")
    override fun stop() {
        synchronized(stateLock) {
            loadGeneration++
            started = false
            source = null
            loadedPath = null
            _state.value = EngineState()
        }
        port.stop()
    }
    override fun seekTo(millis: Long) {
        trace("seek to ${millis}ms from ${_state.value.positionMillis}ms")
        cmd("seek ${millis / 1000.0} absolute")
        synchronized(stateLock) { _state.value = _state.value.copy(buffering = true, positionMillis = millis) }
    }
    override fun seekToLiveEdge() = cmd("seek 100 absolute-percent")
    override fun setSpeed(speed: Float) = set("speed", speed.toString())
    // why: publish at once, the next poll may be 250 ms away and the UI reads the state right after the call
    override fun setVolume(volume: Float) {
        set("volume", (volume * 100).toString())
        set("mute", "no")
        synchronized(stateLock) { _state.value = _state.value.copy(volume = volume, muted = false) }
    }
    override fun setMuted(muted: Boolean) {
        set("mute", if (muted) "yes" else "no")
        synchronized(stateLock) { _state.value = _state.value.copy(muted = muted) }
    }
    private fun volumeOf() = (prop("volume")?.toFloatOrNull() ?: 100f) / 100f
    override fun setMaxHeight(height: Int?) {
        maxHeight = height
        applyCap(parseTracks(::prop))
    }
    override fun selectAudio(trackId: String) = set("aid", trackId)
    override fun selectSubtitle(trackId: String?) = set("sid", trackId ?: "no")
    override fun frameStep(forward: Boolean) = cmd(if (forward) "frame-step" else "frame-back-step")
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {}
    override fun release() = port.close()

    suspend fun screenshot(file: File): Boolean = withContext(Dispatchers.IO) {
        cmd("screenshot-to-file ${quoted(file.path)} video")
        repeat(12) { if (file.exists()) return@withContext true; delay(250) }
        file.exists()
    }
}

private fun trace(message: String) = System.err.println("(tyba.player) $message")
