package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** The Extensions category is a short entry page of tiles, each opening a page in place with a back arrow. */
@OptIn(ExperimentalTestApi::class)
class ExtensionSettingsTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun theEntryPageHoldsOneTilePerPageAndNothingOfThem() = runComposeUiTest {
        val lib = testLibrary()
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettings(lib) } } }
        listOf(Res.string.ext_installed_title, Res.string.source_order_title, Res.string.ext_repos_title, Res.string.ext_add_title, Res.string.search_keys_title)
            .forEach { onNodeWithText(s(it)).assertExists() }
        onNodeWithText(s(Res.string.ext_none_installed)).assertDoesNotExist()
        onNodeWithText(s(Res.string.ext_repo_url_label)).assertDoesNotExist()
    }

    @Test
    fun aTileOpensItsPageAndBackReturns() = runComposeUiTest {
        val lib = testLibrary()
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettings(lib) } } }
        onNodeWithText(s(Res.string.ext_repos_title)).performClick()
        onNodeWithText(s(Res.string.ext_repo_url_label)).assertExists()
        onNodeWithContentDescription(s(Res.string.nav_back)).performClick()
        onNodeWithText(s(Res.string.ext_repo_url_label)).assertDoesNotExist()
        onNodeWithText(s(Res.string.ext_add_title)).assertExists()
    }

    @Test
    fun aSearchResultsSectionOpensItsPage() = runComposeUiTest {
        val lib = testLibrary()
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettings(lib, SettingsSection.AVAILABLE) } } }
        onNodeWithText(s(Res.string.ext_manual_section)).assertExists()
    }
}
