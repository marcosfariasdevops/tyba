package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_webview_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ExtensionWebViewUiTest : UiTest() {
    private val withoutWebView = """{"id":"plain","name":"Plain","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search"]}"""
    private val withWebView = """{"id":"wv","name":"WebExt","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search","webview"]}"""

    private fun s(r: StringResource) = runBlocking { getString(r) }
    private fun p(r: PluralStringResource, n: Int) = runBlocking { getPluralString(r, n, n) }

    private fun openExt(manifestJson: String, id: String, name: String, webView: WebViewBackend?, block: androidx.compose.ui.test.ComposeUiTest.(TestGraph) -> Unit) = runComposeUiTest(400, 1600) {
        val db = testDatabase()
        val graph = testGraph(db).apply { device.webView = webView }
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            db.extensions().upsertInstalled(InstalledExtension(id, LOCAL_REPO, name, "1.0.0", manifestJson, "globalThis.extension = {};", "", 0))
        }
        requestedExtensionPage.value = null
        setContent { TestHost(graph) { SettingsScreen(SettingsSection.INSTALLED, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        openInstalledExtension(name)
        block(graph)
    }

    @Test fun plainExtensionDoesNotShowWebViewRow() = openExt(withoutWebView, "plain", "Plain", FakeWebViewBackend()) {
        onNodeWithText(s(Res.string.ext_webview_open)).assertDoesNotExist()
        onNodeWithTag("ext-webview-open").assertDoesNotExist()
    }

    @Test fun webViewButtonIsDisabledWhenBackendUnavailable() = openExt(withWebView, "wv", "WebExt", FakeWebViewBackend(available = false)) {
        onNodeWithText(s(Res.string.ext_webview_unavailable)).performScrollTo().assertIsDisplayed()
        onNodeWithTag("ext-webview-open").assertIsNotEnabled()
    }

    @Test fun interactiveWebViewSavesCookiesAndClearRemovesThem() {
        val fake = FakeWebViewBackend(
            onOpenInteractive = { _, _, _, _, _, _ ->
                WebViewSessionSnapshot(
                    cookies = listOf(WebViewCookie("sid", "xyz", "example.org")),
                    userAgent = "Browser/2.0",
                    cancelled = false,
                )
            },
        )
        openExt(withWebView, "wv", "WebExt", fake) { graph ->
            // why: whether the WebView can open is the page's own state, which loads after the page shows
            waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodes(hasTestTag("ext-webview-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText(s(Res.string.ext_webview_hint)).performScrollTo().assertIsDisplayed()
            onNodeWithTag("ext-webview-open").performScrollTo().assertIsEnabled().performClick()
            // why: openInteractiveWebView binds a loopback proxy socket and persists cookies through Room before updating UI state
            waitUntil(timeoutMillis = 5_000) { fake.interactiveCalls.size == 1 && runBlocking { graph.prefs.prefValue(webViewCookiesPref("wv")).size } == 1 }
            waitForIdle()

            assertEquals(1, fake.interactiveCalls.size)
            assertEquals(1, runBlocking { graph.prefs.prefValue(webViewCookiesPref("wv")).size })
            onNodeWithText(p(Res.plurals.ext_webview_saved, 1)).performScrollTo().assertIsDisplayed()

            onNodeWithTag("ext-webview-clear").performScrollTo().performClick()
            // why: clearWebViewSession awaits storeWrites and calls clearStorage before removing the row
            waitUntil(timeoutMillis = 5_000) { fake.clearedIds.isNotEmpty() && runBlocking { graph.prefs.prefValue(webViewCookiesPref("wv")).isEmpty() } }
            waitForIdle()

            assertEquals(0, runBlocking { graph.prefs.prefValue(webViewCookiesPref("wv")).size })
            assertEquals(listOf("wv"), fake.clearedIds)
            onNodeWithTag("ext-webview-clear").assertDoesNotExist()
        }
    }

    @Test fun cancelledInteractiveWebViewLeavesSessionEmpty() {
        val fake = FakeWebViewBackend(
            onOpenInteractive = { _, _, _, _, _, _ -> WebViewSessionSnapshot(cancelled = true) },
        )
        openExt(withWebView, "wv", "WebExt", fake) { graph ->
            onNodeWithTag("ext-webview-open").performScrollTo().assertIsEnabled().performClick()
            waitUntil(timeoutMillis = 5_000) { fake.interactiveCalls.size == 1 }
            waitForIdle()
            assertEquals(0, runBlocking { graph.prefs.prefValue(webViewCookiesPref("wv")).size })
            onNodeWithTag("ext-webview-clear").assertDoesNotExist()
        }
    }
}
