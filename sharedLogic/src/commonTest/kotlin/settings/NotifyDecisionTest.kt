package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.notifies
import kotlin.test.Test
import kotlin.test.assertEquals

class NotifyDecisionTest {
    @Test fun defaultFollowsTheGlobalChoice() {
        for (tier in listOf(WatchTier.FREQUENT, WatchTier.OCCASIONAL, WatchTier.RARE, null)) {
            assertEquals(true, notifies(NotifyFor.ALL, NotifyMode.DEFAULT, tier))
            assertEquals(tier == WatchTier.FREQUENT, notifies(NotifyFor.OFTEN, NotifyMode.DEFAULT, tier))
            assertEquals(false, notifies(NotifyFor.CHOSEN, NotifyMode.DEFAULT, tier))
        }
    }

    @Test fun alwaysAndNeverIgnoreTheGlobalChoiceAndTheTier() {
        for (global in NotifyFor.entries) {
            for (tier in listOf(WatchTier.FREQUENT, WatchTier.RARE, null)) {
                assertEquals(true, notifies(global, NotifyMode.ALWAYS, tier))
                assertEquals(false, notifies(global, NotifyMode.NEVER, tier))
            }
        }
    }

    @Test fun storedCodesKeepTheOldFlagsMeaning() {
        assertEquals(NotifyMode.NEVER.code, 0)
        assertEquals(NotifyMode.DEFAULT.code, 1)
    }
}
