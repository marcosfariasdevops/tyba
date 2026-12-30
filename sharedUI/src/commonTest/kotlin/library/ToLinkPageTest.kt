package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Library › To link, as its page is drawn (#840). */
@OptIn(ExperimentalTestApi::class)
class ToLinkPageTest : UiTest() {
    private fun seeded() = testGraph().also { graph -> runBlocking { graph.seedToLink() } }

    private fun ComposeUiTest.show(graph: TestGraph, wide: Boolean) {
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
    }

    // why: unmerged, since a card is one clickable node that would take in the tags of what is inside it
    private fun ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun ComposeUiTest.await(tag: String, count: Int = 1) = waitUntil(timeoutMillis = 10_000) { count(tag) == count }

    private fun ComposeUiTest.open(graph: TestGraph, wide: Boolean) {
        show(graph, wide)
        await("library-to-link")
        onNodeWithTag("library-to-link").performScrollTo().performClick()
        await("to-link-found", 2)
    }

    @Test fun theListIsNotInLibraryWhileNothingWaits() = runComposeUiTest(400, 900) {
        show(testGraph(), wide = false)
        await("library-suggestions")
        assertEquals(0, count("library-to-link"))
    }

    @Test fun oneWorkIsLinkedFromItsCard() = runComposeUiTest(1280, 800) {
        open(seeded(), wide = true)
        onAllNodesWithTag("to-link-check").onFirst().assertIsOff()
        onNodeWithText("Same MyAnimeList entry · imported as Kami no Tsuki", useUnmergedTree = true).assertExists()
        onAllNodesWithTag("to-link-one").onFirst().performClick()
        await("to-link-found", 1)
    }

    @Test fun everyFoundWorkIsLinkedFromTheSelectionBar() = runComposeUiTest(400, 900) {
        open(seeded(), wide = false)
        onNodeWithTag("to-link-select-found").performClick()
        await("to-link-link")
        onNodeWithTag("to-link-link").assertTextContains("Link 2")
        onNodeWithTag("to-link-link").performClick()
        await("to-link-found", 0)
        await("to-link-none")
    }

    @Test fun notTheseLeavesTheWorksWithoutASource() = runComposeUiTest(1280, 800) {
        open(seeded(), wide = true)
        onNodeWithTag("to-link-select-found").performClick()
        await("to-link-refuse")
        onNodeWithTag("to-link-refuse").performClick()
        await("to-link-found", 0)
        await("to-link-none", 3)
    }

    @Test fun aWorkIsSearchedForByHandAndConfirmed() = runComposeUiTest(400, 900) {
        open(seeded(), wide = false)
        onNodeWithTag("to-link-none").performScrollTo().performClick()
        await("to-link-result", 2)
        onAllNodesWithTag("to-link-result").onFirst().performClick()
        await("to-link-confirm")
        onNodeWithTag("to-link-outcome", useUnmergedTree = true).assertTextContains("The first 5 episodes are marked as watched.", substring = true)
        onNodeWithTag("to-link-confirm-yes").performClick()
        await("to-link-choose", 0)
        await("to-link-none", 0)
    }

    @Test fun anotherSourceIsChosenFromTheMenu() = runComposeUiTest(1280, 800) {
        open(seeded(), wide = true)
        onNodeWithTag("to-link-filter-COMICS").performClick()
        await("to-link-found")
        onNodeWithTag("to-link-more", useUnmergedTree = true).performClick()
        onNodeWithTag("to-link-menu-others").performClick()
        await("to-link-others")
        onNodeWithText("Lantern St.").performClick()
        await("to-link-confirm")
        onNodeWithTag("to-link-confirm-yes").performClick()
        await("to-link-found", 0)
    }

    @Test fun theLastLinkEmptiesTheList() = runComposeUiTest(400, 900) {
        val graph = seeded()
        runBlocking { graph.db.pendingWorks().delete(listOf("c")) }
        open(graph, wide = false)
        onNodeWithTag("to-link-select-found").performClick()
        await("to-link-link")
        onNodeWithTag("to-link-link").performClick()
        await("to-link-done")
    }
}
