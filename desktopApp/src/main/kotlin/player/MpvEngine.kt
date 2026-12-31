package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.desktop.SessionMediaBridge
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.explicitRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requestHeadersFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlaybackStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.audioFilters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.net.Proxy
import kotlin.math.roundToInt

// why: the file is no longer served, and an empty http-proxy would send mpv out directly
private const val NOBODY = "http://127.0.0.1:1"

/** libmpv engine. mpv_kmp keeps a process-wide singleton: create one per process. */
class MpvEngine internal constructor(
    private val scope: CoroutineScope,
    private val port: MpvPort,
    autoPoll: Boolean,
    private val fetch: (String, Map<String, String>, RelayProxy?) -> String? = { _, _, _ -> null },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nanoTime: () -> Long = System::nanoTime,
    private val proxy: () -> String? = { null },
    private val bridgeFactory: ((Map<String, String>, RelayProxy?) -> SessionMediaBridge)? = null,
    private val localFetch: (String) -> String? = { url -> fetchText(url, emptyMap(), DIRECT_CLIENT) },
) : PlayerEngine {
    /** The engine on libmpv: playlists come through [network] or the stream's relay, and mpv's own connections go through [proxy] when it is set. */
    constructor(scope: CoroutineScope, network: AppNetwork, proxy: () -> String?) : this(
        scope,
        LibMpvPort(scope),
        true,
        fetch = { url, headers, relay -> fetchText(url, headers, network.okHttp(relay)) },
        proxy = proxy,
        bridgeFactory = { headers, relay ->
            SessionMediaBridge(network.okHttp(relay), { hop -> requestHeadersFor(hop, headers) })
        },
    )

    internal val renderer get() = (port as LibMpvPort).renderer

    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 8)
    override val events = _events.asSharedFlow()
    override val subtitleFormats = setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS)

    @Volatile private var source: MediaSource? = null
    private val bridgeLock = Any()

    @Volatile private var subtitleOrigins = emptyMap<String, String>()

    @Volatile private var mediaBridge: SessionMediaBridge? = null

    /** The subtitles added to the loaded source since its load, and the ones of them that mpv has yet to be told of; changed under [stateLock]. */
    @Volatile private var addedSubtitles = emptyList<Subtitle>()

    @Volatile private var unsentSubtitles = emptyList<String>()

    /** The added ones whose file was written anew since mpv read it. */
    @Volatile private var staleSubtitles = emptySet<String>()

    /** The tracks that were in use when the file was opened again, until they are there to be picked. */
    @Volatile private var keptSubtitle: MpvTrack? = null

    @Volatile private var keptAudio: String? = null

    @Volatile private var maxHeight: Int? = null
    private var loggedTracks: String? = null

    // why: mpv lists only the HLS variant it opened, so the sizes on offer come from the master playlist and a size change reopens the stream
    @Volatile private var variants: List<HlsVariant> = emptyList()

    @Volatile private var hlsRate = "max"

    // why: the master of a video on demand, opened through its media playlists (hlsOpenPath); null for live, where the reopen-back logic needs the master
    @Volatile private var vodMaster: String? = null

    @Volatile private var endedEmitted = false

    @Volatile private var capApplied = false

    @Volatile private var skipSilence = false

    @Volatile private var normalize = false

    @Volatile private var hasVideo = true

    @Volatile private var baseVolume = 1f

    @Volatile private var volumeBoost = 1f

    @Volatile private var videoScaleMode = VideoScaleMode.FIT

    @Volatile private var subtitleDelayMillis = 0L

    @Volatile private var subtitleAppearance = SubtitleAppearance()

    // why: poll runs off the main thread; a poll that began before load() must not publish the previous file's position over the new one
    private val stateLock = Any()

    @Volatile private var loadGeneration = 0

    @Volatile private var started = false

    // why: a load keeps the previous picture on screen until mpv decodes the new file's first frame; its video parameters appear with that frame
    @Volatile private var rendered = false

    @Volatile private var loadedAtNanos = 0L

    // why: mpv handles loadfile on its own thread, so for a moment after load() it still reports the previous file
    @Volatile private var loadedPath: String? = null

    @Volatile private var failedLoadReported = false

    @Volatile private var liveReopened = false

    // why: a reopen keeps the path, so the playlist entry id is what tells the new file from the old one
    @Volatile private var staleEntry: String? = null

    @Volatile private var pendingMillis = 0L

    // why: FFmpeg refuses seeks in a live HLS playlist (#25), so a seek outside mpv's cache reopens the stream that many segments back from the edge.
    // The timeline is anchored at load: 0 is the oldest segment then, and the window slides forward with the clock.
    @Volatile private var window: HlsWindow? = null

    @Volatile private var anchorNanos = 0L

    @Volatile private var openBack = DEFAULT_LIVE_BACK

    @Volatile private var openElapsedMillis = 0L

    // why: a poll already running must finish before mpv is closed under it
    private val pollLock = Any()

    @Volatile private var released = false

    private val pollJob: Job? = if (autoPoll) {
        scope.launch(defaultDispatcher) {
            while (true) {
                delay(250)
                synchronized(pollLock) {
                    if (!released && source != null) {
                        val _ = runCatching { poll() }
                    }
                }
            }
        }
    } else {
        null
    }

    private fun prop(name: String) = port.get(name)
    private fun cmd(c: String) = port.command(c)
    private fun set(name: String, value: String) = port.set(name, value)

    override fun load(source: MediaSource) {
        closeMediaBridge()
        synchronized(stateLock) {
            loadGeneration++
            started = false
            rendered = false
            loadedAtNanos = nanoTime()
            loadedPath = null
            failedLoadReported = false
            liveReopened = false
            pendingMillis = if (source.live) 0 else source.startMillis
            window = null
            anchorNanos = nanoTime()
            openBack = DEFAULT_LIVE_BACK
            openElapsedMillis = 0
            addedSubtitles = emptyList()
            unsentSubtitles = emptyList()
            staleSubtitles = emptySet()
            keptSubtitle = null
            keptAudio = null
            _state.value = EngineState(
                loaded = true,
                live = source.live,
                buffering = true,
                volume = volumeOf(),
                muted = prop("mute") == "yes",
                videoScaleMode = videoScaleMode,
                volumeBoost = volumeBoost,
                subtitleDelayMillis = subtitleDelayMillis,
            )
        }
        trace("load start=${source.startMillis}ms live=${source.live} kind=${source.kind} separateAudio=${source.audioUrl != null}")
        this.source = source
        maxHeight = source.maxHeight
        endedEmitted = false
        capApplied = false
        loggedTracks = null
        hasVideo = !source.audioOnly
        applyFilters()
        applyVideoScale()
        applySubtitleAppearance()
        set("sub-delay", (subtitleDelayMillis / 1000.0).toString())
        val headers = source.headers
        val sessionBridge = if (headers is ExtensionRequestHeaders || needsBridge(source)) {
            bridgeFactory?.let { create ->
                create(headers, source.relay).also { mediaBridge = it }
            }
        } else {
            null
        }
        fun route(url: String): String {
            if (sessionBridge == null || !isWebUrl(url)) return url
            return try {
                sessionBridge.url(url)
            } catch (error: IllegalArgumentException) {
                sessionBridge.close()
                throw error
            }
        }
        val routedUrl = route(source.url)
        val routedAudio = source.audioUrl?.let(::route)
        val routedSubtitles = source.subtitles.map { it.copy(url = route(it.url)) }
        subtitleOrigins = routedSubtitles.indices.associate { routedSubtitles[it].url to source.subtitles[it].url }
        // why: mpv forwards static http-header-fields across redirects/segments; bridge mode keeps all headers inside the bridge
        val mpvHeaders = if (sessionBridge == null) explicitRequestHeaders(source.headers) else emptyMap()
        val (ua, others) = headerArgs(mpvHeaders)
        // why: mpv opens the entries of the playlists it reads itself (PLS and others the bridge does not rewrite), so the bridge is its proxy too
        // The app's file server is one for the same reason
        set("http-proxy", sessionBridge?.origin ?: source.servedBy?.let { it.origin ?: NOBODY } ?: source.relay?.url ?: proxy().orEmpty())
        set("user-agent", ua ?: "")
        cmd("change-list http-header-fields clr \"\"")
        others.forEach { cmd("change-list http-header-fields append ${quoted(it)}") }
        // why: a server the app runs may take long to send a byte of a file that is still arriving
        set("network-timeout", if (source.servedBy == null) "20" else "60")
        set("alang", source.audioLanguage ?: "")
        set("sid", "no")
        set("vid", if (source.audioOnly) "no" else "auto")
        synchronized(stateLock) { unsentSubtitles = subtitleOrigins.keys.toList() + addedSubtitles.map(::addressOf) }
        // why: mpv refuses an empty start and keeps the one of the load before (#1659)
        set("start", if (source.startMillis > 0 && !source.live) "+${source.startMillis / 1000.0}" else "none")
        set("demuxer-lavf-o", demuxerOptions())
        val audioUrl = routedAudio
        val path = if (audioUrl != null) edlOf(routedUrl, audioUrl) else routedUrl
        staleEntry = prop("playlist/0/id")
        variants = emptyList()
        hlsRate = "max"
        vodMaster = null
        if (source.kind != StreamKind.HLS || source.audioUrl != null) {
            set("hls-bitrate", hlsRate)
            loadedPath = path
            port.load(path)
            return
        }
        val generation = loadGeneration
        scope.launch(io) {
            val master = runCatching {
                if (sessionBridge != null) localFetch(routedUrl) else fetch(source.url, mpvHeaders, source.relay)
            }.getOrNull()
            synchronized(stateLock) {
                if (generation != loadGeneration) return@launch
                if (!source.audioOnly) variants = master?.let(::hlsVariantsOf).orEmpty()
                hlsRate = hlsRateOf(variants, maxHeight)
                trace("hls variants ${variants.joinToString { "${it.height}p@${it.bandwidth}" }.ifEmpty { "none" }} open $hlsRate")
                set("hls-bitrate", hlsRate)
                val media = master?.takeIf { !source.live }?.let { hlsOpenPath(it, routedUrl, hlsRate, source.audioLanguage, source.audioOnly, ::allowedMediaUrl) }
                if (media != null) vodMaster = master
                val open = media ?: path
                // why: the failed-load grace starts when mpv gets the file, not before a slow master fetch
                loadedAtNanos = nanoTime()
                loadedPath = open
                port.load(open)
            }
            if (rewindable(source)) {
                val w = runCatching {
                    hlsWindowOf(routedUrl) { hop ->
                        if (hop == routedUrl) {
                            master
                        } else if (sessionBridge != null) {
                            localFetch(hop)
                        } else {
                            fetch(hop, mpvHeaders, source.relay)
                        }
                    }
                }.getOrNull()
                trace("live window ${w?.let { "${it.segments} x ${it.segmentMillis}ms" } ?: "unknown"}")
                if (this@MpvEngine.source === source) window = w
            }
        }
    }

    // why: a file the app serves is plain http from its own server, which is mpv's proxy and refuses every other address
    private fun needsBridge(source: MediaSource) = !port.opensHttps && source.servedBy == null &&
        (listOfNotNull(source.url, source.audioUrl) + source.subtitles.map { it.url }).any(::isWebUrl)

    /** Where mpv finds [added], a subtitle that came after the load. */
    private fun addressOf(added: Subtitle): String {
        val bridge = mediaBridge?.takeIf { isWebUrl(added.url) } ?: return added.url
        // why: an address the bridge cannot read, or a bridge that just closed, costs this subtitle and not the poll that sends it
        return runCatching { bridge.url(added.url) }.getOrDefault(added.url)
    }

    private fun allowedMediaUrl(url: String): Boolean = mediaBridge?.owns(url) ?: isWebUrl(url)

    private fun closeMediaBridge() {
        val old = synchronized(bridgeLock) {
            val current = mediaBridge
            mediaBridge = null
            current
        }
        old?.close()
    }

    private fun rewindable(src: MediaSource) = src.live && src.kind == StreamKind.HLS && src.audioUrl == null
    private fun elapsedMillis() = (nanoTime() - anchorNanos) / 1_000_000

    /** Timeline position of `time-pos` 0 in the current open. */
    private fun openAt(): Long = window?.let { it.millis + openElapsedMillis - openBack * it.segmentMillis } ?: 0
    private fun liveEdge(w: HlsWindow) = w.millis + elapsedMillis()

    // why: two segments of margin, the oldest one may leave the playlist between a seek and the reopen
    private fun liveStart(w: HlsWindow) = elapsedMillis() + 2 * w.segmentMillis

    private fun reopen(back: Int, target: Long) {
        trace("live reopen $back segments back for ${target}ms")
        restart(target) {
            openBack = back
            openElapsedMillis = elapsedMillis()
            set("demuxer-lavf-o", demuxerOptions(back))
        }
    }

    /** Opens the loaded file again with the playhead at [target]; [prepare] sets what the new open needs. */
    private fun restart(target: Long, prepare: () -> Unit) {
        val path = loadedPath ?: return
        synchronized(stateLock) {
            loadGeneration++
            started = false
            loadedAtNanos = nanoTime()
            pendingMillis = target
            staleEntry = prop("playlist/0/id")
            _state.value = _state.value.copy(started = false, buffering = true, positionMillis = target)
            // why: a file opened again has none of the subtitles added to it before
            unsentSubtitles = subtitleOrigins.keys.toList() + addedSubtitles.map(::addressOf)
            staleSubtitles = emptySet()
            keepTracks()
            prepare()
        }
        port.load(path)
    }

    // why: the added subtitles are not there when the file opens, so mpv picks its tracks anew and would not find the ones in use
    private fun keepTracks() {
        val tracks = parseTracks(::prop)
        val sid = prop("sid")
        keptSubtitle = tracks.firstOrNull { it.type == "sub" && it.id == sid } ?: keptSubtitle
        keptAudio = prop("aid")?.takeIf { aid -> tracks.any { it.type == "audio" && it.id == aid } } ?: keptAudio
        set("sid", "no")
    }

    private fun pickKeptTracks(tracks: List<MpvTrack>, generation: Int) = synchronized(stateLock) {
        if (generation != loadGeneration) return@synchronized
        keptSubtitle?.let { kept ->
            val found = tracks.firstOrNull { it.type == "sub" && it.externalFilename == kept.externalFilename && (kept.externalFilename != null || it.id == kept.id) }
            if (found != null) {
                set("sid", found.id)
                keptSubtitle = null
            }
        }
        keptAudio?.let { kept ->
            if (tracks.any { it.type == "audio" && it.id == kept }) {
                set("aid", kept)
                keptAudio = null
            }
        }
    }

    private fun reopenAtSize() {
        val src = source ?: return
        val w = window
        val at = _state.value.positionMillis
        when {
            w != null && rewindable(src) -> reopen(((liveEdge(w) - at + w.segmentMillis - 1) / w.segmentMillis).toInt().coerceIn(DEFAULT_LIVE_BACK, w.segments - 1), at)
            src.live -> restart(at) {}
            else -> restart(at) { set("start", "+${at / 1000.0}") }
        }
    }

    // why: a failed loadfile leaves mpv idle with no path, so without this the engine would show buffering forever
    private fun reportFailedLoad(generation: Int) {
        if (loadedPath == null || prop("idle-active") != "yes" || nanoTime() - loadedAtNanos <= LOAD_FAIL_GRACE_NANOS) return
        synchronized(stateLock) {
            if (generation != loadGeneration || failedLoadReported) return
            failedLoadReported = true
            _state.value = _state.value.copy(buffering = false, playing = false, error = "mpv could not open the stream")
        }
    }

    internal fun poll() {
        val generation = loadGeneration
        val src = source ?: return
        if (prop("path") != loadedPath) {
            reportFailedLoad(generation)
            return
        }
        if (staleEntry != null && prop("playlist/0/id") == staleEntry) return
        val tracks = parseTracks(::prop)
        if (!capApplied && tracks.any { it.type == "video" || it.type == "audio" }) {
            capApplied = true
            hasVideo = !src.audioOnly && tracks.any { it.type == "video" }
            applyFilters()
            src.maxAudioBitsPerSecond?.let { cap -> pickAudioTrack(tracks, src.audioLanguage, cap)?.let { set("aid", it) } }
            applyCap(tracks)
        }
        if (unsentSubtitles.isNotEmpty() && tracks.isNotEmpty()) sendSubtitles(generation)
        if (keptSubtitle != null || keptAudio != null) pickKeptTracks(tracks, generation)
        val trackKey = tracks.filter { it.type == "video" || it.type == "audio" }.joinToString { it.id + it.type + it.height }
        if (trackKey != loggedTracks) {
            loggedTracks = trackKey
            tracks.forEachIndexed { i, t ->
                if (t.type == "video" || t.type == "audio") {
                    trace(
                        "track ${t.type} id=${t.id} h=${t.height} w=${prop("track-list/$i/demux-w")} bps=${t.bitsPerSecond} " +
                            "codec=${prop("track-list/$i/codec")} lang=${t.lang}" +
                            // why: a file served by the app can be from a Telegram channel or a torrent, whose names stay out of logs (docs/telegram.md, ADR 0028)
                            if (src.servedBy == null) " title=${t.title}" else "",
                    )
                }
            }
        }
        val rawPos = secs("time-pos")
        val w = window.takeIf { src.live }
        val openAt = if (src.live) openAt() else 0
        val posMs = openAt + (rawPos ?: 0L)
        // why: mpv reports pause=no from the moment a file is asked to play; core-idle=no is when frames actually advance
        val seeking = prop("seeking") == "yes"
        val running = rawPos != null && prop("core-idle") == "no" && !seeking
        val pausedForCache = prop("paused-for-cache") == "yes"
        val prepared = rawPos != null && !seeking && !pausedForCache
        val durMs = secs("duration")
        val eof = prop("eof-reached") == "yes"
        val duration = when {
            w != null -> liveEdge(w)
            src.live -> maxOf(openAt + (durMs ?: 0), posMs)
            else -> durMs
        }
        fun tracksOf(type: String) = tracks.filter { it.type == type }
        fun sub(t: MpvTrack) = src.subtitles.firstOrNull { it.url == (subtitleOrigins[t.externalFilename] ?: t.externalFilename) }
            ?: addedSubtitles.firstOrNull { addressOf(it) == t.externalFilename }

        // why: mpv titles an external subtitle after its URL's file name ("timedtext?v=…"), so only the source's label counts
        fun label(t: MpvTrack) = if (t.externalFilename == null) t.title else sub(t)?.label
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
                trace("started after ${(nanoTime() - loadedAtNanos) / 1_000_000}ms at ${posMs}ms")
            }
            if (!rendered && stats.width != null) {
                rendered = true
                val hwdec = prop("hwdec-current") ?: "no"
                // why: MpvRenderer asks libmpv for a software render context, so every frame is drawn by the CPU into a Skia bitmap
                Diagnostics.fact("mpv video", "hwdec=$hwdec, frames drawn by the CPU (libmpv software render)")
                Diagnostics.mark("first frame ${stats.width}x${stats.height} ${stats.videoCodec.orEmpty()} hwdec=$hwdec")
            }
            val position = if (started || prepared) posMs else pendingMillis
            _state.value = EngineState(
                loaded = true,
                started = started,
                rendered = rendered,
                positionMillis = position,
                durationMillis = duration,
                // why: demuxer-cache-duration is seconds cached ahead of the playhead, not an absolute position
                bufferedMillis = position + (cacheAhead ?: 0),
                playing = prop("pause") == "no" && !eof,
                // why: paused-for-cache stays "no" while mpv opens the file and while it seeks, which is most of the wait on a remote stream
                buffering = pausedForCache || seeking ||
                    (prop("pause") == "no" && prop("core-idle") == "yes" && !eof),
                ended = eof && !src.live,
                speed = prop("speed")?.toFloatOrNull() ?: 1f,
                volume = volumeOf(),
                muted = prop("mute") == "yes",
                live = src.live,
                seekableStartMillis = w?.let { liveStart(it) } ?: 0,
                // why: the default open already sits DEFAULT_LIVE_BACK segments behind the playlist's last one
                atLiveEdge = src.live && (duration ?: 0) - posMs < LIVE_EDGE_MILLIS + (w?.let { DEFAULT_LIVE_BACK * it.segmentMillis } ?: 0),
                videoHeights = (variants.mapNotNull { it.height }.ifEmpty { v.mapNotNull { it.height } }).distinct().sortedDescending(),
                audioTracks = tracksOf("audio").map { Track(it.id, it.title, it.lang) },
                selectedAudio = prop("aid")?.takeIf { it != "no" },
                subtitleTracks = inSourceOrder(tracksOf("sub"), subtitleOrigins.keys.toList() + addedSubtitles.map(::addressOf)).map { Track(it.id, label(it), if (it.externalFilename == null) it.lang else sub(it)?.language ?: it.lang) },
                selectedSubtitle = prop("sid")?.takeIf { it != "no" },
                stats = stats,
                videoScaleMode = videoScaleMode,
                volumeBoost = volumeBoost,
                subtitleDelayMillis = subtitleDelayMillis,
                prepared = prepared,
            )
        }
        // why: a live stream has no end, so EOF means the connection dropped; reopen once per load instead of freezing
        if (src.live && eof && !liveReopened) {
            liveReopened = true
            restart(posMs) {}
            return
        }
        if (!eof) endedEmitted = false // a seek back from the end (loop) arms Ended again
        if (eof && !src.live && !endedEmitted) {
            endedEmitted = true
            _events.tryEmit(EngineEvent.Ended)
        }
    }

    /** Hands mpv the subtitles added since the load of [generation], whose file it has open: it refuses them before. */
    private fun sendSubtitles(generation: Int) = synchronized(stateLock) {
        // why: under the lock, so a load that begins meanwhile opens its file after this and not before
        if (generation != loadGeneration) return@synchronized
        // why: mpv loads what sub-files lists before it plays the file, so one server that never answers would hold the video; and without
        // "async" the command waits for the subtitle, with the lock held
        unsentSubtitles.forEach { cmd("async sub-add ${quoted(it)} auto") }
        unsentSubtitles = emptyList()
    }

    override fun addSubtitles(track: Subtitle, lines: List<TranscriptCue>) = synchronized(stateLock) {
        if (source == null) return@synchronized
        addedSubtitles += track
        unsentSubtitles += addressOf(track)
    }

    override fun updateSubtitles(track: Subtitle, lines: List<TranscriptCue>) = synchronized(stateLock) {
        val address = addressOf(track)
        // why: mpv reads the file only when it is told of the track
        if (track !in addedSubtitles || address in unsentSubtitles) return@synchronized
        staleSubtitles += address
        prop("sid")?.let(::reloadStale)
    }

    // why: mpv shows a subtitle that it reads again, so it reads one that is not in use only once it is picked
    private fun reloadStale(trackId: String) {
        if (staleSubtitles.isEmpty()) return
        val address = parseTracks(::prop).firstOrNull { it.type == "sub" && it.id == trackId }?.externalFilename ?: return
        if (address !in staleSubtitles) return
        staleSubtitles -= address
        cmd("async sub-reload $trackId")
    }

    private fun secs(name: String): Long? = prop(name)?.toDoubleOrNull()?.let { (it * 1000).toLong() }

    // shortcut: mpv has no ABR, so "Auto" pins the tallest video track or HLS variant; upgrade if adaptive switching is needed.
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
            rendered = false
            source = null
            loadedPath = null
            _state.value = EngineState()
        }
        closeMediaBridge()
        port.stop()
    }
    override fun seekTo(millis: Long) {
        trace("seek to ${millis}ms from ${_state.value.positionMillis}ms")
        val src = source
        val w = window
        if (src != null && w != null && rewindable(src)) return seekLive(w, millis)
        cmd("seek ${millis / 1000.0} absolute")
        // why: the next poll may be 250 ms away, and Play before it would take the item for ended and start it over
        synchronized(stateLock) { _state.value = _state.value.copy(buffering = true, positionMillis = millis, ended = false) }
    }
    private fun seekLive(w: HlsWindow, millis: Long) {
        val edge = liveEdge(w)
        val target = millis.coerceIn(liveStart(w), edge)
        val openAt = openAt()
        val cached = cachedRangeOf(prop("demuxer-cache-state"))
        val inCache = cached != null && (target - openAt) / 1000.0 in cached
        if (inCache) {
            cmd("seek ${(target - openAt) / 1000.0} absolute")
            synchronized(stateLock) { _state.value = _state.value.copy(buffering = true, positionMillis = target) }
        } else {
            val back = ((edge - target + w.segmentMillis - 1) / w.segmentMillis).toInt().coerceIn(DEFAULT_LIVE_BACK, w.segments - 1)
            reopen(back, target)
        }
    }

    override fun seekToLiveEdge() {
        val src = source
        val w = window
        if (src == null || w == null || !rewindable(src)) return cmd("seek 100 absolute-percent")
        if (_state.value.atLiveEdge) return
        reopen(DEFAULT_LIVE_BACK, liveEdge(w) - DEFAULT_LIVE_BACK * w.segmentMillis)
    }
    override fun setSpeed(speed: Float) = set("speed", speed.toString())

    // why: publish at once, the next poll may be 250 ms away and the UI reads the state right after the call
    override fun setVolume(volume: Float) {
        synchronized(pollLock) {
            baseVolume = volume.coerceIn(0f, 1f)
            applyVolume()
            set("mute", "no")
            synchronized(stateLock) { _state.value = _state.value.copy(volume = baseVolume, muted = false) }
        }
    }
    override fun setMuted(muted: Boolean) {
        set("mute", if (muted) "yes" else "no")
        synchronized(stateLock) { _state.value = _state.value.copy(muted = muted) }
    }
    private fun applyVolume() {
        val pct = ((baseVolume * volumeBoost * 100f).coerceIn(0f, 200f) * 10f).roundToInt() / 10f
        set("volume", pct.toString())
    }
    private fun volumeOf(): Float {
        val raw = prop("volume")?.toFloatOrNull() ?: 100f
        return (raw / (100f * volumeBoost.coerceAtLeast(1f))).coerceIn(0f, 1f)
    }
    override fun setSkipSilence(enabled: Boolean) {
        skipSilence = enabled
        applyFilters()
    }
    override fun setNormalizeVolume(enabled: Boolean) {
        normalize = enabled
        applyFilters()
    }
    private fun applyFilters() = set("af", audioFilters(skipSilence, normalize, hasVideo))

    override fun setVideoScaleMode(mode: VideoScaleMode) {
        videoScaleMode = mode
        applyVideoScale()
        synchronized(stateLock) { _state.value = _state.value.copy(videoScaleMode = mode) }
    }

    private fun applyVideoScale() {
        when (videoScaleMode) {
            VideoScaleMode.FIT -> {
                set("keepaspect", "yes")
                set("panscan", "0.0")
            }

            VideoScaleMode.CROP -> {
                set("keepaspect", "yes")
                set("panscan", "1.0")
            }

            VideoScaleMode.STRETCH -> {
                set("keepaspect", "no")
                set("panscan", "0.0")
            }
        }
    }

    override fun setVolumeBoost(boost: Float) {
        synchronized(pollLock) {
            volumeBoost = boost.coerceIn(1f, 2f)
            applyVolume()
            synchronized(stateLock) { _state.value = _state.value.copy(volumeBoost = volumeBoost) }
        }
    }

    override fun setSubtitleDelay(delayMillis: Long) {
        subtitleDelayMillis = delayMillis.coerceIn(subtitleDelayRange.first, subtitleDelayRange.last)
        set("sub-delay", (subtitleDelayMillis / 1000.0).toString())
        synchronized(stateLock) { _state.value = _state.value.copy(subtitleDelayMillis = subtitleDelayMillis) }
    }

    override fun setSubtitleAppearance(appearance: SubtitleAppearance) {
        subtitleAppearance = appearance
        applySubtitleAppearance()
    }

    private fun applySubtitleAppearance() {
        set("sub-scale", subtitleAppearance.scale.coerceIn(0.5f, 2f).toString())
        val alphaByte = (subtitleAppearance.backgroundAlpha.coerceIn(0f, 1f) * 255f).roundToInt()
        val hex = alphaByte.toString(16).uppercase().padStart(2, '0')
        set("sub-back-color", "#${hex}000000")
    }

    override fun setMaxHeight(height: Int?) {
        maxHeight = height
        if (variants.isEmpty()) return applyCap(parseTracks(::prop))
        val rate = hlsRateOf(variants, height)
        if (rate == hlsRate) return
        hlsRate = rate
        trace("hls reopen at $rate for max ${height}p")
        set("hls-bitrate", rate)
        val src = source
        vodMaster?.let { m -> if (src != null) hlsOpenPath(m, src.url, rate, src.audioLanguage, src.audioOnly, ::allowedMediaUrl)?.let { loadedPath = it } }
        reopenAtSize()
    }
    override fun selectAudio(trackId: String) = synchronized(stateLock) {
        keptAudio = null
        set("aid", trackId)
    }
    override fun selectSubtitle(trackId: String?) = synchronized(stateLock) {
        keptSubtitle = null
        set("sid", trackId ?: "no")
        trackId?.let(::reloadStale) ?: Unit
    }
    override fun frameStep(forward: Boolean) = cmd(if (forward) "frame-step" else "frame-back-step")
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {}
    override fun release() {
        synchronized(stateLock) { loadGeneration++ }
        synchronized(pollLock) {
            released = true
            source = null
        }
        closeMediaBridge()
        pollJob?.cancel()
        port.close()
    }

    /**
     * Writes what mpv's demuxer cache holds from the keyframe before [millis] (a timeline time) up to it into [file], with no network read;
     * false when that time is not cached or there is no picture.
     */
    internal fun dumpCache(millis: Long, file: File): Boolean {
        val src = source ?: return false
        if (!hasVideo) return false
        val at = (millis - if (src.live) openAt() else 0) / 1000.0
        if (cachedRangesOf(prop("demuxer-cache-state")).none { at in it }) return false
        file.delete()
        // why: the end only has to pass the time; mpv starts the dump at the keyframe before the start, so the clip opens on a picture
        val _ = runCatching { cmd("dump-cache $at ${at + DUMP_SECONDS} ${quoted(file.path)}") }
        return file.length() > 0
    }

    suspend fun screenshot(file: File): Boolean = withContext(io) {
        cmd("screenshot-to-file ${quoted(file.path)} video")
        repeat(12) {
            if (file.exists()) return@withContext true
            delay(250)
        }
        file.exists()
    }
}

// why: FFmpeg's own default live_start_index
private const val DEFAULT_LIVE_BACK = 3
private const val LIVE_EDGE_MILLIS = 10_000L
private const val DUMP_SECONDS = 0.1

// why: mpv handles loadfile on its own thread and is idle for a moment after the call
private const val LOAD_FAIL_GRACE_NANOS = 2_000_000_000L

private val DIRECT_CLIENT: OkHttpClient by lazy {
    OkHttpClient.Builder().proxy(Proxy.NO_PROXY).followRedirects(false).build()
}

private fun trace(message: String) = System.err.println("(tyba.player) $message")
