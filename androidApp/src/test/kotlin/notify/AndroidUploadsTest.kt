package io.gitlab.marcosfariasdev.tyba.notify

import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidUploadsTest {
    @Test
    fun backgroundRefreshSchedulesPeriodicWorkForEveryInterval() {
        for (every in BackgroundCheck.entries) {
            assertEquals(UploadsSchedule.Periodic(every.minutes), uploadsSchedule(backgroundRefresh = true, interval = every))
        }
    }

    @Test
    fun backgroundRefreshOffCancelsTheWork() {
        for (every in BackgroundCheck.entries) {
            assertEquals(UploadsSchedule.Cancel, uploadsSchedule(backgroundRefresh = false, interval = every))
        }
    }
}
