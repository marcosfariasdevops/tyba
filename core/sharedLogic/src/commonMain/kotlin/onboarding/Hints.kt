package io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumSetPref

/** The one-time hints (docs/ui.md), each shown once on a device where its control is first used. Keep the list short. */
public enum class Hint {
    FEED_FILTERS,
    LIBRARY_CONTINUE,
    READER_PLAYER,
}

// why: device-only, as each device teaches its own controls, and a restore or a sync must not hide them on a new one
public val HintsSeenPref: Pref<Set<Hint>> = enumSetPref("device.hintsSeen", PrefScope.DEVICE)
