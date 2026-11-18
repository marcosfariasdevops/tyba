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
        mpv = Mpv(MpvConfig(other = mapOf("cache" to "yes", "keep-open" to "yes", "screenshot-format" to "png", "curl-max-request-size" to CHUNK_BYTES)))
        local = LocalMpvPlayer(mpv, scope) {}
    }

    // why: setup() runs mpv_initialize and starts the event loop (rememberMpvPlayer does it for you); without it the render context fails and mpv's event queue fills. Lazy, so a host without libmpv fails only on playback.
    private val ready by lazy { check(local.setup()) { "libmpv failed to initialize" } }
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
        mpv.load(if (source.audioUrl != null) edlOf(source.url, source.audioUrl!!) else source.url)
        _state.value = EngineState(loaded = true, live = source.live, buffering = true)
    }

    private fun poll() {
        val src = source ?: return
        val tracks = parseTracks(::prop)
        if (!capApplied && tracks.any { it.type == "video" || it.type == "audio" }) {
            capApplied = true
            src.maxAudioBitsPerSecond?.let { cap -> pickAudioTrack(tracks, src.audioLanguage, cap)?.let { set("aid", it) } }
            applyCap(tracks)
        }
        val posMs = secs("time-pos") ?: 0L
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
        _state.value = EngineState(
            loaded = true,
            positionMillis = posMs,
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

    /** A new render view calls this. mpv tears the video chain down when a view frees its render context and does not rebuild it,
     *  so without this a re-created view stays black (or, paused, shows nothing until the next frame). */
    fun reviveVideo() {
        val src = source ?: return
        if (src.audioOnly || prop("time-pos") == null) return
        if (prop("video-params/h") == null) {
            val vid = prop("vid")?.takeIf { it != "no" && it != "auto" } ?: pickVideoTrack(parseTracks(::prop), maxHeight) ?: "auto"
            set("vid", "no")
            set("vid", vid)
        } else if (prop("pause") == "yes") cmd("seek 0 relative+exact")
    }

    override fun play() = set("pause", "no")
    override fun pause() = set("pause", "yes")
    override fun stop() {
        source = null
        mpv.stop()
        _state.value = EngineState()
    }
    override fun seekTo(millis: Long) {
        cmd("seek ${millis / 1000.0} absolute")
        _state.value = _state.value.copy(buffering = true, positionMillis = millis)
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
    override fun release() = local.close()

    suspend fun screenshot(file: File): Boolean = withContext(Dispatchers.IO) {
        cmd("screenshot-to-file ${quoted(file.path)} video")
        repeat(12) { if (file.exists()) return@withContext true; delay(250) }
        file.exists()
    }
}
