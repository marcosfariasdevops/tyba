package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playlists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.playlistsContaining
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val LOAD_TIMEOUT_MILLIS = 30_000L

@OptIn(ExperimentalTestApi::class)
class SaveToPlaylistPickerTest {
    private val item = PlayItem("rss", "v1", ContentType.VIDEO, "A video", "https://x/v1", "c1", "Chan", null)

    // why: playlists arrive from a Room flow on its own thread, so waitForIdle can return before the picker has them
    private fun ComposeUiTest.awaitCards(n: Int) = waitUntil(timeoutMillis = LOAD_TIMEOUT_MILLIS) { onAllNodesWithTag("picker-card").fetchSemanticsNodes().size == n }

    @Test fun tapTogglesAtOnceAndBuiltinsStayHidden() = runComposeUiTest {
        val lib = testLibrary()
        val id = runBlocking { lib.createPlaylist("Mine") }
        setContent { TestHost(lib) { SaveToPlaylistDialog(item, wide = true) {} } }
        awaitCards(1)
        onNode(hasContentDescription("Mine, 0 items, not saved")).performClick()
        waitUntilExactlyOneExists(hasContentDescription("Mine, 1 items, saved"), LOAD_TIMEOUT_MILLIS)
        assertTrue(id in runBlocking { lib.playlistsContaining(item).first() })
        onNode(hasContentDescription("Mine, 1 items, saved")).performClick()
        waitUntilExactlyOneExists(hasContentDescription("Mine, 0 items, not saved"), LOAD_TIMEOUT_MILLIS)
        assertTrue(runBlocking { lib.playlistsContaining(item).first() }.isEmpty())
    }

    @Test fun newPlaylistCreatesAndChecksIt() = runComposeUiTest {
        val lib = testLibrary()
        setContent { TestHost(lib) { SaveToPlaylistDialog(item, wide = false) {} } }
        waitUntilExactlyOneExists(hasText("Create your first playlist"), LOAD_TIMEOUT_MILLIS)
        onNodeWithTag("picker-new").performClick()
        waitUntilExactlyOneExists(hasSetTextAction(), LOAD_TIMEOUT_MILLIS)
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("Fresh")
        onNodeWithText("Create").performClick()
        waitUntilExactlyOneExists(hasContentDescription("Fresh, 1 items, saved"), LOAD_TIMEOUT_MILLIS)
    }

    @Test fun searchOnlyPastTwelveAndFilters() = runComposeUiTest {
        val lib = testLibrary()
        runBlocking { repeat(12) { lib.createPlaylist("List $it") } }
        setContent { TestHost(lib) { SaveToPlaylistDialog(item, wide = true) {} } }
        waitUntil(timeoutMillis = LOAD_TIMEOUT_MILLIS) { onAllNodesWithTag("picker-card").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        runBlocking { lib.createPlaylist("Needle") }
        waitUntil(timeoutMillis = LOAD_TIMEOUT_MILLIS) { onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("need")
        awaitCards(1)
        onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("zzz")
        waitUntilExactlyOneExists(hasText("No playlist named needzzz"), LOAD_TIMEOUT_MILLIS)
        onNodeWithTag("picker-new").assertExists()
    }
}
