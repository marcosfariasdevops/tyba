package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** docs/ui.md, "Playlist page": what a source's playlist plays from its header is what its list shows. */
@OptIn(ExperimentalTestApi::class)
class RemotePlaylistPageTest : UiTest() {
    private val played = mutableListOf<String>()

    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
const item = (id, rating) => ({ id, type: "video", title: "Video " + id, url: "https://t.test/" + id, contentRating: rating });
globalThis.extension = { async playlist() { return { items: [item("v1", "erotica"), item("v2", "safe"), item("v3", "safe")] }; } };"""

    private fun graph(code: String = this.code, lib: TestGraph = testGraph()): TestGraph {
        val manifest = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking {
            lib.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test"))
            lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        }
        return lib
    }

    private fun ComposeUiTest.open(lib: TestGraph, count: Long) {
        val route = RemotePlaylistRoute("t.ext", "pl", "A playlist", itemCount = count)
        setContent { TestHost(lib, shell = testShell()) { RemotePlaylistScreen(route, { played += it.itemId }, onBack = {}, viewModel = remember { testRemotePlaylistViewModel(lib, route) }) } }
    }

    private fun video(id: String) = PlayItem("t.ext", id, ContentType.VIDEO, "Video $id", "https://t.test/$id")

    @Test fun playAllLeavesOutWhatTheGateHides() = runComposeUiTest(900, 1200) {
        val lib = graph()
        runBlocking {
            lib.prefs.set(SfwStylePref, SfwStyle.HIDE)
            lib.prefs.set(SfwModePref, true)
        }
        open(lib, count = 3)
        waitUntilAtLeastOneExists(hasTestTag("detail-primary") and hasText("Play all"), 10_000)
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("v2"), played)
        assertEquals(listOf("v3"), runBlocking { lib.queueRepository.queue().first() }.map { it.itemId })
    }

    // why: thirty items fill the page, so the next page is not asked for by its end coming into view
    private fun paged(third: String) = """
const item = (n) => ({ id: "t" + n, type: "video", title: "Talk " + n, url: "https://t.test/" + n });
globalThis.extension = { async playlist(id, cursor) {
  if (cursor === "p3") $third
  return cursor ? { items: [item(31)], nextCursor: "p3" } : { items: Array.from({ length: 30 }, (_, n) => item(n + 1)), nextCursor: "p2" }; } };"""

    private fun ComposeUiTest.search(text: String) {
        waitUntilAtLeastOneExists(hasTestTag("volume-tools"), 10_000)
        onNodeWithTag("volume-tools").performClick()
        onNodeWithTag("entry-search").performTextInput(text)
    }

    private val row = hasContentDescription("Talk 3", substring = true)

    @Test fun aSearchSaysHowMuchItCoversAndLoadsTheRest() = runComposeUiTest(900, 1200) {
        open(graph(paged("return { items: [item(32)] };")), count = 32)
        search("talk 32")
        waitUntilAtLeastOneExists(hasText("Loaded so far: 30 items"), 10_000)
        onNode(row).assertDoesNotExist()
        onNodeWithTag("entry-load-all").performClick()
        waitUntilAtLeastOneExists(row, 10_000)
        onNodeWithTag("entry-part-loaded").assertDoesNotExist()
    }

    @Test fun aPageThatFailsKeepsWhatArrivedAndOffersToGoOn() = runComposeUiTest(900, 1200) {
        open(graph(paged("throw new Error(\"down\");")), count = 32)
        search("talk 31")
        waitUntilAtLeastOneExists(hasTestTag("entry-load-all"), 10_000)
        onNodeWithTag("entry-load-all").performClick()
        waitUntilAtLeastOneExists(hasText("down", substring = true), 10_000)
        onNode(row).assertExists()
        onNode(hasText("Loaded so far: 31 items")).assertExists()
        onNodeWithTag("entry-load-all").assertExists()
    }

    /** One item, then pages that add none, each with a cursor of its own, up to the ninth, which ends the playlist. */
    private val mostlyEmpty = """
const item = (n) => ({ id: "t" + n, type: "video", title: "Talk " + n, url: "https://t.test/" + n });
globalThis.extension = { async playlist(id, cursor) { const n = cursor ? Number(cursor) : 1; return { items: n === 1 || n === 9 ? [item(n)] : [], nextCursor: n < 9 ? String(n + 1) : undefined }; } };"""

    @Test fun scrollingStopsAfterPagesThatAddNothingAndOffersToGoOn() = runComposeUiTest(900, 1200) {
        open(graph(mostlyEmpty), count = 2)
        waitUntilAtLeastOneExists(hasTestTag("entry-load-all"), 10_000)
        onNode(hasContentDescription("Talk 9", substring = true)).assertDoesNotExist()
        onNodeWithTag("entry-load-all").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Talk 9", substring = true), 10_000)
        onNodeWithTag("entry-part-loaded").assertDoesNotExist()
    }

    @Test fun aPlaylistThatStartsWithEmptyPagesOffersToGoOn() = runComposeUiTest(900, 1200) {
        open(graph(mostlyEmpty.replace("n === 1 || n === 9", "n === 9")), count = 1)
        waitUntilAtLeastOneExists(hasTestTag("entry-load-all"), 10_000)
        onNode(hasText("This playlist is empty")).assertDoesNotExist()
        onNodeWithTag("entry-load-all").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Talk 9", substring = true), 10_000)
        onNodeWithTag("entry-part-loaded").assertDoesNotExist()
    }

    @Test fun aPlaylistIsNotCalledEmptyWhileItsNextPageIsRead() = runComposeUiTest(900, 1200) {
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<HttpResponse>()
        val http = HttpFetcher {
            asked.complete(Unit)
            answer.await()
        }
        val code = """globalThis.extension = { async playlist(id, cursor) { if (cursor) await http.get("https://t.test/p2"); return { items: [], nextCursor: cursor ? undefined : "p2" }; } };"""
        val lib = testFixture(newGraph = { d, clock -> coreTestGraph(extensionHttp = http, db = d, clock = clock) }).graph
        open(graph(code, lib), count = 1)
        waitUntil(timeoutMillis = 10_000) { asked.isCompleted }
        waitForIdle()
        onNode(hasText("This playlist is empty")).assertDoesNotExist()
        answer.complete(HttpResponse("https://t.test/p2", 200, emptyMap(), "{}"))
        waitUntilAtLeastOneExists(hasText("This playlist is empty"), 10_000)
    }

    @Test fun aCountBelowThePlaceIsLeftOut() = runComposeUiTest(900, 1200) {
        val lib = graph()
        runBlocking { lib.history.recordProgress(video("v3"), 60_000, 600_000, live = false) }
        open(lib, count = 2)
        waitUntilAtLeastOneExists(hasTestTag("detail-primary") and hasText("Continue · 1:00"), 10_000)
        onNode(hasText(" of 2", substring = true)).assertDoesNotExist()
    }
}
