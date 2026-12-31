package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlaybackStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What [RoutedMpvEngine] asks of the app around it. */
public interface MpvRoute {
    /** Why [source] may not play here, in words for the user; null when it may. */
    public fun refusal(source: MediaSource): String?

    /** The proxy every connection for [source] goes through, with its login; null when there is none to be had. A new value means the last one is gone. */
    public fun proxy(source: MediaSource): String?

    /** The HLS playlist at [url], asked for on the route of [source]. Null, or an exception, when it cannot be read there. */
    public suspend fun playlist(url: String, source: MediaSource): String?
}

/**
 * A [PlayerEngine] on libmpv for a platform where mpv never connects by itself: each load takes its proxy from [route], or is refused in
 * [EngineState.error]. It follows the rules of the desktop's `MpvEngine`, without that one's session bridge.
 */
public class RoutedMpvEngine(
    private val scope: CoroutineScope,
    private val port: MpvPort,
    private val route: MpvRoute,
    pollOn: CoroutineDispatcher? = Dispatchers.Default,
    private val time: TimeSource = TimeSource.Monotonic,
) : PlayerEngine {
    /** What one [load] set up; replaced as a whole, so a poll or fetch of an older load finds it is no longer the current one. */
    private inner class Loaded(val source: MediaSource, var proxy: String) {
        // why: mpv lists only the HLS variant it opened, so the sizes on offer come from the master playlist and a size change reopens the stream
        var variants: List<HlsVariant> = emptyList()
        var hlsRate = "max"

        // why: the master of a video on demand, opened through its media playlists (hlsOpenPath); null for live, where the reopen-back logic needs the master
        var vodMaster: String? = null
        var maxHeight = source.maxHeight
        var capApplied = false
        var endedEmitted = false
        var failureReported = false
        var liveReopened = false

        /** What mpv was asked to open; null until then. */
        // why: mpv handles loadfile on its own thread, so for a moment it still reports the previous file
        var path: String? = null

        // why: a reopen keeps the path, so the playlist entry id is what tells the new file from the old one
        var staleEntry: String? = null
        var openedAt: TimeMark = time.markNow()

        // why: a load keeps the previous picture on screen until mpv decodes the new file's first frame; its video parameters appear with that frame
        var started = false
        var rendered = false
        var pendingMillis = if (source.live) 0 else source.startMillis

        // why: FFmpeg refuses seeks in a live HLS playlist (#25), so a seek outside mpv's cache reopens the stream that many segments back from the edge.
        // The timeline is anchored at load: 0 is the oldest segment then, and the window slides forward with the clock.
        var window: HlsWindow? = null
        val anchor: TimeMark = time.markNow()
        var openBack = DEFAULT_LIVE_BACK
        var openElapsedMillis = 0L

        // why: taken from the file's tracks, not from what plays: sound that goes on with the picture off (BackgroundVideo) must keep its time for it
        var picture = !source.audioOnly

        /** The subtitles of [source] and the ones added since. */
        var subtitles = source.subtitles

        /** The ones that mpv has yet to be told of for the file it opens. */
        var unsent = source.subtitles

        /** The ones whose file was written anew since mpv read it. */
        var stale = emptySet<Subtitle>()

        /** The tracks that were in use when the file was opened again, until they are there to be picked. */
        var keptSubtitle: MpvTrack? = null
        var keptAudio: String? = null

        val rewindable get() = source.live && source.kind == StreamKind.HLS && source.audioUrl == null
        val elapsedMillis get() = anchor.elapsedNow().inWholeMilliseconds

        /** Timeline position of `time-pos` 0 in the current open. */
        val openAt get() = window?.let { it.millis + openElapsedMillis - openBack * it.segmentMillis } ?: 0
        fun edge(w: HlsWindow) = w.millis + elapsedMillis

        // why: two segments of margin, the oldest one may leave the playlist between a seek and the reopen
        fun oldest(w: HlsWindow) = elapsedMillis + 2 * w.segmentMillis

        /** How many segments before the edge an open must start to play from [target]. */
        fun segmentsBack(w: HlsWindow, target: Long) = ((edge(w) - target + w.segmentMillis - 1) / w.segmentMillis).toInt().coerceIn(DEFAULT_LIVE_BACK, w.segments - 1)
    }

    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<EngineEvent> = _events.asSharedFlow()
    override val subtitleFormats: Set<SubtitleFormat> = setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS)

    // why: the main thread and the poll both read and write what follows, and a poll already running must finish before mpv is closed under it
    private val lock = newLock()
    private var loaded: Loaded? = null
    private var released = false
    private var baseVolume = 1f
    private var volumeBoost = 1f
    private var videoScaleMode = VideoScaleMode.FIT
    private var subtitleDelayMillis = 0L
    private var subtitleAppearance = SubtitleAppearance()
    private var skipSilence = false
    private var normalizeVolume = false

    private val pollJob: Job? = pollOn?.let { dispatcher ->
        scope.launch(dispatcher) {
            var pollFailed = false
            while (true) {
                delay(POLL)
                runCatchingContained(::poll).onFailure {
                    if (it.isFatal()) throw it
                    if (!pollFailed) Diagnostics.mark("mpv poll failed: ${it.message}")
                    pollFailed = true
                }
            }
        }
    }

    override fun load(source: MediaSource) {
        val proxy = proxyFor(source)
        val refusal = route.refusal(source) ?: NO_PROXY.takeIf { proxy == null }
        if (proxy == null || refusal != null) {
            stop()
            _state.update { it.copy(error = refusal) }
            return
        }
        lock.withLock {
            val l = Loaded(source, proxy).also { loaded = it }
            _state.value = EngineState(
                loaded = true,
                live = source.live,
                buffering = true,
                volume = volumeOf(),
                muted = port.get("mute") == "yes",
                videoScaleMode = videoScaleMode,
                volumeBoost = volumeBoost,
                subtitleDelayMillis = subtitleDelayMillis,
            )
            applyFilters(l)
            applyVideoScale()
            applySubtitleAppearance()
            port.set("sub-delay", (subtitleDelayMillis / 1000.0).toString())
            port.set("http-proxy", proxy)
            val (ua, others) = headerArgs(source.headers)
            port.set("user-agent", ua.orEmpty())
            port.command("change-list http-header-fields clr \"\"")
            others.forEach { port.command("change-list http-header-fields append ${quoted(it)}") }
            // why: a server the app runs may take long to send a byte of a file that is still arriving
            port.set("network-timeout", if (source.servedBy == null) "$NETWORK_TIMEOUT_SECONDS" else "$SERVED_TIMEOUT_SECONDS")
            port.set("alang", source.audioLanguage.orEmpty())
            port.set("sid", "no")
            port.set("vid", if (source.audioOnly) "no" else "auto")
            // why: mpv refuses an empty value here and would start this file where the last one did
            port.set("start", if (l.pendingMillis > 0) "+${l.pendingMillis / 1000.0}" else "none")
            port.set("demuxer-lavf-o", demuxerOptions())
            val url = playable(source.url)
            val path = source.audioUrl?.let { edlOf(url, playable(it)) } ?: url
            if (source.kind == StreamKind.HLS && source.audioUrl == null) {
                // why: a file at its end pauses mpv again when play() comes, and this one would then open paused
                port.stop()
                scope.launch { openHls(l, path) }
            } else {
                open(l, path)
            }
        }
    }

    /** Hands mpv the file of [l]; called with the lock held. */
    private fun open(l: Loaded, path: String) {
        port.set("hls-bitrate", l.hlsRate)
        l.staleEntry = port.get("playlist/0/id")
        // why: the failed-load grace starts when mpv gets the file, not before a slow master fetch
        l.openedAt = time.markNow()
        l.path = path
        port.load(path)
    }

    private suspend fun openHls(l: Loaded, path: String) {
        val source = l.source
        val master = playlistOf(source.url, source)
        lock.withLock {
            if (loaded !== l) return@withLock
            if (!source.audioOnly) l.variants = master?.let(::hlsVariantsOf).orEmpty()
            l.hlsRate = hlsRateOf(l.variants, l.maxHeight)
            if (!source.live) l.vodMaster = master
            open(l, variantPath(l) ?: path)
        }
        if (!l.rewindable) return
        val window = hlsWindowOf(source.url) { if (it == source.url) master else playlistOf(it, source) }
        lock.withLock { l.window = window }
    }

    private suspend fun playlistOf(url: String, source: MediaSource): String? = runCatchingExceptions { route.playlist(url, source) }.getOrNull()

    private fun variantPath(l: Loaded): String? = l.vodMaster?.let { hlsOpenPath(manifestWithoutTls(it), playable(l.source.url), l.hlsRate, l.source.audioLanguage, l.source.audioOnly) }

    // why: an empty http-proxy sends mpv out directly, so nothing plays without one
    private fun proxyFor(source: MediaSource): String? = runCatchingExceptions { route.proxy(source) }.getOrNull()?.ifBlank { null }

    /** Opens the file of [l] again with the playhead at [target]; [prepare] sets what the new open needs. */
    private fun restart(l: Loaded, target: Long, prepare: () -> Unit = {}) {
        val path = l.path ?: return
        l.started = false
        l.pendingMillis = target
        // why: a file opened again has none of the subtitles added to it before
        l.unsent = l.subtitles
        l.stale = emptySet()
        keepTracks(l)
        _state.update { it.copy(started = false, buffering = true, positionMillis = target) }
        prepare()
        open(l, path)
    }

    // why: the added subtitles are not there when the file opens, so mpv picks its tracks anew and would not find the ones in use
    private fun keepTracks(l: Loaded) {
        val tracks = parseTracks(port::get)
        val sid = port.get("sid")
        l.keptSubtitle = tracks.firstOrNull { it.type == "sub" && it.id == sid } ?: l.keptSubtitle
        l.keptAudio = port.get("aid")?.takeIf { aid -> tracks.any { it.type == "audio" && it.id == aid } } ?: l.keptAudio
        port.set("sid", "no")
    }

    private fun pickKeptTracks(l: Loaded, tracks: List<MpvTrack>) {
        l.keptSubtitle?.let { kept ->
            val found = tracks.firstOrNull { it.type == "sub" && it.externalFilename == kept.externalFilename && (kept.externalFilename != null || it.id == kept.id) }
            if (found != null) {
                port.set("sid", found.id)
                l.keptSubtitle = null
            }
        }
        l.keptAudio?.let { kept ->
            if (tracks.any { it.type == "audio" && it.id == kept }) {
                port.set("aid", kept)
                l.keptAudio = null
            }
        }
    }

    private fun reopenLive(l: Loaded, back: Int, target: Long) = restart(l, target) {
        l.openBack = back
        l.openElapsedMillis = l.elapsedMillis
        port.set("demuxer-lavf-o", demuxerOptions(back))
    }

    /** Opens the file of [l] again where it is. */
    private fun reopenInPlace(l: Loaded) {
        val w = l.window
        val at = _state.value.positionMillis
        when {
            w != null && l.rewindable -> reopenLive(l, l.segmentsBack(w, at), at)
            l.source.live -> restart(l, at)
            else -> restart(l, at) { port.set("start", "+${at / 1000.0}") }
        }
    }

    // why: a failed loadfile leaves mpv idle with no path, so without this the engine would show buffering forever
    private fun reportFailedLoad(l: Loaded) {
        if (l.path == null || l.failureReported || port.get("idle-active") != "yes" || l.openedAt.elapsedNow() <= LOAD_FAIL_GRACE) return
        l.failureReported = true
        _state.update { it.copy(buffering = false, playing = false, error = "mpv could not open the stream") }
    }

    /** Publishes what mpv is doing; the engine calls it four times a second, tests by themselves. */
    internal fun poll(): Unit = lock.withLock {
        val l = loaded
        if (!released && l != null) follow(l)
    }

    private fun follow(l: Loaded) {
        // why: iOS takes the proxy's socket from a suspended app, and the next proxy has another address and login
        val proxy = proxyFor(l.source)
        if (l.path != null && proxy != null && proxy != l.proxy) {
            l.proxy = proxy
            port.set("http-proxy", proxy)
            if (!isLocal(l.source.url)) return reopenInPlace(l)
        }
        if (port.get("path") != l.path) return reportFailedLoad(l)
        if (l.staleEntry != null && port.get("playlist/0/id") == l.staleEntry) return
        val tracks = parseTracks(port::get)
        if (!l.capApplied && tracks.any { it.type == "video" || it.type == "audio" }) {
            l.capApplied = true
            l.picture = !l.source.audioOnly && tracks.any { it.type == "video" }
            applyFilters(l)
            l.source.maxAudioBitsPerSecond?.let { cap -> pickAudioTrack(tracks, l.source.audioLanguage, cap)?.let { port.set("aid", it) } }
            applyCap(l, tracks)
        }
        // why: mpv takes a track only for a file it has open. It loads what sub-files lists before it plays the file, so one server that never
        // answers would hold the video; and without "async" the command waits for the subtitle, with the lock held
        if (l.unsent.isNotEmpty() && tracks.isNotEmpty()) {
            l.unsent.forEach { port.command("async sub-add ${quoted(playable(it.url))} auto") }
            l.unsent = emptyList()
        }
        pickKeptTracks(l, tracks)
        val eof = port.get("eof-reached") == "yes"
        _state.value = stateOf(l, tracks, eof)
        // why: a live stream has no end, so EOF means the connection dropped; reopen once per load instead of freezing
        if (l.source.live) {
            if (eof && !l.liveReopened) {
                l.liveReopened = true
                restart(l, _state.value.positionMillis)
            }
            return
        }
        // why: a seek back from the end (loop) arms Ended again
        if (eof && !l.endedEmitted) _events.tryEmit(EngineEvent.Ended)
        l.endedEmitted = eof
    }

    private fun stateOf(l: Loaded, tracks: List<MpvTrack>, eof: Boolean): EngineState {
        val source = l.source
        val at = millis("time-pos")
        val window = l.window.takeIf { source.live }
        val openAt = if (source.live) l.openAt else 0
        val now = openAt + (at ?: 0)
        // why: mpv reports pause=no from the moment a file is asked to play; core-idle=no is when frames actually advance
        val idle = port.get("core-idle") == "yes"
        val paused = port.get("pause") != "no"
        val seeking = port.get("seeking") == "yes"
        val pausedForCache = port.get("paused-for-cache") == "yes"
        val prepared = at != null && !seeking && !pausedForCache
        val length = millis("duration")
        val duration = when {
            window != null -> l.edge(window)
            source.live -> maxOf(openAt + (length ?: 0), now)
            else -> length
        }
        val stats = statsOf(source)
        if (at != null && port.get("core-idle") == "no" && !seeking) l.started = true
        if (!l.rendered && stats.width != null) {
            l.rendered = true
            val hwdec = port.get("hwdec-current") ?: "no"
            Diagnostics.fact("mpv video", "hwdec=$hwdec")
            Diagnostics.mark("first frame ${stats.width}x${stats.height} ${stats.videoCodec.orEmpty()} hwdec=$hwdec")
        }
        val position = if (l.started || prepared) now else l.pendingMillis
        val video = tracks.filter { it.type == "video" }
        return EngineState(
            loaded = true,
            started = l.started,
            rendered = l.rendered,
            positionMillis = position,
            durationMillis = duration,
            // why: demuxer-cache-duration is seconds cached ahead of the playhead, not an absolute position
            bufferedMillis = position + (stats.bufferMillis ?: 0),
            playing = !paused && !eof,
            // why: paused-for-cache stays "no" while mpv opens the file and while it seeks, which is most of the wait on a remote stream
            buffering = pausedForCache || seeking || (!paused && idle && !eof),
            ended = eof && !source.live,
            speed = port.get("speed")?.toFloatOrNull() ?: 1f,
            volume = volumeOf(),
            muted = port.get("mute") == "yes",
            live = source.live,
            seekableStartMillis = window?.let(l::oldest) ?: 0,
            // why: the default open already sits DEFAULT_LIVE_BACK segments behind the playlist's last one
            atLiveEdge = source.live && (duration ?: 0) - now < LIVE_EDGE_MILLIS + (window?.let { DEFAULT_LIVE_BACK * it.segmentMillis } ?: 0),
            videoHeights = l.variants.mapNotNull { it.height }.ifEmpty { video.mapNotNull { it.height } }.distinct().sortedDescending(),
            audioTracks = tracks.filter { it.type == "audio" }.map { Track(it.id, it.title, it.lang) },
            selectedAudio = port.get("aid")?.takeIf { it != "no" },
            subtitleTracks = inSourceOrder(tracks.filter { it.type == "sub" }, l.subtitles.map { playable(it.url) }).map { subtitleOf(it, l.subtitles) },
            selectedSubtitle = port.get("sid")?.takeIf { it != "no" },
            stats = stats,
            videoScaleMode = videoScaleMode,
            volumeBoost = volumeBoost,
            subtitleDelayMillis = subtitleDelayMillis,
            prepared = prepared,
        )
    }

    // why: mpv titles an external subtitle after its URL's file name ("timedtext?v=…"), so only the source's label counts
    private fun subtitleOf(track: MpvTrack, subtitles: List<Subtitle>): Track {
        val given = track.externalFilename?.let { name -> subtitles.firstOrNull { playable(it.url) == name } }
        // why: mpv also takes an added file's language from its name, "WEB" in Show.S01E08.WEB.vtt
        if (track.externalFilename == null) return Track(track.id, track.title, track.lang)
        return Track(track.id, given?.label, given?.language ?: track.lang)
    }

    private fun statsOf(source: MediaSource) = PlaybackStats(
        width = port.get("video-params/w")?.toIntOrNull(),
        height = port.get("video-params/h")?.toIntOrNull(),
        videoCodec = port.get("video-codec"),
        audioCodec = port.get("audio-codec-name"),
        fps = port.get("estimated-vf-fps")?.toDoubleOrNull(),
        droppedFrames = port.get("frame-drop-count")?.toLongOrNull(),
        bufferMillis = millis("demuxer-cache-duration"),
        bitrate = port.get("video-bitrate")?.toDoubleOrNull()?.toLong(),
        streamKind = if (source.audioUrl != null) "video+audio" else source.kind.name.lowercase(),
    )

    private fun millis(name: String): Long? = port.get(name)?.toDoubleOrNull()?.let { (it * 1000).toLong() }

    // shortcut: mpv has no ABR, so "Auto" pins the tallest video track or HLS variant; upgrade if adaptive switching is needed.
    private fun applyCap(l: Loaded, tracks: List<MpvTrack>) {
        if (tracks.count { it.type == "video" } < 2) return
        pickVideoTrack(tracks, l.maxHeight)?.let { port.set("vid", it) }
    }

    override fun play(): Unit = port.set("pause", "no")

    override fun pause(): Unit = port.set("pause", "yes")

    override fun stop(): Unit = lock.withLock {
        loaded = null
        _state.value = EngineState()
        port.stop()
    }

    override fun seekTo(millis: Long): Unit = lock.withLock {
        val l = loaded
        val w = l?.window
        if (l != null && w != null && l.rewindable) {
            seekLive(l, w, millis)
        } else {
            seekInFile(millis, millis)
        }
    }

    private fun seekInFile(target: Long, inFile: Long) {
        port.command("seek ${inFile / 1000.0} absolute")
        // why: the next poll may be 250 ms away, and Play before it would take the item for ended and start it over
        _state.update { it.copy(buffering = true, positionMillis = target, ended = false) }
    }

    private fun seekLive(l: Loaded, w: HlsWindow, millis: Long) {
        val target = millis.coerceIn(l.oldest(w), l.edge(w))
        val inFile = target - l.openAt
        val cached = cachedRangesOf(port.get("demuxer-cache-state")).firstOrNull()
        if (cached != null && inFile / 1000.0 in cached) seekInFile(target, inFile) else reopenLive(l, l.segmentsBack(w, target), target)
    }

    /**
     * Writes what mpv holds from the keyframe before [millis] to the one after it into the file at [path], reading nothing from the network; false when
     * that time is not held or there is no picture. True says only that mpv was asked: the file tells whether it worked.
     */
    public fun dumpCache(millis: Long, path: String): Boolean = lock.withLock {
        val l = loaded
        // why: mpv holds the previous file for a moment after a load
        if (l == null || l.source.audioOnly || port.get("path") != l.path) return@withLock false
        val at = (millis - if (l.source.live) l.openAt else 0) / 1000.0
        if (cachedRangesOf(port.get("demuxer-cache-state")).none { at in it }) return@withLock false
        // why: the end only has to pass the time; mpv starts at the keyframe before the start, so the clip opens on a picture
        port.command("dump-cache $at ${at + DUMP_SECONDS} ${quoted(path)}")
        true
    }

    override fun seekToLiveEdge(): Unit = lock.withLock {
        val l = loaded
        val w = l?.window
        when {
            l == null || w == null || !l.rewindable -> port.command("seek 100 absolute-percent")
            !_state.value.atLiveEdge -> reopenLive(l, DEFAULT_LIVE_BACK, l.edge(w) - DEFAULT_LIVE_BACK * w.segmentMillis)
        }
    }

    override fun setSpeed(speed: Float): Unit = port.set("speed", speed.toString())

    // why: publish at once, the next poll may be 250 ms away and the UI reads the state right after the call
    override fun setVolume(volume: Float): Unit = lock.withLock {
        baseVolume = volume.coerceIn(0f, 1f)
        applyVolume()
        port.set("mute", "no")
        _state.update { it.copy(volume = baseVolume, muted = false) }
    }

    override fun setMuted(muted: Boolean): Unit = lock.withLock {
        port.set("mute", if (muted) "yes" else "no")
        _state.update { it.copy(muted = muted) }
    }

    override fun setVolumeBoost(boost: Float): Unit = lock.withLock {
        volumeBoost = boost.coerceIn(1f, 2f)
        applyVolume()
        _state.update { it.copy(volumeBoost = volumeBoost) }
    }

    private fun applyVolume() {
        val percent = ((baseVolume * volumeBoost * 100f).coerceIn(0f, 200f) * 10f).roundToInt() / 10f
        port.set("volume", percent.toString())
    }

    private fun volumeOf(): Float = ((port.get("volume")?.toFloatOrNull() ?: 100f) / (100f * volumeBoost)).coerceIn(0f, 1f)

    override fun setSkipSilence(enabled: Boolean): Unit = lock.withLock {
        skipSilence = enabled
        loaded?.let(::applyFilters)
    }

    override fun setNormalizeVolume(enabled: Boolean): Unit = lock.withLock {
        normalizeVolume = enabled
        loaded?.let(::applyFilters)
    }

    // why: only with something loaded: the app sets both switches as it starts, and a property set there would start libmpv too early
    private fun applyFilters(l: Loaded) = port.set("af", audioFilters(skipSilence, normalizeVolume, l.picture))

    override fun setVideoScaleMode(mode: VideoScaleMode): Unit = lock.withLock {
        videoScaleMode = mode
        applyVideoScale()
        _state.update { it.copy(videoScaleMode = mode) }
    }

    private fun applyVideoScale() {
        port.set("keepaspect", if (videoScaleMode == VideoScaleMode.STRETCH) "no" else "yes")
        port.set("panscan", if (videoScaleMode == VideoScaleMode.CROP) "1.0" else "0.0")
    }

    override fun setSubtitleDelay(delayMillis: Long): Unit = lock.withLock {
        subtitleDelayMillis = delayMillis.coerceIn(subtitleDelayRange)
        port.set("sub-delay", (subtitleDelayMillis / 1000.0).toString())
        _state.update { it.copy(subtitleDelayMillis = subtitleDelayMillis) }
    }

    override fun setSubtitleAppearance(appearance: SubtitleAppearance): Unit = lock.withLock {
        subtitleAppearance = appearance
        applySubtitleAppearance()
    }

    private fun applySubtitleAppearance() {
        port.set("sub-scale", subtitleAppearance.scale.coerceIn(0.5f, 2f).toString())
        val alpha = (subtitleAppearance.backgroundAlpha.coerceIn(0f, 1f) * 255f).roundToInt()
        port.set("sub-back-color", "#${alpha.toString(16).uppercase().padStart(2, '0')}000000")
    }

    override fun setMaxHeight(height: Int?): Unit = lock.withLock {
        val l = loaded ?: return@withLock
        l.maxHeight = height
        if (l.variants.isEmpty()) return@withLock applyCap(l, parseTracks(port::get))
        val rate = hlsRateOf(l.variants, height)
        if (rate == l.hlsRate) return@withLock
        l.hlsRate = rate
        variantPath(l)?.let { l.path = it }
        reopenInPlace(l)
    }

    override fun selectAudio(trackId: String): Unit = lock.withLock {
        loaded?.keptAudio = null
        port.set("aid", trackId)
    }

    override fun selectSubtitle(trackId: String?): Unit = lock.withLock {
        loaded?.keptSubtitle = null
        port.set("sid", trackId ?: "no")
        loaded?.let { l -> trackId?.let { reloadStale(l, it) } }
    }

    override fun addSubtitles(track: Subtitle, lines: List<TranscriptCue>): Unit = lock.withLock {
        val l = loaded ?: return@withLock
        l.subtitles += track
        l.unsent += track
    }

    override fun updateSubtitles(track: Subtitle, lines: List<TranscriptCue>): Unit = lock.withLock {
        val l = loaded ?: return@withLock
        // why: mpv reads the file only when it is told of the track
        if (track !in l.subtitles || track in l.unsent) return@withLock
        l.stale += track
        port.get("sid")?.let { reloadStale(l, it) }
    }

    // why: mpv shows a subtitle that it reads again, so it reads one that is not in use only once it is picked
    private fun reloadStale(l: Loaded, trackId: String) {
        if (l.stale.isEmpty()) return
        val address = parseTracks(port::get).firstOrNull { it.type == "sub" && it.id == trackId }?.externalFilename ?: return
        val track = l.stale.firstOrNull { playable(it.url) == address } ?: return
        l.stale -= track
        port.command("async sub-reload $trackId")
    }

    override fun frameStep(forward: Boolean): Unit = port.command(if (forward) "frame-step" else "frame-back-step")

    /** Kept by the platform's media controls, which know the queue; mpv has none. */
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean): Unit = Unit

    override fun release() {
        pollJob?.cancel()
        lock.withLock {
            released = true
            loaded = null
        }
        port.close()
    }
}

private val POLL = 250.milliseconds

// why: FFmpeg's own default live_start_index
private const val DEFAULT_LIVE_BACK = 3
private const val NO_PROXY = "The player could not open its connection to the app's network"
private const val DUMP_SECONDS = 0.1
private const val SERVED_TIMEOUT_SECONDS = 60
private const val LIVE_EDGE_MILLIS = 10_000L

// why: mpv handles loadfile on its own thread and is idle for a moment after the call
private val LOAD_FAIL_GRACE = 2.seconds
