package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FeedViewTest {
    private fun feedView(rail: Boolean) = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(rail = rail)) { FeedScreen(library, onOpenSubscriptions = {}) } }
        waitForIdle()
        onNodeWithTag("feed-view").performClick()
        waitForIdle()
        FeedViewTab.entries.forEach { onNodeWithTag("feed-view-tab-${it.name}").assertExists() }
        onNodeWithTag("feed-hide-watched", useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-view-tab-LAYOUT").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-body-LAYOUT", useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-view-tab-ACTIONS").performClick()
        waitForIdle()
        onNodeWithTag("feed-refresh-all").assertExists()
    }

    @Test fun viewButtonOpensThreeTabsOnPhone() = feedView(rail = false)
    @Test fun viewButtonOpensThreeTabsOnRail() = feedView(rail = true)

    @Test fun railLayoutComposesWithItsCard() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(UiLayoutPref, UiLayout.TABLET) }
        setContent { App(library, testPlayerUi(library)) }
        waitForIdle()
        check(onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty()) { "no rail" }
        check(onAllNodesWithText("Feed").fetchSemanticsNodes().isNotEmpty()) { "no feed" }
    }
}
