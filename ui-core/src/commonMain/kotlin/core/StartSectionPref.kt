package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

// why: `device.` keeps it out of backups, like the layout choices
private const val START_SECTION_SETTING = "device.library.start"

/** The section Library opens on when the app starts: All works, also for a stored section that is gone. Picking another one lasts until the app closes. */
val StartSectionPref = enumPref(START_SECTION_SETTING, PrefScope.DEVICE, LibrarySection.WORKS)
