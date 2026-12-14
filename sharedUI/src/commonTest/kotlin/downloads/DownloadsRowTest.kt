package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DownloadsRowTest {
    @Test fun fractionFollowsPages() = assertEquals(0.15f, pagesFraction(3, 20))

    @Test fun fractionIsUnknownWithoutACount() {
        assertNull(pagesFraction(3, null))
        assertNull(pagesFraction(0, 0))
    }

    @Test fun fractionIsClamped() = assertEquals(1f, pagesFraction(25, 20))
}
