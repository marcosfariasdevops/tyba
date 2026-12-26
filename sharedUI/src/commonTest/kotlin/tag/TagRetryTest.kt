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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** A further page of a tag that failed is asked for again from the end of the works (#1439). */
@OptIn(ExperimentalTestApi::class)
class TagRetryTest : UiTest() {
    // why: the first page fails when asked twice, so only asking for the failed page again reaches the second work
    private val failsOnce = """
let firsts = 0, seconds = 0;
const work = (n) => ({ id: "w" + n, type: "comic", title: "Work " + n, url: "https://t.test/w" + n, kind: "series" });
globalThis.extension = { async tagged(tagId, cursor) {
  if (!cursor) { if (firsts++) throw new Error("started over"); return { items: [work(1)], nextCursor: "p2" }; }
  if (!seconds++) throw new Error("down");
  return { items: [work(2)] }; } };"""

    @Test fun aLaterPageThatFailedIsRetriedFromTheTail() = runComposeUiTest(420, 2000) {
        val lib = testGraph()
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), failsOnce.encodeToByteArray()), approved = setOf("t.test")) }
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
