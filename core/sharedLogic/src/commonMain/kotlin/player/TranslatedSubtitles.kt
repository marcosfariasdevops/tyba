package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.cuesToWebVtt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleStanding
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.workInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path

/** The subtitles that AI can make of what plays, [from] one language to [target], and how far they are (docs/player.md). */
public data class AiSubtitles(
    /** The language they are made from; [UNKNOWN_LANGUAGE] where nobody says it. */
    val from: String,
    val target: String,
    /** Who makes them, with the name the person gave it; null for nobody. */
    val providerId: String?,
    val providerName: String,
    val status: FieldStatus = FieldStatus.OFFERED,
    /** They are the ones in use, or will be once the first of them is there. */
    val selected: Boolean = false,
    /** How much of what comes next is translated; null once all of it is. */
    val aheadMillis: Long? = null,
    /** Why the rest is not translated; null also where the source's own subtitles could not be read. */
    val failure: TranslationFailure? = null,
    /** What to ask the person for before they can be made. */
    val need: DeviceNeed? = null,
)

/** The label of the track with them among the engine's; no list shows it. */
private const val AI_TRACK = "tyba:ai"

/** The track with the subtitles by AI, once the engine has it. */
internal val EngineState.aiTrack: Track? get() = subtitleTracks.lastOrNull { it.label == AI_TRACK }

/** The tracks of what plays itself. */
internal val EngineState.ownSubtitles: List<Track> get() = subtitleTracks.filter { it.label != AI_TRACK }

/** What [TranslatedSubtitles] needs of the player. */
internal class SubtitleHost(
    val engine: PlayerEngine,
    val nowPlaying: StateFlow<NowPlaying?>,
    /** What may be sent of what plays (docs/ui.md). */
    val gates: Flow<ContentGate>,
    /** The lines of a track of streams played with some headers. */
    val lines: suspend (Subtitle, Map<String, String>) -> List<TranscriptCue>,
    /** The captions language wanted, "" for none, or null while the person picked a track by its name. */
    val wanted: () -> String?,
    /** The subtitles by AI are in use and are no longer to be. */
    val onGone: () -> Unit,
)

/**
 * The subtitles by AI of what plays: one more track of the engine, written anew as its lines come. Until the first of them is there the subtitles in use stay, and a line
 * without a translation shows as it is said. What has subtitles in the person's language itself, or lets its source translate them, is offered none, and neither is what the
 * content gate covers.
 */
internal class TranslatedSubtitles(private val host: SubtitleHost, private val translator: SubtitleTranslator, private val dir: Path, private val io: CoroutineDispatcher) {
    /** What the person asked for in this item: them or others, null for neither; [language] is the one they [named][pick] for what is said; each try counts. */
    private data class Wish(val picked: Boolean? = null, val language: String? = null, val attempt: Int = 0)

    /** What an item has to translate. */
    private data class Media(val item: PlayItemKey, val streams: Streams)

    private data class PlayItemKey(val source: String, val playId: String)

    private val NowPlaying.key get() = PlayItemKey(item.source, playId)

    /** The track the engine was given for the item, with the lines in it now. */
    private class Sent(val track: Subtitle, val lines: List<TranscriptCue>)

    private val engine get() = host.engine
    private val wish = MutableStateFlow(Wish())
    private var sent: Sent? = null
    private val _state = MutableStateFlow<AiSubtitles?>(null)

    /** Null while there is nothing to offer. */
    val state: StateFlow<AiSubtitles?> = _state.asStateFlow()
    val selected: Boolean get() = _state.value?.selected == true

    /** Follows what plays; it never returns. */
    suspend fun run() = host.nowPlaying.map { it?.media() }.distinctUntilChanged().collectLatest { media ->
        if (media == null) {
            _state.value = null
            return@collectLatest
        }
        val own = engine.state.map { es -> es.ownSubtitles.map { it.language } }.distinctUntilChanged()
        val open = combine(host.nowPlaying, host.gates) { playing, gate -> playing != null && playing.key == media.item && gate.mayName(playing) }.distinctUntilChanged()
        // why: an engine gets its tracks one by one after the load, and each of them would start a request over, so only what they change counts
        combine(translator.rules(media.item.source), own, open, wish) { rules, tracks, isOpen, wish ->
            rules?.takeIf { isOpen && !media.streams.has(it.target, tracks) } to wish
        }.distinctUntilChanged().collectLatest { (rules, wish) -> follow(media, rules, wish) }
    }

