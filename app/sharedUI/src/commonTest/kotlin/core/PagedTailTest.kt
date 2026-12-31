package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.FakePaged
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PagedTailTest : UiTest() {
    private val layout = GridLayout(FeedDensity.LIST, 400.dp)

    @Test fun aFlingPastTheLoadedItemsStaysWhereItLandsWhenAPageArrives() = runComposeUiTest(400, 800) {
        val list = FakePaged(20)
        val state = LazyGridState()
        setContent {
            TestHost(testGraph()) {
                val loaded by list.loaded.collectAsState()
                val end by list.end.collectAsState()
                val more by list.more.collectAsState()
                MediaGrid(layout, state) {
                    // why: as tall as the slot it takes the place of, as a real row is, or the place in the list moves by the difference
                    items(loaded, key = { "i/$it" }) { Text("Item $it", Modifier.height(110.dp)) }
                    pagedTail(list, more, end, loaded, layout)
                }
            }
        }
        waitForIdle()
        runBlocking { state.scrollToItem(25) }
        waitForIdle()
        val landed = state.firstVisibleItemIndex
        assertTrue(landed >= 20, "landed on a slot, was $landed")
        list.end.value = ListEnd.NONE
        list.loaded.value = 40
        waitForIdle()
        list.end.value = ListEnd.AUTO
        waitForIdle()
        assertEquals(landed, state.firstVisibleItemIndex)
        onNodeWithText("Item $landed").assertExists()
    }

    @Test fun noSlotsWhenNoMorePages() = runComposeUiTest(400, 800) {
        val list = FakePaged(20, more = false).also { it.end.value = ListEnd.NONE }
        setContent {
            TestHost(testGraph()) {
                MediaGrid(layout, rememberLazyGridState()) {
                    items(20, key = { "i/$it" }) { Text("Item $it", Modifier.height(80.dp)) }
                    pagedTail(list, false, ListEnd.NONE, 20, layout)
                }
            }
        }
        waitForIdle()
        assertTrue(onAllNodesWithTag("slot").fetchSemanticsNodes().isEmpty())
    }

    @Test fun aFooterThatStaysInViewPullsEachPageOrOneAndThenAsks() {
        for (once in listOf(false, true)) {
            runComposeUiTest(400, 800) {
                val list = FakePaged(20)
                setContent { TestHost(testGraph()) { PagedFooter(list, once = once) } }
                waitForIdle()
                assertEquals(1, list.nearEnds)

                // why: a page that lands ends the loading and offers the next one, with the footer still in view
                list.end.value = ListEnd.NONE
                waitForIdle()
                list.loaded.value = 40
                list.end.value = ListEnd.AUTO
                waitForIdle()

                assertEquals(if (once) 1 else 2, list.nearEnds)
                assertEquals(if (once) 1 else 0, onAllNodesWithText("Load more").fetchSemanticsNodes().size)
            }
        }
    }

    @Test fun slotCountsAreWholeRowsOfAViewport() {
        assertEquals(12, trailingSlotCount(GridLayout(FeedDensity.LIST, 400.dp, multiColumnList = false)))
        val grid = GridLayout(FeedDensity.AUTO, 1200.dp)
        assertEquals(grid.columns * 6, trailingSlotCount(grid))
    }

    @Test fun slotsAreKeyedByPosition() = assertEquals("slot/7", slotKey(7))

    @Test fun slotsShowOnlyWhileMoreExistAndNoButtonIsWaiting() {
        for (end in ListEnd.entries) {
            assertEquals(end == ListEnd.NONE || end == ListEnd.AUTO, showsSlots(true, end))
            assertEquals(false, showsSlots(false, end))
        }
    }
}
