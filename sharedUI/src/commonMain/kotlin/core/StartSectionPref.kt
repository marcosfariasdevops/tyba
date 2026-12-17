package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibrarySection

// why: `device.` keeps it out of backups, like the layout choices
private const val START_SECTION_SETTING = "device.library.start"

/** The section Library opens on when the app starts; picking another tab lasts until the app closes. */
internal val StartSectionPref = enumPref(START_SECTION_SETTING, PrefScope.DEVICE, LibrarySection.HISTORY)
