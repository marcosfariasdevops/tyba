package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaybackHint
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SUBTITLES_DIR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.markedBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.PlaybackAsk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.PodcastExtras
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.prepareSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionRepeat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.canChangeItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.isHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.isWatchPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.sameItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Path
import kotlin.math.roundToInt

public const val SPEED_SETTING: String = "player.speed"
public const val SKIP_SILENCE_SETTING: String = "player.skipSilence"
public const val NORMALIZE_VOLUME_SETTING: String = "player.normalizeVolume"
public const val VOLUME_BOOST_SETTING: String = "player.volumeBoost"
public const val SUBTITLE_SCALE_SETTING: String = "player.subtitleScale"
public const val SUBTITLE_BG_ALPHA_SETTING: String = "player.subtitleBgAlpha"
public const val AUDIO_ONLY_SETTING: String = "player.audioOnly"

/** "true": music (a MUSIC item, or a source category of "Music") starts audio-only; the player's toggle still turns the video on. */
public const val MUSIC_AUDIO_ONLY_SETTING: String = "player.musicAudioOnly"

/** "false": what follows an item, from the queue or as the next episode, waits for Next or a pick. */
public const val AUTOPLAY_SETTING: String = "player.autoplay"

internal fun isMusic(item: PlayItem, detail: Detail?): Boolean = item.type == ContentType.MUSIC || detail?.item?.type == ContentType.MUSIC || detail?.category.equals("Music", ignoreCase = true)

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
    /** The typed cause of a failed start, kept only in memory for recovery; never the widget error text or a recovery URL. */
    val errorCause: Throwable? = null,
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
    /** The timed transcript of a podcast item (Podcasting 2.0), which comes after it starts, as its chapters do; empty when it has none. */
    val transcript: List<TranscriptCue> = emptyList(),
    /** The paired device this item loads through (ADR 0007); null when it loads directly. */
    val relay: RelayProxy? = null,
    /** The entry playing when the item has no parts (API 1.24.0, ADR 0019); null otherwise. */
    val entryRef: EntryRef? = null,
    /** The entries of the playing one's section, in order, once loaded; each carries its [EntryRef]. */
    val entries: List<Item> = emptyList(),
    /** True when no entry is known to follow the playing one: the last of its section, and the section is the last. */
    val lastEntry: Boolean = false,
    /** Where the next page of [entries] starts; null once the whole section is loaded. */
    val entriesCursor: String? = null,
    /** True when [entries] did not load as far as the playing one, so what is beside it is not known; going there loads them again. */
    val entriesFailed: Boolean = false,
    /** Chapters a comment gave this item for this playback only; every new load of an item starts without them. */
    val commentChapters: CommentChapters? = null,
    /** The file that is still arriving while it plays; null for everything else. */
    val arriving: ArrivingMedia? = null,
    /** It plays in place, one of a run of clips that a viewer goes through (docs/player.md): it has no queue, and nothing follows it by itself. */
    val clip: Boolean = false,
) {
    /** A clip too short, or with a length not known yet, to leave a trace: History, the archive and the other devices do not hear of it. */
    internal fun passes(durationMillis: Long?): Boolean = clip && (durationMillis == null || durationMillis <= CLIP_MILLIS)

    /** What the seek bar, the controls and the chapters tab show: the comment's chapters while one is in use, else the item's own. */
    val chapters: List<Chapter> get() = commentChapters?.chapters ?: detail?.chapters.orEmpty()

    /** 0-based index of the playing entry in [entries], or null. */
    val entryIndex: Int? get() = entries.indexOfFirst { it.id == item.itemId }.takeIf { it >= 0 }
    val parts: List<Part> get() = detail?.parts.orEmpty()
    val part: Part? get() = partIndex?.let { parts.getOrNull(it) }

    /** [parts] are episodes, each with its own end for autoplay (docs/player.md); else they are one work, played on to its end, as an audiobook's always are. */
    val partsAreEpisodes: Boolean get() = detail?.partsKind == PartsKind.EPISODES && item.type != ContentType.AUDIOBOOK

    /** Who reads an audiobook aloud (API 1.35.0): the detail's narrators, else its item's; empty when the source does not say. */
    val narrators: List<String> get() = detail?.narrators?.ifEmpty { detail.item.narrators }.orEmpty()

    /** What streams and comments are asked for: the part's id in parts mode, else the item's. */
    val playId: String get() = part?.id ?: item.itemId
}

public sealed interface PlayerNotice {
    public data class Skipped(val segment: Segment) : PlayerNotice
    public data class AskSkip(val segment: Segment) : PlayerNotice
    public data class Failed(val message: String) : PlayerNotice

    /** The entry after the playing one ([forward]), or before it, could not be looked up; asking for it again tries once more. */
    public data class EntryFailed(val forward: Boolean) : PlayerNotice
}

/**
 * Where the engine sends an item it must not play (a comic chapter, docs/reader.md): the app opens it its own way, and the reader resumes the page from history.
 * Only the app knows the screens, so core hands the item over instead of loading it.
 */
public fun interface UnplayableSink {
    public fun handOver(item: PlayItem)
}

