package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PulsingLiveDot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navEnter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navExit
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReduceMotionTest {
    @Test fun navTransitionsAreNoneWhenReduced() {
        assertEquals(EnterTransition.None, navEnter(true))
        assertEquals(ExitTransition.None, navExit(true))
        assertNotEquals(EnterTransition.None, navEnter(false))
    }

    private fun firstIndexAfterReselect(reduce: Boolean): Int {
        var index = -1
        runComposeUiTest {
            val shell = testShell(stack = ListStack(Routes.LIBRARY))
            lateinit var state: androidx.compose.foundation.lazy.grid.LazyGridState
            setContent {
                TestHost(testGraph(), Accessibility(reduceMotion = reduce), shell) {
                    state = rememberLazyGridState(initialFirstVisibleItemIndex = 150)
                    ScrollToTopOnReselect(Routes.LIBRARY, state)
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

    // A grid that is never drawn (the Feed opened on the Music shelves) must not stall reselect for the list that is drawn.
    @Test fun reselectKeepsWorkingBesideAnUndrawnList() {
        runComposeUiTest {
            val shell = testShell(stack = ListStack(Routes.LIBRARY))
            lateinit var list: LazyListState
            setContent {
                TestHost(testGraph(), Accessibility(reduceMotion = false), shell) {
                    ScrollToTopOnReselect(Routes.LIBRARY, rememberLazyGridState(initialFirstVisibleItemIndex = 150))
                    list = rememberLazyListState(initialFirstVisibleItemIndex = 150)
                    ScrollToTopOnReselect(Routes.LIBRARY, list)
                    LazyColumn(state = list) { items(200) { Text("item $it") } }
                }
            }
            repeat(4) { tap ->
                waitForIdle()
                runBlocking { list.scrollToItem(150) }
                waitForIdle()
                shell.nav.select(Destination.Library)
                waitForIdle()
                assertEquals(0, list.firstVisibleItemIndex, "tap ${tap + 1}")
            }
        }
    }

    @Test fun liveDotComposes() {
        for (reduce in listOf(true, false)) {
            runComposeUiTest {
                setContent { TestHost(testGraph(), Accessibility(reduceMotion = reduce)) { PulsingLiveDot() } }
            }
        }
    }
}
