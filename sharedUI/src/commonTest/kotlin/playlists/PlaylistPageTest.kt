package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md: a playlist goes on where the user left it, with the rest of it up next, and still plays from its start. */
@OptIn(ExperimentalTestApi::class)
class PlaylistPageTest : UiTest() {
    private val videos = (1..3).map { PlayItem("rss", "v$it", ContentType.VIDEO, "Video $it", "https://h/v$it") }
    private val played = mutableListOf<String>()

    private fun ComposeUiTest.open(lib: TestGraph) {
        runBlocking {
            val id = lib.playlistRepository.createPlaylist("Mine")
            videos.forEach { lib.playlistRepository.addToPlaylist(id, it) }
        }
        setContent { TestHost(lib) { PlaylistsScreen({ played += it.itemId }, 800.dp, SectionBar("Library", null)) } }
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
        waitUntilAtLeastOneExists(hasTestTag("detail-primary") and hasText("Continue watching · 2 of 3"), 10_000)
        onNode(hasTestTag("detail-secondary") and hasText("Play all")).assertExists()
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("v2"), played)
        assertEquals(listOf("v3"), queued(lib))
    }
}
