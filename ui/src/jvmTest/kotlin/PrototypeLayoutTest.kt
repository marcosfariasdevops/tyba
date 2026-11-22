package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeChromePref
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeFeedViewPref
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeVariant
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

// TODO(#103): removed with the prototypes
@OptIn(ExperimentalTestApi::class)
class PrototypeLayoutTest {
    private val tabs = FeedViewTab.entries.map { "feed-view-tab-${it.name}" }

    private fun feedView(variant: PrototypeVariant, rail: Boolean) = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(PrototypeFeedViewPref, variant) }
        setContent { TestHost(library, shell = testShell(rail = rail)) { FeedScreen(library, onOpenSubscriptions = {}) } }
        waitForIdle()
        onNodeWithTag("feed-view").performClick()
        waitForIdle()
        tabs.forEach { onNodeWithTag(it).assertExists() }
        onNodeWithTag("feed-view-tab-LAYOUT").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-body-LAYOUT", useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-view-tab-ACTIONS").performClick()
        waitForIdle()
        onNodeWithTag("feed-view-refresh-all").assertExists()
    }

    @Test fun offKeepsTodaysBar() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { FeedScreen(library, onOpenSubscriptions = {}) } }
        waitForIdle()
        onAllNodesWithTagCount("feed-view", 0)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.onAllNodesWithTagCount(tag: String, n: Int) =
        check(onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size == n) { "expected $n of $tag" }

    @Test fun feedViewAOnPhone() = feedView(PrototypeVariant.A, rail = false)
    @Test fun feedViewAOnTablet() = feedView(PrototypeVariant.A, rail = true)
    @Test fun feedViewB() = feedView(PrototypeVariant.B, rail = true)
    @Test fun feedViewC() = feedView(PrototypeVariant.C, rail = false)
    @Test fun feedViewD() = feedView(PrototypeVariant.D, rail = false)

    private fun chrome(variant: PrototypeVariant) = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(UiLayoutPref, UiLayout.TABLET); library.set(PrototypeChromePref, variant) }
        setContent { App(library, testPlayerUi(library)) }
        waitForIdle()
        // why: the rail's destinations and the feed's bar both draw in every variant
        check(onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty()) { "no rail" }
        check(onAllNodesWithText("Feed").fetchSemanticsNodes().isNotEmpty()) { "no feed" }
    }

    @Test fun chromeOff() = chrome(PrototypeVariant.OFF)
    @Test fun chromeA() = chrome(PrototypeVariant.A)
    @Test fun chromeB() = chrome(PrototypeVariant.B)
    @Test fun chromeC() = chrome(PrototypeVariant.C)
    @Test fun chromeD() = chrome(PrototypeVariant.D)
}
