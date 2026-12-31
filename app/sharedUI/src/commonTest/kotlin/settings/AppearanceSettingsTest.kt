package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_light
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_palette_dynamic
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_palette_tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CoverColoursPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_palette
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_downloads
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_list
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_screen_layouts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppearanceSettingsTest : UiTest() {
    private fun ComposeUiTest.click(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()
    private fun ComposeUiTest.show(graph: TestGraph) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.SCREEN_LAYOUTS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test
    fun everyScreenHasARow() = runComposeUiTest {
        show(testGraph())
        LayoutScreen.entries.forEach { onNodeWithTag("layout-row-${it.name}").assertExists() }
    }

    @Test
    fun rowsAreTitledWithTheScreenNameNotThePrefKey() = runComposeUiTest {
        show(testGraph())
        onAllNodes(hasText("device.", substring = true), useUnmergedTree = true).assertCountEquals(0)
        listOf(CoreRes.string.appearance_screen_feed, CoreRes.string.appearance_screen_history, CoreRes.string.appearance_screen_downloads, CoreRes.string.appearance_screen_groups).forEach {
            val name = runBlocking { getString(it) }
            onNode(hasText(name) and hasAnyAncestor(hasTestTag("layout-row-${LayoutScreen.entries.first { s -> s.name.equals(it.key.removePrefix("appearance_screen_"), true) }.name}")), useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun theCoverColoursSwitchWritesTheSetting() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THEME, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("cover-colours").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("cover-colours")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { !graph.prefs.pref(CoverColoursPref).first() } }
    }

    @Test
    fun closeRowOnlyOnTheDesktopAndWritesTheSetting() = runComposeUiTest {
        val graph = testGraph()
        var desktop by androidx.compose.runtime.mutableStateOf(false)
        setContent { TestHost(graph, shell = testShell(expanded = true), desktop = desktop) { SettingsScreen(SettingsSection.LAYOUT, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("close-minimizes").assertDoesNotExist()
        desktop = true
        onNodeWithTag("close-minimizes").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("close-minimizes")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { graph.prefs.pref(CloseMinimizesPref).first() } }
    }

    @Test
    fun pickersWriteTheDensity() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        fun stored(s: LayoutScreen) = runBlocking { graph.prefs.density(s).first() }
        click("layout-mode-PLAYLISTS")
        click("layout-mode-PLAYLISTS-list")
        waitUntil { stored(LayoutScreen.PLAYLISTS) == FeedDensity.LIST }
        click("layout-columns-FEED")
        click("layout-columns-FEED-3")
        waitUntil { stored(LayoutScreen.FEED) == FeedDensity(list = false, columns = 3) }
        click("layout-columns-FEED")
        click("layout-columns-FEED-auto")
        waitUntil { stored(LayoutScreen.FEED) == FeedDensity.AUTO }
    }

    @Test
    fun channelShowsBrowseFallback() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(LayoutScreen.BROWSE.pref, FeedDensity.LIST) }
        show(graph)
        val list = runBlocking { getString(CoreRes.string.layout_list) }
        onNodeWithTag("layout-mode-CHANNEL").performScrollTo()
        onNode(hasText(list) and hasAnyAncestor(hasTestTag("layout-mode-CHANNEL")), useUnmergedTree = true).assertExists()
    }

    private fun ComposeUiTest.showTheme(graph: TestGraph) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THEME, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    private fun str(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.hasChild(tag: String, text: String) = onNode(hasText(text) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).assertExists()

    private fun stored(graph: TestGraph) = runBlocking { graph.prefs.pref(ThemeModePref).first() to graph.prefs.pref(HighContrastPref).first() }

    @Test
    fun theThemeStartsOnTheSystems() = runComposeUiTest {
        showTheme(testGraph())
        hasChild("theme-palette", str(SettingsRes.string.appearance_palette_dynamic))
        onNodeWithTag("theme-SYSTEM").assertIsSelected()
        listOf("theme-LIGHT", "theme-DARK", "theme-HIGH_CONTRAST").forEach { onNodeWithTag(it).assertIsNotSelected() }
    }

    @Test
    fun aPreviewIsNamedByItsThemeAndPicksIt() = runComposeUiTest {
        val graph = testGraph()
        showTheme(graph)
        onNodeWithTag("theme-LIGHT").assertTextEquals(str(SettingsRes.string.appearance_mode_light)).performClick()
        waitUntil { stored(graph) == ThemeMode.LIGHT to false }
        onNodeWithTag("theme-LIGHT").assertIsSelected()
        onNodeWithTag("theme-SYSTEM").assertIsNotSelected()
    }

    // why: high contrast is stored apart from the mode and overrides it, so picking it keeps the mode and picking a mode turns it off
    @Test
    fun highContrastTakesThePlaceOfTheModeUntilAnotherIsPicked() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(ThemeModePref, ThemeMode.LIGHT) }
        showTheme(graph)
        onNodeWithTag("theme-HIGH_CONTRAST").performClick()
        waitUntil { stored(graph) == ThemeMode.LIGHT to true }
        onNodeWithTag("theme-HIGH_CONTRAST").assertIsSelected()
        onNodeWithTag("theme-LIGHT").assertIsNotSelected()
        onNodeWithTag("theme-LIGHT").performClick()
        waitUntil { stored(graph) == ThemeMode.LIGHT to false }
        onNodeWithTag("theme-LIGHT").assertIsSelected()
    }

    @Test
    fun aNarrowPagePutsThePreviewsInTwoRows() = runComposeUiTest {
        var narrow by androidx.compose.runtime.mutableStateOf(false)
        val graph = testGraph()
        setContent { TestHost(graph) { Box(Modifier.width(if (narrow) 390.dp else 720.dp)) { Column { ThemePicker(testSettingsModel(graph)) } } } }
        fun top(tag: String) = onNodeWithTag(tag).getUnclippedBoundsInRoot().top
        assertEquals(top("theme-SYSTEM"), top("theme-HIGH_CONTRAST"))
        narrow = true
        waitForIdle()
        assertEquals(top("theme-SYSTEM"), top("theme-LIGHT"))
        assertEquals(top("theme-DARK"), top("theme-HIGH_CONTRAST"))
        assertTrue(top("theme-DARK") > top("theme-SYSTEM"))
    }

    @Test
    fun thePaletteWritesItsSetting() = runComposeUiTest {
        val graph = testGraph()
        showTheme(graph)
        onNodeWithTag("theme-palette").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(CoreRes.string.appearance_palette))) and hasAnyAncestor(hasTestTag("theme-palette")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(SettingsRes.string.appearance_palette_tyba)).onLast().performClick()
        waitUntil { runBlocking { graph.prefs.pref(ThemePalettePref).first() } == ThemePalette.TYBA }
    }

    @Test
    fun theLayoutOpensThePageOfTheScreens() = runComposeUiTest {
        val opened = mutableListOf<SettingsSection>()
        val graph = testGraph()
        setContent { TestHost(graph) { Column { LayoutSection(testSettingsModel(graph), null) { opened += it } } } }
        onNodeWithText(str(CoreRes.string.settings_section_screen_layouts)).performClick()
        assertEquals(listOf(SettingsSection.SCREEN_LAYOUTS), opened)
    }
}
