package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import kotlin.test.Test
import kotlin.test.assertEquals

class QuickPickRowsTest {
    @Test fun onePickTakesOneRow() = assertEquals(1, quickPickRows(1))

    @Test fun threePicksTakeThreeRows() = assertEquals(3, quickPickRows(3))

    @Test fun fivePicksTakeFourRows() = assertEquals(4, quickPickRows(5))
}
