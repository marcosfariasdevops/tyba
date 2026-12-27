package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReaderChromeTest : UiTest() {
    @Test fun theBookmarkButtonAsksToToggleAndNamesWhatItDoes() = runComposeUiTest {
        var toggles = 0
        var marked by mutableStateOf(false)
        setContent { TestHost(testGraph()) { TopBar("Work", "Ch. 1", {}, bookmarked = marked, onBookmark = { toggles++ }) } }
        waitForIdle()
        onNodeWithTag("reader-bookmark").assertContentDescriptionEquals("Bookmark this page").assertIsOff()
        onNodeWithTag("reader-bookmark").performClick()
        assertEquals(1, toggles)
        marked = true
        waitForIdle()
        onNodeWithTag("reader-bookmark").assertContentDescriptionEquals("Remove the bookmark on this page").assertIsOn()
    }

    @Test fun theFullscreenButtonTogglesAndNamesTheNextState() = runComposeUiTest {
        var toggles = 0
        var on by mutableStateOf(false)
        setContent { TestHost(testGraph()) { TopBar("Work", "Ch. 1", {}, fullscreen = on, onFullscreen = { toggles++ }) } }
        waitForIdle()
        onNodeWithTag("reader-fullscreen").assertContentDescriptionEquals("Enter fullscreen")
        onNodeWithTag("reader-fullscreen").performClick()
        assertEquals(1, toggles)
        on = true
        waitForIdle()
        onNodeWithTag("reader-fullscreen").assertContentDescriptionEquals("Exit fullscreen")
    }

    @Test fun aBarWithoutThemHasNeitherButton() = runComposeUiTest {
        setContent { TestHost(testGraph()) { TopBar("Work", "Ch. 1", {}) } }
        waitForIdle()
        onNodeWithTag("reader-bookmark").assertDoesNotExist()
        onNodeWithTag("reader-fullscreen").assertDoesNotExist()
    }

    @Test fun thePageMenuOffersWhatThePlatformCanDoAndReportsThePick() = runComposeUiTest {
        val picked = mutableListOf<PageAction>()
        var dismissed = 0
        setContent {
            TestHost(testGraph()) {
                PageMenu(PageMenuTarget(3, Offset(10f, 10f)), listOf(PageAction.SAVE, PageAction.COPY), { picked += it }, { dismissed++ })
            }
        }
        waitForIdle()
        onNodeWithText("Save page").assertExists()
        onNodeWithText("Copy page").assertExists()
        onNodeWithText("Share page").assertDoesNotExist()
        onNodeWithTag("reader-page-copy").performClick()
        assertEquals(listOf(PageAction.COPY), picked)
        assertEquals(0, dismissed)
    }
}
