package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.WatchMeter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy

// why: progress is saved while playing without a database write on every engine tick
internal const val RECORD_EVERY_MILLIS: Long = 5_000L

/** What one engine tick asks the controller to do; every field false/None is "nothing". */
internal data class Tick(
    /** Apply the captions pick to the tracks the engine just reported. */
    val pickCaptions: Boolean = false,
    /** Record the position and duration of this tick as the item's progress. */
    val recordProgress: Boolean = false,
    /** Save the watch session ([PlaybackSession.watchedMillis]). */
    val saveWatch: Boolean = false,
    /** Skip, or ask about, a segment; already marked handled. */
    val skip: SkipDecision = SkipDecision.None,
)

/** The captions picked: in [language] ("" when they name none), the ones called [label], and the [place] among those, since two can share a name. */
internal data class CaptionsPick(val language: String, val label: String?, val place: Int) {
    /** The pick among [tracks]: by its name, in its own language before another variant of it, else at its place. */
    fun among(tracks: List<Track>): Track? {
        val called = tracks.filter { it.label == label }
        val same = called.filter { it.language.orEmpty() == language }.ifEmpty { if (language.isEmpty()) emptyList() else called }
        return same.getOrNull(place) ?: same.firstOrNull()
    }

    fun encode(): String = "$place|$language|${label.orEmpty()}"

    companion object {
        fun of(track: Track, tracks: List<Track>): CaptionsPick {
            val same = tracks.filter { it.label == track.label && it.language.orEmpty() == track.language.orEmpty() }
            return CaptionsPick(track.language.orEmpty(), track.label, same.indexOfFirst { it.id == track.id }.coerceAtLeast(0))
        }

        fun decode(stored: String): CaptionsPick? {
            val fields = stored.split('|', limit = 3)
            val place = fields.first().toIntOrNull()
            return if (place == null || fields.size < 3) null else CaptionsPick(fields[1], fields[2].ifEmpty { null }, place)
        }
    }
}

/**
 * One item's time in the player, from its load until the next item or close: what it showed, recorded and measured. A reload (quality,
 * audio, audio only, translated captions) stays in the same session; a new item makes a new one. [startedAtMillis] is when it began, for
 * the watch session it records. The session decides each engine tick ([tick]); the controller performs what it returns.
 */
internal class PlaybackSession(val item: PlayItem, val startedAtMillis: Long) {
    /** Segments already skipped or offered, so each is handled once. */
    private val handled: MutableSet<Segment> = mutableSetOf()
    private val meter: WatchMeter = WatchMeter()
    private var wasPlaying: Boolean = false
    private var lastRecordMillis: Long = startedAtMillis

    /** How many tracks the captions pick was applied to in the current load; each load clears it. */
    private var pickedAmong: Int = 0

    /** The captions the app picked by itself in the current load; null once the user picks. A better match that comes later replaces it. */
    var autoPicked: String? = null

    /** The captions language to pick from the tracks ("" = off). */
    var subtitleLanguage: String = ""

    /** The captions picked, for a reload or the series to find the same ones again; null when off. */
    var captions: CaptionsPick? = null

    /** The track with the subtitles by AI that was selected in the current load, and whether they were in use when the captions were last toggled off. */
    var translatedTrack: String? = null
    var translatedOff: Boolean = false

    /** The captions of what plays that were in use before the ones by AI. */
    var beforeTranslated: CaptionsPick? = null

    /** The machine-translated track, already made readable by the engine; a reload reuses it. */
    var translation: Subtitle? = null

    /** The speed every load of this session plays at: the plan's (1 for live), then the user's [PlayerController.setSpeed]. */
    var speed: Float = 1f

    /** The paired device this item loads through (ADR 0007); null when direct. */
    var relay: RelayProxy? = null

    /** Playing time measured so far (the watch session). */
    val watchedMillis: Long get() = meter.watchedMillis

    /** The addresses the current load plays, and those of this item that did not play. */
    var playedUrls: List<String> = emptyList()
    var failedUrls: List<String> = emptyList()

    /** The source was asked again after a failure. */
    var askedAgain = false

    /** Where the current load was to start. */
    var startMillis: Long = 0
        private set

    /** A new load of this session's item started, at [startMillis]: the captions pick applies again to its tracks. */
    fun loaded(startMillis: Long = 0) {
        this.startMillis = startMillis
        pickedAmong = 0
        autoPicked = null
        translatedTrack = null
    }

    /** The item starts over (loop): every segment is skipped or offered again. */
    fun looped() {
        handled.clear()
    }

    /** Decides engine tick [es] at [now] for an item that is [live], with its [segments] and the user's [actions]. */
    fun tick(
        es: EngineState,
        now: Long,
        live: Boolean,
        segments: List<Segment>,
        actions: Map<SegmentCategory, SegmentAction>,
    ): Tick {
        if (!es.loaded) return Tick()
        // why: the captions wanted can come after others (a podcast's transcript, or a slower server); captions the user picked stay
        val pick = es.subtitleTracks.size > pickedAmong && (pickedAmong == 0 || es.selectedSubtitle == null || es.selectedSubtitle == autoPicked)
        pickedAmong = maxOf(pickedAmong, es.subtitleTracks.size)
        if (!es.started) return Tick(pickCaptions = pick)
        meter.tick(now, es.playing && !es.buffering)
        val paused = wasPlaying && !es.playing
        wasPlaying = es.playing
        var save = false
        if (paused || (es.playing && now - lastRecordMillis >= RECORD_EVERY_MILLIS)) {
            lastRecordMillis = now
            save = true
        }
        val base = Tick(pickCaptions = pick, recordProgress = save && !live, saveWatch = save)
        if (live) return base
        // why: while a seek settles the engine still reports the position before it, so a skip there lands at the wrong time
        if (!es.playing || es.buffering) return base
        val d = decideSkip(es.positionMillis, segments, actions, handled)
        when (d) {
            SkipDecision.None -> {}
            is SkipDecision.Skip -> handled += d.segment
            is SkipDecision.Ask -> handled += d.segment
        }
        return base.copy(skip = d)
    }
}
