package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_local
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class PlaylistOriginTest : UiTest() {
    @Test fun syncedAndLocalHeaders() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            db.playlists().insert(Playlist(name = "S", remoteSource = "yt", remoteId = "PL1", syncedAtMillis = System.currentTimeMillis(), remoteCreatorId = "UC1", remoteCreatorName = "Chan"))
            db.playlists().insert(Playlist(name = "L"))
        }
        val rename = runBlocking { getString(Res.string.playlists_rename) }
        val back = runBlocking { getString(CoreRes.string.nav_back) }
        val local = runBlocking { getString(Res.string.origin_local) }
        val syncedPrefix = runBlocking { getString(Res.string.origin_synced, "", "").substringBefore(" · ") }
        setContent { TestHost(lib) { PlaylistsScreen({}, 800.dp, SectionBar("Library", null)) } }
        waitUntilAtLeastOneExists(hasContentDescription("S, ", substring = true), 10_000)
        onNode(hasContentDescription("S, ", substring = true)).performClick()
        waitForIdle()
        onNodeWithText("Chan").assertExists()
        onNode(hasText(syncedPrefix, substring = true)).assertExists()
        onNodeWithText(rename).assertDoesNotExist()
        onNodeWithContentDescription(back).performClick()
        waitUntilAtLeastOneExists(hasContentDescription("L, ", substring = true), 10_000)
        onNode(hasContentDescription("L, ", substring = true)).performClick()
        waitForIdle()
        onNodeWithText(local).assertExists()
        onNodeWithText(rename).assertExists()
    }

    @Test fun routeWithoutCreatorDecodes() {
        val r = Json.decodeFromString<RemotePlaylistRoute>("""{"source":"a","playlistId":"b","title":"c"}""")
        assertEquals("c", r.title)
        assertNull(r.creatorId)
    }
}
