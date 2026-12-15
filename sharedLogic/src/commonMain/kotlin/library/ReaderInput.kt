package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

/** How the reader holds the screen (Android only): [SYSTEM] follows the device's rotation, the others lock it. */
public enum class ReaderOrientation { SYSTEM, PORTRAIT, LANDSCAPE }

/** Whether the volume keys turn pages (Android only): [ON] has volume down turn on and volume up back, [INVERTED] the other way. */
public enum class VolumeKeys { OFF, ON, INVERTED }

public val ReaderOrientationPref: Pref<ReaderOrientation> = enumPref("reader.orientation", PrefScope.SYNCED, ReaderOrientation.SYSTEM)
public val VolumeKeysPref: Pref<VolumeKeys> = enumPref("reader.volumeKeys", PrefScope.SYNCED, VolumeKeys.OFF)

/**
 * What a volume key does in the reader: 1 turns on, -1 turns back, null leaves the key to the system. Keys are left alone while
 * [mediaPlaying], so the volume of what plays can still be changed.
 */
public fun volumeKeyTurn(keys: VolumeKeys, up: Boolean, mediaPlaying: Boolean): Int? {
    if (keys == VolumeKeys.OFF || mediaPlaying) return null
    return if (up == (keys == VolumeKeys.INVERTED)) 1 else -1
}
