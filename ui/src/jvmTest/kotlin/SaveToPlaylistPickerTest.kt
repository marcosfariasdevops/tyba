package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.playlists
import io.gitlab.marcosfariasdev.tyba.core.library.playlistsContaining
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SaveToPlaylistPickerTest {
    private val item = PlayItem("rss", "v1", ContentType.VIDEO, "A video", "https://x/v1", "c1", "Chan", null)

    @Test fun tapTogglesAtOnceAndBuiltinsStayHidden() = runComposeUiTest {
        val lib = testLibrary()
        val id = runBlocking { lib.createPlaylist("Mine") }
        setContent { TestHost(lib) { SaveToPlaylistDialog(item, wide = true) {} } }
        waitForIdle()
        assertEquals(1, onAllNodesWithTag("picker-card").fetchSemanticsNodes().size)
        onNode(hasContentDescription("Mine, 0 items, not saved")).performClick()
        waitForIdle()
        assertTrue(id in runBlocking { lib.playlistsContaining(item).first() })
        onNode(hasContentDescription("Mine, 1 items, saved")).performClick()
        waitForIdle()
        assertTrue(runBlocking { lib.playlistsContaining(item).first() }.isEmpty())
    }

    @Test fun newPlaylistCreatesAndChecksIt() = runComposeUiTest {
        val lib = testLibrary()
        setContent { TestHost(lib) { SaveToPlaylistDialog(item, wide = false) {} } }
        waitForIdle()
        onNodeWithText("Create your first playlist").assertExists()
        onNodeWithTag("picker-new").performClick()
        waitForIdle()
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("Fresh")
        onNodeWithText("Create").performClick()
        waitForIdle()
        onNode(hasContentDescription("Fresh, 1 items, saved")).assertExists()
    }

    @Test fun searchOnlyPastTwelveAndFilters() = runComposeUiTest {
        val lib = testLibrary()
        runBlocking { repeat(12) { lib.createPlaylist("List $it") } }
        setContent { TestHost(lib) { SaveToPlaylistDialog(item, wide = true) {} } }
        waitForIdle()
        assertTrue(onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        runBlocking { lib.createPlaylist("Needle") }
        waitForIdle()
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("need")
        waitForIdle()
        assertEquals(1, onAllNodesWithTag("picker-card").fetchSemanticsNodes().size)
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zzz")
        waitForIdle()
        onNodeWithText("No playlist named needzzz").assertExists()
        onNodeWithTag("picker-new").assertExists()
    }

}
