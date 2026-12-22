package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.settings_search_none
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_palette
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_shorts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_per_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_pause_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_integrations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_screen_layouts
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** Settings' search as Material's search bar: a full-screen view on a compact window, a docked dropdown from medium. */
@OptIn(ExperimentalTestApi::class)
class SettingsSearchScreenTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.search(wide: Boolean, query: String = "SHORTS", onSection: (SettingsSection?) -> Unit = {}) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = wide)) { SettingsScreen(null, onSection, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput(query)
    }

    private fun ComposeUiTest.closeShowing() = onAllNodesWithContentDescription(s(CoreRes.string.search_close)).fetchSemanticsNodes().isNotEmpty()

    private val shortsLabel get() = "${s(CoreRes.string.distractions_shorts)} — ${s(CoreRes.string.settings_cat_content)} › ${s(CoreRes.string.settings_section_hide)}"

    @Test fun onACompactWindowSearchOpensFullScreenListsMatchesWithTheirPlaceAndBackClosesIt() = runComposeUiTest {
        search(wide = false)
        assertEquals(true, closeShowing())
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shortsLabel).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithContentDescription(s(CoreRes.string.search_close)).onLast().performClick()
        waitForIdle()
        assertEquals(false, closeShowing())
        onAllNodesWithText(shortsLabel).assertCountEquals(0)
    }

    @Test fun fromMediumSearchIsADockedDropdownWithNoFullScreenBackArrow() = runComposeUiTest {
        search(wide = true)
        assertEquals(false, closeShowing())
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shortsLabel).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun escapeClosesTheViewAndDropsTheQuery() = runComposeUiTest {
        search(wide = true)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shortsLabel).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onAllNodesWithText(shortsLabel).assertCountEquals(0)
    }

    @Test fun pickingAResultOpensItsSectionAndClearsTheSearch() = runComposeUiTest {
        var opened: SettingsSection? = null
        search(wide = true) { opened = it }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shortsLabel).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(shortsLabel).performClick()
        assertEquals(SettingsSection.DISTRACTIONS, opened)
        waitForIdle()
        onAllNodesWithText(shortsLabel).assertCountEquals(0)
    }

    @Test fun aQueryWithNoMatchSaysSo() = runComposeUiTest {
        search(wide = false, query = "zzzz")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s(SettingsRes.string.settings_search_none).replace("%1\$s", "zzzz")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.pickResult(query: String, category: String): SettingsSection? {
        var opened: SettingsSection? = null
        search(wide = true, query = query) { opened = it }
        val result = hasText(query, substring = true) and hasText("— $category", substring = true)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(result).onFirst().performClick()
        return opened
    }

    @Test fun aTrackerAccountOpensInIntegrations() = runComposeUiTest {
        assertEquals(SettingsSection.TRACKERS, pickResult("AniList", s(CoreRes.string.settings_cat_integrations)))
    }

    @Test fun aDeArrowRowOpensItsPageInIntegrations() = runComposeUiTest {
        assertEquals(SettingsSection.DEARROW, pickResult("DeArrow", s(CoreRes.string.settings_cat_integrations)))
    }

    @Test fun aWireGuardRowOpensTheWireGuardPageInNetwork() = runComposeUiTest {
        assertEquals(SettingsSection.WIREGUARD, pickResult(s(CoreRes.string.net_tunnel_rotate_start), s(CoreRes.string.net_section)))
    }

    /** Searches Settings for the row [title] on the page that shows and picks it. */
    private fun ComposeUiTest.pickRow(title: String) {
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput(title)
        val result = hasText(title, substring = true) and hasText("— ", substring = true)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(result).onFirst().performClick()
        waitForIdle()
    }

    @Test fun aHitOnTheCategorysOwnRowClosesThePageOverIt() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(SettingsSection.THEME)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.settings_section_screen_layouts)).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("layout-row-FEED").assertExists()
        pickRow(s(CoreRes.string.appearance_palette))
        onNodeWithTag("layout-row-FEED").assertDoesNotExist()
        onNodeWithTag("theme-palette").assertExists()
    }

    // why: a page that is no section of its own leaves the section as it was, and so does a hit in that section, so only the hit itself can close the page; the window holds the whole category, as scrolling to its last section would hide the search bar
    @Test fun aHitInTheSectionThatShowsClosesThePageOpenedFromIt() = runComposeUiTest(1300, 2400) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(SettingsSection.HISTORY, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.history_per_source)).performClick()
        waitForIdle()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertExists()
        pickRow(s(CoreRes.string.playback_pause_history))
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.playback_pause_history)).assertExists()
    }
}
