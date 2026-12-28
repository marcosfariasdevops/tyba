package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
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

    @Test fun aPageLeftScrolledDownKeepsItsPlaceWhenTheListComesBack() = runComposeUiTest {
        val scroll = ScrollState(initial = 0)
        var list by mutableStateOf(false)
        setContent {
            CompositionLocalProvider(LocalPageScroll provides scroll) {
                Column(Modifier.height(700.dp).verticalScroll(scroll)) {
                    if (list) repeat(rowsByFrame(100)) { Box(Modifier.height(72.dp)) } else Box(Modifier.height(2_000.dp))
                }
            }
        }
        runOnIdle { scroll.dispatchRawDelta(200f) }
        waitForIdle()
        val place = scroll.value
        assertTrue(place > 0)
        list = true
        waitForIdle()
        assertEquals(place, scroll.value)
    }

    // why: a restored ScrollState knows its value and not yet its viewport
    @Test fun aRestoredScrollKeepsItsPlace() = runComposeUiTest {
        val scroll = ScrollState(initial = 200)
        setContent {
            CompositionLocalProvider(LocalPageScroll provides scroll) {
                Column(Modifier.height(700.dp).verticalScroll(scroll)) { repeat(rowsByFrame(100)) { Box(Modifier.height(72.dp)) } }
            }
        }
        waitForIdle()
        assertEquals(200, scroll.value)
    }
}
