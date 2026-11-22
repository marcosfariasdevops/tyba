package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Keeps the device awake while something plays; on by default, per device. */
public val KeepAwakePref: Pref<Boolean> = boolPref("device.player.keepAwake", PrefScope.DEVICE, true)

/** What playback needs from the device: nothing, no suspend (audio), or no suspend and the screen on (video). */
public enum class Awake { NONE, SYSTEM, SCREEN }

public fun awakeFor(on: Boolean, playing: Boolean, audioOnly: Boolean): Awake = when {
    !on || !playing -> Awake.NONE
    audioOnly -> Awake.SYSTEM
    else -> Awake.SCREEN
}

/** What the device must stay awake for as playback and [KeepAwakePref] change. */
public fun PlayerController.awake(library: Library): Flow<Awake> =
    combine(library.pref(KeepAwakePref), engine.state, nowPlaying) { on, s, np ->
        awakeFor(on, s.playing, np?.audioOnly ?: true)
    }.distinctUntilChanged()
