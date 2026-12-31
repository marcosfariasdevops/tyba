package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/ui.md: a page's header is a supporting pane beside its grid from an expanded page width, and the grid's first row below it. */
@OptIn(ExperimentalTestApi::class)
class HeaderPanesTest : UiTest() {
    private fun mediaLink(): Pair<TestGraph, Long> {
        val db = testDatabase()
        val graph = testGraph(db)
        val id = runBlocking {
            val a = Subscription("rss", "https://h/a", "Alpha")
            val b = Subscription("other", "b", "Alpha too")
            db.subscriptions().upsert(a)
            db.subscriptions().upsert(b)
            graph.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        }
        return graph to id
    }

    @Test fun onAWideWindowTheMediaLinkHeaderIsASupportingPane() = runComposeUiTest(1300, 900) {
        val (graph, id) = mediaLink()
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) }) } }
        waitUntilAtLeastOneExists(hasTestTag("link-preference"))
        onNodeWithTag("link-header-pane").assertExists()
        onNodeWithTag("link-main-pane").assertExists()
        onNodeWithTag("link-pane-handle").assertExists()
    }

    @Test fun onACompactWindowTheMediaLinkHeaderIsTheGridsFirstRow() = runComposeUiTest(400, 800) {
        val (graph, id) = mediaLink()
        setContent { TestHost(graph, shell = testShell()) { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) }) } }
        waitUntilAtLeastOneExists(hasTestTag("link-preference"))
        onNodeWithTag("link-header-pane").assertDoesNotExist()
    }
}
