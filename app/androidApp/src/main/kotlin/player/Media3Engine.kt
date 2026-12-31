package io.gitlab.marcosfariasdev.tyba.player

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.explicitRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlaybackStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.rated
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.subtitleFormatOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.PlayingTitle
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.File
import kotlin.math.roundToInt

private const val NORMALIZE_GAIN_MILLIBELS = 600
private const val MAX_BOOST_GAIN_MILLIBELS = 1200
private const val MAX_TOTAL_GAIN_MILLIBELS = 1500
private const val PREVIEW_CACHE_BYTES = 200L * 1024 * 1024
private const val MAX_MEDIA_REDIRECTS = 20
private const val TICK_MILLIS = 250L
private val MEDIA_REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)

/**
 * Follows redirects by hand for Media3's OkHttp calls, resolving the owning extension's allowlisted session Cookie/User-Agent per hop so
 * they never reach a host the extension's policy does not allow; explicit extension headers stay on every hop. A redirect from HTTPS to HTTP fails
 * the request.
 */
internal class WebViewSessionRedirectInterceptor(
    private val explicit: Map<String, String>,
    private val sessionHeaders: (url: String, explicit: Collection<String>) -> Map<String, String>,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        var url = original.url
        var method = original.method
        var redirects = 0
        while (true) {
            val builder = original.newBuilder().url(url)
            if (method != original.method) builder.method(method, null)
            sessionHeaders(url.toString(), explicit.keys).forEach { (name, value) -> builder.header(name, value) }
            val response = chain.proceed(builder.build())
            val location = response.header("Location")
            if (response.code in MEDIA_REDIRECT_STATUSES && location != null) {
                val status = response.code
                val next = url.resolve(location)
                response.close()
                if (next == null) throw java.io.IOException("bad redirect from ${original.url}")
                if (url.isHttps && !next.isHttps) throw java.io.IOException("redirect from HTTPS to HTTP refused from ${original.url}")
                if (++redirects > MAX_MEDIA_REDIRECTS) throw java.io.IOException("too many redirects from ${original.url}")
                url = next
                method = if (status == 307 || status == 308) original.method else "GET"
                continue
            }
            return response
        }
    }
}

