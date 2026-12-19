package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SaveToPlaylistPickerTest : UiTest() {
    private val item = PlayItem("rss", "v1", ContentType.VIDEO, "A video", "https://x/v1", "c1", "Chan", null)

    private fun ComposeUiTest.cards() = onAllNodesWithTag("picker-card").fetchSemanticsNodes().size

    private fun ComposeUiTest.assertOne(matcher: SemanticsMatcher) {
        waitForIdle()
        onNode(matcher).assertExists()
    }

    @Test fun tapTogglesAtOnceAndBuiltinsStayHidden() = runComposeUiTest {
        val lib = testGraph()
        val id = runBlocking { lib.playlistRepository.createPlaylist("Mine") }
        setContent { TestHost(lib) { SaveToPlaylistScreen(item, wide = true) {} } }
        waitForIdle()
        assertEquals(1, cards())
        onNode(hasContentDescription("Mine, 0 items, not saved")).performClick()
        assertOne(hasContentDescription("Mine, 1 items, saved"))
        assertTrue(id in runBlocking { lib.playlistRepository.playlistsContaining(item).first() })
        onNode(hasContentDescription("Mine, 1 items, saved")).performClick()
        assertOne(hasContentDescription("Mine, 0 items, not saved"))
        assertTrue(runBlocking { lib.playlistRepository.playlistsContaining(item).first() }.isEmpty())
    }

    @Test fun newPlaylistCreatesAndChecksIt() = runComposeUiTest {
        val lib = testGraph()
        setContent { TestHost(lib) { SaveToPlaylistScreen(item, wide = false) {} } }
        assertOne(hasText("Create your first playlist"))
        onNodeWithTag("picker-new").performClick()
        assertOne(hasSetTextAction())
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("Fresh")
        onNodeWithText("Create").performClick()
        assertOne(hasContentDescription("Fresh, 1 items, saved"))
    }

    @Test fun searchOnlyPastTwelveAndFilters() = runComposeUiTest {
        val lib = testGraph()
        runBlocking { repeat(12) { lib.playlistRepository.createPlaylist("List $it") } }
        setContent { TestHost(lib) { SaveToPlaylistScreen(item, wide = true) {} } }
        waitForIdle()
        assertTrue(cards() > 0)
        assertTrue(onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        runBlocking { lib.playlistRepository.createPlaylist("Needle") }
        // why: the playlists reach the picker through its ViewModel's scope, on a real thread the test clock does not drive
        waitUntil { onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes().size)
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("need")
        waitForIdle()
        assertEquals(1, cards())
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zzz")
        assertOne(hasText("No playlist named needzzz"))
        onNodeWithTag("picker-new").assertExists()
    }
}
