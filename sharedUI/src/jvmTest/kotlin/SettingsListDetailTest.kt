package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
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
        setContent { TestHost(library, shell = testShell()) { SettingsScreen(section, { section = it }, null, lock = null, onJoinWatch = {}) } }
        waitForIdle()
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertDoesNotExist()
        onNodeWithText(s(Res.string.settings_cat_content)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.RATING, section)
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
        setContent { TestHost(library, shell = testShell()) { SettingsScreen(SettingsSection.THEME, {}, null, lock = null, onJoinWatch = {}) } }
        waitForIdle()
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-list-pane").assertDoesNotExist()
    }

    @Test fun onATwoPaneWindowTheListAndTheFirstPageShowTogether() = runDesktopComposeUiTest(1300, 900) {
        val library = testLibrary()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { SettingsScreen(section, { section = it }, null, lock = null, onJoinWatch = {}) } }
        waitForIdle()
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertExists()
        onNodeWithTag("settings-pane-handle", useUnmergedTree = true).assertExists()
        onNodeWithText(s(Res.string.settings_cat_content)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.RATING, section)
        onNodeWithTag("settings-list-pane").assertExists()
        onNodeWithTag("settings-detail-pane").assertExists()
    }

    @Test fun theOverviewListsTheTenCategoriesWithoutHeaders() = runDesktopComposeUiTest(400, 1600) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell()) { SettingsScreen(null, {}, null, lock = null, onJoinWatch = {}) } }
        waitForIdle()
        SettingsCategory.entries.forEach { onNodeWithText(s(it.title)).assertExists() }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(0)
    }
}
