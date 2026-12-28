package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How the installed extensions' list fills over frames, so no frame composes all of it (#2251). */
@OptIn(ExperimentalTestApi::class)
class RowsByFrameTest : UiTest() {
    @Test fun aLongListStartsWithAScreenfulAndFillsUp() = runComposeUiTest {
        val drawn = mutableListOf<Int>()
        mainClock.autoAdvance = false
        setContent { drawn += rowsByFrame(20) }
        assertEquals(ROWS_PER_FRAME, drawn.first())
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(20, drawn.last())
    }

    @Test fun aShortListIsWholeAtOnce() = runComposeUiTest {
        val drawn = mutableListOf<Int>()
        setContent { drawn += rowsByFrame(3) }
        waitForIdle()
        assertEquals(listOf(3), drawn.distinct())
    }

    @Test fun aPageLeftScrolledDownStartsWithTheRowsDownToItsPlace() = runComposeUiTest {
        val drawn = mutableListOf<Int>()
        mainClock.autoAdvance = false
        setContent { CompositionLocalProvider(LocalPageScroll provides ScrollState(initial = 1_000)) { drawn += rowsByFrame(100) } }
        assertTrue(drawn.first() > ROWS_PER_FRAME, "started with ${drawn.first()} rows")
    }
}
