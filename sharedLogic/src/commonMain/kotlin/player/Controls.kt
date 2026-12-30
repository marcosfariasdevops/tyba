package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.math.roundToInt

/** One audio choice: [id] is the language tag ("" when unknown), [label] the source's own name for it (null: the UI names it from [language]), [original] the source marks it as the original audio. */
public data class AudioChoice(val id: String, val language: String?, val label: String?, val original: Boolean)

/** What the player controls show, derived from the item and the engine. */
public data class ControlState(
    val live: Boolean,
    val audioOnly: Boolean,
    val speed: Float,
    /** "1×", "1.25×": one format everywhere. */
    val speedLabel: String,
    /** The speed menu applies (not live). */
    val speedMenu: Boolean,
    /** The quality menu applies (not audio-only). */
    val qualityMenu: Boolean,
    val qualityHeights: List<Int>,
    /** The cap shown: null is Auto; else the highest available height at or below the pick (the pick itself when none is). */
    val qualityHeight: Int?,
    val audio: List<AudioChoice>,
    /** Two or more audio choices. */
    val audioMenu: Boolean,
    val translations: List<String>,
    /** The engine's subtitle tracks, those in the languages the user reads first. */
    val subtitles: List<Track>,
    /** Subtitle tracks or translations exist. */
    val subtitlesMenu: Boolean,
    /** The loop toggle applies (not live). */
    val loopMenu: Boolean,
    /** 0 while muted. */
    val volume: Float,
    /** Muted, or at volume 0: the controls show the muted icon. */
    val muted: Boolean,
    val videoScaleMode: VideoScaleMode = VideoScaleMode.FIT,
    val volumeBoost: Float = 1f,
    val subtitleDelayMillis: Long = 0L,
    /** The languages the user reads, in their order. */
    val languages: List<String> = emptyList(),
    /** Subtitle groups of the [languages] start open. */
    val openSubtitleGroups: Boolean = true,
    /** The subtitles that AI can make of what plays; null while there is nothing to offer. Their track is not among [subtitles]. */
    val ai: AiSubtitles? = null,
) {
    /** Whether the user reads the [language] of a track; one without a language is not known to be read. */
    public fun reads(language: String?): Boolean = primary(language).let { it != null && it in languages.map(::primary) }
}

public fun speedLabel(speed: Float): String {
    val hundredths = (speed * 100f).roundToInt()
    val whole = hundredths / 100
    val frac = hundredths % 100
    val formatted = when {
        frac == 0 -> whole.toString()
        frac % 10 == 0 -> "$whole.${frac / 10}"
        else -> "$whole.${frac.toString().padStart(2, '0')}"
    }
    return "$formatted×"
}

/** The volume the controls show: 0 while muted. */
public fun shownVolume(s: EngineState): Float = if (s.muted) 0f else s.volume

/** [items] with those in [languages] first, in the order of [languages], and the others after them as they came; a language matches by its primary subtag (docs/library.md). */
internal fun <T> languagesFirst(items: List<T>, languages: List<String>, language: (T) -> String?): List<T> {
    val order = languages.map(::primary)
    return items.sortedBy { item -> order.indexOf(primary(language(item))).let { if (it < 0) order.size else it } }
}

/** [languages]: the ones the user reads, in their order, which come first among the audio and the subtitles; [ai]: the subtitles that AI can make. */
public fun controlState(np: NowPlaying, s: EngineState, languages: List<String> = emptyList(), ai: AiSubtitles? = null): ControlState {
    val live = np.live || s.live
    val streams = np.streams
    val original = streams?.let(::originalAudioOf)
    val labels = streams?.let(::audioLabelsOf).orEmpty()
    val hasOriginal = streams?.streams?.any { it.original } == true
    val audio = streams?.let(::audioLanguagesOf).orEmpty()
        .ifEmpty { s.audioTracks.map { it.language } }
        .map { AudioChoice(it.orEmpty(), it, labels[it], it != null && it == original && hasOriginal) }
    val translations = streams?.takeIf { st -> st.subtitles.any { it.translateUrl != null } }?.translations.orEmpty()
    val heights = qualityChoices(np, s)
    val shown = shownVolume(s)
    val own = s.ownSubtitles
    return ControlState(
        live = live,
        audioOnly = np.audioOnly,
        speed = s.speed,
        speedLabel = speedLabel(s.speed),
        speedMenu = !live,
        qualityMenu = !np.audioOnly,
        qualityHeights = heights,
        qualityHeight = (np.quality as? Quality.Max)?.let { q -> heights.filter { it <= q.height }.maxOrNull() ?: q.height },
        audio = languagesFirst(audio, languages) { it.language },
        audioMenu = audio.size >= 2,
        translations = translations,
        subtitles = languagesFirst(own, languages) { it.language },
        subtitlesMenu = own.isNotEmpty() || translations.isNotEmpty() || ai != null,
        loopMenu = !live,
        volume = shown,
        muted = s.muted || s.volume == 0f,
        videoScaleMode = s.videoScaleMode,
        volumeBoost = s.volumeBoost,
        subtitleDelayMillis = s.subtitleDelayMillis,
        languages = languages,
        ai = ai,
    )
}
