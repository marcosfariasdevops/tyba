package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

public sealed interface Quality {
    public data object Auto : Quality
    public data class Max(val height: Int) : Quality
}

public val DEFAULT_QUALITY: Quality = Quality.Max(1080)

/** "auto" or a height, e.g. "720". Synced by backup on purpose: the default follows the user. */
public const val QUALITY_SETTING: String = "player.quality"

public fun Quality.encode(): String = when (this) {
    Quality.Auto -> "auto"
    is Quality.Max -> height.toString()
}

public fun decodeQuality(v: String?): Quality = when {
    v == "auto" -> Quality.Auto
    else -> v?.toIntOrNull()?.takeIf { it > 0 }?.let { Quality.Max(it) } ?: DEFAULT_QUALITY
}

public val QualityPref: Pref<Quality> = Pref(QUALITY_SETTING, PrefScope.SYNCED, DEFAULT_QUALITY, Quality::encode) { decodeQuality(it) }

public fun Library.defaultQuality(): Flow<Quality> = pref(QualityPref)

public suspend fun Library.setDefaultQuality(q: Quality): Unit = set(QualityPref, q)

public enum class AudioQuality(public val maxBitrate: Long?) { LOW(64_000), MEDIUM(128_000), HIGH(null) }

public const val AUDIO_QUALITY_SETTING: String = "player.audio_quality"

public fun decodeAudioQuality(v: String?): AudioQuality? = AudioQuality.entries.firstOrNull { it.name == v }

public val AudioQualityPref: Pref<AudioQuality> = Pref(AUDIO_QUALITY_SETTING, PrefScope.SYNCED, AudioQuality.HIGH, { it.name }) { decodeAudioQuality(it) }

public fun Library.defaultAudioQuality(): Flow<AudioQuality> = pref(AudioQualityPref)

public suspend fun Library.setDefaultAudioQuality(q: AudioQuality): Unit = set(AudioQualityPref, q)

private val VIDEO = setOf(StreamKind.PROGRESSIVE, StreamKind.VIDEO_ONLY)

public fun heightsOf(streams: Streams): List<Int> =
    streams.streams.filter { it.kind in VIDEO }.mapNotNull { it.height }.distinct().sortedDescending()

public fun audioLanguagesOf(streams: Streams): List<String?> =
    streams.streams.filter { it.kind == StreamKind.AUDIO_ONLY }.map { it.language }.distinct()

public fun hasAdaptive(streams: Streams): Boolean =
    streams.streams.any { it.kind == StreamKind.HLS || it.kind == StreamKind.DASH }

internal fun primary(tag: String?): String? = tag?.substringBefore('-')?.substringBefore('_')?.lowercase()

/** The original audio's language: the track marked original, else the first listed. */
public fun originalAudioOf(streams: Streams): String? {
    val audio = streams.streams.filter { it.kind == StreamKind.AUDIO_ONLY }
    return (audio.firstOrNull { it.original } ?: audio.firstOrNull())?.language
}

/** The source's name for each audio language, when it gives one. */
public fun audioLabelsOf(streams: Streams): Map<String?, String> =
    streams.streams.filter { it.kind == StreamKind.AUDIO_ONLY && it.label != null }
        .groupBy { it.language }.mapValues { it.value.first().label!! }

/** [AUDIO_SETTING] value for "always the original audio". */
public const val ORIGINAL_AUDIO: String = "original"

/**
 * The language to play. [saved]: the user's last pick ([ORIGINAL_AUDIO] or a tag), when [available] has it.
 * Otherwise the first of [available] in the system's language, else the [original].
 */
public fun pickAudioLanguage(available: List<String?>, systemLanguage: String, original: String? = available.firstOrNull(), saved: String? = null): String? {
    if (saved == ORIGINAL_AUDIO) return original
    available.firstOrNull { it != null && saved != null && primary(it) == primary(saved) }?.let { return it }
    return available.firstOrNull { it != null && primary(it) == primary(systemLanguage) } ?: original
}

