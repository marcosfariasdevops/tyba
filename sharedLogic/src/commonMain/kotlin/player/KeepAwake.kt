package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Keeps the device awake while something plays; on by default, per device. */
public val KeepAwakePref: Pref<Boolean> = boolPref("device.player.keepAwake", PrefScope.DEVICE, true)

/** What playback or an open chapter needs from the device: nothing, no suspend (audio), or no suspend and the screen on (video, reading). */
public enum class Awake { NONE, SYSTEM, SCREEN }

public fun awakeFor(on: Boolean, playing: Boolean, audioOnly: Boolean, reading: Boolean = false): Awake = when {
    !on -> Awake.NONE
    reading -> Awake.SCREEN
    !playing -> Awake.NONE
    audioOnly -> Awake.SYSTEM
    else -> Awake.SCREEN
}

/** What the device must stay awake for as playback and [KeepAwakePref] change. */
public fun PlayerController.awake(library: Library): Flow<Awake> =
    combine(library.pref(KeepAwakePref), engine.state, nowPlaying, library.reading) { on, s, np, reading ->
        awakeFor(on, s.playing, np?.audioOnly ?: true, reading)
    }.distinctUntilChanged()
