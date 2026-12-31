package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope

/** A series of a source, which keeps what is picked in the player for all its episodes (docs/player.md). */
public data class SeriesKey(val source: String, val seriesId: String)

/** The series [item] is an episode of: its entry's, or the item itself when its parts are the episodes; null outside a series. */
public fun seriesKey(item: PlayItem, detail: Detail?): SeriesKey? {
    val entry = detail?.item?.entry ?: item.entry
    val holdsEpisodes = detail?.partsKind == PartsKind.EPISODES && detail.parts.size >= 2 && item.type != ContentType.AUDIOBOOK
    val id = entry?.seriesId ?: item.itemId.takeIf { holdsEpisodes } ?: return null
    return SeriesKey(item.source, id)
}

// why: an unset pref and captions turned off are both empty, so off is stored as a word no language tag is
private const val SUBTITLES_OFF = "off"

/** What the key of every choice kept for a series of [source] starts with. */
internal fun seriesChoicesOf(source: String): String = "player.series.$source."

private fun <T : Any> seriesPref(series: SeriesKey, name: String, encode: (T) -> String, decode: (String) -> T?): Pref<T?> = Pref("${seriesChoicesOf(series.source)}${series.seriesId}.$name", PrefScope.SYNCED, null, { it?.let(encode).orEmpty() }, decode)

/** The quality picked in [series]; null (the default) follows [QualityPref]. */
public fun seriesQualityPref(series: SeriesKey): Pref<Quality?> = seriesPref(series, "quality", Quality::encode) { decodeQuality(it) }

/** The language of the captions picked in [series], "" for off; null (the default) means none were picked in it. */
public fun seriesSubtitlesPref(series: SeriesKey): Pref<String?> = seriesPref(series, "subtitles", { it.ifEmpty { SUBTITLES_OFF } }) { if (it == SUBTITLES_OFF) "" else it }

/** Which of the captions of that language was picked in [series]; null (the default) means the first of them. */
public fun seriesSubtitleTrackPref(series: SeriesKey): Pref<String?> = seriesPref(series, "subtitleTrack", { it }) { it }

/** The audio picked in [series], as [AudioLanguagePref] stores it; null (the default) follows that one. */
public fun seriesAudioPref(series: SeriesKey): Pref<String?> = seriesPref(series, "audio", { it }) { it }

/** The speed picked in [series]; null (the default) follows [SpeedPref]. */
public fun seriesSpeedPref(series: SeriesKey): Pref<Float?> = seriesPref(series, "speed", SpeedPref.encode, SpeedPref.decode)
