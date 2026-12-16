package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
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

    // A grid that is never drawn (the Feed opened on the Music shelves) must not stall reselect for the list that is drawn.
    @Test fun reselectKeepsWorkingBesideAnUndrawnList() {
        runComposeUiTest {
            val shell = testShell(stack = NavState().apply { switchTo(LibraryRoute) })
            lateinit var list: LazyListState
            setContent {
                TestHost(testGraph(), Accessibility(reduceMotion = false), shell) {
                    ScrollToTopOnReselect(LibraryRoute, rememberLazyGridState(initialFirstVisibleItemIndex = 150))
                    list = rememberLazyListState(initialFirstVisibleItemIndex = 150)
                    ScrollToTopOnReselect(LibraryRoute, list)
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
