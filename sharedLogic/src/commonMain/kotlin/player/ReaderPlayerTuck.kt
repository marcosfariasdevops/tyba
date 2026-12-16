package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

/** Whether the player toolbar over a reader shows, or waits tucked into a handle on the start or end edge (docs/player.md). */
public enum class ReaderPlayerTuck {
    SHOWN,
    START,
    END,
}

// why: the `device.` prefix keeps it out of backups, like the mini-player's corner, because it suits this screen
public const val READER_PLAYER_TUCK_SETTING: String = "device.reader.player"

public val ReaderPlayerTuckPref: Pref<ReaderPlayerTuck> = enumPref(READER_PLAYER_TUCK_SETTING, PrefScope.DEVICE, ReaderPlayerTuck.SHOWN)
