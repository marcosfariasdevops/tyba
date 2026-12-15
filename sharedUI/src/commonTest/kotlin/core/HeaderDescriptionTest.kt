package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test

/** #159: a header's description starts open in the side pane, clamped elsewhere, and offers a toggle only when it is long. */
@OptIn(ExperimentalTestApi::class)
class HeaderDescriptionTest : UiTest() {
    private val long = (1..12).joinToString("\n") { "Line $it of a long description." }

    private fun ComposeUiTest.show(text: String, startExpanded: Boolean) {
        val graph = testGraph(testDatabase())
        setContent {
            TestHost(graph, shell = testShell()) {
                HeaderDescription(text, LinkContext("rss"), remember { testLinkEvents(graph) }, remember { testItemActions(graph).menuEvents() }, {}, startExpanded)
            }
        }
    }

    @Test fun inTheSidePaneItStartsOpenWithShowLess() = runComposeUiTest(600, 900) {
        show(long, startExpanded = true)
        onNodeWithText("Show less").assertExists()
        onNodeWithText("Line 12", substring = true).assertExists()
        onNodeWithText("Show less").performClick()
        onNodeWithText("Show more").assertExists()
    }

    @Test fun aboveTheGridItStartsClampedWithShowMore() = runComposeUiTest(600, 900) {
        show(long, startExpanded = false)
        onNodeWithText("Show more").assertExists()
        onNodeWithText("Show less").assertDoesNotExist()
    }

    @Test fun aShortDescriptionHasNoToggleEvenWhenOpen() = runComposeUiTest(600, 900) {
        show("Short.", startExpanded = true)
        onNodeWithText("Short.").assertExists()
        onNodeWithText("Show less").assertDoesNotExist()
        onNodeWithText("Show more").assertDoesNotExist()
    }
}
