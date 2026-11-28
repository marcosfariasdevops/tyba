package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagedList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class FakePaged(loaded: Int, more: Boolean = true) : PagedList {
    override val end = MutableStateFlow(ListEnd.AUTO)
    override val loaded = MutableStateFlow(loaded)
    override val more = MutableStateFlow(more)
    var nearEnds = 0
    override fun nearEnd() {
        nearEnds++
    }
    override fun loadMore() {}
}

@OptIn(ExperimentalTestApi::class)
class PagedTailTest {
    private val layout = GridLayout(FeedDensity.LIST, 400.dp)

    @Test fun aFlingPastTheLoadedItemsStaysWhereItLandsWhenAPageArrives() = runDesktopComposeUiTest(400, 800) {
        val list = FakePaged(20)
        val state = LazyGridState()
        setContent {
            TestHost(testLibrary()) {
                val loaded by list.loaded.collectAsState()
                val end by list.end.collectAsState()
                val more by list.more.collectAsState()
                MediaGrid(layout, state) {
                    items(loaded, key = { "i/$it" }) { Text("Item $it", Modifier.height(80.dp)) }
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

    @Test fun noSlotsWhenNoMorePages() = runDesktopComposeUiTest(400, 800) {
        val list = FakePaged(20, more = false).also { it.end.value = ListEnd.NONE }
        setContent {
            TestHost(testLibrary()) {
                MediaGrid(layout, rememberLazyGridState()) {
                    items(20, key = { "i/$it" }) { Text("Item $it", Modifier.height(80.dp)) }
                    pagedTail(list, false, ListEnd.NONE, 20, layout)
                }
            }
        }
        waitForIdle()
        assertTrue(onAllNodesWithTag("slot").fetchSemanticsNodes().isEmpty())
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
