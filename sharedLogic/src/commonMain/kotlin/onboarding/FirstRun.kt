package io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialRepoRemovedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

/** Whether this device still owes the person the introduction (docs/ui.md). */
public enum class FirstRun {
    /** No start-up has decided yet. */
    UNDECIDED,

    /** The library was new at its first start-up, and the introduction was neither finished nor skipped since. */
    DUE,

    /** It was finished or skipped, or the library is from an earlier version. */
    SEEN,
}

// why: device-only, so a backup or a sync from a device that has seen it neither hides nor brings it back in the middle of the flow, whose own steps restore and pair
public val FirstRunPref: Pref<FirstRun> = enumPref("device.firstRun", PrefScope.DEVICE, FirstRun.UNDECIDED)

/**
 * Decides once whether the introduction is due: only for a library no start-up has run on. Every start-up adds the official repo unless
 * the person removed it, so either says that one ran; a follow says the same of a library from before that repo.
 */
// why: settings alone decide nothing, as the platform may store one before the first start-up
internal suspend fun PrefStore.decideFirstRun(extensions: ExtensionDao, subscriptions: SubscriptionDao) {
    if (prefValue(FirstRunPref) != FirstRun.UNDECIDED) return
    val used = extensions.listRepos().isNotEmpty() || prefValue(OfficialRepoRemovedPref) || subscriptions.list().isNotEmpty()
    set(FirstRunPref, if (used) FirstRun.SEEN else FirstRun.DUE)
}
