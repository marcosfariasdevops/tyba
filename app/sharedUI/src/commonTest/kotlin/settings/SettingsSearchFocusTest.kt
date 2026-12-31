package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Settings' search takes focus (and so the keyboard) only on a tap, never when the screen appears. */
@OptIn(ExperimentalTestApi::class)
class SettingsSearchFocusTest : UiTest() {
    private var focus: androidx.compose.ui.focus.FocusManager? = null

    @Composable private fun Probe() {
        focus = LocalFocusManager.current
    }

    private fun ComposeUiTest.open(wide: Boolean) {
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(expanded = wide)) {
                SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
                Probe()
            }
        }
        waitForIdle()
    }

    /** What Android does when the screen appears: hand focus to the first focusable node. */
    private fun ComposeUiTest.platformFirstFocus() {
        runOnIdle { focus!!.moveFocus(FocusDirection.Next) }
        waitForIdle()
    }

    private fun ComposeUiTest.searchFocused() = onAllNodesWithTag("settings-search").fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.Focused) == true }

    private fun ComposeUiTest.closeShowing() = onAllNodesWithContentDescription(runBlocking { getString(CoreRes.string.search_close) }).fetchSemanticsNodes().isNotEmpty()

    @Test fun openingSettingsDoesNotFocusTheSearchField() = runComposeUiTest {
        open(wide = false)
        platformFirstFocus()
        assertEquals(false, searchFocused())
    }

    @Test fun openingSettingsOnTwoPanesDoesNotFocusTheSearchField() = runComposeUiTest {
        open(wide = true)
        platformFirstFocus()
        assertEquals(false, searchFocused())
    }

    @Test fun tappingTheSearchFieldFocusesIt() = runComposeUiTest {
        open(wide = false)
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        assertTrue(searchFocused())
        assertTrue(closeShowing())
    }

    @Test fun searchStillWorksAfterClosingIt() = runComposeUiTest {
        open(wide = false)
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput("SHORTS")
        onAllNodesWithContentDescription(runBlocking { getString(CoreRes.string.search_close) }).onLast().performClick()
        waitForIdle()
        platformFirstFocus()
        assertEquals(false, searchFocused())
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        assertTrue(searchFocused())
    }
}
