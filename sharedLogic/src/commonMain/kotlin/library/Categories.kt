package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref

/** Categories the user hid from the chips (by their source name); backed up. */
public val HiddenCategoriesPref: Pref<Set<String>> = Pref(
    "groups.hiddenCategories",
    PrefScope.SYNCED,
    emptySet(),
    { it.sorted().joinToString("\n") },
    { v -> v.split("\n").filter { it.isNotEmpty() }.toSet() },
)

// why: synced, so a backup from before the split carries no flag and the restored groups are split on the next start
internal val CategoriesSplitPref: Pref<Boolean> = boolPref("groups.categoriesSplit", PrefScope.SYNCED, false)
