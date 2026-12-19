package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsListDetailTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test fun onAOnePaneWindowAPickOpensThePageAndBackReturnsToTheList() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = testShell()) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.settings_cat_content)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.RATING, section)
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-list-pane").assertDoesNotExist()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        waitForIdle()
        assertEquals(null, section)
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertDoesNotExist()
    }

    @Test fun onAOnePaneWindowAnOpenedSectionLandsOnItsPage() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell()) { SettingsScreen(SettingsSection.THEME, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-list-pane").assertDoesNotExist()
    }

    @Test fun onATwoPaneWindowTheListAndTheFirstPageShowTogether() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-pane-handle", useUnmergedTree = true).assertExists()
        onNodeWithText(s(CoreRes.string.settings_cat_content)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.RATING, section)
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertExists()
    }

    @Test fun theOverviewListsTheTenCategoriesWithoutHeaders() = runComposeUiTest(400, 1600) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell()) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        SettingsCategory.entries.forEach { onNodeWithText(s(it.title)).assertExists() }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(0)
    }
}
