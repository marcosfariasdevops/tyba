package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playbackAudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playbackQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref

/** The empty string is unset: how the player stores "Auto". */
public val AudioLanguagePref: Pref<String> = stringPref(AUDIO_SETTING, PrefScope.SYNCED)
public val CaptionsLanguagePref: Pref<String> = stringPref(CAPTIONS_SETTING, PrefScope.SYNCED)
public val SpeedPref: Pref<Float> = Pref(SPEED_SETTING, PrefScope.SYNCED, 1f, { it.toString() }) { it.toFloatOrNull()?.coerceIn(SPEEDS.first(), SPEEDS.last()) }
public val AudioOnlyPref: Pref<Boolean> = boolPref(AUDIO_ONLY_SETTING, PrefScope.SYNCED, false)
public val MusicAudioOnlyPref: Pref<Boolean> = boolPref(MUSIC_AUDIO_ONLY_SETTING, PrefScope.SYNCED, false)
public val SubtitlesLanguagePref: Pref<String> = stringPref(SUBTITLES_SETTING, PrefScope.SYNCED)

/** Skips quiet stretches while playing; off by default. */
public val SkipSilencePref: Pref<Boolean> = boolPref(SKIP_SILENCE_SETTING, PrefScope.SYNCED, false)

/** Evens out loudness between videos; off by default. */
public val NormalizeVolumePref: Pref<Boolean> = boolPref(NORMALIZE_VOLUME_SETTING, PrefScope.SYNCED, false)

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
)

public suspend fun Library.playbackPrefs(): PlaybackPrefs = PlaybackPrefs(
    playbackQuality(),
    playbackAudioQuality(),
    prefValue(AudioLanguagePref).ifEmpty { null },
    prefValue(AudioOnlyPref),
    prefValue(MusicAudioOnlyPref),
    prefValue(CaptionsLanguagePref).ifEmpty { null },
    prefValue(SubtitlesLanguagePref),
    prefValue(SpeedPref),
)
