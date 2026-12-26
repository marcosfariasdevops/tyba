package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/ui.md: progress has a share only over a total the source knows. */
class DetailProgressTest {
    private fun fraction(finished: Int, total: Int?) = DetailProgress(finished, total, EntryTerm.CHAPTER).fraction

    @Test fun aKnownTotalGivesTheFinishedShare() {
        assertEquals(0.25f, fraction(3, 12))
        assertEquals(0f, fraction(0, 12))
        assertEquals(1f, fraction(12, 12))
    }

    @Test fun anUnknownTotalGivesNoShare() {
        assertNull(fraction(3, null))
        assertNull(fraction(0, 0))
    }

    @Test fun aTotalBelowWhatIsFinishedIsNotKnown() {
        assertNull(fraction(13, 12))
        assertNull(DetailProgress(13, 12).knownTotal)
    }

    @Test fun whatIsBegunAddsItsShareOfOne() {
        assertEquals(0.375f, DetailProgress(1, 4, begun = 0.5f).fraction)
        assertEquals(1f, DetailProgress(4, 4, begun = 0.5f).fraction)
        assertNull(DetailProgress(1, null, begun = 0.5f).fraction)
    }
}
