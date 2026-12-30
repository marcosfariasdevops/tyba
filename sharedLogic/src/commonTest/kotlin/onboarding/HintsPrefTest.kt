package io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.deviceOnly
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The hints this device has shown (docs/ui.md). */
class HintsPrefTest {
    @Test fun whatWasShownIsKept() = runTest {
        val lib = testGraph()
        assertEquals(emptySet(), lib.prefs.prefValue(HintsSeenPref))
        lib.prefs.set(HintsSeenPref, setOf(Hint.FEED_FILTERS, Hint.READER_PLAYER))
        assertEquals(setOf(Hint.FEED_FILTERS, Hint.READER_PLAYER), lib.prefs.prefValue(HintsSeenPref))
        lib.prefs.set(HintsSeenPref, emptySet())
        assertEquals(emptySet(), lib.prefs.prefValue(HintsSeenPref))
    }

    @Test fun itStaysOnThisDevice() = assertTrue(HintsSeenPref.deviceOnly)
}
