package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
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
    fun categoryHasLayoutSection() = assertEquals(listOf(SettingsSection.LAYOUT), SettingsCategory.APPEARANCE.sections)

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
}
