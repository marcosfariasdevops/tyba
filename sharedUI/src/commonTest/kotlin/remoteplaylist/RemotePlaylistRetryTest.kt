package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** docs/ui.md, "Playlist page": a further page that failed is asked for again from the end of the rows (#1439). */
@OptIn(ExperimentalTestApi::class)
class RemotePlaylistRetryTest : UiTest() {
    private val code = """
const item = (n) => ({ id: "t" + n, type: "video", title: "Talk " + n, url: "https://t.test/" + n });
globalThis.extension = { async playlist(id, cursor) {
  await http.get("https://t.test/" + (cursor || "p1"));
  return cursor ? { items: [item(2)] } : { items: [item(1)], nextCursor: "p2" }; } };"""

    // why: the first page fails when asked twice, so only asking for the failed page again reaches the second one
    private fun failsOnce(): HttpFetcher {
        val asked = mutableMapOf<String, Int>()
        return HttpFetcher { request ->
            val times = (asked[request.url] ?: 0) + 1
            asked[request.url] = times
            check(!request.url.endsWith("p1") || times == 1) { "started over" }
            check(!request.url.endsWith("p2") || times != 1) { "down" }
            HttpResponse(request.url, 200, emptyMap(), "{}")
        }
    }

    private fun ComposeUiTest.open() {
        val lib = testFixture(newGraph = { d, clock -> coreTestGraph(extensionHttp = failsOnce(), db = d, clock = clock) }).graph
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        val route = RemotePlaylistRoute("t.ext", "pl", "A playlist", itemCount = 2)
        setContent { TestHost(lib, shell = testShell()) { RemotePlaylistScreen(route, {}, onBack = {}, viewModel = remember { testRemotePlaylistViewModel(lib, route) }) } }
    }

    @Test fun aLaterPageThatFailedIsRetriedFromTheTail() = runComposeUiTest(900, 1200) {
        open()
        waitUntilAtLeastOneExists(hasTestTag("channel-error"), 10_000)
        onNode(hasContentDescription("Talk 1", substring = true)).assertExists()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Talk 2", substring = true), 10_000)
        onNodeWithTag("channel-error").assertDoesNotExist()
        onNode(hasText("started over", substring = true)).assertDoesNotExist()
    }
}
