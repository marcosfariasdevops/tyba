package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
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

public fun Library.defaultQuality(): Flow<Quality> = db.settings().observe(QUALITY_SETTING).map(::decodeQuality)

public suspend fun Library.setDefaultQuality(q: Quality) {
    db.settings().put(Setting(QUALITY_SETTING, q.encode()))
}

private val VIDEO = setOf(StreamKind.PROGRESSIVE, StreamKind.VIDEO_ONLY)

public fun heightsOf(streams: Streams): List<Int> =
    streams.streams.filter { it.kind in VIDEO }.mapNotNull { it.height }.distinct().sortedDescending()

public fun audioLanguagesOf(streams: Streams): List<String?> =
    streams.streams.filter { it.kind == StreamKind.AUDIO_ONLY }.map { it.language }.distinct()

public fun hasAdaptive(streams: Streams): Boolean =
    streams.streams.any { it.kind == StreamKind.HLS || it.kind == StreamKind.DASH }

internal fun primary(tag: String?): String? = tag?.substringBefore('-')?.substringBefore('_')?.lowercase()

/**
 * The language to play: the first of [available] whose primary subtag equals the system's,
 * else the "original", which is the first entry. Assumption: extensions list the original audio first.
 */
public fun pickAudioLanguage(available: List<String?>, systemLanguage: String): String? =
    available.firstOrNull { it != null && primary(it) == primary(systemLanguage) } ?: available.firstOrNull()

internal fun bestAudio(streams: Streams, language: String?): Stream? =
    streams.streams.filter { it.kind == StreamKind.AUDIO_ONLY }
        .sortedWith(
            compareByDescending<Stream> { language != null && primary(it.language) == primary(language) }
                .thenByDescending { it.bitrate ?: Long.MIN_VALUE },
        ).firstOrNull()

public fun buildSource(
    item: PlayItem,
    streams: Streams,
    quality: Quality,
    audioLanguage: String?,
    audioOnly: Boolean,
    startMillis: Long,
): MediaSource {
    val live = streams.live || item.type == ContentType.LIVE
    fun make(s: Stream, audioUrl: String? = null, maxHeight: Int? = null, audioOnly: Boolean = false) = MediaSource(
        url = s.url, kind = s.kind, audioUrl = audioUrl, headers = streams.playerHeaders,
        subtitles = streams.subtitles, live = live, maxHeight = maxHeight, audioLanguage = audioLanguage,
        audioOnly = audioOnly, startMillis = if (live) 0 else startMillis,
        title = item.title, artist = item.creatorName, artworkUrl = item.thumbnail,
    )

    val audio = bestAudio(streams, audioLanguage)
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
