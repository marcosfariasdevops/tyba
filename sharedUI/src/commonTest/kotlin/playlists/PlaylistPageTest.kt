package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** docs/library.md: a playlist goes on where the user left it, with the rest of it up next, and still plays from its start; its page finds, orders and downloads its items. */
@OptIn(ExperimentalTestApi::class)
class PlaylistPageTest : UiTest() {
    private fun videos(count: Int) = (1..count).map { PlayItem("rss", "v$it", ContentType.VIDEO, "Video $it", "https://h/v$it") }
    private val videos = videos(3)
    private val played = mutableListOf<String>()

    private fun ComposeUiTest.open(lib: TestGraph, width: Dp = 900.dp, items: List<PlayItem> = videos, shell: Shell = testShell()) = open(lib, items, shell) { width }

    private fun ComposeUiTest.open(lib: TestGraph, items: List<PlayItem> = videos, shell: Shell = testShell(), width: () -> Dp) {
        runBlocking {
            val id = lib.playlistRepository.createPlaylist("Mine")
            items.forEach { lib.playlistRepository.addToPlaylist(id, it) }
        }
        setContent { TestHost(lib, shell = shell) { Box(Modifier.requiredWidthIn(max = width())) { PlaylistsScreen({ played += it.itemId }, width(), SectionBar("Library", null)) } } }
        waitUntilAtLeastOneExists(hasContentDescription("Mine, ", substring = true), 10_000)
        onNode(hasContentDescription("Mine, ", substring = true)).performClick()
    }

    private fun queued(lib: TestGraph) = runBlocking { lib.queueRepository.queue().first() }.map { it.itemId }

