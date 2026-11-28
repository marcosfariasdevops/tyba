package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlin.test.Test

/** #159: a header's description starts open in the side pane, clamped elsewhere, and offers a toggle only when it is long. */
@OptIn(ExperimentalTestApi::class)
class HeaderDescriptionTest {
    private val long = (1..12).joinToString("\n") { "Line $it of a long description." }

    @Test fun inTheSidePaneItStartsOpenWithShowLess() = runDesktopComposeUiTest(600, 900) {
        setContent { TestHost(testLibrary(testDatabase()), shell = testShell()) { HeaderDescription(long, LinkContext("rss"), startExpanded = true) } }
        onNodeWithText("Show less").assertExists()
        onNodeWithText("Line 12", substring = true).assertExists()
        onNodeWithText("Show less").performClick()
        onNodeWithText("Show more").assertExists()
    }

    @Test fun aboveTheGridItStartsClampedWithShowMore() = runDesktopComposeUiTest(600, 900) {
        setContent { TestHost(testLibrary(testDatabase()), shell = testShell()) { HeaderDescription(long, LinkContext("rss"), startExpanded = false) } }
        onNodeWithText("Show more").assertExists()
        onNodeWithText("Show less").assertDoesNotExist()
    }

    @Test fun aShortDescriptionHasNoToggleEvenWhenOpen() = runDesktopComposeUiTest(600, 900) {
        setContent { TestHost(testLibrary(testDatabase()), shell = testShell()) { HeaderDescription("Short.", LinkContext("rss"), startExpanded = true) } }
        onNodeWithText("Short.").assertExists()
        onNodeWithText("Show less").assertDoesNotExist()
        onNodeWithText("Show more").assertDoesNotExist()
    }
}
