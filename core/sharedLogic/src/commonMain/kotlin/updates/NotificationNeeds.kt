package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumSetPref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** What the person does that would notify them: the reason a platform gives when it asks for the permission. */
public enum class NotificationNeed { NEW_UPLOADS, DOWNLOAD, SYNC }

/** The reasons this device has already given, so each is given once. */
public val NotificationAskedPref: Pref<Set<NotificationNeed>> = enumSetPref("device.notify.asked", PrefScope.DEVICE)

/**
 * Emits a [NotificationNeed] when something starts to notify while collected: [newUploads] is turned on, a follow appears (or its bell is set to
 * always) while it is on, a download is [downloading], or the device is set to keep syncing ([keepsSyncing]). What was so at the start asks for
 * nothing, except a download in progress.
 */
public fun notificationNeeds(
    newUploads: Flow<Boolean>,
    follows: Flow<List<Subscription>>,
    downloading: Flow<Boolean>,
    keepsSyncing: Flow<Boolean>,
): Flow<NotificationNeed> = merge(
    newUploads.changes().filter { (before, now) -> now && !before }.map { NotificationNeed.NEW_UPLOADS },
    follows.map { list -> list.associate { SubKey(it.source, it.creatorId) to it.notify } }.changes()
        .filter { (before, now) -> startsNotifying(before, now) && newUploads.first() }.map { NotificationNeed.NEW_UPLOADS },
    downloading.distinctUntilChanged().filter { it }.map { NotificationNeed.DOWNLOAD },
    keepsSyncing.changes().filter { (before, now) -> now && !before }.map { NotificationNeed.SYNC },
)

private fun startsNotifying(before: Map<SubKey, NotifyMode>, now: Map<SubKey, NotifyMode>): Boolean = now.any { (key, mode) ->
    mode != NotifyMode.NEVER && (key !in before || (mode == NotifyMode.ALWAYS && before[key] != NotifyMode.ALWAYS))
}

/** Each value with the one before it; the first value has none, so it is not emitted. */
private fun <T> Flow<T>.changes(): Flow<Pair<T, T>> = flow {
    val last = ArrayList<T>(1)
    collect { now ->
        last.firstOrNull()?.let { emit(it to now) }
        last.clear()
        last.add(now)
    }
}
