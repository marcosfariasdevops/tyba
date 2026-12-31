package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val SOURCE = "test.ext"

private const val CHALLENGE_BOOK_BUNDLE = """
globalThis.extension = {
  async book(id) {
    await http.get("https://example.org/books/" + id);
    return { html: '<h1>After verification</h1><p>The source content loaded.</p>' };
  }
};
"""

private val CHALLENGE_MANIFEST = """{"id":"$SOURCE","name":"Test","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search","webview"]}"""

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class BookRecoveryTest : UiTest() {
    private lateinit var ui: PlayerUi

    private fun item(hash: String, source: String = LOCAL_SOURCE) = PlayItem(source, hash, ContentType.BOOK, "Row title", "u")

    private fun ComposeUiTest.mount(graph: TestGraph) {
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                CompositionLocalProvider(LocalBookMeasureDispatcher provides UnconfinedTestDispatcher()) { BookReaderScreen(ui, WatchControls.None) }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.open(item: PlayItem) {
        runOnIdle { ui.readingBook = item }
        waitForIdle()
    }

    @Test fun aSourceChallengeResumesTheOriginalBookRequestOnceAfterVerification() = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val requests = MutableStateFlow(emptyList<String>())
        val itemId = "challenge-${Random.nextLong()}"
        val sourceUrl = "https://example.org/books/$itemId"
        val fetcher = HttpFetcher { request ->
            requests.update { it + request.url }
            if (requests.value.size == 1) {
                HttpResponse(request.url, 403, mapOf("cf-mitigated" to "challenge"), "<html><head><title>Just a moment...</title></head></html>")
            } else {
                HttpResponse(request.url, 200, emptyMap(), "<html><body>ok</body></html>")
            }
        }
        val webView = FakeWebViewBackend(onOpenInteractive = { _, _, _, _, _, _ -> WebViewSessionSnapshot(cancelled = false) })
        val graph = testFixture(db) { d, clock -> coreTestGraph(db = d, clock = clock, extensionHttp = fetcher, webView = webView) }.graph
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            db.extensions().upsertInstalled(InstalledExtension(SOURCE, LOCAL_REPO, "Test", "1.0.0", CHALLENGE_MANIFEST, CHALLENGE_BOOK_BUNDLE, "", 0))
            graph.extensions.installed().first()
        }
        mount(graph)
        open(item(itemId, SOURCE))
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Verify in browser").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf(sourceUrl), requests.value)
        onNodeWithText("Verify in browser").performClick()
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("The source content loaded.", substring = true).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        assertEquals(listOf(sourceUrl, sourceUrl), requests.value)
        assertEquals(1, webView.interactiveCalls.size)
        val call = webView.interactiveCalls.single()
        assertEquals(SOURCE, call.policy.extensionId)
        assertEquals(sourceUrl, call.url)
    }
}
