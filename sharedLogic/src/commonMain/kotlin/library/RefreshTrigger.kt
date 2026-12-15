package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RefreshLease

/** [USER]: the user asked (pull to refresh, Refresh all, a new subscription); [BACKGROUND]: start-up and the periodic check. */
public enum class RefreshTrigger { USER, BACKGROUND }

internal const val LEASE_MILLIS: Long = 15 * 60_000L

/** Whether this device runs the round. */
internal fun leaseAllows(lease: RefreshLease?, me: String, now: Long, trigger: RefreshTrigger, onBattery: Boolean, intervalMillis: Long): Boolean {
    if (trigger == RefreshTrigger.USER) return true
    if (lease != null && lease.deviceId != me && lease.untilMillis > now) return false
    val finished = lease?.finishedAtMillis
    if (onBattery && finished != null && now - finished < intervalMillis) return false
    return true
}
