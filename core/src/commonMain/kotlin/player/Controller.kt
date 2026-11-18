package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.playbackAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.library.playbackQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import io.gitlab.marcosfariasdev.tyba.core.download.localMedia
import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PartRef
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.recordPartProgress
import io.gitlab.marcosfariasdev.tyba.core.library.recordProgress
import io.gitlab.marcosfariasdev.tyba.core.library.resumePart
import io.gitlab.marcosfariasdev.tyba.core.library.resumePartPosition
import io.gitlab.marcosfariasdev.tyba.core.library.resumePosition
import io.gitlab.marcosfariasdev.tyba.core.library.takeNext
import io.gitlab.marcosfariasdev.tyba.core.subtitle.prepareSubtitles
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public const val SPEED_SETTING: String = "player.speed"
public const val AUDIO_ONLY_SETTING: String = "player.audioOnly"
/** "true": music (a MUSIC item, or a source category of "Music") starts audio-only; the player's toggle still turns the video on. */
public const val MUSIC_AUDIO_ONLY_SETTING: String = "player.musicAudioOnly"

public fun Library.musicAudioOnly(): Flow<Boolean> = db.settings().observe(MUSIC_AUDIO_ONLY_SETTING).map { it == "true" }
public suspend fun Library.setMusicAudioOnly(on: Boolean): Unit = db.settings().put(Setting(MUSIC_AUDIO_ONLY_SETTING, on.toString()))

internal fun isMusic(item: PlayItem, detail: Detail?): Boolean =
    item.type == ContentType.MUSIC || detail?.item?.type == ContentType.MUSIC || detail?.category.equals("Music", ignoreCase = true)
public val NowPlaying.showsMusicPlayer: Boolean get() = audioOnly && isMusic(item, detail)
/** The language of the last captions picked; empty means off. */
public const val SUBTITLES_SETTING: String = "player.subtitles"
/** The audio last picked: [ORIGINAL_AUDIO], a language tag, or unset (the system's language, else the original). */
public const val AUDIO_SETTING: String = "player.audio"
/**
 * Captions turned on, in this language, for every video spoken in another one: a language tag, or [APP_LANGUAGE].
 * Unset: the last captions picked carry over instead ([SUBTITLES_SETTING]).
 */
public const val CAPTIONS_SETTING: String = "player.captionsLanguage"
public const val APP_LANGUAGE: String = "app"
public val SPEEDS: List<Float> = (1..12).map { it * 0.25f }

public data class NowPlaying(
    val item: PlayItem,
    val loading: Boolean = true,
    val error: String? = null,
    val detail: Detail? = null,
    val streams: Streams? = null,
    val segments: List<Segment> = emptyList(),
    val live: Boolean = false,
    val quality: Quality = DEFAULT_QUALITY,
    val audioLanguage: String? = null,
    val audioOnly: Boolean = false,
    val offline: Boolean = false,
    /** Captions machine-translated into this language are loaded as an extra track. */
    val subtitleTranslation: String? = null,
    /** 0-based index into [parts] while a parts/episodes item plays; null otherwise. */
    val partIndex: Int? = null,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
) {
    val parts: List<Part> get() = detail?.parts.orEmpty()
    val part: Part? get() = partIndex?.let { parts.getOrNull(it) }
    /** What streams and comments are asked for: the part's id in parts mode, else the item's. */
    val playId: String get() = part?.id ?: item.itemId
}

public sealed interface PlayerNotice {
    public data class Skipped(val segment: Segment) : PlayerNotice
    public data class AskSkip(val segment: Segment) : PlayerNotice
    public data class Failed(val message: String) : PlayerNotice
}

private const val PLAYED_CAP = 50
private const val RECORD_EVERY_MILLIS = 5_000L
private const val RESTART_MILLIS = 5_000L

