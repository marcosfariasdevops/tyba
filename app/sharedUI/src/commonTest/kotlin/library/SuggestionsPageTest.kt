package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** Library › Suggestions, as its page is drawn (#2144). */
@OptIn(ExperimentalTestApi::class)
class SuggestionsPageTest : UiTest() {
    private fun seeded() = testGraph().also { graph ->
        runBlocking {
            for (source in listOf("a", "b")) graph.db.tracked().upsert(TrackedWork(source, "s", ContentType.COMIC, "Harbor Lights", addedAtMillis = 1, updatedAtMillis = 1))
        }
    }

    // why: unmerged, since a row is one clickable node that would take in the tags of what is inside it
    private fun androidx.compose.ui.test.ComposeUiTest.await(tag: String, count: Int = 1) = waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size == count }

    @Test fun aSuggestionIsJoinedFromItsRow() = runComposeUiTest(1280, 800) {
        val graph = seeded()
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
        onNode(hasTestTag("library-suggestions")).performScrollTo().performClick()
        await("suggestion-join")
        onNodeWithTag("suggestion-join").performClick()
        await("suggestion-join", 0)
    }

    @Test fun aPickedSuggestionIsKeptSeparateFromTheSelectionBar() = runComposeUiTest(400, 900) {
        val graph = seeded()
        setContent { TestHost(graph) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
        onNodeWithTag("library-suggestions").performScrollTo().performClick()
        await("suggestion-more")
        onNodeWithTag("suggestion-more", useUnmergedTree = true).performClick()
        onNodeWithTag("suggestion-select").performClick()
        await("suggestions-keep")
        onNodeWithTag("suggestions-keep").performClick()
        await("suggestion-more", 0)
    }
}
