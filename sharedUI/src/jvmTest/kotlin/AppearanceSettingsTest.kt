package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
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
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_high_contrast_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode_light
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode_system
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette_dynamic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette_tyba
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_downloads
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_groups
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.layout_list
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AppearanceSettingsTest {
    private fun ComposeUiTest.click(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()
    private fun ComposeUiTest.show(library: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library) = setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.LAYOUT, {}, null, lock = null, onJoinWatch = {}) } }

    @Test
    fun categoryHasLayoutSection() = assertEquals(listOf(SettingsSection.THEME, SettingsSection.LAYOUT, SettingsSection.LANGUAGE, SettingsSection.ACCESSIBILITY, SettingsSection.SHORTCUTS), SettingsCategory.APPEARANCE.sections)

    @Test
    fun everyScreenHasARow() = runComposeUiTest {
        show(testLibrary())
        LayoutScreen.entries.forEach { onNodeWithTag("layout-row-${it.name}").assertExists() }
    }

    @Test
    fun rowsAreTitledWithTheScreenNameNotThePrefKey() = runComposeUiTest {
        show(testLibrary())
        onAllNodes(hasText("device.", substring = true), useUnmergedTree = true).assertCountEquals(0)
        listOf(Res.string.appearance_screen_feed, Res.string.appearance_screen_history, Res.string.appearance_screen_downloads, Res.string.appearance_screen_groups).forEach {
            val name = runBlocking { getString(it) }
            onNode(hasText(name) and hasAnyAncestor(hasTestTag("layout-row-${LayoutScreen.entries.first { s -> s.name.equals(it.key.removePrefix("appearance_screen_"), true) }.name}")), useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun closeRowOnlyOnTheDesktopAndWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        var desktop by androidx.compose.runtime.mutableStateOf(false)
        setContent { TestHost(library, shell = testShell(expanded = true), desktop = desktop) { SettingsScreen(SettingsSection.LAYOUT, {}, null, lock = null, onJoinWatch = {}) } }
        onNodeWithTag("close-minimizes").assertDoesNotExist()
        desktop = true
        onNodeWithTag("close-minimizes").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("close-minimizes")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { library.prefs.pref(CloseMinimizesPref).first() } }
    }

    @Test
    fun pickersWriteTheDensity() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        fun stored(s: LayoutScreen) = runBlocking { library.prefs.density(s).first() }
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
        val library = testLibrary()
        runBlocking { library.prefs.set(LayoutScreen.BROWSE.pref, FeedDensity.LIST) }
        show(library)
        val list = runBlocking { getString(Res.string.layout_list) }
        onNodeWithTag("layout-mode-CHANNEL").performScrollTo()
        onNode(hasText(list) and hasAnyAncestor(hasTestTag("layout-mode-CHANNEL")), useUnmergedTree = true).assertExists()
    }

    private fun ComposeUiTest.showTheme(library: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library) = setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.THEME, {}, null, lock = null, onJoinWatch = {}) } }

    private fun str(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.hasChild(tag: String, text: String) = onNode(hasText(text) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).assertExists()

    @Test
    fun themeRowsShowDefaults() = runComposeUiTest {
        showTheme(testLibrary())
        hasChild("theme-palette", str(Res.string.appearance_palette_dynamic))
        hasChild("theme-mode", str(Res.string.appearance_mode_system))
    }

    @Test
    fun paletteAndModeWriteTheirSettings() = runComposeUiTest {
        val library = testLibrary()
        showTheme(library)
        onNodeWithTag("theme-palette").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(Res.string.appearance_palette))) and hasAnyAncestor(hasTestTag("theme-palette")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(Res.string.appearance_palette_tyba)).onLast().performClick()
        waitUntil { runBlocking { library.prefs.pref(ThemePalettePref).first() } == ThemePalette.TYBA }
        onNodeWithTag("theme-mode").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(Res.string.appearance_mode))) and hasAnyAncestor(hasTestTag("theme-mode")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(Res.string.appearance_mode_light)).onLast().performClick()
        waitUntil { runBlocking { library.prefs.pref(ThemeModePref).first() } == ThemeMode.LIGHT }
    }

    @Test
    fun highContrastNoteShowsOnlyWhenOn() = runComposeUiTest {
        val off = testLibrary()
        showTheme(off)
        onNodeWithText(str(Res.string.appearance_high_contrast_on)).assertDoesNotExist()
    }

    @Test
    fun highContrastNoteShows() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(HighContrastPref, true) }
        showTheme(library)
        waitUntil { onAllNodesWithText(str(Res.string.appearance_high_contrast_on)).fetchSemanticsNodes().isNotEmpty() }
    }
}
