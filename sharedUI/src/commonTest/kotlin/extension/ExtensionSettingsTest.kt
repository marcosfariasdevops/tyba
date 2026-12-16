package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_installed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_url_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** The Extensions category is a short entry page of tiles, each opening a page in place with a back arrow. */
@OptIn(ExperimentalTestApi::class)
class ExtensionSettingsTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun theEntryPageHoldsOneTilePerPageAndNothingOfThem() = runComposeUiTest {
        val lib = testGraph()
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettingsScreen() } } }
        listOf(Res.string.ext_installed_title, Res.string.source_order_title, Res.string.ext_repos_title, Res.string.ext_add_title, Res.string.search_keys_title)
            .forEach { onNodeWithText(s(it)).assertExists() }
        onNodeWithText(s(Res.string.ext_none_installed)).assertDoesNotExist()
        onNodeWithText(s(Res.string.ext_repo_url_label)).assertDoesNotExist()
    }

    @Test
    fun aTileOpensItsPageAndBackReturns() = runComposeUiTest {
        val lib = testGraph()
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettingsScreen() } } }
        onNodeWithText(s(Res.string.ext_repos_title)).performClick()
        // why: the open page lives in ExtensionsViewModel's state, whose scope runs on the real Main dispatcher and not the test's clock
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(s(Res.string.ext_repo_url_label)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription(s(Res.string.nav_back)).performClick()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(s(Res.string.ext_repo_url_label)).fetchSemanticsNodes().isEmpty() }
        onNodeWithText(s(Res.string.ext_add_title)).assertExists()
    }

    @Test
    fun aSearchResultsSectionOpensItsPage() = runComposeUiTest {
        val lib = testGraph()
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettingsScreen(SettingsSection.AVAILABLE) } } }
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(s(Res.string.ext_manual_section)).fetchSemanticsNodes().isNotEmpty() }
    }
}
