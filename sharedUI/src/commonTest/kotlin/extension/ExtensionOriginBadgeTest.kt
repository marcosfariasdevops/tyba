package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ExtensionOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ExtensionOriginBadgeTest : UiTest() {
    private class Recorder : UriHandler {
        val opened = mutableListOf<String>()
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private fun manifest(origin: String?) = """{"id":"e","name":"Ext","version":"1","minApi":"2.0.0","audience":"general","domains":["a.example"],"capabilities":[]${origin?.let { ""","origin":$it""" } ?: ""}}"""

    @Test fun aLinkedOriginOpensItsUrl() = runComposeUiTest {
        val uri = Recorder()
        setContent { CompositionLocalProvider(LocalUriHandler provides uri) { TestHost(testGraph()) { OriginBadge(ExtensionOrigin("Mihon", "https://github.com/x")) } } }
        onNodeWithText("From Mihon").assertHasClickAction()
        onNodeWithTag("extension-origin").performClick()
        assertEquals(listOf("https://github.com/x"), uri.opened)
    }

    @Test fun anOriginWithoutAUrlIsPlainText() = runComposeUiTest {
        setContent { TestHost(testGraph()) { OriginBadge(ExtensionOrigin("Mihon")) } }
        onNodeWithText("From Mihon").assertHasNoClickAction()
    }

    @Test fun aNonWebUrlIsNotALink() = runComposeUiTest {
        setContent { TestHost(testGraph()) { OriginBadge(ExtensionOrigin("Mihon", "javascript:alert(1)")) } }
        onNodeWithText("From Mihon").assertHasNoClickAction()
    }

    @Test fun noOriginOrABlankNameShowsNothing() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                OriginBadge(null)
                OriginBadge(ExtensionOrigin(" ", "https://x.example"))
            }
        }
        onAllNodesWithTag("extension-origin").assertCountEquals(0)
    }

    private fun page(origin: String?, block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("e", "https://r/index.json", "Ext", "1", manifest(origin), "", "sig", 0))
        }
        requestedExtensionPage.value = null
        setContent { TestHost(graph) { SettingsScreen(SettingsSection.INSTALLED, { }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        openInstalledExtension("Ext")
        block()
    }

    @Test fun theExtensionPageShowsItsOrigin() = page("""{"name":"Mihon"}""") { onNodeWithText("From Mihon").assertHasNoClickAction() }

    @Test fun theExtensionPageWithoutOriginShowsNoBadge() = page(null) { onAllNodesWithTag("extension-origin").assertCountEquals(0) }

    private fun entry(origin: ExtensionOrigin?) = Available("https://r/index.json", IndexEntry("a", "A", "1.0.0", "m.json", "b.js", "sig", origin))

    @Test fun aRepoRowNamesItsOriginAndLinksIt() = runComposeUiTest {
        val uri = Recorder()
        setContent { CompositionLocalProvider(LocalUriHandler provides uri) { TestHost(testGraph()) { AvailableRow(entry(ExtensionOrigin("Mihon", "https://github.com/x")), false) { } } } }
        onNodeWithText("From Mihon", substring = true).assertExists()
        onNodeWithContentDescription("From Mihon").performClick()
        assertEquals(listOf("https://github.com/x"), uri.opened)
    }

    @Test fun aRepoRowWithoutAUrlHasNoLink() = runComposeUiTest {
        setContent { TestHost(testGraph()) { AvailableRow(entry(ExtensionOrigin("Mihon")), false) { } } }
        onNodeWithText("From Mihon", substring = true).assertExists()
        onAllNodesWithContentDescription("From Mihon").assertCountEquals(0)
    }

    @Test fun aRepoRowWithoutAnOriginKeepsTodaysHint() = runComposeUiTest {
        setContent { TestHost(testGraph()) { AvailableRow(entry(null), false) { } } }
        onNodeWithText("From", substring = true).assertDoesNotExist()
    }
}
