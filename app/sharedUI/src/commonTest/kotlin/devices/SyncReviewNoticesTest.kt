package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ReviewRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RowKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SyncReviewNoticesTest : UiTest() {
    private val mix = ReviewRow(SyncType.PLAYLISTS, RowKey("playlists", "[7]"), "me", "Mix")
    private val road = ReviewRow(SyncType.PLAYLISTS, RowKey("playlists", "[8]"), "phone", "Road trip")
    private val watched = ReviewRow(SyncType.HISTORY, RowKey("history", "[\"yt\",\"v1\"]"), "phone", "A video")
    private val names = mapOf("me" to "this device", "phone" to "Phone")

    private class Calls {
        val restored = mutableListOf<List<RowKey>>()
        val deleted = mutableListOf<List<RowKey>>()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.show(rows: List<ReviewRow>, calls: Calls) = setContent {
        TestHost(testGraph(), shell = testShell(expanded = true)) {
            Column { SyncReviewNotices(rows, { names.getValue(it) }, { calls.restored += it }, { calls.deleted += it }) }
        }
    }

    @Test
    fun eachTypeHasANoticeThatNamesTheDevices() = runComposeUiTest {
        show(listOf(mix, road, watched), Calls())
        onNodeWithTag("sync-review-playlists").assertExists()
        onNodeWithTag("sync-review-history").assertExists()
        onNodeWithText("2 rows of Playlists and bookmarks may have been deleted on another device").assertExists()
        onNodeWithText("Last changed on: this device, Phone", substring = true).assertExists()
        onNodeWithTag("sync-review-queue").assertDoesNotExist()
    }

    @Test
    fun nothingShowsWithoutRowsToReview() = runComposeUiTest {
        show(emptyList(), Calls())
        onNodeWithTag("sync-review-playlists").assertDoesNotExist()
    }

    @Test
    fun restoreAllRestoresEveryRowOfThatTypeOnly() = runComposeUiTest {
        val calls = Calls()
        show(listOf(mix, road, watched), calls)
        onNodeWithTag("sync-review-restore-all-playlists").performClick()
        assertEquals(listOf(listOf(mix.key, road.key)), calls.restored)
        assertEquals(emptyList(), calls.deleted)
    }

    @Test
    fun deleteAllAsksFirst() = runComposeUiTest {
        val calls = Calls()
        show(listOf(mix, road, watched), calls)
        onNodeWithTag("sync-review-delete-all-history").performClick()
        assertEquals(emptyList(), calls.deleted)
        onNodeWithText("Delete these History and progress rows?").assertExists()
        onAllNodesWithText("Delete all").onLast().performClick()
        assertEquals(listOf(listOf(watched.key)), calls.deleted)
    }

    @Test
    fun theListDecidesRowByRow() = runComposeUiTest {
        val calls = Calls()
        show(listOf(mix, road, watched), calls)
        onNodeWithTag("sync-review-open-playlists").performClick()
        onNodeWithTag("sync-review-dialog").assertExists()
        onNodeWithText("Road trip").assertExists()
        onNodeWithText("Last changed on Phone").assertExists()
        onNodeWithText("A video").assertDoesNotExist()
        onNodeWithTag("sync-review-restore-playlists[7]").performClick()
        onNodeWithTag("sync-review-delete-playlists[8]").performClick()
        assertEquals(listOf(listOf(mix.key)), calls.restored)
        assertEquals(listOf(listOf(road.key)), calls.deleted)
    }
}