/** A track of [streams] machine-translated into [language], or null when the source cannot. */
public fun translatedSubtitle(streams: Streams, language: String, label: String?): Subtitle? {
    val tag = streams.translations.firstOrNull { primary(it) == primary(language) } ?: return null
    val from = streams.subtitles.filter { it.translateUrl != null }.minByOrNull { it.auto } ?: return null
    return Subtitle(from.translateUrl!!.replace("{lang}", tag), tag, label, auto = true)
}

/** The language spoken: the audio playing, else the source's speech-recognised captions; null when unknown. */
public fun spokenLanguage(streams: Streams, audioLanguage: String?): String? =
    audioLanguage ?: streams.subtitles.firstOrNull { it.auto }?.language

/** True when [streams] has captions of their own in [language]. */
public fun hasSubtitle(streams: Streams, language: String): Boolean =
    streams.subtitles.any { primary(it.language) == primary(language) }

// why: nothing within the cap falls back to the lowest bitrate, so data saver never picks the biggest stream
internal fun bestAudio(streams: Streams, language: String?, maxBitrate: Long? = null): Stream? {
    val audio = streams.streams.filter { it.kind == StreamKind.AUDIO_ONLY }
    val pool = audio.filter { language != null && primary(it.language) == primary(language) }.ifEmpty { audio }
    val under = pool.filter { maxBitrate == null || (it.bitrate ?: Long.MAX_VALUE) <= maxBitrate }
    return under.maxByOrNull { it.bitrate ?: Long.MIN_VALUE } ?: pool.minByOrNull { it.bitrate ?: Long.MAX_VALUE }
}

public fun buildSource(
    item: PlayItem,
    streams: Streams,
    quality: Quality,
    audioLanguage: String?,
    audioOnly: Boolean,
    startMillis: Long,
    extraSubtitle: Subtitle? = null,
    audioQuality: AudioQuality = AudioQuality.HIGH,
): MediaSource {
    val live = streams.live || item.type == ContentType.LIVE
    fun make(s: Stream, audioUrl: String? = null, maxHeight: Int? = null, audioOnly: Boolean = false) = MediaSource(
        url = s.url, kind = s.kind, audioUrl = audioUrl, headers = streams.playerHeaders,
        subtitles = streams.subtitles + listOfNotNull(extraSubtitle), live = live, maxHeight = maxHeight, maxAudioBitsPerSecond = audioQuality.maxBitrate, audioLanguage = audioLanguage,
        audioOnly = audioOnly, startMillis = if (live) 0 else startMillis,
        title = item.title, artist = item.creatorName, artworkUrl = item.thumbnail,
    )

    val audio = bestAudio(streams, audioLanguage, audioQuality.maxBitrate)
    if (audioOnly && audio != null) return make(audio, audioOnly = true)

    val adaptive = streams.streams.firstOrNull { it.kind == StreamKind.DASH }
        ?: streams.streams.firstOrNull { it.kind == StreamKind.HLS }
    if (adaptive != null) return make(adaptive, maxHeight = (quality as? Quality.Max)?.height, audioOnly = audioOnly)

    val videos = streams.streams.filter { it.kind in VIDEO }
    if (videos.isEmpty()) {
        require(audio != null) { "no playable stream" }
        return make(audio, audioOnly = true)
    }
    val cap = (quality as? Quality.Max)?.height
    val prefer = compareBy<Stream> { it.kind != StreamKind.PROGRESSIVE }
    val under = videos.filter { cap == null || (it.height ?: Int.MAX_VALUE) <= cap }
    // no height known ranks lowest; nothing under the cap -> the lowest height
    val pick = if (under.isNotEmpty()) under.sortedWith(compareByDescending<Stream> { it.height ?: -1 }.then(prefer)).first()
    else videos.sortedWith(compareBy<Stream> { it.height ?: Int.MAX_VALUE }.then(prefer)).first()
    return make(pick, audioUrl = if (pick.kind == StreamKind.VIDEO_ONLY) audio?.url else null, audioOnly = audioOnly)
}

/** RSS items play their enclosure. */
public fun podcastStreams(item: PlayItem): Streams = Streams(listOf(Stream(item.url, StreamKind.PROGRESSIVE)))
