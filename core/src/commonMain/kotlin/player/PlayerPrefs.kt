package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.stringPref

/** The empty string is unset: how the player stores "Auto". */
public val AudioLanguagePref: Pref<String> = stringPref(AUDIO_SETTING)
public val CaptionsLanguagePref: Pref<String> = stringPref(CAPTIONS_SETTING)
