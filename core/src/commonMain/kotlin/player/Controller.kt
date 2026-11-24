package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.sync.RelayProxy
import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import kotlinx.coroutines.flow.map
import io.gitlab.marcosfariasdev.tyba.core.download.localMedia
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.Opening
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PartRef
import io.gitlab.marcosfariasdev.tyba.core.library.cachedSectionEntries
import io.gitlab.marcosfariasdev.tyba.core.library.SectionWalk
import io.gitlab.marcosfariasdev.tyba.core.library.seriesInfo
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.SUBTITLES_DIR
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.queue
import io.gitlab.marcosfariasdev.tyba.core.library.recordPartProgress
import io.gitlab.marcosfariasdev.tyba.core.library.recordProgress
import io.gitlab.marcosfariasdev.tyba.core.library.recordWatch
import io.gitlab.marcosfariasdev.tyba.core.library.WatchMeter
import io.gitlab.marcosfariasdev.tyba.core.library.resumePart
import io.gitlab.marcosfariasdev.tyba.core.library.resumePartPosition
import io.gitlab.marcosfariasdev.tyba.core.library.resumePosition
import io.gitlab.marcosfariasdev.tyba.core.library.advanceQueue
import io.gitlab.marcosfariasdev.tyba.core.library.retreatQueue
import io.gitlab.marcosfariasdev.tyba.core.library.upNext
import io.gitlab.marcosfariasdev.tyba.core.library.pointerIndex
import io.gitlab.marcosfariasdev.tyba.core.library.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.core.subtitle.prepareSubtitles
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public const val SPEED_SETTING: String = "player.speed"
public const val SKIP_SILENCE_SETTING: String = "player.skipSilence"
public const val NORMALIZE_VOLUME_SETTING: String = "player.normalizeVolume"
public const val AUDIO_ONLY_SETTING: String = "player.audioOnly"
/** "true": music (a MUSIC item, or a source category of "Music") starts audio-only; the player's toggle still turns the video on. */
public const val MUSIC_AUDIO_ONLY_SETTING: String = "player.musicAudioOnly"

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
    /** 0-based index into [parts] while a parts/entries item plays; null otherwise. */
    val partIndex: Int? = null,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    /** The timed transcript of a podcast item (Podcasting 2.0); empty when it has none. */
    val transcript: List<TranscriptCue> = emptyList(),
    /** The paired device this item loads through (ADR 0037); null when it loads directly. */
    val relay: RelayProxy? = null,
    /** The entry playing when the item has no parts (API 1.24.0, ADR 0066); null otherwise. */
    val entryRef: EntryRef? = null,
    /** The entries of the playing one's section, in order, once loaded; each carries its [EntryRef]. */
    val entries: List<Item> = emptyList(),
    /** True when no entry is known to follow the playing one: the last of its section, and the section is the last. */
    val lastEntry: Boolean = false,
    /** Where the next page of [entries] starts; null once the whole section is loaded. */
    val entriesCursor: String? = null,
    /** Chapters a comment gave this item for this playback only; every new load of an item starts without them. */
    val commentChapters: CommentChapters? = null,
) {
    /** What the seek bar, the controls and the chapters tab show: the comment's chapters while one is in use, else the item's own. */
    val chapters: List<Chapter> get() = commentChapters?.chapters ?: detail?.chapters.orEmpty()
    /** 0-based index of the playing entry in [entries], or null. */
    val entryIndex: Int? get() = entries.indexOfFirst { it.id == item.itemId }.takeIf { it >= 0 }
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

/**
 * Where the engine sends an item it must not play (a comic chapter, ADR 0069): the app opens it its own way, and the reader resumes the page from history.
 * Only the app knows the screens, so core hands the item over instead of loading it.
 */
public fun interface UnplayableSink {
    public fun handOver(item: PlayItem)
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
    private val subtitleDir: File = File(library.cacheDir, SUBTITLES_DIR),
) {
    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    public val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()
    private val _notices = MutableSharedFlow<PlayerNotice>(extraBufferCapacity = 16)
    public val notices: SharedFlow<PlayerNotice> = _notices

    /** The controls' state; null while nothing plays. */
    public val controls: StateFlow<ControlState?> =
        combine(nowPlaying, engine.state) { np, s -> np?.let { controlState(it, s) } }.stateIn(scope, SharingStarted.Eagerly, null)

    private val played = ArrayDeque<PlayItem>()
    internal var actions: Map<SegmentCategory, SegmentAction> = emptyMap()
        private set
    private var queueHasNext = false
    private var queueHasPrevious = false
    private var session: PlaybackSession? = null
    private var loadJob: Job? = null
    private val _loop = MutableStateFlow(false)
    /** Replay the current item when it ends instead of moving on in the queue. */
    public val loop: StateFlow<Boolean> = _loop.asStateFlow()
    /** Names the machine-translated track by its language tag; the UI sets it to a localised label. */
    public var translatedLabel: (String) -> String = { it }

    /** Receives every item the engine refuses to play; the app sets it to its opener. Until then such an item is dropped. */
    public var unplayable: UnplayableSink = UnplayableSink { }

    /** Whether [item] goes to [unplayable] instead of the engine, which it then does. */
    private fun handedOver(item: PlayItem): Boolean {
        if (Opening.of(item) != Opening.Play) { unplayable.handOver(item); return true }
        return false
    }

    /** Pauses after a while or at the end of the item; the player's menu drives it. */
    public val sleepTimer: SleepTimer = SleepTimer(engine, scope, library.clock)

    /** The options menu's rows; null while nothing plays. */
    public val options: StateFlow<List<OptionRow>?> =
        combine(controls, nowPlaying, loop, sleepTimer.state, combine(library.pref(SkipSilencePref), library.pref(NormalizeVolumePref), ::Pair)) { c, np, l, s, (skip, norm) ->
            if (c == null || np == null) null else playerOptions(np, c, l, s, skip, norm)
        }.stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch { library.pref(SkipSilencePref).collect { engine.setSkipSilence(it) } }
        scope.launch { library.pref(NormalizeVolumePref).collect { engine.setNormalizeVolume(it) } }
        scope.launch { engine.state.collect { onState(it) } }
        scope.launch { engine.events.collect { onEvent(it) } }
        scope.launch { library.segmentActions().collect { actions = it } }
        scope.launch { library.queue().collect { queueHasNext = it.upNext().isNotEmpty(); queueHasPrevious = it.pointerIndex() > 0; updateNavigation() } }
    }

    private suspend fun prepared(subs: List<Subtitle>, headers: Map<String, String>): List<Subtitle> =
        prepareSubtitles(subs, headers, engine.subtitleFormats, library.http, subtitleDir)

    private fun nextPart(np: NowPlaying?): Int? = np?.partIndex?.plus(1)?.takeIf { it < np.parts.size }

    private fun updateNavigation() {
        val np = _nowPlaying.value
        engine.setQueueNavigation(
            hasPrevious = played.isNotEmpty() || queueHasPrevious || (np?.partIndex ?: 0) > 0 || (np?.entryIndex ?: 0) > 0 || np?.entryRef?.let { it.sectionId != null && it.section != 1 } == true,
            hasNext = queueHasNext || nextPart(np) != null || (np?.entryRef?.sectionId != null && !np.lastEntry),
        )
    }

    private fun walkOf(np: NowPlaying, ref: EntryRef) = SectionWalk(library, np.item.source, ref, np.entries, np.entriesCursor)

    /** Loads the section of the playing entry into [NowPlaying.entries]; a failure leaves the list empty, playback goes on. */
    private suspend fun loadEntries(item: PlayItem, ref: EntryRef) {
        if (ref.sectionId == null) return
        val walk = try {
            SectionWalk(library, item.source, ref).load(item.itemId, cached = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("(tyba.player) section ${ref.seriesId}/${ref.sectionId} failed: ${e.errorText()}")
            return
        }
        val last = walk.isLast(item.itemId)
        _nowPlaying.update { if (it?.item?.source == item.source && it.item.itemId == item.itemId) it.copy(entries = walk.items, lastEntry = last, entriesCursor = walk.cursor) else it }
        updateNavigation()
    }

    private var moreEntries: Job? = null

    /** Appends the next page of the playing entry's section to [NowPlaying.entries]; nothing once all are loaded or while a page loads. A failure keeps the list. */
    public fun loadMoreEntries() {
        val np = _nowPlaying.value ?: return
        val ref = np.entryRef ?: return
        val cursor = np.entriesCursor ?: return
        if (moreEntries?.isActive == true) return
        moreEntries = scope.launch {
            val walk = try {
                walkOf(np, ref).more()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                println("(tyba.player) section ${ref.seriesId}/${ref.sectionId} page failed: ${e.errorText()}")
                return@launch
            }
            val last = walk.isLast(np.item.itemId)
            _nowPlaying.update { if (it?.item == np.item && it.entriesCursor == cursor) it.copy(entries = walk.items, lastEntry = last, entriesCursor = walk.cursor) else it }
            updateNavigation()
        }
    }

    /** The entry after the playing one, across pages and sections ([SectionWalk.next]). A failing source ends playback quietly. */
    private suspend fun nextEntryItem(np: NowPlaying): PlayItem? {
        val ref = np.entryRef ?: return null
        val item = try {
            walkOf(np, ref).next(np.item.itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("(tyba.player) next entry failed: ${e.errorText()}")
            null
        }
        return item?.toPlayItem(np.item.source, np.item.sourceId)
    }

    private suspend fun previousEntryItem(np: NowPlaying): PlayItem? {
        val ref = np.entryRef ?: return null
        val item = try {
            walkOf(np, ref).previous(np.item.itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("(tyba.player) previous entry failed: ${e.errorText()}")
            null
        }
        return item?.toPlayItem(np.item.source, np.item.sourceId)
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

    private fun titled(np: NowPlaying): PlayItem = titled(np.item, np.detail, np.partIndex)

    /** The only way a load starts: cancels the previous one, so the last request wins. */
    private fun launchLoad(block: suspend () -> Unit): Job {
        loadJob?.cancel()
        return scope.launch { block() }.also { loadJob = it }
    }

    /** Starts [item]; [startMillis] overrides the resume point (a bookmark). */
    public fun open(item: PlayItem, startMillis: Long? = null) {
        if (!handedOver(item)) launchLoad { start(item, push = true, startMillis = startMillis) }
    }

    public suspend fun play(item: PlayItem, startMillis: Long? = null) {
        if (!handedOver(item)) launchLoad { start(item, push = true, startMillis = startMillis) }.join()
    }

    /** Loads [item] paused at [startMillis] (or its resume point), ready to play: what another device played (handoff, ADR 0028). */
    public fun prepare(item: PlayItem, startMillis: Long? = null) {
        if (!handedOver(item)) launchLoad { start(item, push = true, startMillis = startMillis, autoplay = false) }
    }

    private suspend fun start(item: PlayItem, push: Boolean, partIndex: Int? = null, reuse: Detail? = null, startMillis: Long? = null, autoplay: Boolean = true) {
        val current = _nowPlaying.value
        saveProgress()
        saveSession()
        // why: the previous item must not keep playing under this item's loading state or error
        engine.pause()
        if (push && current != null) {
            played.addLast(current.item)
            if (played.size > PLAYED_CAP) played.removeFirst()
        }
        updateNavigation()
        _nowPlaying.value = NowPlaying(item)
        var entry: EntryRef? = null
        val s = PlaybackSession(item, library.clock()).also { session = it }
        var index: Int? = null
        try {
            val (r, segments) = coroutineScope {
                val seg = async { if (item.source == RSS_SOURCE) emptyList() else library.fetchSegments(item) }
                val r = library.resolveMedia(item, partIndex, reuse)
                if (r.partIndex != null) seg.cancel()
                r to (if (r.partIndex != null) emptyList() else seg.await())
            }
            index = r.partIndex
            val streams = r.streams.copy(subtitles = prepared(r.streams.subtitles, r.streams.playerHeaders))
            val prefs = library.playbackPrefs()
            val part = r.detail?.parts?.getOrNull(index ?: -1)
            val start = startMillis ?: if (part != null) library.resumePartPosition(item, part.id) else library.resumePosition(item)
            val p = plan(item, r.copy(streams = streams), prefs, systemLanguage(), start, translatedLabel)
            s.subtitleLanguage = p.subtitleLanguage
            val translation = p.translation?.let { prepared(listOf(it), streams.playerHeaders).single() }
            s.translation = translation
            val relay = if (r.local != null || item.source == RSS_SOURCE) null else library.sourceRelay.proxyFor(item.source)
            val source = (if (translation == null) p.source else p.source.copy(subtitles = p.source.subtitles.dropLast(1) + translation))
            s.relay = relay
            s.speed = p.speed
            apply(s, source, autoplay)
            entry = if (r.partIndex == null && r.detail?.parts.isNullOrEmpty()) r.detail?.item?.entry ?: item.entry else null
            // why: history rows store the entry of the item; a source may name it in detail() only
            val shown = if (entry != null && item.entry == null) item.copy(entry = entry) else item
            _nowPlaying.value = NowPlaying(
                item = shown, loading = false, error = null, detail = r.detail, streams = streams, segments = segments, live = p.live,
                quality = p.quality, audioLanguage = p.audioLanguage, audioOnly = p.audioOnly, offline = r.local != null,
                subtitleTranslation = translation?.language, partIndex = index, audioQuality = p.audioQuality, transcript = r.transcript, relay = relay, entryRef = entry,
            )
            updateNavigation()
            entry?.let { loadEntries(shown, it) }
            if (p.live) library.recordProgress(item, 0, null, true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.errorText()
            _nowPlaying.update { it?.copy(loading = false, error = msg) }
            _notices.emit(PlayerNotice.Failed(msg))
        }
    }

    /** Loads [source] for [s]: through its relay, at its speed, its captions pick applied anew once the tracks arrive; playing when [play]. */
    private fun apply(s: PlaybackSession, source: MediaSource, play: Boolean) {
        s.subtitleApplied = false
        engine.load(source.copy(relay = s.relay))
        engine.setSpeed(s.speed)
        if (play) engine.play() else engine.pause()
    }

    private suspend fun saveSession() {
        val np = _nowPlaying.value ?: return
        val s = session ?: return
        library.recordWatch(np.item, s.startedAtMillis, s.meter.watchedMillis)
    }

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
        val es = engine.state.value
        es.durationMillis?.let { seekTo(es.seekableStartMillis + ((it - es.seekableStartMillis) * f.coerceIn(0f, 1f)).toLong()) }
    }

    /** Carries out [a] when it acts on playback and returns true; returns false for the window's and the view's own actions (fullscreen, theater, stats, screenshot, bookmark). */
    public fun perform(a: PlayerAction): Boolean {
        when (a) {
            PlayerAction.TogglePlay -> togglePlay()
            is PlayerAction.SeekBy -> seekBy(a.millis)
            is PlayerAction.SeekToFraction -> seekToFraction(a.fraction)
            is PlayerAction.Volume -> stepVolume(a.delta)
            PlayerAction.ToggleMute -> toggleMute()
            is PlayerAction.FrameStep -> frameStep(a.forward)
            is PlayerAction.Speed -> stepSpeed(a.up)
            PlayerAction.ToggleSubtitles -> toggleSubtitles()
            PlayerAction.Next -> scope.launch { next() }
            PlayerAction.Previous -> scope.launch { previous() }
            PlayerAction.ToggleFullscreen, PlayerAction.ToggleTheater, PlayerAction.ToggleStats, PlayerAction.Screenshot, PlayerAction.AddBookmark -> return false
        }
        return true
    }

    /** Carries out an options command. */
    public fun perform(c: PlayerCommand) {
        when (c) {
            is PlayerCommand.SetQuality -> setQuality(c.quality)
            is PlayerCommand.SetSpeed -> setSpeed(c.speed)
            is PlayerCommand.SetAudio -> setAudioLanguage(c.choice.id.ifEmpty { null })
            PlayerCommand.SleepOff -> sleepTimer.cancel()
            is PlayerCommand.SleepIn -> sleepTimer.start(c.minutes)
            PlayerCommand.SleepAtEnd -> sleepTimer.endOfItem()
            is PlayerCommand.SleepExtend -> sleepTimer.extend(c.minutes)
            is PlayerCommand.SetAudioOnly -> setAudioOnly(c.on)
            is PlayerCommand.SetSkipSilence -> setSkipSilence(c.on)
            is PlayerCommand.SetNormalizeVolume -> setNormalizeVolume(c.on)
            is PlayerCommand.SetLoop -> setLoop(c.on)
        }
    }

    /** Sets the volume (0..1, clamped); unmutes. */
    public fun setVolume(volume: Float): Unit = engine.setVolume(volume.coerceIn(0f, 1f))
    /** Steps from the shown volume ([shownVolume]). */
    public fun stepVolume(delta: Float): Unit = setVolume(shownVolume(engine.state.value) + delta)
    public fun toggleMute(): Unit = engine.setMuted(!engine.state.value.muted)
    /** One frame forward or back; ignored while playing. */
    public fun frameStep(forward: Boolean) { if (!engine.state.value.playing) engine.frameStep(forward) }

    public fun setSkipSilence(on: Boolean) { scope.launch { library.set(SkipSilencePref, on) } }
    public fun setNormalizeVolume(on: Boolean) { scope.launch { library.set(NormalizeVolumePref, on) } }

    public fun goLive(): Unit = engine.seekToLiveEdge()

    public fun setSpeed(speed: Float) {
        if (_nowPlaying.value?.live == true) return
        val v = speed.coerceIn(SPEEDS.first(), SPEEDS.last())
        engine.setSpeed(v)
        session?.speed = v
        scope.launch { library.set(SpeedPref, v) }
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
        scope.launch { library.set(AudioLanguagePref, remember.orEmpty()) }
        if (np.streams?.let(::hasAdaptive) == true) {
            val p = lang?.substringBefore('-')?.lowercase()
            engine.state.value.audioTracks.firstOrNull { p != null && it.language?.substringBefore('-')?.lowercase() == p }
                ?.let { engine.selectAudio(it.id) }
        } else reload()
    }

    public fun setAudioOnly(on: Boolean) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(audioOnly = on)
        scope.launch { library.set(AudioOnlyPref, on) }
        reload()
    }

    /** Reloads the current item with the current choices, at the current position. */
    private fun reload() {
        val np = _nowPlaying.value ?: return
        val streams = np.streams ?: return
        val s = session ?: return
        val es = engine.state.value
        runCatching { buildSource(titled(np), streams, np.quality, np.audioLanguage, np.audioOnly, es.positionMillis, np.subtitleTranslation?.let { s.translation }, np.audioQuality) }
            .onSuccess { apply(s, it, play = es.playing) }
            .onFailure { scope.launch { _notices.emit(PlayerNotice.Failed(it.errorText())) } }
    }

    public fun setLoop(on: Boolean) { _loop.value = on }

    /** Shows [chapters] from a comment in place of the item's own, until [clearCommentChapters] or the next item; nothing is saved. */
    public fun useCommentChapters(commentId: String, author: String, chapters: List<Chapter>) {
        _nowPlaying.update { np -> np?.takeIf { !it.loading && chapters.isNotEmpty() }?.copy(commentChapters = CommentChapters(commentId, author, chapters.sortedBy { it.startSeconds })) ?: np }
    }

    public fun clearCommentChapters() { _nowPlaying.update { it?.copy(commentChapters = null) } }

    /** Shows captions [trackId] (null: off) and remembers its language for the next items. */
    public fun selectSubtitle(trackId: String?) {
        engine.selectSubtitle(trackId)
        val s = session ?: return
        s.subtitleLanguage = engine.state.value.subtitleTracks.firstOrNull { it.id == trackId }?.language.orEmpty()
        val language = s.subtitleLanguage
        scope.launch { library.set(SubtitlesLanguagePref, language) }
    }

    /**
     * Shows the captions machine-translated into [language]: the source's own track when it has one in that language,
     * else reloads at the current position with the translation added, and remembers the language.
     */
    public fun translateSubtitles(language: String) {
        val np = _nowPlaying.value ?: return
        val streams = np.streams ?: return
        val s = session ?: return
        val own = subtitleTrack(engine.state.value, language)
        if (own != null && np.subtitleTranslation != language) return selectSubtitle(own.id)
        if (translatedSubtitle(streams, language, null) == null) return
        s.subtitleLanguage = language
        scope.launch { library.set(SubtitlesLanguagePref, language) }
        if (np.subtitleTranslation == language) { own?.let { engine.selectSubtitle(it.id) }; return }
        scope.launch {
            val sub = translatedSubtitle(streams, language, translatedLabel(language))?.let { prepared(listOf(it), streams.playerHeaders).single() }
            // why: the user may have moved to another item while the captions were prepared
            if (_nowPlaying.value?.item != np.item) return@launch
            session?.translation = sub
            _nowPlaying.update { it?.copy(subtitleTranslation = language) }
            reload()
        }
    }

    /** `c`: captions off, or on in the remembered language (else the first track). */
    public fun toggleSubtitles() {
        val s = engine.state.value
        selectSubtitle(if (s.selectedSubtitle != null) null else (subtitleTrack(s) ?: s.subtitleTracks.firstOrNull())?.id)
    }

    private fun subtitleTrack(s: EngineState, language: String? = session?.subtitleLanguage): Track? {
        val want = primary(language.orEmpty()).orEmpty().ifEmpty { return null }
        val matches = s.subtitleTracks.filter { primary(it.language) == want }
        // why: the translated track is added last; once loaded it is the one asked for
        return if (_nowPlaying.value?.subtitleTranslation?.let(::primary) == want) matches.lastOrNull() else matches.firstOrNull()
    }

    public fun acceptSkip(segment: Segment): Unit = seekTo((segment.endSeconds * 1000).toLong())
    public fun undoSkip(segment: Segment): Unit = seekTo((segment.startSeconds * 1000).toLong())

    public suspend fun next() {
        nextPart(_nowPlaying.value)?.let { return partJob(it).join() }
        launchLoad {
            val np = _nowPlaying.value
            val target = library.advanceQueue() ?: np?.let { nextEntryItem(it) }
            // why: a comic opens in the reader, which the UI owns; the player stops before it
            target?.let { if (!handedOver(it)) start(it, push = true) }
        }.join()
    }

    public suspend fun previous() {
        val np = _nowPlaying.value ?: return
        if (engine.state.value.positionMillis > RESTART_MILLIS) return seekTo(0)
        np.partIndex?.takeIf { it > 0 }?.let { return partJob(it - 1).join() }
        launchLoad {
            val queued = library.retreatQueue(np.item)
            // why: the queue wins; only without it does the series walk (and its source) get asked
            val back = if (queued == null) previousEntryItem(np) else null
            when {
                queued != null -> if (!handedOver(queued)) start(queued, push = false)
                back != null -> if (!handedOver(back)) start(back, push = false)
                played.isEmpty() -> seekTo(0)
                else -> start(played.removeLast(), push = false)
            }
        }.join()
    }

    public suspend fun close() {
        loadJob?.cancel()
        sleepTimer.cancel()
        saveProgress()
        saveSession()
        session = null
        engine.stop()
        _nowPlaying.value = null
    }

    internal suspend fun onState(es: EngineState) {
        val np = _nowPlaying.value ?: return
        if (np.loading || np.error != null || !es.loaded) return
        val s = session ?: return
        if (!s.subtitleApplied && es.subtitleTracks.isNotEmpty()) {
            s.subtitleApplied = true
            subtitleTrack(es)?.let { engine.selectSubtitle(it.id) }
        }
        if (!es.started) return
        val now = library.clock()
        s.meter.tick(now, es.playing && !es.buffering)
        val paused = s.wasPlaying && !es.playing
        s.wasPlaying = es.playing
        if (paused || (es.playing && now - s.lastRecordMillis >= RECORD_EVERY_MILLIS)) {
            s.lastRecordMillis = now
            if (!np.live) record(np, es.positionMillis, es.durationMillis)
            saveSession()
        }
        if (np.live) return
        // why: while a seek settles the engine still reports the position before it, so a skip there lands at the wrong time
        if (!es.playing || es.buffering) return
        when (val d = decideSkip(es.positionMillis, np.segments, actions, s.handled)) {
            SkipDecision.None -> {}
            is SkipDecision.Skip -> {
                s.handled += d.segment
                println("(tyba.player) skip ${d.segment.category} at ${es.positionMillis}ms to ${d.toMillis}ms")
                engine.seekTo(d.toMillis)
                _notices.emit(PlayerNotice.Skipped(d.segment))
            }
            is SkipDecision.Ask -> { s.handled += d.segment; _notices.emit(PlayerNotice.AskSkip(d.segment)) }
        }
    }

    internal suspend fun onEvent(e: EngineEvent) {
        when (e) {
            EngineEvent.Ended -> {
                val np = _nowPlaying.value ?: return
                if (sleepTimer.itemEnded()) { saveSession(); return }
                if (_loop.value && !np.live) { session?.handled?.clear(); engine.seekTo(0); engine.play(); return }
                val s = engine.state.value
                val d = s.durationMillis ?: s.positionMillis
                record(np, d, d)
                saveSession()
                next()
            }
            EngineEvent.NextRequested -> next()
            EngineEvent.PreviousRequested -> previous()
        }
    }
}

public fun qualityChoices(np: NowPlaying?, s: EngineState): List<Int> =
    if (s.videoHeights.isNotEmpty()) s.videoHeights else np?.streams?.let(::heightsOf).orEmpty()
