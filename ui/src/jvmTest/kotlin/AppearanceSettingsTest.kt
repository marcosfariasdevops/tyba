package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.imagePrefs
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.core.library.setHighContrast
import io.gitlab.marcosfariasdev.tyba.core.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.core.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.core.library.themeMode
import io.gitlab.marcosfariasdev.tyba.core.library.themePalette
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AppearanceSettingsTest {
    private fun ComposeUiTest.click(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()
    private fun ComposeUiTest.show(library: io.gitlab.marcosfariasdev.tyba.core.library.Library) =
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, SettingsSection.LAYOUT, {}, null) } }

    @Test
    fun categoryHasLayoutSection() = assertEquals(listOf(SettingsSection.THEME, SettingsSection.LAYOUT, SettingsSection.IMAGES), SettingsCategory.APPEARANCE.sections)

    @Test
    fun everyScreenHasARow() = runComposeUiTest {
        show(testLibrary())
        LayoutScreen.entries.forEach { onNodeWithTag("layout-row-${it.name}").assertExists() }
    }

    @Test
    fun pickersWriteTheDensity() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        fun stored(s: LayoutScreen) = runBlocking { library.density(s).first() }
        click("layout-mode-PLAYLISTS"); click("layout-mode-PLAYLISTS-list")
        waitUntil { stored(LayoutScreen.PLAYLISTS) == FeedDensity.LIST }
        click("layout-columns-FEED"); click("layout-columns-FEED-3")
        waitUntil { stored(LayoutScreen.FEED) == FeedDensity(list = false, columns = 3) }
        click("layout-columns-FEED"); click("layout-columns-FEED-auto")
        waitUntil { stored(LayoutScreen.FEED) == FeedDensity.AUTO }
    }

    @Test
    fun channelShowsBrowseFallback() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.setDensity(LayoutScreen.BROWSE, FeedDensity.LIST) }
        show(library)
        val list = runBlocking { getString(Res.string.layout_list) }
        onNodeWithTag("layout-mode-CHANNEL").performScrollTo()
        onNode(hasText(list) and hasAnyAncestor(hasTestTag("layout-mode-CHANNEL")), useUnmergedTree = true).assertExists()
    }

    private fun ComposeUiTest.showTheme(library: io.gitlab.marcosfariasdev.tyba.core.library.Library) =
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, SettingsSection.THEME, {}, null) } }

    private fun str(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.hasChild(tag: String, text: String) =
        onNode(hasText(text) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).assertExists()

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
        waitUntil { runBlocking { library.themePalette().first() } == ThemePalette.TYBA }
        onNodeWithTag("theme-mode").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(Res.string.appearance_mode))) and hasAnyAncestor(hasTestTag("theme-mode")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(Res.string.appearance_mode_light)).onLast().performClick()
        waitUntil { runBlocking { library.themeMode().first() } == ThemeMode.LIGHT }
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
        runBlocking { library.setHighContrast(true) }
        showTheme(library)
        waitUntil { onAllNodesWithText(str(Res.string.appearance_high_contrast_on)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun imageQualityRowsWriteTheSetting() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, SettingsSection.IMAGES, {}, null) } }
        ImageKind.entries.forEach { onNodeWithTag("image-quality-${it.name}").assertExists() }
        onNodeWithTag("image-quality-THUMBNAIL").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(Res.string.appearance_images_thumbnails))) and hasAnyAncestor(hasTestTag("image-quality-THUMBNAIL")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(Res.string.appearance_quality_original)).onLast().performClick()
        waitUntil { runBlocking { library.imagePrefs().first() }[ImageKind.THUMBNAIL] == ImageQuality.ORIGINAL }
    }
}