    /** Another item plays, or none. */
    fun clear() {
        wish.value = Wish()
        sent = null
        _state.value = null
    }

    /** The engine loaded the item again, without what was added to it. */
    fun loaded() {
        sent?.let { engine.addSubtitles(it.track, it.lines) }
    }

    /** Asks for them, [from] the language the person named where the source does not. */
    fun pick(from: String?) = wish.update { Wish(true, from ?: it.language, it.attempt + 1) }

    /** Other subtitles are in use, or none. */
    fun leave() {
        wish.update { it.copy(picked = false) }
        _state.update { it?.copy(selected = false) }
    }

    private fun NowPlaying.media(): Media? = streams?.takeIf { !loading && error == null && !live && it.subtitles.isNotEmpty() }?.let { Media(key, it) }

    /** Offers or makes them by [rules], null for an item that is offered none. */
    private suspend fun follow(media: Media, rules: SubtitleRules?, wish: Wish) {
        val offer = rules?.let { offer(media.streams, it, wish) }
        _state.value = offer?.state
        if (offer?.state?.selected != true) {
            // why: the engine may still tell of the ones before a pick, which must not be taken back
            if (wish.picked != false && engine.state.value.let { it.selectedSubtitle != null && it.selectedSubtitle == it.aiTrack?.id }) host.onGone()
            return
        }
        if (offer.coming) return
        runCatchingExceptions { translate(media, rules, offer) }.onFailure { failed(null) }
    }

    /** Whether what plays has subtitles in [language] without AI: its own, the [tracks] in its file among them, or those its source translates. */
    private fun Streams.has(language: String, tracks: List<String?>): Boolean {
        val given = if (subtitles.any { it.translateUrl != null }) translations else emptyList()
        return (subtitles.map { it.language } + tracks + given).any { primary(it) == primary(language) }
    }

    /** The [track] to translate from [state]'s language; [coming] while this device still gets the files for it. */
    private class Offer(val track: Subtitle, val state: AiSubtitles, val coming: Boolean)

    private fun offer(streams: Streams, rules: SubtitleRules, wish: Wish): Offer? {
        val spoken = spokenLanguage(streams, originalAudioOf(streams))

        // why: a transcript may not say what it is written in, which is what is spoken
        fun languageOf(track: Subtitle) = track.language.takeIf { it.isNotEmpty() && it != UNKNOWN_LANGUAGE } ?: wish.language ?: spoken ?: UNKNOWN_LANGUAGE
        val standings = streams.subtitles.associateWith { translator.standing(languageOf(it), rules) }.filterValues { it != SubtitleStanding.Never }
        val (track, standing) = standings.minWithOrNull(compareBy({ it.value != SubtitleStanding.Ready }, { languageOf(it.key) == UNKNOWN_LANGUAGE }, { it.key.auto }, { primary(languageOf(it.key)) != primary(spoken) })) ?: return null
        val from = languageOf(track)
        val lacks = standing as? SubtitleStanding.Lacks
        val need = lacks?.need?.takeUnless { lacks.coming }
        val selected = rules.provider != null && need == null && (wish.picked ?: startsAlone(from, rules))
        val state = AiSubtitles(from, rules.target, rules.provider?.id, rules.provider?.name.orEmpty(), if (selected) FieldStatus.RUNNING else FieldStatus.OFFERED, selected, need = need)
        return Offer(track, state, lacks?.coming == true)
    }

    // why: captions that are off stay off, and somebody who reads the language that is spoken, or picked a track by its name, has what they want
    private fun startsAlone(from: String, rules: SubtitleRules): Boolean {
        val wanted = host.wanted()?.ifEmpty { null } ?: return false
        val reads = rules.kept.map(::primary)
        return rules.automatic && from != UNKNOWN_LANGUAGE && primary(from) !in reads && (primary(wanted) == primary(rules.target) || primary(wanted) !in reads)
    }

