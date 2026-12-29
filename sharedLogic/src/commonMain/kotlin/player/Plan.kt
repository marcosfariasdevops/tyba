package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

public data class PlaybackPlan(
    /** When [translation] is set it is the last entry of source.subtitles, not yet prepared. */
    val source: MediaSource,
    val audioLanguage: String?,
    val audioOnly: Boolean,
    /** "" = captions off. */
    val subtitleLanguage: String,
    val translation: Subtitle?,
    val quality: Quality,
    val audioQuality: AudioQuality,
    val live: Boolean,
    /** 1f for live. */
    val speed: Float,
)

/** The audio language to play; the player and the downloader share it. */
public fun pickAudio(streams: Streams, saved: String?, sysLang: String): String? = pickAudioLanguage(audioLanguagesOf(streams), sysLang, originalAudioOf(streams), saved)

/** Between the title of an item and that of its part in what the engine is told plays ([titled]). */
internal const val PART_SEPARATOR = " · "

/** [item] as an engine gets it: titled with the part that plays, and with the rating the content gate judges it by. */
internal fun titled(item: PlayItem, detail: Detail?, partIndex: Int?): PlayItem {
    val parts = detail?.parts.orEmpty()
    val rated = item.ratedBy(detail)
    return partIndex?.let { parts.getOrNull(it) }?.takeIf { parts.size >= 2 }?.let { rated.copy(title = "${item.title}$PART_SEPARATOR${it.title}") } ?: rated
}

/** Whether [prefs] ask for [item]'s sound alone; [detail] may tell that it is music. */
internal fun wantsAudioOnly(item: PlayItem, detail: Detail?, prefs: PlaybackPrefs): Boolean = prefs.audioOnly || (isMusic(item, detail) && prefs.musicAudioOnly)

/** The languages captions are wanted in under [prefs], the one that would show first and then those the user reads ([read]). */
internal fun captionLanguages(prefs: PlaybackPrefs, sysLang: String, read: List<String>): List<String> = listOf(prefs.seriesSubtitles ?: prefs.captions?.let { if (it == APP_LANGUAGE) sysLang else it } ?: prefs.lastSubtitles).filter { it.isNotEmpty() } + read

/** Turns what an item resolved to and the user's prefs into the source to load and the choices around it. Pure. */
public fun plan(
    item: PlayItem,
    resolved: ResolvedMedia,
    prefs: PlaybackPrefs,
    sysLang: String,
    startMillis: Long,
    translatedLabel: (String) -> String = { it },
): PlaybackPlan {
    val (detail, streams, partIndex, local) = resolved
    val live = streams.live || item.type == ContentType.LIVE
    // why: the tracks inside a file or a manifest are known only once it plays, so the engine is asked for the language the other episodes had
    val inside = prefs.seriesAudio?.takeIf { it != ORIGINAL_AUDIO && audioLanguagesOf(streams).isEmpty() }
    val language = inside ?: pickAudio(streams, prefs.savedAudio, sysLang)
    val audioOnly = local?.audioOnly == true || wantsAudioOnly(item, detail, prefs)
    val subtitleLanguage = prefs.seriesSubtitles ?: when (val want = prefs.captions) {
        null -> prefs.lastSubtitles

        else -> {
            // why: the language asked for inside a file is a wish, which the file may not have
            val target = if (want == APP_LANGUAGE) sysLang else want
            val spoken = spokenLanguage(streams, language.takeIf { inside == null })
            // why: an unknown spoken language is more often the user's own than not; captions stay off
            if (spoken != null && primary(spoken) != primary(target)) target else ""
        }
    }
    // why: the remembered captions language follows the user to sources that only offer it machine-translated
    val translation = subtitleLanguage.takeIf { it.isNotEmpty() && !hasSubtitle(streams, it) }
        ?.let { translatedSubtitle(streams, it, translatedLabel(it)) }
    val source = buildSource(titled(item, detail, partIndex), streams, prefs.quality, language, audioOnly, startMillis, translation, prefs.audioQuality)
    return PlaybackPlan(source, language, audioOnly, subtitleLanguage, translation, prefs.quality, prefs.audioQuality, live, if (live) 1f else prefs.speed)
}
