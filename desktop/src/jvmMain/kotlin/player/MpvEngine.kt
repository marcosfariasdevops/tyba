package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.guyuuan.kmp.mpv.LocalMpvPlayer
import com.guyuuan.kmp.mpv.Mpv
import com.guyuuan.kmp.mpv.config.MpvConfig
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

private const val GLIBC_LC_NUMERIC = 1

// why: googlevideo.com answers 403 to open-ended Range requests (mpv's default) and only serves bounded chunks
private const val CHUNK_BYTES = "10485760"

// why: mpv_kmp 0.1.0 calls setlocale(4, "C"), which is LC_NUMERIC on macOS but LC_MONETARY on glibc, so mpv_create refuses to start.
private fun forceCNumericLocale() {
    com.sun.jna.NativeLibrary.getInstance("c").getFunction("setlocale").invokePointer(arrayOf<Any>(GLIBC_LC_NUMERIC, "C"))
}

/** libmpv engine. mpv_kmp keeps a process-wide singleton: create one per process. */
class MpvEngine(private val scope: CoroutineScope) : PlayerEngine {
    private val mpv: Mpv
    private val local: LocalMpvPlayer

    init {
        forceCNumericLocale()
        // why: the app draws its own controls; mpv's OSD otherwise paints its progress bar into the video on every seek
        mpv = Mpv(MpvConfig(other = mapOf("osd-level" to "0", "osd-bar" to "no", "cache" to "yes", "keep-open" to "yes", "screenshot-format" to "png", "curl-max-request-size" to CHUNK_BYTES)))
        local = LocalMpvPlayer(mpv, scope) {}
    }

    // why: setup() runs mpv_initialize and starts the event loop (rememberMpvPlayer does it for you); without it the render context fails and mpv's event queue fills. Lazy, so a host without libmpv fails only on playback.
    internal val renderer = MpvRenderer(mpv)
    private val ready by lazy {
        check(local.setup()) { "libmpv failed to initialize" }
        renderer.ensureContext()
    }
    val player: LocalMpvPlayer get() = local.also { ready }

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
        scope.launch(Dispatchers.Default) {
            while (true) {
                delay(250)
                if (source != null) runCatching { poll() }
            }
        }
    }

    private fun prop(name: String) = ready.let { mpv.getProperty(name) }
    private fun cmd(c: String) { ready; mpv.commandString(c) }
    private fun set(name: String, value: String) { ready; mpv.setProperty(name, value) }

    override fun load(source: MediaSource) {
        synchronized(stateLock) {
            loadGeneration++
            started = false
            loadedAtNanos = System.nanoTime()
            loadedPath = null
            _state.value = EngineState(loaded = true, live = source.live, buffering = true)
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
        mpv.load(path)
    }

    private fun poll() {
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
        val stats = PlaybackStats(
            width = prop("video-params/w")?.toIntOrNull(),
            height = prop("video-params/h")?.toIntOrNull(),
            videoCodec = prop("video-codec"),
            audioCodec = prop("audio-codec-name"),
            fps = prop("estimated-vf-fps")?.toDoubleOrNull(),
            droppedFrames = prop("frame-drop-count")?.toLongOrNull(),
            bufferMillis = secs("demuxer-cache-duration"),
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
            bufferedMillis = secs("demuxer-cache-duration") ?: 0,
            playing = prop("pause") == "no" && !eof,
            // why: paused-for-cache stays "no" while mpv opens the file and while it seeks, which is most of the wait on a remote stream
            buffering = prop("paused-for-cache") == "yes" || prop("seeking") == "yes" ||
                (prop("pause") == "no" && prop("core-idle") == "yes" && !eof),
            ended = eof && !src.live,
            speed = prop("speed")?.toFloatOrNull() ?: 1f,
            volume = (prop("volume")?.toFloatOrNull() ?: 100f) / 100f,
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
        mpv.stop()
    }
    override fun seekTo(millis: Long) {
        trace("seek to ${millis}ms from ${_state.value.positionMillis}ms")
        cmd("seek ${millis / 1000.0} absolute")
        synchronized(stateLock) { _state.value = _state.value.copy(buffering = true, positionMillis = millis) }
    }
    override fun seekToLiveEdge() = cmd("seek 100 absolute-percent")
    override fun setSpeed(speed: Float) = set("speed", speed.toString())
    override fun setVolume(volume: Float) = set("volume", (volume * 100).toString())
    override fun setMuted(muted: Boolean) = set("mute", if (muted) "yes" else "no")
    override fun setMaxHeight(height: Int?) {
        maxHeight = height
        applyCap(parseTracks(::prop))
    }
    override fun selectAudio(trackId: String) = set("aid", trackId)
    override fun selectSubtitle(trackId: String?) = set("sid", trackId ?: "no")
    override fun frameStep(forward: Boolean) = cmd(if (forward) "frame-step" else "frame-back-step")
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {}
    override fun release() {
        renderer.release()
        local.close()
    }

    suspend fun screenshot(file: File): Boolean = withContext(Dispatchers.IO) {
        cmd("screenshot-to-file ${quoted(file.path)} video")
        repeat(12) { if (file.exists()) return@withContext true; delay(250) }
        file.exists()
    }
}

private fun trace(message: String) = System.err.println("(tyba.player) $message")
