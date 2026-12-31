package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_help
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HelpButtonTest : UiTest() {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun ComposeUiTest.devices(desktop: Boolean) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = desktop), desktop = desktop) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
    }

    @Test fun theSyncSectionsHelpOpensARichTooltipOnTheDesktop() = runComposeUiTest {
        devices(desktop = true)
        val label = str(CoreRes.string.help_for, str(CoreRes.string.devices_section_data))
        onNodeWithTag("help-text").assertDoesNotExist()
        onNodeWithContentDescription(label).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText(str(CoreRes.string.devices_section_data)).assertCountEquals(2)
        val help = str(CoreRes.string.sync_help)
        assertTrue("\n\n" in help)
        onNodeWithText(help).assertExists()
    }

    @Test fun theSyncSectionsHelpOpensASheetWithItsTitleElsewhere() = runComposeUiTest {
        devices(desktop = false)
        onNodeWithContentDescription(str(CoreRes.string.help_for, str(CoreRes.string.devices_section_data))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(str(CoreRes.string.sync_help)).assertExists()
        onAllNodesWithText(str(CoreRes.string.devices_section_data)).assertCountEquals(2)
    }

    @Test fun theSyncNoteIsNoLongerUnderTheChips() = runComposeUiTest {
        devices(desktop = true)
        onAllNodesWithText(str(CoreRes.string.sync_help)).assertCountEquals(0)
    }

    private fun ComposeUiTest.bare(desktop: Boolean, learn: Boolean, opened: IntArray) {
        setContent {
            TestHost(testGraph(), shell = testShell(expanded = desktop), desktop = desktop) {
                HelpButton("Title", "Body", learnMore = if (learn) ({ opened[0]++ }) else null)
            }
        }
        onNodeWithContentDescription(str(CoreRes.string.help_for, "Title")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.learnMoreCloses(desktop: Boolean) {
        val opened = intArrayOf(0)
        bare(desktop, true, opened)
        onNodeWithTag("help-learn-more").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isEmpty() }
        assertEquals(1, opened[0])
    }

    @Test fun learnMoreOpensThePageAndClosesTheTooltip() = runComposeUiTest { learnMoreCloses(desktop = true) }

    @Test fun learnMoreOpensThePageAndClosesTheSheet() = runComposeUiTest { learnMoreCloses(desktop = false) }

    private fun ComposeUiTest.learnMoreShowsDetails(desktop: Boolean) {
        setContent { TestHost(testGraph(), shell = testShell(expanded = desktop), desktop = desktop) { HelpButton("Title", "Short", details = "The long explanation") } }
        onNodeWithContentDescription(str(CoreRes.string.help_for, "Title")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("help-learn-more").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-details").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("The long explanation").assertExists()
        onNodeWithTag("help-details-close").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-details").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun learnMoreShowsTheLongTextFromTheTooltip() = runComposeUiTest { learnMoreShowsDetails(desktop = true) }

    @Test fun learnMoreShowsTheLongTextFromTheSheet() = runComposeUiTest { learnMoreShowsDetails(desktop = false) }

    @Test fun noLearnMoreActionWithoutTheCallback() = runComposeUiTest {
        bare(desktop = true, learn = false, opened = intArrayOf(0))
        onNodeWithTag("help-learn-more").assertDoesNotExist()
    }

    @Test fun noLearnMoreActionInTheSheetWithoutTheCallback() = runComposeUiTest {
        bare(desktop = false, learn = false, opened = intArrayOf(0))
        onNodeWithTag("help-learn-more").assertDoesNotExist()
    }
}
