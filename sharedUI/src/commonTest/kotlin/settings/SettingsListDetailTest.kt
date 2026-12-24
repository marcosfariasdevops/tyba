package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CategoryGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_rating
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_screen_layouts
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test fun backReturnsToThePlaceTheListWasLeftAt() = runComposeUiTest(400, 500) {
        val graph = testGraph()
        val shell = testShell()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onNodeWithText(s(CoreRes.string.settings_cat_about)).performScrollTo().performClick()
        waitForIdle()
        assertEquals(SettingsSection.ABOUT, section)
        section = null
        waitForIdle()
        onNodeWithText(s(CoreRes.string.settings_cat_about)).assertIsDisplayed()
    }

    @Test fun aResizeKeepsTheOpenPageAndItsPlace() = runComposeUiTest(1300, 600) {
        val graph = testGraph()
        val wide = testShell(rail = true, large = true)
        val narrow = testShell()
        var shell by mutableStateOf(wide)
        var section by mutableStateOf<SettingsSection?>(SettingsSection.THEME)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.settings_section_screen_layouts)).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("layout-row-SEARCH").performScrollTo().assertIsDisplayed()
        listOf(narrow, wide).forEach {
            shell = it
            waitForIdle()
            onNodeWithTag("layout-row-SEARCH").assertIsDisplayed()
        }
    }

    @Test fun aPageStartsAtItsTopAndBackReturnsToItsTile() = runComposeUiTest(400, 500) {
        val graph = testGraph()
        val shell = testShell()
        var section by mutableStateOf<SettingsSection?>(SettingsSection.THEME)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.settings_section_screen_layouts)).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("layout-row-FEED").assertIsDisplayed()
        assertEquals(SettingsSection.SCREEN_LAYOUTS, section)
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        waitForIdle()
        assertEquals(SettingsSection.THEME, section)
        onNodeWithText(s(CoreRes.string.settings_section_screen_layouts)).assertIsDisplayed()
    }

    @Test fun aLinkFromOnePageToAnotherStartsAtItsTop() = runComposeUiTest(1300, 500) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(SettingsSection.SCREEN_LAYOUTS)
        setContent { TestHost(graph, shell = shell, desktop = true) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("layout-row-SEARCH").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertIsNotDisplayed()
        section = SettingsSection.SHORTCUTS
        waitForIdle()
        onNodeWithTag("layout-row-SEARCH").assertDoesNotExist()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertIsDisplayed()
    }

    @Test fun privacyLinksToTheContentRating() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(SettingsSection.APP_LOCK)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.settings_section_rating)).performScrollTo().performClick()
        waitForIdle()
        assertEquals(SettingsSection.RATING, section)
    }

    @Test fun theDevicesCategoryOpensItsBackupAndImportPages() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(SettingsSection.THIS_DEVICE)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        listOf(SettingsSection.BACKUP to Setting.dataRestore, SettingsSection.TRANSFER to Setting.dataImport).forEach { (page, row) ->
            onNodeWithText(s(checkNotNull(page.page?.hint))).performScrollTo().performClick()
            waitForIdle()
            onNodeWithText(s(row.title)).assertExists()
            onNodeWithTag("this-device").assertDoesNotExist()
            onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
            waitForIdle()
            onNodeWithTag("this-device").assertExists()
        }
    }

    @Test fun theOverviewListsTheCategoriesAndWhatTheyHoldInTheirGroups() = runComposeUiTest(400, 1600) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell()) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        // why: no page is beside the list, so a category is a button that opens one, not the picked one of a set
        SettingsCategory.entries.forEach { onNode(hasText(s(it.title)) and hasText(s(it.hint)) and hasRole(Role.Button) and hasClickAction()).assertExists() }
        onAllNodes(isSelectable()).assertCountEquals(0)
        onAllNodes(isHeading()).assertCountEquals(CategoryGroup.entries.size)
        // why: the groups' names are for a screen reader alone
        CategoryGroup.entries.forEach { onNode(hasContentDescription(s(it.title)) and isHeading()).assertExists() }
    }

    @Test fun besideThePageTheOpenCategoryIsThePickedOneOfTheList() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        fun item(c: SettingsCategory) = onNode(hasText(s(c.title)) and hasRole(Role.RadioButton))
        item(SettingsCategory.APPEARANCE).assertIsSelected()
        item(SettingsCategory.READING).assertIsNotSelected().performClick()
        waitForIdle()
        assertEquals(SettingsSection.READER_READING, section)
        item(SettingsCategory.READING).assertIsSelected()
        item(SettingsCategory.APPEARANCE).assertIsNotSelected()
    }

    @Test fun whatACategoryHoldsShowsWhenThePointerRestsOnIt() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        val hint = s(SettingsCategory.NETWORK.hint)
        onNodeWithText(hint).assertDoesNotExist()
        onNodeWithText(s(SettingsCategory.NETWORK.title)).performMouseInput { moveTo(center) }
        waitUntil { onAllNodesWithText(hint).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun whatACategoryHoldsShowsToThePersonMovingByKeyboardAndNotWhenTheListOpens() = runComposeUiTest(1300, 1000) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        val keyboard = KeyboardMode()
        setContent {
            keyboard.Capture()
            TestHost(graph, shell = shell) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
        }
        runOnIdle { keyboard.use() }
        fun hint(c: SettingsCategory) = onAllNodesWithText(s(c.hint)).fetchSemanticsNodes()
        val first = onNode(hasText(s(SettingsCategory.APPEARANCE.title)) and hasRole(Role.RadioButton))
        first.requestFocus()
        first.assertIsFocused()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertTrue(hint(SettingsCategory.APPEARANCE).isEmpty())
        first.performKeyInput { pressKey(Key.Tab) }
        waitUntil { hint(SettingsCategory.PLAYBACK).isNotEmpty() }
    }

    @Test fun aLongPressShowsWhatTheFocusedCategoryHolds() = runComposeUiTest(1300, 1000) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        fun hint() = onAllNodesWithText(s(SettingsCategory.READING.hint)).fetchSemanticsNodes()
        val item = onNodeWithText(s(SettingsCategory.READING.title))
        item.requestFocus()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        assertTrue(hint().isEmpty())
        mainClock.autoAdvance = false
        item.performTouchInput { down(center) }
        mainClock.advanceTimeBy(1_000)
        assertTrue(hint().isNotEmpty())
        item.performTouchInput { up() }
        mainClock.autoAdvance = true
    }

    @Test fun aScreenReaderReadsWhatACategoryHoldsWithItsName() = runComposeUiTest(1300, 1000) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        listOf(SettingsCategory.APPEARANCE, SettingsCategory.NETWORK).forEach { onNodeWithContentDescription("${s(it.title)}, ${s(it.hint)}").assert(hasClickAction()) }
    }

    @Test fun theOpenCategoryLeavesTheNextOneFreeToClick() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        fun item(c: SettingsCategory) = onNode(hasText(s(c.title)) and hasRole(Role.RadioButton))
        item(SettingsCategory.PLAYBACK).performMouseInput { moveTo(center) }
        waitUntil { onAllNodesWithText(s(SettingsCategory.PLAYBACK.hint)).fetchSemanticsNodes().isNotEmpty() }
        item(SettingsCategory.PLAYBACK).performClick()
        waitUntil { onAllNodesWithText(s(SettingsCategory.PLAYBACK.hint)).fetchSemanticsNodes().isEmpty() }
        item(SettingsCategory.READING).performClick()
        waitForIdle()
        assertEquals(SettingsSection.READER_READING, section)
    }

    @Test fun besideTheListAPageTakesThePlaceOfItsCategorysTitle() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(SettingsSection.LAYOUT)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        val title = hasText(s(SettingsCategory.APPEARANCE.title)) and isHeading()
        onNode(title).assertExists()
        section = SettingsSection.SCREEN_LAYOUTS
        waitForIdle()
        onNode(title).assertDoesNotExist()
        onNode(hasText(s(SettingsSection.SCREEN_LAYOUTS.title)) and isHeading()).assertExists()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        waitForIdle()
        onNode(title).assertExists()
    }

    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)
}
