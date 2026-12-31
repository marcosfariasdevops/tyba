package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_browser_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_reach
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_reach_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_update
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_paste
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_review
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_warning
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_no_addresses
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_available
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_offered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_update
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.signManifestBundle
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val REPO = "https://repo.test/index.json"
private const val BUNDLE = "globalThis.extension = {};"

/** What the person is asked before an extension is installed or updated, from a repo and from files (ADR 0004). */
@OptIn(ExperimentalTestApi::class)
class ApproveInstallUiTest : UiTest() {
    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun manifest(version: String, hidden: Boolean, domains: List<String> = listOf("harbor.example")) = """{"id":"harbor","name":"Harbor Comics","version":"$version","minApi":"2.0.0","audience":"general","userDomains":true,""" +
        """"domains":[${domains.joinToString { "\"$it\"" }}],"capabilities":["search"${if (hidden) ""","webview"""" else ""}]}"""

    /** Settings over a repo that offers [offered], with [installed] in place from [from]. */
    private fun settings(section: SettingsSection, offered: String? = null, installed: String? = null, from: String = REPO, width: Int = 1024, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined, block: ComposeUiTest.(TestGraph) -> Unit) = runComposeUiTest(width, 1600) {
        val (key, signature) = signManifestBundle(offered.orEmpty().encodeToByteArray(), BUNDLE.encodeToByteArray())
        val publicKey = Base64.encode(key)
        val version = offered?.substringAfter("\"version\":\"")?.substringBefore('"')
        val client = HttpClient(
            MockEngine { request ->
                val entry = """{"id":"harbor","name":"Harbor Comics","version":"$version","manifest":"m.json","bundle":"b.js","signature":"${Base64.encode(signature)}"}"""
                when (request.url.encodedPath) {
                    "/m.json" -> respond(offered.orEmpty())
                    "/b.js" -> respond(BUNDLE)
                    else -> respond("""{"publicKey":"$publicKey","extensions":[${if (offered == null) "" else entry}]}""")
                }
            },
        ) { expectSuccess = true }
        val graph = testFixture(newGraph = { d, clock -> coreTestGraph(db = d, clock = clock, http = client, defaultDispatcher = dispatcher) }).graph
        runBlocking {
            graph.db.extensions().insertRepos(listOf(Repo(REPO, publicKey, 1), Repo(LOCAL_REPO, "", 2)))
            installed?.let { graph.db.extensions().upsertInstalled(InstalledExtension("harbor", from, "Harbor Comics", "1.0.0", it, BUNDLE, "", 0)) }
        }
        requestedExtensionPage.value = null
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettingsScreen(section) } } }
        block(graph)
    }

    private fun TestGraph.version(): String? = runBlocking { db.extensions().installed("harbor")?.version }

    private fun ComposeUiTest.press(text: String) {
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(text).performScrollTo().performClick()
    }

    /** Waits for the dialog and until it takes an answer. */
    private fun ComposeUiTest.waitForDialog() = waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodes(hasTestTag("ext-approve-confirm") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.asks(vararg texts: String) = texts.forEach { onNode(hasText(it) and hasAnyAncestor(hasTestTag("ext-approve"))).assertIsDisplayed() }

    private fun ComposeUiTest.asksNot(vararg texts: String) = texts.forEach { onNodeWithText(it).assertDoesNotExist() }

    private fun ComposeUiTest.approve(graph: TestGraph, version: String) {
        onNodeWithTag("ext-approve-confirm").performClick()
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { graph.version() == version }
        waitForIdle()
        onNodeWithTag("ext-approve").assertDoesNotExist()
    }

    private fun ComposeUiTest.paste(manifest: String, offers: StringResource = Res.string.ext_none_offered) {
        // why: the offers above the button load on their own, and what they show moves it away from a press under way
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(s(offers)).fetchSemanticsNodes().isNotEmpty() }
        press(s(Res.string.ext_manual_paste))
        val field = hasSetTextAction() and hasText("manifest.json")
        // why: the dialog is a window of its own, whose content can come after the press is done
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodes(field).fetchSemanticsNodes().isNotEmpty() }
        onNode(field).performTextInput(manifest)
        onNode(hasSetTextAction() and hasText(s(Res.string.ext_manual_code))).performTextInput(BUNDLE)
        onNodeWithText(s(Res.string.ext_manual_review)).performClick()
        waitForDialog()
    }

    @Test fun aFirstInstallNamesTheAddressesAndTheHiddenBrowser() = settings(SettingsSection.AVAILABLE, offered = manifest("1.0.0", hidden = true)) { graph ->
        press(s(Res.string.ext_install))
        waitForDialog()
        asks(s(Res.string.ext_approve_install, "Harbor Comics"), s(Res.string.ext_approve_reach), "harbor.example", s(Res.string.ext_approve_browser), s(Res.string.ext_approve_later))
        asksNot(s(Res.string.ext_manual_warning))
        assertNull(graph.version())
        approve(graph, "1.0.0")
    }

    @Test fun cancelInstallsNothing() = settings(SettingsSection.AVAILABLE, offered = manifest("1.0.0", hidden = true)) { graph ->
        press(s(Res.string.ext_install))
        waitForDialog()
        onNodeWithText(s(CoreRes.string.common_cancel)).performClick()
        onNodeWithTag("ext-approve").assertDoesNotExist()
        assertNull(graph.version())
    }

    @Test fun theHiddenBrowserIsAskedForWithNoAddresses() = settings(SettingsSection.AVAILABLE, offered = manifest("1.0.0", hidden = true, domains = emptyList())) { graph ->
        press(s(Res.string.ext_install))
        waitForDialog()
        asks(s(Res.string.ext_no_addresses), s(Res.string.ext_approve_browser))
        approve(graph, "1.0.0")
    }

    @Test fun anExtensionWithoutTheHiddenBrowserAsksOnlyForItsAddresses() = settings(SettingsSection.AVAILABLE, offered = manifest("1.0.0", hidden = false)) {
        press(s(Res.string.ext_install))
        waitForDialog()
        asks("harbor.example")
        asksNot(s(Res.string.ext_approve_browser), s(Res.string.ext_approve_later))
    }

    @Test fun anUpdateThatAddsTheHiddenBrowserAsksForThatAlone() = settings(SettingsSection.INSTALLED, offered = manifest("1.1.0", hidden = true), installed = manifest("1.0.0", hidden = false)) { graph ->
        press(s(Res.string.ext_update))
        waitForDialog()
        asks(s(Res.string.ext_approve_update, "Harbor Comics"), s(Res.string.ext_approve_browser_new))
        asksNot(s(Res.string.ext_approve_reach_new), "harbor.example")
        assertEquals("1.0.0", graph.version())
        approve(graph, "1.1.0")
    }

    @Test fun anUpdateWithNothingNewDoesNotAsk() = settings(SettingsSection.INSTALLED, offered = manifest("1.1.0", hidden = true), installed = manifest("1.0.0", hidden = true)) { graph ->
        press(s(Res.string.ext_update))
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { graph.version() == "1.1.0" }
        onNodeWithTag("ext-approve").assertDoesNotExist()
    }

    @Test fun aManualInstallWarnsAndNamesTheHiddenBrowser() = settings(SettingsSection.MANUAL_INSTALL, width = textDialogWidth) { graph ->
        paste(manifest("1.0.0", hidden = true))
        asks(s(Res.string.ext_approve_install, "Harbor Comics 1.0.0"), s(Res.string.ext_manual_warning), "harbor.example", s(Res.string.ext_approve_browser))
        assertNull(graph.version())
        approve(graph, "1.0.0")
    }

    // why: no repo vouches for the code, so what was approved for the version before is shown again
    @Test fun aManualUpdateShowsAllItAsksForAgain() = settings(SettingsSection.MANUAL_INSTALL, installed = manifest("1.0.0", hidden = true), from = LOCAL_REPO, width = textDialogWidth) { graph ->
        paste(manifest("1.1.0", hidden = true), offers = Res.string.ext_none_available)
        asks(s(Res.string.ext_approve_update, "Harbor Comics 1.1.0"), s(Res.string.ext_manual_warning), s(Res.string.ext_approve_reach), "harbor.example", s(Res.string.ext_approve_browser))
        approve(graph, "1.1.0")
    }
}
