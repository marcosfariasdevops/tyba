package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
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
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.settings_search_depends
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.settings_search_none
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_changelog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_license
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_palette
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_keep
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_shorts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_manual_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_recent_window
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_per_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_about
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

    // why: a result's row is one node, with its title and its place each a text of it
    private val shorts get() = hasText(s(CoreRes.string.distractions_shorts)) and hasText("${s(CoreRes.string.settings_cat_content)} › ${s(CoreRes.string.settings_section_hide)}")

    @Test fun onACompactWindowSearchOpensFullScreenListsMatchesWithTheirPlaceAndBackClosesIt() = runComposeUiTest {
        search(wide = false)
        assertEquals(true, closeShowing())
        waitUntil(timeoutMillis = 5_000) { onAllNodes(shorts).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithContentDescription(s(CoreRes.string.search_close)).onLast().performClick()
        waitForIdle()
        assertEquals(false, closeShowing())
        onAllNodes(shorts).assertCountEquals(0)
    }

    @Test fun fromMediumSearchIsADockedDropdownWithNoFullScreenBackArrow() = runComposeUiTest {
        search(wide = true)
        assertEquals(false, closeShowing())
        waitUntil(timeoutMillis = 5_000) { onAllNodes(shorts).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun escapeClosesTheViewAndDropsTheQuery() = runComposeUiTest {
        search(wide = true)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(shorts).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onAllNodes(shorts).assertCountEquals(0)
    }

    @Test fun pickingAResultOpensItsSectionAndClearsTheSearch() = runComposeUiTest {
        var opened: SettingsSection? = null
        search(wide = true) { opened = it }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(shorts).fetchSemanticsNodes().isNotEmpty() }
        onNode(shorts).performClick()
        assertEquals(SettingsSection.DISTRACTIONS, opened)
        waitForIdle()
        onAllNodes(shorts).assertCountEquals(0)
    }

    @Test fun aQueryWithNoMatchSaysSo() = runComposeUiTest {
        search(wide = false, query = "zzzz")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s(SettingsRes.string.settings_search_none).replace("%1\$s", "zzzz")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aQueryOfSpacesIsNoSearchWithoutResults() = runComposeUiTest {
        search(wide = false, query = "  ")
        waitForIdle()
        onAllNodesWithText(s(SettingsRes.string.settings_search_none).substringBefore("%"), substring = true).assertCountEquals(0)
    }

    @Test fun aResultSaysWhichSettingItsRowDependsOn() = runComposeUiTest {
        search(wide = true, query = s(CoreRes.string.data_auto_keep))
        val depends = s(SettingsRes.string.settings_search_depends).replace("%1\$s", s(CoreRes.string.data_auto))
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(s(CoreRes.string.data_auto_keep)) and hasText(depends)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aStoredValueIsNotFound() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(DohUrlPref, "https://resolver.example/hush") }
        setContent { TestHost(graph, shell = testShell()) { SettingsScreen(null, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput("hush")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s(SettingsRes.string.settings_search_none).replace("%1\$s", "hush")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.pickResult(query: String, category: String): SettingsSection? {
        var opened: SettingsSection? = null
        search(wide = true, query = query) { opened = it }
        val result = hasText(query, substring = true) and hasText("$category › ", substring = true)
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
    private fun ComposeUiTest.pickRow(title: String, result: SemanticsMatcher = hasText(title, substring = true) and hasText(" › ", substring = true)) {
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performTextInput(title)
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

    // why: a page that is no section of its own leaves the section as it was, and so does a hit in that section, so only the hit itself can close the page; the section is the category's first, as landing on another's header scrolls the search bar away
    @Test fun aHitInTheSectionThatShowsClosesThePageOpenedFromIt() = runComposeUiTest(1300, 2400) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(SettingsSection.FEED, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.history_per_source)).performClick()
        waitForIdle()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertExists()
        pickRow(s(CoreRes.string.feed_recent_window))
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.feed_recent_window)).assertExists()
    }

    @Test fun aHitClosesWhatsNewOverTheRowsOfAbout() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell) { SettingsScreen(SettingsSection.ABOUT, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText(s(CoreRes.string.about_changelog)).performClick()
        waitForIdle()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertExists()
        // why: a category with one section has no section to name, so the place of its results is the category alone
        pickRow(s(CoreRes.string.about_license), hasText(s(CoreRes.string.about_license)) and hasText(s(CoreRes.string.settings_cat_about)))
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.about_license)).assertExists()
    }

    private var section by mutableStateOf<SettingsSection?>(null)
    private var systemBack: () -> Unit = {}

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        content()
    }

    private fun ComposeUiTest.openSettings(wide: Boolean) {
        val graph = testGraph()
        val shell = if (wide) testShell(rail = true, large = true) else testShell()
        setContent { TestHost(graph, shell = shell) { SystemBack { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } } }
        waitForIdle()
    }

    private fun ComposeUiTest.back() {
        runOnIdle { systemBack() }
        waitForIdle()
    }

    private fun ComposeUiTest.results(title: String) = onAllNodes(hasText(title, substring = true) and hasText(" › ", substring = true)).fetchSemanticsNodes().size

    private fun ComposeUiTest.awaitResults(title: String) = waitUntil(timeoutMillis = 5_000) { results(title) > 0 }

    @Test fun backFromAHitBringsTheResultsBackAndASecondBackClearsThem() = runComposeUiTest(400, 800) {
        val palette = s(CoreRes.string.appearance_palette)
        openSettings(wide = false)
        pickRow(palette)
        assertEquals(SettingsSection.THEME, section)
        assertEquals(0, results(palette))
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        awaitResults(palette)
        assertEquals(null, section)
        assertEquals(true, closeShowing())
        onAllNodesWithContentDescription(s(CoreRes.string.search_close)).onLast().performClick()
        waitForIdle()
        assertEquals(false, closeShowing())
        assertEquals(0, results(palette))
        onNodeWithTag("settings-list-pane").assertExists()
    }

    @Test fun backFromAHitOnAPageOfItsOwnBringsTheResultsBack() = runComposeUiTest(400, 800) {
        val rotate = s(CoreRes.string.net_tunnel_rotate_start)
        openSettings(wide = false)
        pickRow(rotate)
        assertEquals(SettingsSection.WIREGUARD, section)
        back()
        awaitResults(rotate)
        assertEquals(null, section)
    }

    @Test fun backFromAHitOnASourcesPageBringsTheResultsBack() = runComposeUiTest(400, 800) {
        val manual = s(CoreRes.string.ext_manual_title)
        openSettings(wide = false)
        pickRow(manual)
        assertEquals(SettingsSection.MANUAL_INSTALL, section)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(manual).fetchSemanticsNodes().isNotEmpty() }
        back()
        awaitResults(manual)
        assertEquals(null, section)
    }

    @Test fun onTwoPanesBackFromAHitOpensTheResultsOverThePage() = runComposeUiTest(1300, 900) {
        val palette = s(CoreRes.string.appearance_palette)
        openSettings(wide = true)
        pickRow(palette)
        back()
        awaitResults(palette)
        assertEquals(SettingsSection.THEME, section)
        onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(0, results(palette))
    }

    @Test fun backFromAPageOpenedAfterAHitClosesThePageAlone() = runComposeUiTest(1300, 2400) {
        val recent = s(CoreRes.string.feed_recent_window)
        openSettings(wide = true)
        pickRow(recent)
        onNodeWithText(s(CoreRes.string.history_per_source)).performClick()
        waitForIdle()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertExists()
        back()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertDoesNotExist()
        assertEquals(0, results(recent))
    }

    @Test fun backFromALinkReturnsToTheListAsBefore() = runComposeUiTest(400, 800) {
        val palette = s(CoreRes.string.appearance_palette)
        openSettings(wide = false)
        pickRow(palette)
        runOnIdle { section = SettingsSection.ABOUT }
        waitForIdle()
        back()
        assertEquals(null, section)
        assertEquals(false, closeShowing())
        assertEquals(0, results(palette))
    }

    /** Lands on the inline row of [setting], opens [page] from its tile and goes back to the category's page, not to the list or the results. */
    private fun ComposeUiTest.backFromATileOpenedAfterAHit(setting: Setting, page: SettingsSection) {
        val title = s(setting.title)
        pickRow(title)
        assertEquals(setting.section, section)
        onNodeWithText(s(checkNotNull(page.page?.hint))).performScrollTo().performClick()
        waitForIdle()
        assertEquals(page, section)
        back()
        assertEquals(page.category.sections.first(), section)
        assertEquals(0, results(title))
    }

    @Test fun backFromATileOpenedAfterAHitShowsTheCategorysPage() = runComposeUiTest(400, 800) {
        openSettings(wide = false)
        backFromATileOpenedAfterAHit(Setting.appearancePalette, SettingsSection.SCREEN_LAYOUTS)
    }

    // why: a category that is not the first, as two panes with no section show the first one
    @Test fun onTwoPanesBackFromATileOpenedAfterAHitShowsTheCategorysPage() = runComposeUiTest(1300, 900) {
        openSettings(wide = true)
        backFromATileOpenedAfterAHit(Setting.devicesRelay, SettingsSection.BACKUP)
    }

    @Test fun oneBackFromThePerSourcePageAHitOpenedBringsTheResultsBack() = runComposeUiTest(400, 800) {
        val record = s(Setting.historySourceRecord.title)
        openSettings(wide = false)
        pickRow(record)
        assertEquals(SettingsSection.HISTORY, section)
        back()
        awaitResults(record)
        assertEquals(null, section)
    }

    @Test fun backFromAHitBringsTheResultsBackAfterSettingsWasLeft() = runComposeUiTest(400, 800) {
        val palette = s(CoreRes.string.appearance_palette)
        val graph = testGraph()
        val shell = testShell()
        var shown by mutableStateOf(true)
        setContent {
            TestHost(graph, shell = shell) {
                SystemBack {
                    val holder = rememberSaveableStateHolder()
                    if (shown) holder.SaveableStateProvider("settings") { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
                }
            }
        }
        waitForIdle()
        pickRow(palette)
        shown = false
        waitForIdle()
        shown = true
        waitForIdle()
        back()
        awaitResults(palette)
        assertEquals(null, section)
    }
}
