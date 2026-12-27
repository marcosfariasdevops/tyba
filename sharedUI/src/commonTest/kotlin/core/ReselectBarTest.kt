package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Selecting the open place again takes its list to the top, where the bar that scrolled away or shrank with the list has to be whole too. */
@OptIn(ExperimentalTestApi::class)
class ReselectBarTest : UiTest() {
    private fun returns(kind: BarKind) = runComposeUiTest(700, 900) {
        val shell = testShell(stack = NavState().apply { switchTo(LibraryRoute) })
        setContent {
            TestHost(testGraph(), shell = shell) {
                val scroll = rememberBarScroll(kind, LibraryRoute)
                val state = rememberLazyListState()
                ScrollToTopOnReselect(LibraryRoute, state)
                Column(Modifier.fillMaxSize()) {
                    AppBar("Shelf", search = if (kind == BarKind.Search) rememberBarSearch().spec("Search the shelf") else null, scroll = scroll, flexible = kind == BarKind.Medium)
                    LazyColumn(Modifier.fillMaxSize().barScroll(scroll).testTag("list"), state) { items(200) { Text("item $it") } }
                }
            }
        }
        val top = { onNodeWithTag("list").fetchSemanticsNode().boundsInRoot.top }
        val whole = top()
        onNodeWithTag("list").performTouchInput { swipeUp() }
        waitForIdle()
        assertTrue(top() < whole, "the $kind bar did not scroll away")
        shell.nav.select(Destination.Library)
        waitForIdle()
        onNodeWithText("item 0").assertIsDisplayed()
        assertEquals(whole, top(), "the $kind bar is not whole again")
    }

    @Test fun aSmallBarReturnsWhenItsPlaceIsSelectedAgain() = returns(BarKind.Small)

    @Test fun aSearchBarReturnsWhenItsPlaceIsSelectedAgain() = returns(BarKind.Search)

    @Test fun aFlexibleBarGrowsBackWhenItsPlaceIsSelectedAgain() = returns(BarKind.Medium)
}