/** The one player of the process. Every engine call runs in [scope] (the main thread). */
public class PlayerController internal constructor(
    private val parts: PlayerParts,
    public val engine: PlayerEngine,
    private val scope: CoroutineScope,
    private val systemLanguage: () -> String,
    private val subtitleDir: Path,
    navigationSource: NavigationSource,
    private val watchSessions: StateFlow<SessionControl?> = parts.watchTogether.session,
    watchDispatcher: CoroutineDispatcher? = null,
) {
    public constructor(
        parts: PlayerParts,
        engine: PlayerEngine,
        scope: CoroutineScope,
        systemLanguage: () -> String = ::deviceLanguage,
        subtitleDir: Path = parts.cacheDir / SUBTITLES_DIR,
    ) : this(parts, engine, scope, systemLanguage, subtitleDir, RepositoryNavigation(parts.queue, parts.series), parts.watchTogether.session)

    private val prefs get() = parts.prefs
    private val device get() = parts.device
    private val history get() = parts.history
    private val streamRepository get() = parts.streams
    private val sourceRelay get() = parts.sourceRelay
    private val tunnelControl get() = parts.tunnelControl
    private val http get() = parts.http
    private val ioDispatcher get() = parts.ioDispatcher
    private val clock get() = parts.clock

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    public val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()
    private val _notices = MutableSharedFlow<PlayerNotice>(extraBufferCapacity = 16)
    public val notices: SharedFlow<PlayerNotice> = _notices

    private val translated = TranslatedSubtitles(
        SubtitleHost(engine, nowPlaying, parts.gatekeeper.contentGate(), streamRepository::captionLines, wanted = { session?.takeIf { it.captions == null }?.subtitleLanguage }, onGone = ::showOwnSubtitles),
        parts.subtitles,
        subtitleDir,
        ioDispatcher,
    )

    /** The controls' state; null while nothing plays. */
    public val controls: StateFlow<ControlState?> =
        combine(nowPlaying, engine.state, prefs.prefState(KeptLanguagesPref).map { keptLanguagesFor(it, systemLanguage()) }, prefs.prefState(OpenSubtitleGroupsPref), translated.state) { np, s, read, open, ai -> np?.let { controlState(it, s, read, ai).copy(openSubtitleGroups = open) } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    private val navigation = Navigation(navigationSource)
    internal var actions: Map<SegmentCategory, SegmentAction> = emptyMap()
        private set
    private var session: PlaybackSession? = null

    /** What a start loads: [partIndex] of [item] with its detail in [reuse], at [startMillis] instead of its resume point, with [captions] picked in the session. */
    private class Start(var item: PlayItem, val partIndex: Int? = null, val reuse: Detail? = null, val startMillis: Long? = null, var clip: Boolean = false, val captions: CaptionsPick? = null, val failedUrls: List<String> = emptyList(), val askedAgain: Boolean = false, val quality: Quality? = null) {
        /** The server is still to change for this item, a new one. */
        var changesServer = false

        /** The clip was closed while it was the item in [NowPlaying]; a request that cancels the close ends it instead of loading it. */
        var closed = false
    }

    /** The detail of the item in [NowPlaying] that started before it was known, and the job that puts it there; let go of when playback moves on. */
    private class LateDetail(val detail: Deferred<Detail?>) {
        var job: Job? = null

        /** Starts the item over at its part, once the detail told of parts. */
        var restart: Job? = null

        fun drop() {
            job?.cancel()
            restart?.cancel()
            detail.cancel()
        }
    }
    private var lateDetail: LateDetail? = null

    /** The start of the item in [NowPlaying] while it loads. */
    private var starting: Start? = null

    private class FailedStart(
        val start: Start,
        /** Null for an item that failed while it played, as [NowPlaying.errorCause] is, unless its file stopped arriving. */
        val error: Throwable?,
    )
    private var failedStart: FailedStart? = null
    private var loadJob: Job? = null

    /** The load of the last [clip], cancelled by any other. */
    private var clipJob: Job? = null
    private var entriesJob: Job? = null

    /** What the engine reads while it arrives, let go of when playback moves on; [arrivingJob] stops the item when it fails. */
    private var arriving: ArrivingMedia? = null
    private var arrivingJob: Job? = null

    /** Whether the item being loaded plays once it is ready: as it was opened, or as [setPlaying] asked since. A failed start keeps it for its retry. */
    private var playWhenLoaded = true

    /** Whether the loaded item is meant to be playing, for an engine that does not tell ([EngineState.playWhenReady]) once it has failed. */
    private var meantToPlay = true

    /** Another item, or none, has been asked for and is not on yet. */
    private var switching = false
    private var segmentsJob: Job? = null
    private var extrasJob: Job? = null
    private val _loop = MutableStateFlow(false)

    /** Replay the current item when it ends instead of moving on in the queue. */
    public val loop: StateFlow<Boolean> = _loop.asStateFlow()

    private val _abLoop = MutableStateFlow(AbLoop())

    /** Optional A-B segment repeat bounds for the current item. */
    public val abLoop: StateFlow<AbLoop> = _abLoop.asStateFlow()
    private var abLoopWaitingForReturn: Boolean = false

    /** Names the machine-translated track by its language tag; the UI sets it to a localised label. */
    public var translatedLabel: (String) -> String = { it }

    /** Receives every item the engine refuses to play; the app sets it to its opener. Until then such an item is dropped. */
    public var unplayable: UnplayableSink = UnplayableSink { }

    /** Whether [item] goes to [unplayable] instead of the engine, which it then does. */
    private fun handedOver(item: PlayItem): Boolean {
        if (Opening.of(item) != Opening.Play) {
            unplayable.handOver(item)
            return true
        }
        return false
    }

    /** Pauses after a while or at the end of the item; the player's menu drives it. */
    public val sleepTimer: SleepTimer = SleepTimer(engine, scope, clock, pause = { setPlaying(false) })

    /** The options menu's rows; null while nothing plays. */
    public val options: StateFlow<List<OptionRow>?> =
        combine(controls, nowPlaying, loop, sleepTimer.state, combine(prefs.pref(SkipSilencePref), prefs.pref(NormalizeVolumePref), ::Pair)) { c, np, l, s, (skip, norm) ->
            if (c == null || np == null) null else playerOptions(np, c, l, s, skip, norm, engine.audioFilters)
        }.stateIn(scope, SharingStarted.Eagerly, null)

    internal val patience = StallPatience(prefs)

    init {
        scope.launch { prefs.pref(SkipSilencePref).collect { engine.setSkipSilence(it) } }
        scope.launch { prefs.pref(NormalizeVolumePref).collect { engine.setNormalizeVolume(it) } }
        scope.launch { prefs.pref(VolumeBoostPref).collect { engine.setVolumeBoost(it) } }
        scope.launch {
            combine(prefs.pref(SubtitleScalePref), prefs.pref(SubtitleBackgroundAlphaPref), ::SubtitleAppearance)
                .collect { engine.setSubtitleAppearance(it) }
        }
        scope.launch { engine.state.collect { guarded { onState(it) } } }
        scope.launch { guarded { translated.run() } }
        scope.launch { patience.stalls(nowPlaying, engine.state).collect { guarded { onStall() } } }
        scope.launch { engine.events.collect { guarded { onEvent(it) } } }
        scope.launch { combine(nowPlaying, engine.state) { np, s -> np != null && !s.ended }.distinctUntilChanged().collect { tunnelControl.playbackActive(it) } }
        scope.launch { streamRepository.segmentActions().collect { actions = it } }
        scope.launch {
            navigation.source.queue.collect {
                guarded {
                    navigation.queueChanged(it)
                    updateNavigation()
                }
            }
        }
    }

    /** Runs one collector step; a failure is reported and the collection goes on. */
    internal suspend inline fun guarded(block: suspend () -> Unit) {
        runCatchingContained {
            block()
        }.onFailure { e ->
            // why: one failed database write must not end the collector for the rest of the process
            CrashReports.error("player", e)
        }
    }

    private suspend fun prepared(subs: List<Subtitle>, headers: Map<String, String>, first: List<String> = emptyList()): List<Subtitle> = prepareSubtitles(subs, headers, engine.subtitleFormats, http, subtitleDir, io = ioDispatcher, first = first)

    private fun updateNavigation() {
        val (previous, next) = if (_nowPlaying.value?.clip == true) false to false else navigation.buttons(_nowPlaying.value)
        engine.setQueueNavigation(hasPrevious = previous, hasNext = next)
    }

    /**
     * Loads the section of the playing entry, up to its page, into [NowPlaying.entries]; a failure leaves what was read before it, playback goes on. A job of its own:
     * a next, a previous or an end that comes meanwhile waits for it, and only another item ends it.
     */
    private fun loadEntries(item: PlayItem, ref: EntryRef): Job? {
        if (ref.sectionId == null) return null
        entriesJob?.cancel()
        return scope.launch {
            val page = navigation.source.entries(item, ref) ?: return@launch
            _nowPlaying.update {
                if (it != null && sameItem(it.item, item)) it.copy(entries = page.items, lastEntry = page.last, entriesCursor = page.cursor, entriesFailed = page.failed) else it
            }
            updateNavigation()
        }.also { entriesJob = it }
    }

    /** The playing item once it and its entries are loaded, and loaded again when they failed; [detail]: also once a detail that is still to come names its entry. */
    private suspend fun withEntries(detail: Boolean): NowPlaying? {
        whileLoading()?.let { return it }
        // why: what is beside any other item is known once it has loaded, and the next or previous that asks ended its load
        finishLoad()
        if (detail) lateDetail?.job?.join()
        entriesJob?.join()
        val np = _nowPlaying.value ?: return null
        val ref = np.entryRef?.takeIf { np.entriesFailed } ?: return np
        loadEntries(np.item, ref)?.join()
        return _nowPlaying.value
    }

    /** The item that still loads, with its entries: a file that arrives can take minutes, and what is beside it does not wait for that. Null when only the load tells it. */
    private suspend fun whileLoading(): NowPlaying? {
        val np = _nowPlaying.value?.takeIf { it.loading } ?: return null
        // why: the parts of an item come before what is beside it, and which it has is known once it has loaded
        if (np.item.source != TORRENT_SOURCE) return null
        val ref = np.item.entry?.takeIf { it.sectionId != null } ?: return null
        val page = navigation.source.entries(np.item, ref)?.takeIf { !it.failed } ?: return null
        return np.copy(entryRef = ref, entries = page.items, lastEntry = page.last, entriesCursor = page.cursor).takeIf { it.entryIndex != null }
    }

    /** What [find] finds on the way to the next item ([forward]) or the previous one, or what [none] does when there is nothing; null, with a notice, when the source failed. */
    private suspend fun found(forward: Boolean, none: () -> Unit = {}, find: suspend () -> PlayItem?): PlayItem? = runCatchingExceptions {
        find().also { if (it == null) none() }
    }.getOrElse { e ->
        println("(tyba.player) ${if (forward) "next" else "previous"} entry failed: ${e.errorText()}")
        _notices.emit(PlayerNotice.EntryFailed(forward))
        null
    }

    private var moreEntries: Job? = null

    /** Appends the next page of the playing entry's section to [NowPlaying.entries]; nothing once all are loaded or while a page loads. A failure keeps the list. */
    public fun loadMoreEntries() {
        val np = _nowPlaying.value ?: return
        val ref = np.entryRef ?: return
        val cursor = np.entriesCursor ?: return
        if (moreEntries?.isActive == true) return
        moreEntries = scope.launch {
            val page = navigation.source.moreEntries(np, ref) ?: return@launch
            _nowPlaying.update { if (it?.item == np.item && it.entriesCursor == cursor) it.copy(entries = page.items, lastEntry = page.last, entriesCursor = page.cursor, entriesFailed = it.entriesFailed && page.items.none { e -> e.id == np.item.itemId }) else it }
            updateNavigation()
        }
    }

    /** Loads part [index] of the playing item, reusing its detail. */
    private fun partJob(index: Int): Job {
        val np = _nowPlaying.value
        return launchLoad { if (np != null) start(Start(np.item, index, np.detail), push = false) }
    }

    public fun playPart(index: Int) {
        if (watchControl != null) return
        if (_nowPlaying.value?.parts?.indices?.contains(index) == true) partJob(index)
    }

    private val pushes = ProgressPush()
    private val watchControl get() = watchSessions.value
    private val watchNavigation = Mutex()

    init {
        WatchPlayback(this, watchSessions, scope, watchDispatcher)
    }

    private fun sendWatch(control: SessionControl, command: Command): Job = scope.launch {
        if (control === watchControl) guarded { control.command(command) }
    }

    private fun proposeOpen(control: SessionControl, item: PlayItem, startMillis: Long = 0, reader: ReaderPosition? = null, autoplay: Boolean = true): Job? {
        val state = control.state.value ?: return null
        if (!state.canChangeItem(control.selfId) || sameItem(item, state.item)) return null
        return sendWatch(control, Command.Open(item.toWire(), startMillis.coerceAtLeast(0), reader, autoplay = autoplay))
    }

    /** Saves the place; [force] is false only for a save while playing, so an audiobook's source hears of it at [ProgressPush]'s pace. */
    private suspend fun record(np: NowPlaying, pos: Long, dur: Long?, force: Boolean = true) {
        if (np.passes(dur)) return
        val p = np.part ?: return history.recordProgress(np.item, pos, dur, false)
        val kind = if (np.detail?.partsKind == PartsKind.EPISODES) "episodes" else "parts"
        history.recordPartProgress(np.item, PartRef(p.id, checkNotNull(np.partIndex) { "a part is playing without an index" } + 1, np.parts.size, kind), pos, dur)
        if (np.item.type == ContentType.AUDIOBOOK && pushes.due(clock(), force)) {
            val finished = Progress.reached(np.item.type, pos, dur)
            // why: docs/library.md, the source's answer never holds up playback
            scope.launch { history.pushProgress(np.item, p.id, pos, finished) }
        }
    }

    private fun titled(np: NowPlaying): PlayItem = titled(np.item, np.detail, np.partIndex)

    /** The only way a load starts: cancels the previous one, so the last request wins; a request that starts nothing takes up again the load it cancelled. */
    private fun launchLoad(block: suspend () -> Unit): Job {
        val prev = loadJob
        prev?.cancel()
        switching = true
        segmentsJob?.cancel()
        // why: the previous load finishes its non-cancellable move before this one reads the playing item or the queue
        return scope.launch {
            prev?.cancelAndJoin()
            block()
            finishLoad()
            switching = false
        }.also { loadJob = it }
    }

    /** Loads the item on screen whose load was cancelled, if any, or ends it when it is a closed clip. */
    private suspend fun finishLoad() {
        val np = _nowPlaying.value?.takeIf { it.loading } ?: return
        val start = starting?.takeIf { sameItem(it.item, np.item) } ?: return
        if (start.clip && start.closed) shut() else load(start)
    }

    /** Starts [item]; [startMillis] overrides the resume point (a bookmark). */
    public fun open(item: PlayItem, startMillis: Long? = null) {
        requestOpen(item, startMillis, autoplay = true)
    }

    public suspend fun play(item: PlayItem, startMillis: Long? = null) {
        requestOpen(item, startMillis, autoplay = true)?.join()
    }

    /** Loads [item] paused at [startMillis] (or its resume point), ready to play: what another device played (handoff, ADR 0007). */
    public fun prepare(item: PlayItem, startMillis: Long? = null) {
        requestOpen(item, startMillis, autoplay = false)
    }

    /** Whether [clip] plays anything now: in a watch session what plays is everybody's. */
    public val playsClips: Boolean get() = watchControl == null

    /** Plays [item] in place, as one of a run of clips ([NowPlaying.clip]), from where History left it. */
    public fun clip(item: PlayItem) {
        if (!playsClips || Opening.of(item) != Opening.Play) return
        clipJob = launchLoad { start(Start(item, clip = true), push = true) }
    }

    /** The clip goes on as anything else that plays, at the same position. */
    public fun keepClip() {
        starting?.clip = false
        failedStart?.start?.clip = false
        _nowPlaying.update { it?.copy(clip = false) }
        updateNavigation()
    }

    /** Ends the clip that plays; whatever else plays goes on. */
    public fun closeClip() {
        // why: another request in the same instant cancels the close before it has run
        if (_nowPlaying.value?.clip == true) starting?.closed = true
        // why: one asked for a moment ago is not on yet, and would play on with nothing to stop it by
        if (_nowPlaying.value?.clip == true || clipJob?.isActive == true) launchLoad { if (_nowPlaying.value?.clip == true) shut() }
    }

    private fun requestOpen(item: PlayItem, startMillis: Long?, autoplay: Boolean): Job? {
        val control = watchControl
        if (control != null) {
            val start = (startMillis ?: 0).coerceAtLeast(0)
            when (Opening.of(item)) {
                Opening.Read -> return proposeOpen(control, item, reader = ReaderPosition(start.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), 0), autoplay = autoplay)

                // why: library bookmarks hold an absolute text offset, while ReaderPosition is relative to a document chapter
                Opening.ReadBook -> return proposeOpen(control, item, start, autoplay = autoplay)

                Opening.Play -> return if (item.type.isWatchPlayback) proposeOpen(control, item, start, autoplay = autoplay) else null

                is Opening.SeriesPage, Opening.Unavailable -> Unit
            }
        }
        if (handedOver(item)) return null
        return launchLoad { start(Start(item, startMillis = startMillis), push = true, autoplay = autoplay) }
    }

    internal fun openFromWatch(control: SessionControl, item: PlayItem, startMillis: Long) {
        val current = _nowPlaying.value
        val push = current == null || !sameItem(current.item, item)
        launchLoad {
            start(Start(item, startMillis = startMillis), push = push, autoplay = false) { watchControl === control && sameItem(item, control.state.value?.item) }
        }
    }

    // why: the media never waits for SponsorBlock or an extension; segments of an item that is no longer playing are dropped
    private fun loadSegments(item: PlayItem) {
        segmentsJob = scope.launch {
            val found = streamRepository.fetchSegments(item)
            _nowPlaying.update { np -> if (np != null && np.item.source == item.source && np.item.itemId == item.itemId) np.copy(segments = found) else np }
        }
    }

    // why: the sound never waits for a podcast's chapters and transcript, which can be on a slow server
    private fun loadExtras(s: PlaybackSession) {
        extrasJob = scope.launch {
            guarded { streamRepository.podcastExtras(s.item.source, s.item.itemId).collect { if (session === s) attach(it) } }
        }
    }

    /** Puts what has come of the playing item's [extras] on it; the transcript is one more subtitle track of what plays. */
    private fun attach(extras: PodcastExtras) {
        val np = _nowPlaying.value ?: return
        val transcript = extras.transcript
        val new = transcript?.takeIf { it.track !in np.streams?.subtitles.orEmpty() }
        _nowPlaying.update {
            it?.copy(
                detail = extras.detail(it.item) ?: it.detail,
                streams = if (new == null) it.streams else it.streams?.let { s -> s.copy(subtitles = s.subtitles + new.track) },
                transcript = transcript?.cues.orEmpty(),
            )
        }
        if (new != null && np.error == null) engine.addSubtitles(new.track, new.cues)
    }

    /** Makes [start] the playing item, unless it is no longer [wanted] once this device's own link of it is known. */
    private suspend fun start(start: Start, push: Boolean, autoplay: Boolean = true, wanted: () -> Boolean = { true }) {
        locate(start)
        if (!wanted()) return
        prelude(start, push, autoplay)
        load(start)
    }

    /**
     * Starts the failed item again without moving the queue or saving history again: a failed start with its original arguments, and one that failed
     * while it played at its part, where that stopped. [error] rejects a stale callback; null for whatever failed.
     */
    public fun retry(error: Throwable? = null) {
        val np = _nowPlaying.value ?: return
        val failed = failedStart ?: return
        if (error != null && failed.error !== error) return
        if (np.error == null || np.errorCause !== failed.error || !sameItem(np.item, failed.start.item)) return
        launchLoad { start(failed.start, push = false, autoplay = playWhenLoaded) }
    }

    // why: what comes from a watch session carries no link, and the history keeps the one of the item that plays
    private suspend fun locate(start: Start) {
        start.item = streamRepository.located(start.item)
    }

    /** The part of a [start] that changes what is playing: saves the previous item, then makes the start's the playing one (loading). */
    private suspend fun prelude(start: Start, push: Boolean, autoplay: Boolean = true) {
        val item = start.item
        failedStart = null
        segmentsJob?.cancel()
        extrasJob?.cancel()
        val current = _nowPlaying.value
        // why: a failed save must not stop the next item from loading
        guarded {
            saveProgress()
            saveSession()
        }
        // why: the previous item must not keep playing under this item's loading state or error
        engine.pause()
        letGo()
        dropLateDetail()
        translated.clear()
        _abLoop.value = AbLoop()
        abLoopWaitingForReturn = false
        engine.setSubtitleDelay(0L)
        if (push && current != null && !current.clip) navigation.left(current.item)
        updateNavigation()
        val newVideo = current == null || current.item.source != item.source || current.item.itemId != item.itemId
        playWhenLoaded = autoplay
        if (newVideo) entriesJob?.cancel()
        start.changesServer = newVideo
        // why: a retry starts the same one again, also when it was closed a moment before
        start.closed = false
        starting = start
        _nowPlaying.value = NowPlaying(item, clip = start.clip)
        if (start.clip) updateNavigation()
    }

    private suspend fun load(from: Start) {
        val item = from.item
        switching = false
        // why: the server must change before the stream URL is resolved, because the URL may be bound to the exit IP; parts and reloads of the same item keep the server
        if (from.changesServer) tunnelControl.beforeNewVideo()
        from.changesServer = false
        var entry: EntryRef? = null
        val s = PlaybackSession(item, clock()).also { session = it }
        // why: a load that fails before its plan is retried with the pick it came with
        s.captions = from.captions
        var index: Int? = null
        runCatchingExceptions {
            // why: a load that was cancelled and taken up again left the detail of its first try
            dropLateDetail()
            // why: everyone in a watch session starts the same part, so there the detail comes first
            val ask: PlaybackAsk = { detail -> playbackHint(item, detail, from) }
            val r = streamRepository.resolveMedia(item, from.partIndex, from.reuse, later = scope.takeIf { watchControl == null }, playback = ask)
            s.askedAgain = from.askedAgain
            s.failedUrls = from.failedUrls
            lateDetail = r.later?.let(::LateDetail)
            index = r.partIndex
            r.arriving?.let(::follow)
            // why: a clip is watched where its picture would be, so it has one whatever the player is set to
            val playback = prefs.playbackPrefs(device.metered.value, seriesKey(item, r.detail)).let { if (from.quality != null) it.copy(quality = from.quality) else it }
                .let { if (from.clip) it.copy(audioOnly = false, musicAudioOnly = false) else it }
            val wanted = captionLanguages(playback, systemLanguage(), keptLanguagesFor(prefs.prefValue(KeptLanguagesPref), systemLanguage()))
            val streams = r.streams.copy(subtitles = prepared(r.streams.subtitles + r.arriving?.subtitles().orEmpty(), r.streams.playerHeaders, wanted))
            r.arriving?.arrival?.value?.failure?.let { throw it }
            val part = r.detail?.parts?.getOrNull(index ?: -1)
            val start = from.startMillis ?: if (part != null) history.resumePartPosition(item, part.id) else history.resumePosition(item)
            val p = plan(item, r.copy(streams = streams), playback, systemLanguage(), start, translatedLabel)
            s.subtitleLanguage = p.subtitleLanguage
            s.captions = from.captions ?: playback.seriesSubtitleTrack?.let(CaptionsPick::decode)
            val translation = p.translation?.let { prepared(listOf(it), streams.playerHeaders).single() }
            s.translation = translation
            val relay = if (r.local != null || r.arriving != null || item.source == RSS_SOURCE) null else sourceRelay.proxyFor(item.source)
            val source = (if (translation == null) p.source else p.source.copy(subtitles = p.source.subtitles.dropLast(1) + translation))
            s.relay = relay
            s.speed = p.speed
            apply(s, source, playWhenLoaded)
            entry = if (r.partIndex == null && r.detail?.parts.isNullOrEmpty()) r.detail?.item?.entry ?: item.entry else null
            // why: history rows store the entry of the item; a source may name it in detail() only
            val shown = item.markedBy(r.detail).let { if (entry != null && it.entry == null) it.copy(entry = entry) else it }
            failedStart = null
            _nowPlaying.value = NowPlaying(
                item = shown, loading = false, error = null, errorCause = null, detail = r.detail, streams = streams, live = p.live,
                quality = p.quality, audioLanguage = p.audioLanguage, audioOnly = p.audioOnly, offline = r.local != null,
                subtitleTranslation = translation?.language, partIndex = index, audioQuality = p.audioQuality, relay = relay, entryRef = entry, arriving = r.arriving, clip = from.clip,
            )
            updateNavigation()
            if (r.partIndex == null && item.source != RSS_SOURCE) loadSegments(item)
            if (r.local == null && item.source == RSS_SOURCE) loadExtras(s)
            val entries = entry?.let { loadEntries(shown, it) }
            lateDetail?.let { late -> late.job = scope.launch { guarded { complete(from, s, late.detail.await()) } } }
            if (p.live) history.recordProgress(item, 0, null, true)
            entries?.join()
        }.onFailure { e ->
            dropLateDetail()
            val msg = e.errorText()
            failedStart = FailedStart(from, e)
            session = null
            letGo()
            _nowPlaying.update { it?.copy(loading = false, error = msg, errorCause = e, arriving = null) }
            _notices.emit(PlayerNotice.Failed(msg))
        }
    }

    private suspend fun playbackHint(item: PlayItem, detail: Detail?, from: Start): PlaybackHint {
        val playback = prefs.playbackPrefs(device.metered.value, seriesKey(item, detail))
        val system = systemLanguage()
        val read = keptLanguagesFor(prefs.prefValue(KeptLanguagesPref), system)
        return PlaybackHint(
            maxHeight = ((from.quality ?: playback.quality) as? Quality.Max)?.height,
            // why: what the original is spoken in is known only from the streams
            audioLanguage = (playback.savedAudio ?: system).takeIf { it != ORIGINAL_AUDIO },
            subtitleLanguages = captionLanguages(playback, system, read).distinct(),
            failedUrls = from.failedUrls,
        )
    }

    /**
     * Gives the playing item of session [s], started as [from] without its detail, what [detail] adds: chapters, facts, what is up next and the entry it is.
     * One that turns out to have parts starts over as if the detail had come first, so a part that has no streams is the error it would have been. Null when
     * the source did not answer: the item goes on without.
     */
    private fun complete(from: Start, s: PlaybackSession, detail: Detail?) {
        if (detail == null || session !== s) return
        if (detail.parts.isNotEmpty() && watchControl == null) {
            // why: a job of its own, as the load it starts ends the one that may be waiting for this
            lateDetail?.restart = scope.launch {
                // why: whoever asked for something else meanwhile goes first, and what they ask for may keep this item
                while (loadJob?.isActive == true) loadJob?.join()
                if (session === s) launchLoad { start(Start(from.item, reuse = detail, startMillis = from.startMillis, clip = from.clip, captions = s.captions, failedUrls = s.failedUrls, askedAgain = s.askedAgain), push = false, autoplay = engine.state.value.let { it.playWhenReady ?: it.playing }) }
            }
            return
        }
        val np = _nowPlaying.value ?: return
        val entry = detail.item.entry ?: np.item.entry
        val shown = np.item.markedBy(detail).copy(entry = entry)
        _nowPlaying.value = np.copy(item = shown, detail = detail, entryRef = entry)
        updateNavigation()
        entry?.let { loadEntries(shown, it) }
    }

    private fun dropLateDetail() {
        lateDetail?.drop()
        lateDetail = null
    }

    /** Shows how [media] arrives, and stops the item once it fails while it plays; a failure before that ends the load. */
    private fun follow(media: ArrivingMedia) {
        // why: a load that was cancelled and taken up again opened its media before
        letGo()
        arriving = media
        val item = _nowPlaying.value?.item
        // why: the notification and a headset skip only when the engine knows what is beside the item, and the end of the load can be minutes away
        val ref = item?.entry?.takeIf { it.sectionId != null }
        _nowPlaying.update { it?.copy(arriving = media, entryRef = ref) }
        if (ref != null) loadEntries(item, ref)
        arrivingJob = scope.launch {
            val telling = launch { combine(nowPlaying, engine.state) { np, es -> np == null || np.starves(es) }.collect(media::starving) }
            val (np, failure) = combine(nowPlaying, media.arrival) { np, arrival -> np to arrival.failure }
                .first { (np, failure) -> failure != null && np?.arriving === media && !np.loading && np.error == null }
            telling.cancel()
            // why: stopping lets go of the media, which must not cancel this
            arrivingJob = null
            if (np != null && failure != null) guarded { stopped(np, engine.state.value, failure.errorText()) }
        }
    }

    private fun letGo() {
        arrivingJob?.cancel()
        arrivingJob = null
        arriving?.close()
        arriving = null
    }

    /** Loads [source] for [s]: through its relay, at its speed, its captions pick applied anew once the tracks arrive; playing when [play]. */
    private fun apply(s: PlaybackSession, source: MediaSource, play: Boolean) {
        val following = watchControl != null
        if (following) engine.pause()
        s.loaded(source.startMillis)
        s.playedUrls = listOfNotNull(source.url, source.audioUrl)
        engine.load(source.copy(relay = s.relay, servedBy = arriving?.server))
        translated.loaded()
        engine.setSpeed(s.speed)
        meantToPlay = play && !following
        if (meantToPlay) engine.play() else engine.pause()
    }

    private suspend fun saveSession() {
        val np = _nowPlaying.value ?: return
        val s = session ?: return
        saveSession(np, s)
    }

    // why: the engine collector runs beside play(); a session saved under the item read at its own tick keeps a new item from taking the previous item's watch time
    private suspend fun saveSession(np: NowPlaying, s: PlaybackSession) {
        if (np.passes(engine.state.value.durationMillis)) return
        history.recordWatch(np.item, s.startedAtMillis, s.watchedMillis)
    }

    private suspend fun saveProgress() {
        val np = _nowPlaying.value ?: return
        if (np.loading || np.live || np.error != null) return
        val s = engine.state.value
        if (s.loaded) record(np, s.positionMillis, s.durationMillis)
    }

    public fun togglePlay() {
        val control = watchControl
        if (control != null) {
            val state = control.state.value
            val selfPaused = state?.participants?.firstOrNull { it.id == control.selfId }?.readiness == Readiness.Paused
            setPlaying(!(if (selfPaused) false else state?.playing ?: false))
            return
        }
        // why: a failed item has nothing to pause, whatever the engine still reports
        setPlaying(_nowPlaying.value?.error != null || !engine.state.value.playing)
    }

    /** Starts or pauses the item on screen, including requests from the system media session: while it loads, once it is ready; Play on a failed one starts it again. */
    public fun setPlaying(playing: Boolean) {
        val control = watchControl
        val np = _nowPlaying.value
        when {
            control != null -> sendWatch(control, if (playing) Command.Play else Command.Pause)

            // why: until the load ends the engine holds the item before this one
            np?.loading == true -> playWhenLoaded = playing

            !playing -> {
                meantToPlay = false
                engine.pause()
            }

            np?.error != null -> {
                playWhenLoaded = true
                retry()
            }

            else -> {
                // why: both engines stay at the end they reached until something seeks, and Play there means the item again
                if (engine.state.value.ended && np?.live != true) startOver()
                meantToPlay = true
                engine.play()
            }
        }
    }

    /** Whether the item on screen plays, or will once it is loaded. */
    internal val playRequested: Boolean get() = if (_nowPlaying.value?.loading == true) playWhenLoaded else engine.state.value.playing

    /** Pauses a video whose window went away, rather than let it play unseen; what only sounds goes on, and so does a watch session. */
    public suspend fun pauseUnseen() {
        val np = _nowPlaying.value ?: return
        val sounds = np.audioOnly || np.item.type == ContentType.PODCAST || np.item.type == ContentType.AUDIOBOOK ||
            // why: whether an item plays its sound alone is known once it is loaded, so until then the settings tell
            (np.loading && wantsAudioOnly(np.item, np.detail, prefs.playbackPrefs(device.metered.value, seriesKey(np.item, np.detail))))
        if (!sounds && watchControl == null) setPlaying(false)
    }

    public fun seekTo(ms: Long) {
        val target = ms.coerceAtLeast(0)
        val control = watchControl
        if (control == null) {
            // why: a system Play at the end of an item seeks to its start first (Media3), which is the item again
            if (target == 0L && engine.state.value.ended) startOver() else engine.seekTo(target)
            return
        }
        val state = control.state.value
        val edge = engine.state.value.durationMillis
        if (state?.live == true && edge != null) {
            sendWatch(control, Command.SeekLive((edge - target).coerceAtLeast(0)))
        } else {
            sendWatch(control, Command.Seek(target))
        }
    }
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
            is PlayerCommand.SleepIn -> if (watchControl == null) sleepTimer.start(c.minutes)
            PlayerCommand.SleepAtEnd -> if (watchControl == null) sleepTimer.endOfItem()
            is PlayerCommand.SleepExtend -> if (watchControl == null) sleepTimer.extend(c.minutes)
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
    public fun frameStep(forward: Boolean) {
        if (!engine.state.value.playing && watchControl?.state?.value?.playing != true) engine.frameStep(forward)
    }

    public fun setSkipSilence(on: Boolean) {
        scope.launch { prefs.set(SkipSilencePref, on) }
    }
    public fun setNormalizeVolume(on: Boolean) {
        scope.launch { prefs.set(NormalizeVolumePref, on) }
    }

    public fun goLive() {
        val control = watchControl
        if (control == null) {
            engine.seekToLiveEdge()
        } else if (control.state.value?.live == true) {
            sendWatch(control, Command.SeekLive(0))
        }
    }

    public fun setSpeed(speed: Float) {
        if (_nowPlaying.value?.live == true) return
        val clamped = speed.coerceIn(SPEEDS.first(), SPEEDS.last())
        val steps = (clamped * 20f).roundToInt()
        val control = watchControl
        if (control != null) {
            sendWatch(control, Command.Speed(steps / 20.0))
            return
        }
        val v = steps / 20f
        engine.setSpeed(v)
        session?.speed = v
        scope.launch { prefs.set(SpeedPref, v) }
        keepForSeries(::seriesSpeedPref, v)
    }

    /** Changes speed for a hold gesture without saving it as the default speed. */
    public fun setTemporarySpeed(speed: Float) {
        if (watchControl == null) engine.setSpeed(speed) else setSpeed(speed)
    }

    public fun stepSpeed(up: Boolean) {
        val cur = watchControl?.state?.value?.speed?.toFloat() ?: engine.state.value.speed
        val i = SPEEDS.indices.minBy { kotlin.math.abs(SPEEDS[it] - cur) }
        setSpeed(SPEEDS[(if (up) i + 1 else i - 1).coerceIn(SPEEDS.indices)])
    }

    /** Keeps [value] for every episode of the playing item's series, when it has one (docs/player.md); null forgets the one kept. */
    private fun <T : Any> keepForSeries(pref: (SeriesKey) -> Pref<T?>, value: T?) {
        val series = _nowPlaying.value?.let { seriesKey(it.item, it.detail) } ?: return
        scope.launch { prefs.set(pref(series), value) }
    }

    public fun setQuality(q: Quality) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(quality = q)
        keepForSeries(::seriesQualityPref, q)
        if (np.streams?.let(::hasAdaptive) == true) engine.setMaxHeight((q as? Quality.Max)?.height) else reload()
    }

    /** Plays the audio in [lang] and remembers the pick ("original" when it is the original's language). */
    public fun setAudioLanguage(lang: String?) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(audioLanguage = lang)
        val remember = if (lang == np.streams?.let(::originalAudioOf)) ORIGINAL_AUDIO else lang
        scope.launch { prefs.set(AudioLanguagePref, remember.orEmpty()) }
        keepForSeries(::seriesAudioPref, remember)
        if (np.streams?.let(::hasAdaptive) == true) {
            val p = primary(lang)
            engine.state.value.audioTracks.firstOrNull { p != null && primary(it.language) == p }
                ?.let { engine.selectAudio(it.id) }
        } else {
            reload()
        }
    }

    /** Plays the current item with or without its picture; [remember] keeps the choice for the next items, which a reader's switch does not (docs/player.md). */
    public fun setAudioOnly(on: Boolean, remember: Boolean = true) {
        val np = _nowPlaying.value ?: return
        _nowPlaying.value = np.copy(audioOnly = on)
        if (remember) scope.launch { prefs.set(AudioOnlyPref, on) }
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

    public fun setLoop(on: Boolean) {
        if (watchControl == null) _loop.value = on
    }

    internal fun resetForWatch() {
        _loop.value = false
        clearAbLoop()
        sleepTimer.cancel()
    }

    internal fun restoreLocalPlaybackSpeed() {
        session?.let { engine.setSpeed(it.speed) }
    }

    /** Marks the A-point for segment repeat at [millis] (defaults to current position). */
    public fun setLoopStart(millis: Long = engine.state.value.positionMillis) {
        if (watchControl != null || _nowPlaying.value?.live == true) return
        val start = millis.coerceAtLeast(0L)
        val end = _abLoop.value.endMillis?.takeIf { it > start }
        _abLoop.value = AbLoop(startMillis = start, endMillis = end)
        abLoopWaitingForReturn = false
    }

    /** Marks the B-point for segment repeat at [millis]; sets A to `0` when unset. */
    public fun setLoopEnd(millis: Long = engine.state.value.positionMillis) {
        if (watchControl != null || _nowPlaying.value?.live == true) return
        val end = millis.coerceAtLeast(0L)
        val start = _abLoop.value.startMillis ?: 0L
        if (end <= start) return
        _abLoop.value = AbLoop(startMillis = start, endMillis = end)
        abLoopWaitingForReturn = false
    }

    /** Clears any A-B loop bounds. */
    public fun clearAbLoop() {
        _abLoop.value = AbLoop()
        abLoopWaitingForReturn = false
    }

    /** Sets how the video picture fits its viewport. */
    public fun setVideoScaleMode(mode: VideoScaleMode) {
        engine.setVideoScaleMode(mode)
    }

    /** Cycles video scale mode (`FIT` -> `CROP` -> `STRETCH` -> `FIT`) and returns the new mode. */
    public fun cycleVideoScaleMode(): VideoScaleMode {
        val all = VideoScaleMode.entries
        val next = all[(all.indexOf(engine.state.value.videoScaleMode) + 1) % all.size]
        setVideoScaleMode(next)
        return next
    }

    /** Sets the volume boost multiplier (`1f..2f`) and persists it. */
    public fun setVolumeBoost(boost: Float) {
        scope.launch { prefs.set(VolumeBoostPref, boost.coerceIn(1f, 2f)) }
    }

    /** Shifts subtitle timing for the current item, clamped to the engine's supported range. */
    public fun setSubtitleDelay(delayMillis: Long) {
        val range = engine.subtitleDelayRange
        engine.setSubtitleDelay(delayMillis.coerceIn(range.first, range.last))
    }

    /** Sets subtitle text scale (`0.5f..2f`) and persists it. */
    public fun setSubtitleScale(scale: Float) {
        scope.launch { prefs.set(SubtitleScalePref, scale.coerceIn(0.5f, 2f)) }
    }

    /** Sets subtitle background opacity (`0f..1f`) and persists it. */
    public fun setSubtitleBackgroundAlpha(alpha: Float) {
        scope.launch { prefs.set(SubtitleBackgroundAlphaPref, alpha.coerceIn(0f, 1f)) }
    }

    /** Shows [chapters] from a comment in place of the item's own, until [clearCommentChapters] or the next item; nothing is saved. */
    public fun useCommentChapters(commentId: String, author: String, chapters: List<Chapter>) {
        _nowPlaying.update { np -> np?.takeIf { !it.loading && chapters.isNotEmpty() }?.copy(commentChapters = CommentChapters(commentId, author, chapters.sortedBy { it.startSeconds })) ?: np }
    }

    public fun clearCommentChapters() {
        _nowPlaying.update { it?.copy(commentChapters = null) }
    }

    /** Shows captions [trackId] (null: off) and remembers its language for the next items. */
    public fun selectSubtitle(trackId: String?) {
        engine.selectSubtitle(trackId)
        leaveTranslated()
        val s = session ?: return
        s.autoPicked = null
        val tracks = engine.state.value.ownSubtitles
        val track = tracks.firstOrNull { it.id == trackId }
        val language = track?.language.orEmpty()
        s.subtitleLanguage = language
        s.captions = track?.let { CaptionsPick.of(it, tracks) }
        scope.launch { prefs.set(SubtitlesLanguagePref, language) }
        // why: "" keeps captions off in every episode, so it takes someone turning them off: a track without a language, or an episode without captions, is not that
        val turnedOff = trackId == null && tracks.isNotEmpty()
        if (language.isNotEmpty() || turnedOff) {
            keepForSeries(::seriesSubtitlesPref, language)
            keepForSeries(::seriesSubtitleTrackPref, s.captions?.takeIf { language.isNotEmpty() }?.encode())
        } else if (trackId != null) {
            keepForSeries(::seriesSubtitlesPref, null)
            keepForSeries(::seriesSubtitleTrackPref, null)
        }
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
        leaveTranslated()
        s.subtitleLanguage = language
        s.captions = null
        scope.launch { prefs.set(SubtitlesLanguagePref, language) }
        keepForSeries(::seriesSubtitlesPref, language)
        keepForSeries(::seriesSubtitleTrackPref, null)
        if (np.subtitleTranslation == language) {
            own?.let { engine.selectSubtitle(it.id) }
            return
        }
        scope.launch {
            val sub = translatedSubtitle(streams, language, translatedLabel(language))?.let { prepared(listOf(it), streams.playerHeaders).single() }
            // why: the user may have moved to another item while the captions were prepared
            if (_nowPlaying.value?.item != np.item) return@launch
            session?.translation = sub
            _nowPlaying.update { it?.copy(subtitleTranslation = language) }
            reload()
        }
    }

    /**
     * Shows the subtitles that AI makes of what plays ([ControlState.ai]) as soon as the first of them is there, and remembers their language; asked for again, it tries again
     * what failed. [from] is the language of what is said, which the person named where the source does not say it.
     */
    public fun translateSubtitlesWithAi(from: String? = null) {
        val s = session ?: return
        val language = translated.state.value?.target ?: return
        s.translatedOff = false
        s.autoPicked = null
        s.subtitleLanguage = language
        s.captions = null
        scope.launch { prefs.set(SubtitlesLanguagePref, language) }
        keepForSeries(::seriesSubtitlesPref, language)
        keepForSeries(::seriesSubtitleTrackPref, null)
        translated.pick(from)
        engine.state.value.aiTrack?.let { showTranslated(s, it) }
    }

    private fun showTranslated(s: PlaybackSession, track: Track) {
        val es = engine.state.value
        es.ownSubtitles.firstOrNull { it.id == es.selectedSubtitle }?.let { s.beforeTranslated = CaptionsPick.of(it, es.ownSubtitles) }
        s.translatedTrack = track.id
        engine.selectSubtitle(track.id)
    }

    /** Other subtitles than the ones by AI are picked, or none. */
    private fun leaveTranslated() {
        translated.leave()
        session?.translatedOff = false
    }

    private fun showOwnSubtitles() {
        val es = engine.state.value
        val own = subtitleTrack(es) ?: session?.beforeTranslated?.among(es.ownSubtitles) ?: unnamedTrack(es)
        engine.selectSubtitle(own?.id)
        session?.autoPicked = own?.id
    }

    /** `c`: captions off, or on as they were turned off: the ones by AI, else in the remembered language (else the first track). */
    public fun toggleSubtitles() {
        val s = engine.state.value
        val on = s.selectedSubtitle != null || translated.selected
        val again = !on && session?.translatedOff == true && translated.state.value?.let { it.providerId != null && it.need == null } == true
        if (again) return translateSubtitlesWithAi()
        val byAi = translated.selected
        selectSubtitle(if (on) null else (subtitleTrack(s) ?: s.ownSubtitles.firstOrNull())?.id)
        session?.translatedOff = on && byAi
    }

    private fun subtitleTrack(s: EngineState, language: String? = session?.subtitleLanguage): Track? {
        val want = primary(language.orEmpty()).orEmpty().ifEmpty { return null }
        val matches = s.ownSubtitles.filter { primary(it.language) == want }
        // why: the translated track is added last; once loaded it is the one asked for
        if (_nowPlaying.value?.subtitleTranslation?.let(::primary) == want) return matches.lastOrNull()
        return session?.captions?.takeIf { primary(it.language) == want }?.among(matches)
            ?: matches.firstOrNull { it.language == language } ?: matches.firstOrNull()
    }

    /** The captions without a language picked in this session, after a reload or a retry. */
    private fun unnamedTrack(s: EngineState): Track? = session?.captions?.takeIf { it.language.isEmpty() }?.among(s.ownSubtitles)

    public fun acceptSkip(segment: Segment): Unit = seekTo((segment.endSeconds * 1000).toLong())
    public fun undoSkip(segment: Segment): Unit = seekTo((segment.startSeconds * 1000).toLong())

    public suspend fun next() {
        val control = watchControl
        if (control != null) return navigateWatch(control, forward = true)
        navigation.nextPart(_nowPlaying.value)?.let { return partJob(it).join() }
        launchLoad {
            // why: the way to the next entry can be many pages, so a later request does cancel the walk, which has moved nothing yet
            val walking = currentCoroutineContext().job
            // why: the queue pointer moves only together with the item becoming the playing one, so a later request cannot cancel between them
            val target = withContext(NonCancellable) {
                // why: with nothing queued only the detail can tell what is next, while the way back is open without it
                found(forward = true) { navigation.nextItem(walking) { withEntries(detail = true) } }?.takeIf { !handedOver(it) }?.let(::Start)?.also { locate(it) }?.also { prelude(it, push = true) }
            }
            target?.let { load(it) }
        }.join()
    }

    /** Goes to the item before the playing one; with [restarts], one that played for a while starts over instead, as it does with nothing before it. */
    public suspend fun previous(restarts: Boolean = true) {
        val control = watchControl
        if (control != null) return navigateWatch(control, forward = false)
        val np = _nowPlaying.value ?: return
        // why: until the load ends the engine holds the item before this one, whose place says nothing
        if (restarts && !np.loading && navigation.restarts(engine.state.value.positionMillis)) return seekTo(0)
        navigation.previousPart(np)?.let { return partJob(it).join() }
        launchLoad {
            val walking = currentCoroutineContext().job
            // why: the back-stack entry is removed only together with the item becoming the playing one
            val back = withContext(NonCancellable) {
                val playing = _nowPlaying.value ?: return@withContext null
                // why: an item that was still loading starts where it is to start
                found(forward = false, none = { if (!playing.loading) seekTo(0) }) { navigation.previousItem(playing.item, walking) { withEntries(detail = false) } }
                    ?.takeIf { !handedOver(it) }?.let(::Start)?.also { locate(it) }?.also { prelude(it, push = false) }
            }
            back?.let { load(it) }
        }.join()
    }

    private suspend fun navigateWatch(control: SessionControl, forward: Boolean) {
        watchNavigation.withLock {
            if (control !== watchControl || !control.isHost) return
            val state = control.state.value ?: return
            val queue = state.queue
            val at = queue.indexOfFirst { it.id == state.currentQueueId }.takeIf { it >= 0 }
                ?: queue.indexOfFirst { sameItem(it.item, state.item) }
            val target = if (forward) {
                if (at >= 0 && at + 1 < queue.size) {
                    queue[at + 1]
                } else if (state.repeat == SessionRepeat.QUEUE) {
                    queue.firstOrNull()
                } else {
                    null
                }
            } else {
                if (at > 0) {
                    queue[at - 1]
                } else if (state.repeat == SessionRepeat.QUEUE) {
                    queue.lastOrNull()
                } else {
                    null
                }
            } ?: return
            if (target.id == state.currentQueueId) return
            sendWatch(control, Command.PlayEntry(target.id, autoplay = true))
        }
    }

    private fun advanceWatchAfterEnd(control: SessionControl) {
        if (control !== watchControl || !control.isHost) return
        val state = control.state.value ?: return
        if (state.repeat == SessionRepeat.ITEM) {
            val current = state.currentQueueId
            if (current != null && state.queue.any { it.id == current }) {
                sendWatch(control, Command.PlayEntry(current, autoplay = true))
            } else {
                state.item?.let { sendWatch(control, Command.Open(it, autoplay = true)) }
            }
            return
        }
        if (!state.autoplay) return
        val queue = state.queue
        val at = queue.indexOfFirst { it.id == state.currentQueueId }.takeIf { it >= 0 }
            ?: queue.indexOfFirst { sameItem(it.item, state.item) }
        val target = if (at >= 0 && at + 1 < queue.size) {
            queue[at + 1]
        } else if (state.repeat == SessionRepeat.QUEUE) {
            queue.firstOrNull()
        } else {
            null
        }
        if (target != null) sendWatch(control, Command.PlayEntry(target.id, autoplay = true))
    }

    private fun startOver() {
        session?.looped()
        engine.seekTo(0)
    }

    /** Whether what follows [np], which ended, starts by itself (docs/player.md, "Autoplay"): the next part of the same work always, an episode or the queue only with the setting on. */
    private suspend fun goesOn(np: NowPlaying): Boolean = (navigation.nextPart(np) != null && !np.partsAreEpisodes) || prefs.prefValue(AutoplayPref)

    public suspend fun close() {
        loadJob?.cancel()
        // why: the saves suspend, and a failure that comes meanwhile must not start the item again
        switching = true
        shut()
        switching = false
    }

    private suspend fun shut() {
        entriesJob?.cancel()
        segmentsJob?.cancel()
        extrasJob?.cancel()
        sleepTimer.cancel()
        // why: the saves suspend, and a detail that comes meanwhile must not start the item again; the session stays until they are done, as another
        // request can end a close of a clip half way and has to save it again
        dropLateDetail()
        saveProgress()
        saveSession()
        failedStart = null
        session = null
        translated.clear()
        _abLoop.value = AbLoop()
        abLoopWaitingForReturn = false
        engine.setSubtitleDelay(0L)
        engine.stop()
        letGo()
        _nowPlaying.value = null
    }

    internal suspend fun onState(es: EngineState) {
        val np = _nowPlaying.value ?: return
        if (np.loading || np.error != null) return
        // why: a pause from outside the app's own buttons, such as the sleep timer's, is only told here
        if (es.error == null && es.loaded && es.started && !es.ended) meantToPlay = es.playWhenReady ?: es.playing
        val failure = es.error
        if (failure != null && es.loaded) {
            if (es.started) record(np, es.positionMillis, es.durationMillis)
            stopped(np, es, failure)
            return
        }
        val s = session ?: return
        val ab = _abLoop.value
        val abStart = ab.startMillis
        val abEnd = ab.endMillis
        val watch = watchControl
        if (watch == null && ab.active && abStart != null && abEnd != null && !np.live && es.playing && es.started) {
            if (es.positionMillis >= abEnd) {
                if (!abLoopWaitingForReturn) {
                    abLoopWaitingForReturn = true
                    engine.seekTo(abStart)
                }
            } else {
                abLoopWaitingForReturn = false
            }
        }
        val segmentActions = if (watch == null || (watch.isHost && sameItem(np.item, watch.state.value?.item))) actions else emptyMap()
        val t = s.tick(es, clock(), np.live, np.segments, segmentActions)
        val byAi = es.aiTrack?.takeIf { translated.selected }
        if (byAi != null) {
            // why: the engine has it after each load again, and may give it another id with its new lines
            if (byAi.id != s.translatedTrack) showTranslated(s, byAi)
        } else if (t.pickCaptions) {
            (subtitleTrack(es) ?: unnamedTrack(es))?.let {
                engine.selectSubtitle(it.id)
                s.autoPicked = it.id
            }
        }
        if (t.recordProgress) record(np, es.positionMillis, es.durationMillis, force = !es.playing)
        if (t.saveWatch) saveSession(np, s)
        when (val d = t.skip) {
            SkipDecision.None -> {}

            is SkipDecision.Skip -> {
                println("(tyba.player) skip ${d.segment.category} at ${es.positionMillis}ms to ${d.toMillis}ms")
                if (watch === watchControl) seekTo(d.toMillis)
                _notices.emit(PlayerNotice.Skipped(d.segment))
            }

            is SkipDecision.Ask -> _notices.emit(PlayerNotice.AskSkip(d.segment))
        }
    }

    /** The playing item waited too long for data that did not come: it failed, and the engine gives up on it. */
    private suspend fun onStall() {
        val np = _nowPlaying.value?.takeIf { !it.loading && it.error == null } ?: return
        val es = engine.state.value
        if (es.started) record(np, es.positionMillis, es.durationMillis)
        // why: the save suspends, and another item may have been opened meanwhile
        if (_nowPlaying.value?.let { it.playId == np.playId && !it.loading } != true) return
        stopped(np, es, "The stream stopped answering")
        engine.stop()
    }

    /** [np] failed with [message] while it played: [retry] and Play start it again at its part, where [es] left it. */
    private suspend fun stopped(np: NowPlaying, es: EngineState, message: String) {
        // why: the engine and a file that arrives can both say that the same item ended, and it is told once
        // why: the callers save the place first, which suspends, and another item may have been opened or this one closed meanwhile
        if (_nowPlaying.value?.let { it.playId == np.playId && !it.loading && it.error == null } != true) return
        // why: a live item starts at its edge, and one that failed at its very end has nothing left to go on with, so those start as an open does;
        // until the engine starts its position says nothing, so the place is the one it was to start at
        val left = when {
            np.live -> null
            !es.started -> session?.startMillis
            else -> es.positionMillis.takeIf { at -> es.durationMillis?.let { at < it - PREMATURE_END_MILLIS } != false }
        }
        // why: the engine only knows that its connection ended, and the file knows why
        val cause = np.arriving?.arrival?.value?.failure
        val s = session
        val again = !switching && s != null && asksAgain(np, s)
        // why: what failed before a long stretch that played says nothing about the source now
        val earlier = s?.takeIf { it.watchedMillis < PLAYED_WELL_MILLIS }?.failedUrls.orEmpty()
        val failedUrls = (earlier + s?.playedUrls.orEmpty()).distinct()
        val next = Start(np.item, np.partIndex, np.detail.takeIf { np.partIndex != null }, left, np.clip, s?.captions, failedUrls, askedAgain = again || s?.askedAgain == true, quality = np.quality.takeIf { again })
        if (again) {
            val autoplay = es.playWhenReady ?: meantToPlay
            // why: the load saves no place of an item that is loading, so none from an engine that is giving up
            _nowPlaying.value = np.copy(loading = true)
            launchLoad { start(next, push = false, autoplay = autoplay) }
            return
        }
        failedStart = FailedStart(next, cause)
        // why: it played, however it was opened
        playWhenLoaded = true
        if (np.arriving != null) engine.pause()
        letGo()
        val told = cause?.errorText() ?: message
        _nowPlaying.value = np.copy(error = told, errorCause = cause, arriving = null)
        _notices.emit(PlayerNotice.Failed(told))
    }

    /**
     * Whether a failure of [np] has the source asked once more before it is shown: only an extension's stream, since a file or a feed would answer the same,
     * and once, until what that brought has played for a while.
     */
    private fun asksAgain(np: NowPlaying, s: PlaybackSession): Boolean = watchControl == null && !np.offline && np.arriving == null &&
        np.item.source != RSS_SOURCE && !isBuiltInSource(np.item.source) && (!s.askedAgain || s.watchedMillis >= PLAYED_WELL_MILLIS)

    internal suspend fun onEvent(e: EngineEvent) {
        when (e) {
            EngineEvent.Ended -> {
                val np = _nowPlaying.value ?: return
                val watch = watchControl
                if (watch != null && !sameItem(np.item, watch.state.value?.item)) return
                val cur = engine.state.value
                val total = cur.durationMillis
                // why: a VBR file without a seek header reports an estimated duration, so a real end can fall short of it by a few percent, capped so a long film's dropped last minutes still count as a failure
                val margin = maxOf(PREMATURE_END_MILLIS, minOf(total?.div(PREMATURE_END_FRACTION) ?: 0, PREMATURE_END_CAP_MILLIS))
                if (!np.live && total != null && total - cur.positionMillis > margin) {
                    record(np, cur.positionMillis, total)
                    stopped(np, cur, "The stream stopped before the end")
                    return
                }
                if (watchControl == null && sleepTimer.itemEnded()) {
                    saveSession()
                    return
                }
                if (watchControl == null && _loop.value && !np.live && !np.clip) {
                    startOver()
                    engine.play()
                    return
                }
                val s = engine.state.value
                val d = s.durationMillis ?: s.positionMillis
                record(np, d, d)
                saveSession()
                val control = watchControl
                if (control != null) {
                    advanceWatchAfterEnd(control)
                } else if (_nowPlaying.value?.clip != true && goesOn(np)) {
                    next()
                } else if (_nowPlaying.value?.playId == np.playId) {
                    // why: an item picked while this end was saved keeps playing
                    engine.pause()
                }
            }

            // why: a media key would leave the clip for the queue, behind the viewer it plays in
            EngineEvent.NextRequested -> if (_nowPlaying.value?.clip != true) next()

            EngineEvent.PreviousRequested -> if (_nowPlaying.value?.clip != true) previous()
        }
    }
}

// why: a dropped connection makes the engine report EOF before the real end; a real end can also come a little early (duration rounding)
private const val PREMATURE_END_MILLIS = 2_000L

/** A playback that was watched this long after the source was asked again may have it asked once more. */
private const val PLAYED_WELL_MILLIS = 60_000L
private const val PREMATURE_END_FRACTION = 20
private const val PREMATURE_END_CAP_MILLIS = 60_000L

// why: a longer one is something watched, whose place is worth keeping
private const val CLIP_MILLIS = 180_000L

public fun qualityChoices(np: NowPlaying?, s: EngineState): List<Int> = if (s.videoHeights.isNotEmpty()) s.videoHeights else np?.streams?.let(::heightsOf).orEmpty()

/** Whether the item is out of data while it is meant to play; the engine's state says nothing until the load ends. */
internal fun NowPlaying.starves(es: EngineState): Boolean = loading || ((es.playWhenReady ?: es.playing) && (es.buffering || !es.started))