    @Test fun aPlaylistNotStartedPlaysAll() = runComposeUiTest(900, 1200) {
        val lib = testGraph()
        open(lib)
        waitUntilAtLeastOneExists(hasTestTag("detail-primary") and hasText("Play all"), 10_000)
        onNode(hasText("3 items", substring = true)).assertExists()
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("v1"), played)
        assertEquals(listOf("v2", "v3"), queued(lib))
    }

    @Test fun aStartedPlaylistGoesOnAndQueuesTheRest() = runComposeUiTest(900, 1200) {
        val lib = testGraph()
        runBlocking { lib.history.markWatched(videos[0]) }
        open(lib)
        waitUntilAtLeastOneExists(hasTestTag("detail-primary") and hasText("Continue · 2 of 3"), 10_000)
        onNode(hasTestTag("detail-secondary") and hasText("Play all")).assertExists()
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("v2"), played)
        assertEquals(listOf("v3"), queued(lib))
    }

    @Test fun theItemToGoOnWithIsLitAndTheHeaderCountsTheWatchedOnes() = runComposeUiTest(900, 1200) {
        val lib = testGraph()
        runBlocking { lib.history.markWatched(videos[0]) }
        open(lib)
        waitUntilAtLeastOneExists(hasTestTag("playlist-current") and hasContentDescription("Video 2", substring = true), 10_000)
        onAllNodesWithTag("playlist-row").assertCountEquals(2)
        onNode(hasText("1 of 3 watched")).assertExists()
    }

    @Test fun aNewPlaylistHasNoRowLit() = runComposeUiTest(900, 1200) {
        open(testGraph())
        waitUntilAtLeastOneExists(hasTestTag("playlist-row"), 10_000)
        onNodeWithTag("playlist-current").assertDoesNotExist()
        onNode(hasText("0 of 3 watched")).assertExists()
    }

    @Test fun aSearchAndAnOrderChangeTheListAndNotWhatPlays() = runComposeUiTest(900, 1200) {
        val lib = testGraph()
        open(lib)
        val row = hasTestTag("playlist-row")
        waitUntilAtLeastOneExists(row, 10_000)
        onNodeWithTag("volume-sort").performClick()
        onNodeWithTag("playlist-order-reversed").performClick()
        waitUntil(timeoutMillis = 10_000) { onNode(row and hasContentDescription("Video 3", substring = true)).getBoundsInRoot().top < onNode(row and hasContentDescription("Video 1", substring = true)).getBoundsInRoot().top }
        onNodeWithTag("volume-tools").performClick()
        onNodeWithTag("entry-search").performTextInput("video 2")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("playlist-row").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("v1"), played)
        assertEquals(listOf("v2", "v3"), queued(lib))
    }

    @Test fun onAPhoneTheSearchAndTheOrderAreInTheMenu() = runComposeUiTest(400, 900) {
        open(testGraph(), 400.dp)
        waitUntilAtLeastOneExists(hasTestTag("playlist-row"), 10_000)
        onNodeWithTag("volume-tools").assertDoesNotExist()
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))).performClick()
        onNode(hasText("Search and sort")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("entry-search"), 10_000)
        onNodeWithTag("volume-sort").assertExists()
        onNodeWithTag("entry-search").performTextInput("nothing like it")
        waitUntilAtLeastOneExists(hasText("Clear", substring = true) and hasClickAction(), 10_000)
        onNodeWithTag("playlist-row").assertDoesNotExist()
    }

    private fun ComposeUiTest.searchAndSort() {
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))).performClick()
        onNode(hasText("Search and sort")).performClick()
    }

    @Test fun onAPhoneASearchThatHidesItemsStaysInView() = runComposeUiTest(400, 900) {
        open(testGraph(), 400.dp)
        waitUntilAtLeastOneExists(hasTestTag("playlist-row"), 10_000)
        searchAndSort()
        waitUntilAtLeastOneExists(hasTestTag("entry-search"), 10_000)
        onNodeWithTag("entry-search").performTextInput("video 2")
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("playlist-row").fetchSemanticsNodes().size == 1 }
        searchAndSort()
        waitForIdle()
        onNodeWithTag("entry-search").assertExists()
        onNodeWithTag("entry-search").performTextClearance()
        searchAndSort()
        waitUntilDoesNotExist(hasTestTag("entry-search"), 10_000)
    }

    @Test fun anOrderPickedOnAWidePageIsInViewOnceItIsNarrow() = runComposeUiTest(900, 1200) {
        var width by mutableStateOf(900.dp)
        open(testGraph()) { width }
        waitUntilAtLeastOneExists(hasTestTag("playlist-row"), 10_000)
        onNodeWithTag("volume-sort").performClick()
        onNodeWithTag("playlist-order-title").performClick()
        onNodeWithTag("entry-search").assertDoesNotExist()
        width = 400.dp
        waitUntilAtLeastOneExists(hasTestTag("playlist-tools"), 10_000)
        onNodeWithTag("volume-sort").assertExists()
    }

    @Test fun downloadingAllAsksFirst() = runComposeUiTest(900, 1200) {
        val lib = testGraph()
        open(lib)
        waitUntilAtLeastOneExists(hasTestTag("playlist-row"), 10_000)
        onNode(hasContentDescription("Download all") or hasText("Download all")).performClick()
        waitUntilAtLeastOneExists(hasText("Download 3 items?"), 10_000)
        onNode(hasText("Download") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { fixtureOf(lib).downloads.downloads().first() }.size == 3 }
    }

    private fun library() = testShell(stack = NavState().apply { switchTo(LibraryRoute) })

    @Test fun theBarOfTheListReturnsWhenLibraryIsSelectedAgain() = runComposeUiTest(900, 700) {
        val lib = testGraph()
        val shell = library()
        runBlocking { repeat(40) { lib.playlistRepository.createPlaylist("Mine $it") } }
        setContent { TestHost(lib, shell = shell) { PlaylistsScreen({}, 800.dp, SectionBar("Shelf", null)) } }
        waitUntilAtLeastOneExists(hasContentDescription("Mine ", substring = true), 10_000)
        returns(shell, hasText("Shelf"))
    }

    @Test fun theBarOfAPlaylistReturnsWhenLibraryIsSelectedAgain() = runComposeUiTest(900, 700) {
        val shell = library()
        open(testGraph(), items = videos(60), shell = shell)
        waitUntilAtLeastOneExists(hasContentDescription("Video 1", substring = true), 10_000)
        returns(shell, hasContentDescription("Back"))
    }

    private fun ComposeUiTest.returns(shell: Shell, bar: SemanticsMatcher) {
        onNode(bar).assertIsDisplayed()
        onRoot().performTouchInput { swipeUp() }
        waitForIdle()
        onNode(bar).assertIsNotDisplayed()
        shell.nav.select(Destination.Library)
        waitForIdle()
        onNode(bar).assertIsDisplayed()
    }
}
