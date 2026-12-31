package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref

/** Whether text fields have a microphone. It is on from the start, since nothing is downloaded or heard before the person presses one. */
public val VoiceTypingPref: Pref<Boolean> = boolPref("device.voice.enabled", PrefScope.DEVICE, true)

/** The tag of the language voice typing starts in; null is the app's own. */
public val VoiceLanguagePref: Pref<String?> = optionalStringPref("device.voice.language", PrefScope.DEVICE)