    private suspend fun translate(media: Media, rules: SubtitleRules, offer: Offer) {
        val playing = host.nowPlaying.value?.takeIf { it.key == media.item } ?: return
        val item = playing.item
        val cues = host.lines(offer.track, media.streams.playerHeaders)
        if (cues.isEmpty()) return failed(null)

        // why: the page of an item, which may rate it higher, can come after it started, and what was made is also kept once something else plays
        val seen = MutableStateFlow(playing)
        fun work() = (host.nowPlaying.value?.takeIf { it.key == media.item } ?: seen.value).rated().workInfo()
        val text = SubtitleText(item.source, item.itemId, item.title, ::work, offer.state.from, cues)
        val position = engine.state.map { it.positionMillis }.distinctUntilChanged()
        val made = MutableStateFlow(List<String?>(cues.size) { null })
        val name = sha1Of("${media.item.source}\n${media.item.playId}".encodeToByteArray()).toHexString()
        val track = Subtitle(url = (dir / "ai-$name-${rules.target}.vtt").toString(), language = rules.target, label = AI_TRACK, format = "vtt")
        coroutineScope {
            val following = launch { host.nowPlaying.collect { now -> if (now?.key == media.item) seen.value = now } }
            val showing = launch { show(track, cues, made, position) }
            val failure = translator.translate(text, rules, position) { made.value = it }
            // why: it may be writing the same file
            showing.cancelAndJoin()
            following.cancel()
            // why: a try that made nothing leaves the subtitles in use alone
            if (failure == null || sent?.track == track) write(track, cues, made.value)
            if (failure == null) _state.update { it?.copy(status = FieldStatus.DONE, aheadMillis = null) } else failed(failure)
        }
    }

    private fun failed(reason: TranslationFailure?) = _state.update { it?.copy(status = FieldStatus.FAILED, failure = reason) }

    /** Keeps the engine's [track] ahead of what plays with what is [made], and the state at how far that is. */
    private suspend fun show(track: Subtitle, cues: List<TranscriptCue>, made: Flow<List<String?>>, position: Flow<Long>) {
        var shown: List<String?>? = null
        combine(made, position, ::Pair).collect { (lines, at) ->
            val ahead = cues.translatedFrom(at, lines)
            _state.update { it?.copy(aheadMillis = ahead.takeIf { _ -> lines.any { line -> line == null } }) }
            val before = shown?.let { cues.translatedFrom(at, it) }
            // why: an engine reads the whole track again for each change, so it gets one before it runs out and not one for each line
            if (ahead > 0 && (before == null || (before < MARGIN_MILLIS && ahead >= before + (if (before < SHORT_MILLIS) 1 else STEP_MILLIS)))) {
                write(track, cues, lines)
                shown = lines
            }
        }
    }

    /** How long after [at] every line has a translation in [lines]; to the end of the last one where none lacks it. */
    private fun List<TranscriptCue>.translatedFrom(at: Long, lines: List<String?>): Long {
        val next = indices.firstOrNull { lines[it] == null && this[it].endMillis > at }
        return ((next?.let { this[it].startMillis } ?: maxOf { it.endMillis }) - at).coerceAtLeast(0)
    }

    private suspend fun write(track: Subtitle, cues: List<TranscriptCue>, lines: List<String?>) {
        val shown = cues.mapIndexed { i, cue -> lines[i]?.let { cue.copy(text = it) } ?: cue }
        if (sent?.track == track && sent?.lines == shown) return
        withContext(io) {
            val fs = systemFileSystem()
            fs.createDirectories(dir)
            val file = dir / track.url.substringAfterLast('/').substringAfterLast('\\')
            val new = dir / "${file.name}.tmp"
            // why: mpv may read the file while it is written
            fs.write(new) { writeUtf8(cuesToWebVtt(shown)) }
            fs.atomicMove(new, file)
        }
        val known = sent?.track == track
        sent = Sent(track, shown)
        if (known) engine.updateSubtitles(track, shown) else engine.addSubtitles(track, shown)
    }

    private companion object {
        /** The engine gets more lines once it has less than this ahead, and at least [STEP_MILLIS] more; every line counts under [SHORT_MILLIS]. */
        const val MARGIN_MILLIS = 60_000L
        const val STEP_MILLIS = 20_000L
        const val SHORT_MILLIS = 5_000L
    }
}
