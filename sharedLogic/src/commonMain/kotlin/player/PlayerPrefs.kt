package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.playbackAudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.playbackQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref

/** The empty string is unset: how the player stores "Auto". */
public val AudioLanguagePref: Pref<String> = stringPref(AUDIO_SETTING, PrefScope.SYNCED)
public val CaptionsLanguagePref: Pref<String> = stringPref(CAPTIONS_SETTING, PrefScope.SYNCED)
public val SpeedPref: Pref<Float> = Pref(SPEED_SETTING, PrefScope.SYNCED, 1f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(SPEEDS.first(), SPEEDS.last()) }
public val AudioOnlyPref: Pref<Boolean> = boolPref(AUDIO_ONLY_SETTING, PrefScope.SYNCED, false)
public val MusicAudioOnlyPref: Pref<Boolean> = boolPref(MUSIC_AUDIO_ONLY_SETTING, PrefScope.SYNCED, false)

/** What follows an item, from the queue or as the next episode, starts by itself when the item ends; on by default. A watch together session has its own. */
public val AutoplayPref: Pref<Boolean> = boolPref(AUTOPLAY_SETTING, PrefScope.SYNCED, true)
public val SubtitlesLanguagePref: Pref<String> = stringPref(SUBTITLES_SETTING, PrefScope.SYNCED)

/** Whether the subtitles of a language the user reads, when it has several, are listed open; on by default. */
public val OpenSubtitleGroupsPref: Pref<Boolean> = boolPref("player.openSubtitleGroups", PrefScope.SYNCED, true)

/** Skips quiet stretches while playing; off by default. */
public val SkipSilencePref: Pref<Boolean> = boolPref(SKIP_SILENCE_SETTING, PrefScope.SYNCED, false)

/** Evens out loudness between videos; off by default. */
public val NormalizeVolumePref: Pref<Boolean> = boolPref(NORMALIZE_VOLUME_SETTING, PrefScope.SYNCED, false)

/** Output volume multiplier (`1f..2f`, default `1f` = 100%). */
public val VolumeBoostPref: Pref<Float> = Pref(VOLUME_BOOST_SETTING, PrefScope.SYNCED, 1f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(1f, 2f) }

/** Subtitle font size multiplier (`0.5f..2f`, default `1f`). */
public val SubtitleScalePref: Pref<Float> = Pref(SUBTITLE_SCALE_SETTING, PrefScope.SYNCED, 1f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0.5f, 2f) }

/** Subtitle background opacity (`0f..1f`, default `0.65f`). */
public val SubtitleBackgroundAlphaPref: Pref<Float> = Pref(SUBTITLE_BG_ALPHA_SETTING, PrefScope.SYNCED, 0.65f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(0f, 1f) }

/** Everything the player reads from settings, read once per load. */
public data class PlaybackPrefs(
    val quality: Quality,
    val audioQuality: AudioQuality,
    /** [AUDIO_SETTING]: [ORIGINAL_AUDIO], a tag, or null when unset/empty. */
    val savedAudio: String?,
    val audioOnly: Boolean,
    val musicAudioOnly: Boolean,
    /** [CAPTIONS_SETTING]: a tag, [APP_LANGUAGE], or null when unset/empty. */
    val captions: String?,
    /** [SUBTITLES_SETTING], "" = off. */
    val lastSubtitles: String,
    val speed: Float,
    /** The captions picked in the item's series, "" = off; null: none were, so [captions] and [lastSubtitles] tell. */
    val seriesSubtitles: String? = null,
    /** The part of [savedAudio] picked in the item's series; null: none was. */
    val seriesAudio: String? = null,
    /** Which captions of [seriesSubtitles] were picked there; null: none were. */
    val seriesSubtitleTrack: String? = null,
)

/** The playback settings that apply now, those picked in [series] first; [metered]: the Data saver qualities win over the usual ones and the series'. */
public suspend fun PrefStore.playbackPrefs(metered: Boolean, series: SeriesKey?): PlaybackPrefs {
    val seriesAudio = series?.let { prefValue(seriesAudioPref(it)) }
    return PlaybackPrefs(
        playbackQuality(metered, series?.let { prefValue(seriesQualityPref(it)) }),
        playbackAudioQuality(metered),
        seriesAudio ?: prefValue(AudioLanguagePref).ifEmpty { null },
        prefValue(AudioOnlyPref),
        prefValue(MusicAudioOnlyPref),
        prefValue(CaptionsLanguagePref).ifEmpty { null },
        prefValue(SubtitlesLanguagePref),
        series?.let { prefValue(seriesSpeedPref(it)) } ?: prefValue(SpeedPref),
        series?.let { prefValue(seriesSubtitlesPref(it)) },
        seriesAudio,
        series?.let { prefValue(seriesSubtitleTrackPref(it)) },
    )
}
