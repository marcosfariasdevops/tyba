package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RefreshLease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.leaseAllows
import kotlin.test.Test
import kotlin.test.assertEquals

class RefreshLeaseTest {
    private val now = 10_000_000L
    private val interval = 3_600_000L
    private fun allows(lease: RefreshLease?, trigger: RefreshTrigger = RefreshTrigger.BACKGROUND, onBattery: Boolean = false) = leaseAllows(lease, "me", now, trigger, onBattery, interval)
    private fun lease(device: String = "other", until: Long = now + 60_000, finished: Long? = null) = RefreshLease(0, device, now - 1_000, until, finished)

    @Test fun aUserRoundAlwaysRuns() {
        assertEquals(true, allows(lease(until = now + 60_000, finished = now - 1), RefreshTrigger.USER, onBattery = true))
    }

    @Test fun anotherDevicesValidLeaseSkipsABackgroundRound() = assertEquals(false, allows(lease()))

    @Test fun anExpiredLeaseLetsTheRoundRun() = assertEquals(true, allows(lease(until = now - 1)))

    @Test fun myOwnLeaseDoesNotBlockMe() = assertEquals(true, allows(lease(device = "me")))

    @Test fun onBatteryARecentGroupRoundSkips() = assertEquals(false, allows(lease(until = now - 1, finished = now - interval + 1), onBattery = true))

    @Test fun pluggedInARecentGroupRoundStillRuns() = assertEquals(true, allows(lease(until = now - 1, finished = now - interval + 1), onBattery = false))

    @Test fun noLeaseRuns() = assertEquals(true, allows(null, onBattery = true))
}
