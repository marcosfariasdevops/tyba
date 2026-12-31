package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpRect
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ListItemActionsTest : UiTest() {
    private val bookmark = Bookmark(1, "test", "i", ContentType.VIDEO, "Title", "https://x/i", positionMillis = 0, note = "Note", createdAtMillis = 0)

    private val DpRect.middle get() = (top + bottom) / 2

    @Test
    fun buttonsSideBySideKeepATargetOf48dpEach() = runComposeUiTest {
        setContent { TestHost(testGraph()) { BookmarkRow(bookmark, {}, {}, {}) } }
        waitForIdle()
        val edit = onNodeWithContentDescription("Edit note").getBoundsInRoot()
        val delete = onNodeWithContentDescription("Delete bookmark").getBoundsInRoot()
        assertTrue((delete.left - edit.left).value >= 47.5f, "$edit $delete")
    }

    @Test
    fun aCollectionRowCentresItsMenuBesideItsArt() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                CollectionRow("Name", "Line", "Name, 3", {}, art = { Box(it) }, trailing = { Text("Menu", it) })
            }
        }
        waitForIdle()
        val row = onNodeWithContentDescription("Name, 3").getBoundsInRoot()
        val menu = onNodeWithText("Menu", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(row.middle.value, menu.middle.value, 1f)
    }
}
