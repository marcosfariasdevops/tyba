package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsListDetailTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test fun onAOnePaneWindowAPickOpensThePageAndBackReturnsToTheList() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(library, shell = testShell()) { SettingsScreen(library, section, { section = it }, null) } }
        waitForIdle()
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertDoesNotExist()
        onNodeWithText(s(Res.string.distractions_title)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.DISTRACTIONS, section)
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-list-pane").assertDoesNotExist()
        onNodeWithContentDescription(s(Res.string.nav_back)).performClick()
        waitForIdle()
        assertEquals(null, section)
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertDoesNotExist()
    }

    @Test fun onAOnePaneWindowAnOpenedSectionLandsOnItsPage() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell()) { SettingsScreen(library, SettingsSection.THEME, {}, null) } }
        waitForIdle()
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-list-pane").assertDoesNotExist()
    }

    @Test fun onATwoPaneWindowTheListAndTheFirstPageShowTogether() = runDesktopComposeUiTest(1300, 900) {
        val library = testLibrary()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { SettingsScreen(library, section, { section = it }, null) } }
        waitForIdle()
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-pane-handle", useUnmergedTree = true).assertExists()
        onNodeWithText(s(Res.string.distractions_title)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.DISTRACTIONS, section)
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertExists()
    }

    @Test fun theOverviewGroupsTheCategoriesUnderTheirHeaders() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell()) { SettingsScreen(library, null, {}, null) } }
        waitForIdle()
        listOf("Watching", "Reading", "Library", "Third-party integrations", "Devices", "App", "Trackers", "YouTube extras").forEach { text ->
            onAllNodesWithText(text).onFirst().assertExists()
        }
    }
}
