package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope

/** The side panel's width beside the video, as the index of the width it last snapped to; 0, the narrowest, when unset. Stays on this device, whose window it fits. */
public val PlayerPanelWidthPref: Pref<Int> = Pref("device.player.panelWidth", PrefScope.DEVICE, 0, Int::toString) { v -> v.toIntOrNull()?.takeIf { it >= 0 } }