/** The Android engine on Media3, fetching through [network] or the stream's relay. */
@OptIn(UnstableApi::class)
class Media3Engine(private val context: Context, private val network: AppNetwork) : PlayerEngine {
    private fun sessionMediaClient(base: OkHttpClient, headers: Map<String, String>): OkHttpClient {
        val owned = headers as? ExtensionRequestHeaders ?: return base
        val session = owned.request ?: return base.newBuilder().followRedirects(false).followSslRedirects(false).build()
        return base.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(WebViewSessionRedirectInterceptor(owned.explicit, session::headersFor))
            .build()
    }

    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 8)
    override val events = _events
    override val subtitleFormats = setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.TTML)
    override val subtitleDelayRange: LongRange = 0L..10_000L

    private val _cues = MutableStateFlow<List<String>>(emptyList())
    val cues: StateFlow<List<String>> = _cues.asStateFlow()
    private val _subtitleAppearance = MutableStateFlow(SubtitleAppearance())
    val subtitleAppearance: StateFlow<SubtitleAppearance> = _subtitleAppearance.asStateFlow()

    private val main = Handler(Looper.getMainLooper())
    private var kind: StreamKind = StreamKind.PROGRESSIVE
    private var merged = false
    private var endedSent = false
    private var started = false
    private var rendered = false
    private var muted = false
    private var volume = 1f
    private var volumeBoost = 1f
    private var videoScaleMode = VideoScaleMode.FIT
    private var subtitleDelayMillis = 0L
    private var cueGeneration = 0
    private var added = emptyList<AddedCaptions>()
    private var shownAdded: AddedCaptions? = null
    private val drawing = Runnable(::drawAdded)
    private var hasPrev = false
    private var hasNext = false
    private var released = false
    private var normalize = false
    private var enhancer: LoudnessEnhancer? = null
    private var controller: ListenableFuture<MediaController>? = null
    private val sessionListeners = mutableSetOf<Player.Listener>()

    /** What is loaded, with its item as [follow] last rated it; null while nothing is. */
    private var loaded: MediaSource? = null
    private var gate: ContentGate? = null

    // why: docs/player.md, a progressive video stream or the segments of an HLS or DASH source from the web are read through this disk
    // cache, so the seek bar's preview decodes frames from what playback downloaded instead of asking the network again; one cache per
    // folder and process, and the engine is one per process
    private val cacheOnce = lazy { SimpleCache(File(context.cacheDir, "playback"), LeastRecentlyUsedCacheEvictor(PREVIEW_CACHE_BYTES), StandaloneDatabaseProvider(context)) }
    val cache: SimpleCache by cacheOnce

    /** What the seek bar's preview may read for the loaded source; null when it shows no frame. */
    @Volatile internal var preview: PreviewSource? = null
        private set

    /** The loaded source is HLS or DASH whose segments go through [cache], so [publish] keeps [preview] on the player's latest manifest. */
    private var segmented = false

    private val ticker = object : Runnable {
        override fun run() {
            publish()
            if (!released) main.postDelayed(this, TICK_MILLIS)
        }
    }

    init {
        askNoTimeServer()
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = publish()
            override fun onAudioSessionIdChanged(audioSessionId: Int) = applyAudioGain()

            override fun onCues(cueGroup: CueGroup) {
                if (shownAdded != null) return
                val texts = cueGroup.cues.mapNotNull { it.text?.toString()?.takeIf(String::isNotBlank) }
                if (subtitleDelayMillis <= 0L) {
                    _cues.value = texts
                } else {
                    val gen = cueGeneration
                    main.postDelayed({ if (!released && cueGeneration == gen) _cues.value = texts }, subtitleDelayMillis)
                }
            }

            // why: the TextureView keeps the previous item's last frame until the new one draws its first
            override fun onRenderedFirstFrame() {
                rendered = true
                publish()
            }
        })
        exo.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                Diagnostics.fact("video decoder", decoderName)
                Diagnostics.mark("video decoder $decoderName")
            }
        })
        main.post(ticker)
    }

    /** Binding the service lets Media3 promote it to a foreground service with the notification. */
    fun connect(context: Context) {
        if (controller != null) return
        controller = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
    }

    /** The controller during a watch together session, which every seek and speed goes through; null outside one. */
    internal var watchController: () -> PlayerController? = { null }

    /** The controller Play and Pause from the notification, a headset or the lock screen go through: it alone knows the item on screen from the one still in [exo]. */
    internal var playController: () -> PlayerController? = { null }

    val sessionPlayer: Player = object : ForwardingPlayer(exo) {
        private val nav = setOf(
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )

        override fun getAvailableCommands(): Player.Commands {
            val b = super.getAvailableCommands().buildUpon()
            if (hasNext) {
                b.addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            } else {
                b.removeAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
            if (hasPrev) {
                b.addAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            } else {
                b.removeAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            return b.build()
        }

        override fun isCommandAvailable(command: Int) = if (command in nav) availableCommands.contains(command) else super.isCommandAvailable(command)

        override fun addListener(listener: Player.Listener) {
            sessionListeners += listener
            super.addListener(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            sessionListeners -= listener
            super.removeListener(listener)
        }

        /** Media3 seeks here before a Play at the end of the item, which is the item again. */
        private fun endedController() = watchController() ?: playController().takeIf { exo.playbackState == Player.STATE_ENDED && !exo.isCurrentMediaItemLive }

        override fun play() {
            playController()?.setPlaying(true) ?: super.play()
        }

        override fun pause() {
            playController()?.setPlaying(false) ?: super.pause()
        }

        override fun setPlayWhenReady(playWhenReady: Boolean) {
            playController()?.setPlaying(playWhenReady) ?: super.setPlayWhenReady(playWhenReady)
        }

        override fun seekTo(positionMs: Long) {
            watchController()?.seekTo(positionMs) ?: super.seekTo(positionMs)
        }

        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            watchController()?.seekTo(positionMs) ?: super.seekTo(mediaItemIndex, positionMs)
        }

        override fun seekToDefaultPosition() {
            endedController()?.seekTo(0) ?: super.seekToDefaultPosition()
        }

        override fun seekToDefaultPosition(mediaItemIndex: Int) {
            endedController()?.seekTo(0) ?: super.seekToDefaultPosition(mediaItemIndex)
        }

        override fun seekBack() {
            watchController()?.seekBy(-seekBackIncrement) ?: super.seekBack()
        }

        override fun seekForward() {
            watchController()?.seekBy(seekForwardIncrement) ?: super.seekForward()
        }

        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
            watchController()?.setSpeed(playbackParameters.speed) ?: super.setPlaybackParameters(playbackParameters)
        }

        override fun setPlaybackSpeed(speed: Float) {
            watchController()?.setSpeed(speed) ?: super.setPlaybackSpeed(speed)
        }

        override fun seekToNext() {
            _events.tryEmit(EngineEvent.NextRequested)
        }
        override fun seekToNextMediaItem() {
            _events.tryEmit(EngineEvent.NextRequested)
        }
        override fun seekToPrevious() {
            _events.tryEmit(EngineEvent.PreviousRequested)
        }
        override fun seekToPreviousMediaItem() {
            _events.tryEmit(EngineEvent.PreviousRequested)
        }
    }

    /** What [showTitle] writes over the title of what plays, and the title in the notification and on the lock screen now. */
    private var playingTitle: PlayingTitle? = null
    private var shownTitle: String? = null

    /** Writes [title] in the notification and on the lock screen, where the gate lets it be named: now, or once its item loads. */
    fun showTitle(title: PlayingTitle?) {
        playingTitle = title
        val source = loaded ?: return
        // why: the next item is known before it loads, and until then what still plays keeps its own title
        val shown = title?.over(source.title) ?: return
        // why: Media3 changes the title of an item in place, but a live one whose settings its source adjusted would load again
        if (exo.isCurrentMediaItemLive) return
        shownTitle = shown
        writeMetadata(source)
    }

    /**
     * Names what is loaded in the media session, so in the notification and on the lock screen too, or masks it there, by [gate]. [playing] is what the
     * controller has on: the detail of the loaded item may rate it after it started. Until the first call nothing is named.
     */
    internal fun follow(gate: ContentGate, playing: NowPlaying?) {
        this.gate = gate
        val source = loaded ?: return
        // why: while the next item is resolved the one still loaded keeps the rating it had
        val rated = playing?.rated()?.takeIf { it.source == source.item?.source && it.itemId == source.item?.itemId }
        val now = (if (rated == null) source else source.copy(item = rated)).also { loaded = it }
        writeMetadata(now)
    }

    private fun writeMetadata(source: MediaSource) {
        val item = exo.currentMediaItem ?: return
        val metadata = sessionMetadata(source)
        // why: only the metadata differs, so Media3 gives it to the source that plays instead of loading it again
        if (item.mediaMetadata != metadata) exo.replaceMediaItem(exo.currentMediaItemIndex, item.buildUpon().setMediaMetadata(metadata).build())
    }

    private fun sessionMetadata(source: MediaSource): MediaMetadata {
        val item = source.item
        if (item != null && gate?.mayName(item) == true) return MediaMetadata.Builder().setTitle(shownTitle ?: source.title).setArtist(source.artist).setArtworkUri(source.artworkUrl?.toUri()).build()
        // why: Media3 fills what is not set from the tags and the cover inside the file, which name it as well
        val app = context.getString(R.string.app_name)
        return MediaMetadata.Builder().setTitle(app).setDisplayTitle(app)
            .setArtist("").setAlbumTitle("").setAlbumArtist("").setSubtitle("").setDescription("")
            .setWriter("").setComposer("").setConductor("").setDiscSubtitle("").setGenre("").setStation("")
            .setArtworkData(byteArrayOf(), null)
            .build()
    }

    override fun load(source: MediaSource) {
        loaded = source
        kind = source.kind
        shownTitle = playingTitle?.over(source.title)
        merged = source.audioUrl != null
        endedSent = false
        started = false
        rendered = false
        cueGeneration++
        dropAdded()
        _cues.value = emptyList()
        val explicit = explicitRequestHeaders(source.headers)
        val http = OkHttpDataSource.Factory(sessionMediaClient(network.okHttp(source.relay), source.headers)).setDefaultRequestProperties(explicit)
        explicit.entries.firstOrNull { it.key.equals("User-Agent", true) }?.let { http.setUserAgent(it.value) }
        val upstream = mediaUpstream(context, source.servedBy?.let { DataSource.Factory { ServedDataSource(it as Media3Files) } } ?: http)
        val factory = DefaultMediaSourceFactory(upstream)
        val video = !source.live && !source.audioOnly
        val progressive = video && source.kind == StreamKind.PROGRESSIVE
        segmented = video && (source.kind == StreamKind.HLS || source.kind == StreamKind.DASH) && isWebUrl(source.url)
        // why: a served file is on the disk already, so it does not go through the playback cache, which the preview reads
        val cached = progressive && source.servedBy == null
        preview = if (cached) PreviewSource.Stream(source.url) else null
        val videoFactory = when {
            cached && isWebUrl(source.url) -> DefaultMediaSourceFactory(
                CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(upstream).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR),
            )

            segmented -> DefaultMediaSourceFactory(WriteThroughDataSource(cache, upstream))

            else -> factory
        }
        val item = MediaItem.Builder()
            .setUri(source.url)
            .apply {
                when (source.kind) {
                    StreamKind.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    StreamKind.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
                    else -> {}
                }
            }
            .setSubtitleConfigurations(
                source.subtitles.map {
                    MediaItem.SubtitleConfiguration.Builder(if (it.url.contains("://")) it.url.toUri() else Uri.fromFile(File(it.url)))
                        .setMimeType(subtitleMime(it))
                        .setLanguage(it.language)
                        .setLabel(it.label)
                        .build()
                },
            )
            .setMediaMetadata(sessionMetadata(source))
            .apply { if (source.live) setLiveConfiguration(MediaItem.LiveConfiguration.Builder().build()) }
            .build()
        val audioUrl = source.audioUrl
        val ms = if (audioUrl != null) {
            MergingMediaSource(videoFactory.createMediaSource(item), factory.createMediaSource(MediaItem.fromUri(audioUrl)))
        } else {
            videoFactory.createMediaSource(item)
        }
        exo.volume = volume
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, source.audioOnly)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
            .setPreferredTextLanguage(null)
            .setPreferredAudioLanguage(source.audioLanguage)
            .apply { source.maxHeight?.let { setMaxVideoSize(Int.MAX_VALUE, it) } ?: clearVideoSizeConstraints() }
            .setMaxAudioBitrate(source.maxAudioBitsPerSecond?.toInt() ?: Int.MAX_VALUE)
            .build()
        if (source.live) exo.setMediaSource(ms) else exo.setMediaSource(ms, source.startMillis)
        exo.prepare()
        publish()
    }

    private fun subtitleMime(sub: Subtitle): String {
        when (subtitleFormatOf(sub.format)) {
            SubtitleFormat.VTT -> return MimeTypes.TEXT_VTT
            SubtitleFormat.SRT -> return MimeTypes.APPLICATION_SUBRIP
            SubtitleFormat.TTML -> return MimeTypes.APPLICATION_TTML
            else -> {}
        }
        val path = sub.url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            path.endsWith(".ttml") || path.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.TEXT_VTT
        }
    }

    override fun play() = exo.play()
    override fun pause() = exo.pause()

    override fun stop() {
        loaded = null
        rendered = false
        segmented = false
        preview = null
        cueGeneration++
        dropAdded()
        _cues.value = emptyList()
        exo.stop()
        exo.clearMediaItems()
        publish()
    }

    override fun seekTo(millis: Long) {
        cueGeneration++
        _cues.value = emptyList()
        exo.seekTo(millis)
    }
    override fun seekToLiveEdge() = exo.seekToDefaultPosition()
    override fun setSpeed(speed: Float) = exo.setPlaybackSpeed(speed)

    override fun setVolume(volume: Float) {
        this.volume = volume
        muted = false
        exo.volume = volume
        publish()
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
        exo.volume = if (muted) 0f else volume
        publish()
    }

    override fun setSkipSilence(enabled: Boolean) {
        exo.skipSilenceEnabled = enabled
    }

    override fun setNormalizeVolume(enabled: Boolean) {
        normalize = enabled
        applyAudioGain()
    }

    override fun setVolumeBoost(boost: Float) {
        volumeBoost = boost.coerceIn(1f, 2f)
        applyAudioGain()
        publish()
    }

    override fun setVideoScaleMode(mode: VideoScaleMode) {
        videoScaleMode = mode
        publish()
    }

    override fun setSubtitleDelay(delayMillis: Long) {
        subtitleDelayMillis = delayMillis.coerceIn(subtitleDelayRange.first, subtitleDelayRange.last)
        cueGeneration++
        _cues.value = emptyList()
        publish()
    }

    override fun setSubtitleAppearance(appearance: SubtitleAppearance) {
        _subtitleAppearance.value = appearance
    }

    // why: LoudnessEnhancer is bound to one audio session and Media3 hands out a new id on some reconfigurations
    private fun applyAudioGain() {
        enhancer?.release()
        enhancer = null
        val boostGain = ((volumeBoost - 1f) * MAX_BOOST_GAIN_MILLIBELS).roundToInt()
        val targetGain = ((if (normalize) NORMALIZE_GAIN_MILLIBELS else 0) + boostGain).coerceIn(0, MAX_TOTAL_GAIN_MILLIBELS)
        val id = exo.audioSessionId
        if (targetGain == 0 || id == C.AUDIO_SESSION_ID_UNSET) return
        enhancer = runCatching {
            LoudnessEnhancer(id).apply {
                setTargetGain(targetGain)
                enabled = true
            }
        }.getOrNull()
    }

    override fun setMaxHeight(height: Int?) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .apply { if (height != null) setMaxVideoSize(Int.MAX_VALUE, height) else clearVideoSizeConstraints() }
            .build()
    }

    override fun selectAudio(trackId: String) = select(C.TRACK_TYPE_AUDIO, trackId)

    override fun selectSubtitle(trackId: String?) {
        cueGeneration++
        _cues.value = emptyList()
        shownAdded = added.firstOrNull { it.track.id == trackId }
        if (trackId == null || shownAdded != null) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        } else {
            select(C.TRACK_TYPE_TEXT, trackId)
        }
        publish()
    }

    // why: ExoPlayer takes a subtitle only with a new source, which would stop the sound and fill its buffer again; a reload has the track in its source
    override fun addSubtitles(track: Subtitle, lines: List<TranscriptCue>) {
        if (exo.mediaItemCount == 0) return
        added += AddedCaptions(Track(addedId(track), track.label, track.language), lines)
        publish()
    }

    override fun updateSubtitles(track: Subtitle, lines: List<TranscriptCue>) {
        val id = addedId(track)
        added = added.map { if (it.track.id == id) AddedCaptions(it.track, lines) else it }
        if (shownAdded?.track?.id != id) return
        shownAdded = added.first { it.track.id == id }
        drawAdded()
    }

    private fun addedId(track: Subtitle) = "added:${track.url}"

    private fun dropAdded() {
        added = emptyList()
        shownAdded = null
        main.removeCallbacks(drawing)
    }

    /** Shows the lines of the added captions in use for the position now, and again when they change before the next [publish]. */
    private fun drawAdded() {
        main.removeCallbacks(drawing)
        val captions = shownAdded ?: return
        val at = exo.currentPosition - subtitleDelayMillis
        _cues.value = captions.at(at)
        val wait = captions.nextChange(at)?.let { ((it - at) / exo.playbackParameters.speed).toLong() } ?: return
        if (exo.isPlaying && wait < TICK_MILLIS) main.postDelayed(drawing, wait.coerceAtLeast(1))
    }

    private fun select(type: Int, id: String) {
        // why: the pick can name an added track that a load has just dropped
        val (g, t) = id.split(':').map { it.toIntOrNull() ?: return }
        val group = exo.currentTracks.groups.getOrNull(g)?.takeIf { it.type == type } ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, t))
            .build()
    }

    // shortcut: approximate, Media3 has no frame step; exact stepping needs a custom renderer
    override fun frameStep(forward: Boolean) {
        val fps = exo.videoFormat?.frameRate?.takeIf { it > 0 } ?: 30f
        val delta = (1000 / fps).toLong().coerceAtLeast(1)
        exo.seekTo((exo.currentPosition + if (forward) delta else -delta).coerceAtLeast(0))
    }

    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {
        if (hasPrev == hasPrevious && this.hasNext == hasNext) return
        hasPrev = hasPrevious
        this.hasNext = hasNext
        val cmds = sessionPlayer.availableCommands
        sessionListeners.toList().forEach { it.onAvailableCommandsChanged(cmds) }
    }

    override fun release() {
        released = true
        cueGeneration++
        enhancer?.release()
        main.removeCallbacksAndMessages(null)
        controller?.let { MediaController.releaseFuture(it) }
        exo.release()
        if (cacheOnce.isInitialized()) cache.release()
    }

    private fun followManifest() {
        val manifest = exo.currentManifest ?: return
        val playing = exo.videoFormat?.id
        val now = preview
        if (now !is PreviewSource.Segments || now.manifest !== manifest || now.playing != playing) preview = PreviewSource.Segments(manifest, playing)
    }

    private fun trackList(type: Int): Pair<List<Track>, String?> {
        val out = mutableListOf<Track>()
        var selected: String? = null
        exo.currentTracks.groups.forEachIndexed { g, group ->
            if (group.type != type) return@forEachIndexed
            for (t in 0 until group.length) {
                if (!group.isTrackSupported(t)) continue
                val f = group.getTrackFormat(t)
                val id = "$g:$t"
                out += Track(id, f.label, f.language)
                if (group.isTrackSelected(t)) selected = id
            }
        }
        return out to selected
    }

    private fun publish() {
        if (released) return
        if (segmented) followManifest()
        val loaded = exo.mediaItemCount > 0
        val st = exo.playbackState
        if (st == Player.STATE_ENDED && loaded) {
            if (!endedSent) {
                endedSent = true
                _events.tryEmit(EngineEvent.Ended)
            }
        } else if (st != Player.STATE_ENDED) {
            endedSent = false
        }
        val live = loaded && exo.isCurrentMediaItemLive
        val dur = exo.duration.takeIf { it != C.TIME_UNSET }
        val (audio, selAudio) = trackList(C.TRACK_TYPE_AUDIO)
        val (subs, selSub) = trackList(C.TRACK_TYPE_TEXT)
        val textOff = exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        val heights = exo.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it).height } }
            .filter { it > 0 }.distinct().sortedDescending()
        val vf = exo.videoFormat
        val af = exo.audioFormat
        val stats = PlaybackStats(
            width = vf?.width?.takeIf { it > 0 },
            height = vf?.height?.takeIf { it > 0 },
            videoCodec = vf?.let { it.codecs ?: it.sampleMimeType },
            audioCodec = af?.let { it.codecs ?: it.sampleMimeType },
            fps = vf?.frameRate?.takeIf { it > 0 }?.toDouble(),
            droppedFrames = exo.videoDecoderCounters?.droppedBufferCount?.toLong(),
            bufferMillis = exo.totalBufferedDuration,
            bitrate = (vf?.bitrate?.takeIf { it > 0 } ?: 0).toLong() + (af?.bitrate?.takeIf { it > 0 } ?: 0),
            streamKind = if (merged) "video+audio" else kind.name.lowercase().replace('_', '-'),
        ).let { if (it.bitrate == 0L) it.copy(bitrate = null) else it }
        if (exo.isPlaying) started = true
        drawAdded()
        _state.value = EngineState(
            loaded = loaded,
            started = started,
            rendered = rendered,
            positionMillis = exo.currentPosition,
            durationMillis = dur,
            bufferedMillis = exo.bufferedPosition,
            playing = exo.isPlaying,
            buffering = st == Player.STATE_BUFFERING,
            ended = st == Player.STATE_ENDED,
            error = exo.playerError?.let { it.message ?: it.errorCodeName },
            speed = exo.playbackParameters.speed,
            volume = volume,
            muted = muted,
            live = live,
            seekableStartMillis = 0,
            atLiveEdge = live && exo.currentLiveOffset != C.TIME_UNSET && exo.currentLiveOffset < 10_000,
            videoHeights = heights,
            audioTracks = audio,
            selectedAudio = selAudio,
            subtitleTracks = subs + added.map { it.track },
            selectedSubtitle = shownAdded?.track?.id ?: if (textOff) null else selSub,
            stats = stats,
            videoScaleMode = videoScaleMode,
            volumeBoost = volumeBoost,
            subtitleDelayMillis = subtitleDelayMillis,
            prepared = st == Player.STATE_READY,
            playWhenReady = exo.playWhenReady,
        )
    }
}

/** What the seek bar's preview reads for a source (docs/player.md). */
internal sealed interface PreviewSource {
    /** A progressive video stream: from the playback cache for a web URL, the file itself otherwise. */
    data class Stream(val url: String) : PreviewSource

    /** An HLS or DASH source: the player's latest [manifest] (an HlsManifest or a DashManifest) and the id of the video format [playing]. */
    class Segments(val manifest: Any, val playing: String?) : PreviewSource
}
