package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.compose.runtime.remember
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** A further page of a tag that failed is asked for again from the end of the works (#1439). */
@OptIn(ExperimentalTestApi::class)
class TagRetryTest : UiTest() {
    private val code = """
const work = (n) => ({ id: "w" + n, type: "comic", title: "Work " + n, url: "https://t.test/w" + n, kind: "series" });
globalThis.extension = { async tagged(tagId, cursor) {
  await http.get("https://t.test/" + (cursor || "p1"));
  return cursor ? { items: [work(2)] } : { items: [work(1)], nextCursor: "p2" }; } };"""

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

    @Test fun aLaterPageThatFailedIsRetriedFromTheTail() = runComposeUiTest(420, 2000) {
        val lib = testFixture(newGraph = { d, clock -> coreTestGraph(extensionHttp = failsOnce(), db = d, clock = clock) }).graph
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        val route = TagRoute("t.ext", "t1", "Action")
        setContent { TestHost(lib, shell = testShell()) { TagScreen(route, {}, onBack = {}, viewModel = remember { testTagViewModel(lib, route) }) } }
        waitUntilAtLeastOneExists(hasTestTag("channel-error"), 10_000)
        onNode(hasContentDescription("Work 1", substring = true)).assertExists()
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Work 2", substring = true), 10_000)
        onNodeWithTag("channel-error").assertDoesNotExist()
        onNode(hasText("started over", substring = true)).assertDoesNotExist()
    }
}