/** The one player of the process. Every engine call runs in [scope] (the main thread). */
public class PlayerController(
    private val library: Library,
    public val engine: PlayerEngine,
    private val scope: CoroutineScope,
    private val systemLanguage: () -> String = { java.util.Locale.getDefault().language },
    private val subtitleDir: File = File(System.getProperty("java.io.tmpdir"), "tyba-subtitles"),
) {
    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    public val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()
    private val _notices = MutableSharedFlow<PlayerNotice>(extraBufferCapacity = 16)
    public val notices: SharedFlow<PlayerNotice> = _notices

    private val played = ArrayDeque<PlayItem>()
    private val handled = mutableSetOf<Segment>()
    internal var actions: Map<SegmentCategory, SegmentAction> = emptyMap()
        private set
    private var queueHasNext = false
    private var wasPlaying = false
    private var lastRecordMillis = 0L
    private var loadJob: Job? = null
    private val _loop = MutableStateFlow(false)
    /** Replay the current item when it ends instead of moving on in the queue. */
    public val loop: StateFlow<Boolean> = _loop.asStateFlow()
    private var subtitleLanguage = ""
    private var subtitleApplied = false
    /** The machine-translated track, already made readable by the engine; [reload] reuses it. */
    private var preparedTranslation: Subtitle? = null
    /** Names the machine-translated track by its language tag; the UI sets it to a localised label. */
    public var translatedLabel: (String) -> String = { it }

    init {
        scope.launch { engine.state.collect { onState(it) } }
        scope.launch { engine.events.collect { onEvent(it) } }
        scope.launch { library.segmentActions().collect { actions = it } }
        scope.launch { library.queue().collect { queueHasNext = it.isNotEmpty(); updateNavigation() } }
    }

    private suspend fun prepared(subs: List<Subtitle>, headers: Map<String, String>): List<Subtitle> =
        prepareSubtitles(subs, headers, engine.subtitleFormats, library.http, subtitleDir)

    private fun nextPart(np: NowPlaying?): Int? = np?.partIndex?.plus(1)?.takeIf { it < np.parts.size }

    private fun updateNavigation() {
        val np = _nowPlaying.value
        engine.setQueueNavigation(
            hasPrevious = played.isNotEmpty() || (np?.partIndex ?: 0) > 0,
            hasNext = queueHasNext || nextPart(np) != null,
        )
    }

    /** Loads part [index] of the playing item, reusing its detail. */
    private fun partJob(index: Int): Job {
        val np = _nowPlaying.value
        return launchLoad { if (np != null) start(np.item, push = false, partIndex = index, reuse = np.detail) }
    }

    public fun playPart(index: Int) { if (_nowPlaying.value?.parts?.indices?.contains(index) == true) partJob(index) }

    private suspend fun record(np: NowPlaying, pos: Long, dur: Long?) {
        val p = np.part ?: return library.recordProgress(np.item, pos, dur, false)
        val kind = if (np.detail?.partsKind == PartsKind.EPISODES) "episodes" else "parts"
        library.recordPartProgress(np.item, PartRef(p.id, np.partIndex!! + 1, np.parts.size, kind), pos, dur)
    }

    private fun titled(np: NowPlaying): PlayItem = np.part?.takeIf { np.parts.size >= 2 }?.let { np.item.copy(title = "${np.item.title} · ${it.title}") } ?: np.item

    /** The only way a load starts: cancels the previous one, so the last request wins. */
    private fun launchLoad(block: suspend () -> Unit): Job {
        loadJob?.cancel()
        return scope.launch { block() }.also { loadJob = it }
    }

    public fun open(item: PlayItem) { launchLoad { start(item, push = true) } }

    public suspend fun play(item: PlayItem): Unit = launchLoad { start(item, push = true) }.join()

    private suspend fun start(item: PlayItem, push: Boolean, partIndex: Int? = null, reuse: Detail? = null) {
        val current = _nowPlaying.value
        saveProgress()
        if (push && current != null) {
            played.addLast(current.item)
            if (played.size > PLAYED_CAP) played.removeFirst()
        }
        updateNavigation()
        _nowPlaying.value = NowPlaying(item)
        handled.clear()
        wasPlaying = false
        subtitleApplied = false
        lastRecordMillis = library.clock()
        var index: Int? = null
        try {
            val local = library.localMedia(item.source, item.itemId)
            val (detail, fetched, segments) = coroutineScope {
                val seg = async { if (item.source == RSS_SOURCE) emptyList() else library.fetchSegments(item) }
                if (local != null) Triple(local.detail, Streams(listOf(Stream(local.path, StreamKind.PROGRESSIVE)), local.subtitles), seg.await())
                else if (item.source == RSS_SOURCE) Triple(null, podcastStreams(item), seg.await())
                else {
                    val rt = library.openRuntime(item.source, item.sourceId) ?: throw IllegalStateException("No extension for ${item.source}")
                    rt.use {
                        val d = reuse ?: runCatching { it.detail(item.itemId) }.getOrNull()
                        val parts = d?.parts.orEmpty()
                        if (parts.isEmpty()) Triple(d, it.streams(item.itemId), seg.await())
                        else {
                            val i = partIndex ?: parts.map { p -> p.id }.let { ids -> library.resumePart(item, ids)?.let(ids::indexOf) } ?: 0
                            index = i
                            seg.cancel()
                            Triple(d, it.streams(parts[i].id), emptyList())
                        }
                    }
                }
            }
            val streams = fetched.copy(subtitles = prepared(fetched.subtitles, fetched.playerHeaders))
            val live = streams.live || item.type == ContentType.LIVE
            val quality = library.playbackQuality()
            val audioQuality = library.playbackAudioQuality()
            val language = pickAudioLanguage(
                audioLanguagesOf(streams), systemLanguage(), originalAudioOf(streams), library.db.settings().get(AUDIO_SETTING),
            )
            val audioOnly = local?.audioOnly == true || library.db.settings().get(AUDIO_ONLY_SETTING) == "true" ||
                (isMusic(item, detail) && library.db.settings().get(MUSIC_AUDIO_ONLY_SETTING) == "true")
            subtitleLanguage = when (val want = library.db.settings().get(CAPTIONS_SETTING)?.ifEmpty { null }) {
                null -> library.db.settings().get(SUBTITLES_SETTING).orEmpty()
                else -> {
                    val target = if (want == APP_LANGUAGE) systemLanguage() else want
                    val spoken = spokenLanguage(streams, language)
                    // why: an unknown spoken language is more often the user's own than not; captions stay off
                    if (spoken != null && primary(spoken) != primary(target)) target else ""
                }
            }
            val shown = NowPlaying(item, detail = detail, partIndex = index)
            val start = if (live) 0 else shown.part?.let { library.resumePartPosition(item, it.id) } ?: library.resumePosition(item)
            // why: the remembered captions language follows the user to sources that only offer it machine-translated
            val translation = subtitleLanguage.takeIf { it.isNotEmpty() && !hasSubtitle(streams, it) }
                ?.let { translatedSubtitle(streams, it, translatedLabel(it)) }?.let { prepared(listOf(it), streams.playerHeaders).single() }
            preparedTranslation = translation
            val source = buildSource(titled(shown), streams, quality, language, audioOnly, start, translation, audioQuality)
            engine.load(source)
            engine.setSpeed(if (live) 1f else savedSpeed())
            engine.play()
            _nowPlaying.value = NowPlaying(item, false, null, detail, streams, segments, live, quality, language, audioOnly, local != null, translation?.language, index, audioQuality)
            updateNavigation()
            if (live) library.recordProgress(item, 0, null, true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: e.toString()
            _nowPlaying.update { it?.copy(loading = false, error = msg) }
            _notices.emit(PlayerNotice.Failed(msg))
        }
    }

    private suspend fun savedSpeed(): Float = library.db.settings().get(SPEED_SETTING)?.toFloatOrNull()?.coerceIn(SPEEDS.first(), SPEEDS.last()) ?: 1f

    private suspend fun saveProgress() {
        val np = _nowPlaying.value ?: return
        if (np.loading || np.live) return
        val s = engine.state.value
        if (s.loaded) record(np, s.positionMillis, s.durationMillis)
    }

    public fun togglePlay() { if (engine.state.value.playing) engine.pause() else engine.play() }
    public fun seekTo(ms: Long): Unit = engine.seekTo(ms.coerceAtLeast(0))
    public fun seekBy(deltaMs: Long): Unit = seekTo(engine.state.value.positionMillis + deltaMs)
    public fun seekToFraction(f: Float) {
        engine.state.value.durationMillis?.let { seekTo((it * f.coerceIn(0f, 1f)).toLong()) }
    }
    public fun goLive(): Unit = engine.seekToLiveEdge()

    public fun setSpeed(speed: Float) {
        if (_nowPlaying.value?.live == true) return
        val v = speed.coerceIn(SPEEDS.first(), SPEEDS.last())
        engine.setSpeed(v)
        scope.launch { library.db.settings().put(Setting(SPEED_SETTING, v.toString())) }
    }

    public fun stepSpeed(up: Boolean) {
        val cur = engine.state.value.speed
        val i = SPEEDS.indices.minBy { kotlin.math.abs(SPEEDS[it] - cur) }
        setSpeed(SPEEDS[(if (up) i + 1 else i - 1).coerceIn(SPEEDS.indices)])
    }

    public fun setQuality(q: Quality) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(quality = q)
        if (np.streams?.let(::hasAdaptive) == true) engine.setMaxHeight((q as? Quality.Max)?.height) else reload()
    }

    /** Plays the audio in [lang] and remembers the pick ("original" when it is the original's language). */
    public fun setAudioLanguage(lang: String?) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(audioLanguage = lang)
        val remember = if (lang == np.streams?.let(::originalAudioOf)) ORIGINAL_AUDIO else lang
        scope.launch { library.db.settings().put(Setting(AUDIO_SETTING, remember.orEmpty())) }
        if (np.streams?.let(::hasAdaptive) == true) {
            val p = lang?.substringBefore('-')?.lowercase()
            engine.state.value.audioTracks.firstOrNull { p != null && it.language?.substringBefore('-')?.lowercase() == p }
                ?.let { engine.selectAudio(it.id) }
        } else reload()
    }

    public fun setAudioOnly(on: Boolean) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(audioOnly = on)
        scope.launch { library.db.settings().put(Setting(AUDIO_ONLY_SETTING, on.toString())) }
        reload()
    }

    /** Reloads the current item with the current choices, at the current position. */
    private fun reload() {
        val np = _nowPlaying.value ?: return
        val streams = np.streams ?: return
        val s = engine.state.value
        val translation = np.subtitleTranslation?.let { preparedTranslation }
        runCatching { buildSource(titled(np), streams, np.quality, np.audioLanguage, np.audioOnly, s.positionMillis, translation, np.audioQuality) }
            .onSuccess {
                subtitleApplied = false
                engine.load(it)
                engine.setSpeed(if (np.live) 1f else s.speed)
                if (s.playing) engine.play() else engine.pause()
            }
            .onFailure { scope.launch { _notices.emit(PlayerNotice.Failed(it.message ?: it.toString())) } }
    }

    public fun setLoop(on: Boolean) { _loop.value = on }

    /** Shows captions [trackId] (null: off) and remembers its language for the next items. */
    public fun selectSubtitle(trackId: String?) {
        engine.selectSubtitle(trackId)
        subtitleLanguage = engine.state.value.subtitleTracks.firstOrNull { it.id == trackId }?.language.orEmpty()
        scope.launch { library.db.settings().put(Setting(SUBTITLES_SETTING, subtitleLanguage)) }
    }

    /**
     * Shows the captions machine-translated into [language]: the source's own track when it has one in that language,
     * else reloads at the current position with the translation added, and remembers the language.
     */
    public fun translateSubtitles(language: String) {
        val np = _nowPlaying.value ?: return
        val streams = np.streams ?: return
        val own = subtitleTrack(engine.state.value, language)
        if (own != null && np.subtitleTranslation != language) return selectSubtitle(own.id)
        if (translatedSubtitle(streams, language, null) == null) return
        subtitleLanguage = language
        scope.launch { library.db.settings().put(Setting(SUBTITLES_SETTING, language)) }
        if (np.subtitleTranslation == language) { own?.let { engine.selectSubtitle(it.id) }; return }
        scope.launch {
            val sub = translatedSubtitle(streams, language, translatedLabel(language))?.let { prepared(listOf(it), streams.playerHeaders).single() }
            preparedTranslation = sub
            _nowPlaying.value = np.copy(subtitleTranslation = language)
            reload()
        }
    }

    /** `c`: captions off, or on in the remembered language (else the first track). */
    public fun toggleSubtitles() {
        val s = engine.state.value
        selectSubtitle(if (s.selectedSubtitle != null) null else (subtitleTrack(s) ?: s.subtitleTracks.firstOrNull())?.id)
    }

    private fun subtitleTrack(s: EngineState, language: String = subtitleLanguage): Track? {
        val want = primary(language).orEmpty().ifEmpty { return null }
        val matches = s.subtitleTracks.filter { primary(it.language) == want }
        // why: the translated track is added last; once loaded it is the one asked for
        return if (_nowPlaying.value?.subtitleTranslation?.let(::primary) == want) matches.lastOrNull() else matches.firstOrNull()
    }

    public fun acceptSkip(segment: Segment): Unit = seekTo((segment.endSeconds * 1000).toLong())
    public fun undoSkip(segment: Segment): Unit = seekTo((segment.startSeconds * 1000).toLong())

    public suspend fun next() {
        nextPart(_nowPlaying.value)?.let { return partJob(it).join() }
        launchLoad { library.takeNext()?.let { start(it, push = true) } }.join()
    }

    public suspend fun previous() {
        val np = _nowPlaying.value ?: return
        if (engine.state.value.positionMillis > RESTART_MILLIS) return seekTo(0)
        np.partIndex?.takeIf { it > 0 }?.let { return partJob(it - 1).join() }
        if (played.isEmpty()) return seekTo(0)
        launchLoad { library.playNext(np.item); start(played.removeLast(), push = false) }.join()
    }

    public suspend fun close() {
        loadJob?.cancel()
        saveProgress()
        engine.stop()
        _nowPlaying.value = null
        wasPlaying = false
    }

    internal suspend fun onState(s: EngineState) {
        val np = _nowPlaying.value ?: return
        if (np.loading || np.error != null || !s.loaded) return
        if (!subtitleApplied && s.subtitleTracks.isNotEmpty()) {
            subtitleApplied = true
            subtitleTrack(s)?.let { engine.selectSubtitle(it.id) }
        }
        if (np.live || !s.started) return
        val now = library.clock()
        val paused = wasPlaying && !s.playing
        wasPlaying = s.playing
        if (paused || (s.playing && now - lastRecordMillis >= RECORD_EVERY_MILLIS)) {
            lastRecordMillis = now
            record(np, s.positionMillis, s.durationMillis)
        }
        // why: while a seek settles the engine still reports the position before it, so a skip there lands at the wrong time
        if (!s.playing || s.buffering) return
        when (val d = decideSkip(s.positionMillis, np.segments, actions, handled)) {
            SkipDecision.None -> {}
            is SkipDecision.Skip -> {
                handled += d.segment
                println("(tyba.player) skip ${d.segment.category} at ${s.positionMillis}ms to ${d.toMillis}ms")
                engine.seekTo(d.toMillis)
                _notices.emit(PlayerNotice.Skipped(d.segment))
            }
            is SkipDecision.Ask -> { handled += d.segment; _notices.emit(PlayerNotice.AskSkip(d.segment)) }
        }
    }

    internal suspend fun onEvent(e: EngineEvent) {
        when (e) {
            EngineEvent.Ended -> {
                val np = _nowPlaying.value ?: return
                if (_loop.value && !np.live) { engine.seekTo(0); engine.play(); return }
                val s = engine.state.value
                val d = s.durationMillis ?: s.positionMillis
                record(np, d, d)
                next()
            }
            EngineEvent.NextRequested -> next()
            EngineEvent.PreviousRequested -> previous()
        }
    }
}

public fun qualityChoices(np: NowPlaying?, s: EngineState): List<Int> =
    if (s.videoHeights.isNotEmpty()) s.videoHeights else np?.streams?.let(::heightsOf).orEmpty()
