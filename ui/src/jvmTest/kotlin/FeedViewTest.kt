package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.FeedViewPanePref
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FeedViewTest {
    private fun androidx.compose.ui.test.ComposeUiTest.tabsWork() {
        FeedViewTab.entries.forEach { onNodeWithTag("feed-view-tab-${it.name}").assertExists() }
        onNodeWithTag("feed-hide-watched", useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-view-tab-LAYOUT").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-body-LAYOUT", useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-view-tab-ACTIONS").performClick()
        waitForIdle()
        onNodeWithTag("feed-refresh-all").assertExists()
    }

    @Test fun onAOnePaneWindowViewOpensABottomSheetThatCloses() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell()) { FeedScreen(library, onOpenSubscriptions = {}) } }
        waitForIdle()
        onNodeWithTag("feed-view-pane").assertDoesNotExist()
        onNodeWithTag("feed-view").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-sheet-handle", useUnmergedTree = true).assertExists()
        tabsWork()
        onNodeWithTag("feed-view-close").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-pane").assertDoesNotExist()
    }

    @Test fun onATwoPaneWindowViewIsASidePaneThatStaysClosed() = runDesktopComposeUiTest(1300, 900) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { FeedScreen(library, onOpenSubscriptions = {}) } }
        waitForIdle()
        onNodeWithTag("feed-main-pane").assertExists()
        onNodeWithTag("feed-view-pane").assertExists()
        onNodeWithTag("feed-view-sheet-handle", useUnmergedTree = true).assertDoesNotExist()
        tabsWork()
        onNodeWithTag("feed-view-close").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-pane").assertDoesNotExist()
        assertFalse(runBlocking { library.pref(FeedViewPanePref).first() })
        onNodeWithTag("feed-view").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-pane").assertExists()
        assertTrue(runBlocking { library.pref(FeedViewPanePref).first() })
    }

    @Test fun railLayoutComposesWithItsCard() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(UiLayoutPref, UiLayout.TABLET) }
        setContent { App(library, testPlayerUi(library)) }
        waitForIdle()
        check(onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty()) { "no rail" }
        check(onAllNodesWithText("Feed").fetchSemanticsNodes().isNotEmpty()) { "no feed" }
    }
}
