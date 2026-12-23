package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class PlaylistOriginTest : UiTest() {
    private val more = hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))

    private fun ComposeUiTest.open(name: String, vararg playlists: Playlist) {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking { playlists.forEach { db.playlists().insert(it) } }
        setContent { TestHost(lib) { PlaylistsScreen({}, 800.dp, SectionBar("Library", null)) } }
        waitUntilAtLeastOneExists(hasContentDescription("$name, ", substring = true), 10_000)
        onNode(hasContentDescription("$name, ", substring = true)).performClick()
        waitUntilAtLeastOneExists(more, 10_000)
    }

    @Test fun aSyncedPlaylistNamesItsChannelAndCannotBeRenamed() = runComposeUiTest(900, 1200) {
        open("S", Playlist(name = "S", remoteSource = "yt", remoteId = "PL1", syncedAtMillis = System.currentTimeMillis(), remoteCreatorId = "UC1", remoteCreatorName = "Chan"))
        onNode(hasText("Chan") and hasClickAction()).assertExists()
        onNode(hasText("Synced · ", substring = true)).assertExists()
        onNode(more).performClick()
        waitUntilAtLeastOneExists(hasText("Delete playlist"), 10_000)
        onNodeWithText("Rename").assertDoesNotExist()
    }

    @Test fun aLocalPlaylistSaysSoAndCanBeRenamed() = runComposeUiTest(900, 1200) {
        open("L", Playlist(name = "L"))
        onNodeWithText("Local", substring = true).assertExists()
        onNode(more).performClick()
        waitUntilAtLeastOneExists(hasText("Rename"), 10_000)
    }

    @Test fun routeWithoutCreatorDecodes() {
        val r = Json.decodeFromString<RemotePlaylistRoute>("""{"source":"a","playlistId":"b","title":"c"}""")
        assertEquals("c", r.title)
        assertNull(r.creatorId)
    }
}
