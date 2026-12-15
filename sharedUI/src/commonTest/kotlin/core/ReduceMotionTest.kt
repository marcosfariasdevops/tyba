package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReduceMotionTest : UiTest() {
    @Test fun navTransitionsAreNoneWhenReduced() {
        assertEquals(EnterTransition.None, navEnter(true))
        assertEquals(ExitTransition.None, navExit(true))
        assertNotEquals(EnterTransition.None, navEnter(false))
    }

    private fun firstIndexAfterReselect(reduce: Boolean): Int {
        var index = -1
        runComposeUiTest {
            val shell = testShell(stack = NavState().apply { switchTo(LibraryRoute) })
            lateinit var state: androidx.compose.foundation.lazy.grid.LazyGridState
            setContent {
                TestHost(testGraph(), Accessibility(reduceMotion = reduce), shell) {
                    state = rememberLazyGridState(initialFirstVisibleItemIndex = 150)
                    ScrollToTopOnReselect(LibraryRoute, state)
                    LazyVerticalGrid(GridCells.Fixed(2), state = state) { items((0 until 200).toList()) { Text("item $it") } }
                }
            }
            waitForIdle()
            mainClock.autoAdvance = false
            shell.nav.select(Destination.Library)
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            index = state.firstVisibleItemIndex
        }
        return index
    }

    @Test fun reselectJumpsWhenReduced() = assertEquals(0, firstIndexAfterReselect(true))

    @Test fun reselectGlidesOtherwise() = assertTrue(firstIndexAfterReselect(false) > 0)

    @Test fun liveDotComposes() {
        for (reduce in listOf(true, false)) {
            runComposeUiTest {
                setContent { TestHost(testGraph(), Accessibility(reduceMotion = reduce)) { PulsingLiveDot() } }
            }
        }
    }
}
