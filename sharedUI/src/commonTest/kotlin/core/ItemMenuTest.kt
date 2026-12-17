package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_later
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_play_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_dislike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_like
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_unlike
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ItemMenuTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun aComicMenuOffersNoQueueNorVotes() = runComposeUiTest {
        val item = PlayItem("test", "c", ContentType.COMIC, "Ch 1", "https://x/c", creatorName = "Manga")
        val graph = testGraph()
        setContent { TestHost(graph) { ItemMenu(true, {}, item, remember { testItemActions(graph).menuEvents() }) } }
        listOf(CoreRes.string.playlists_like, CoreRes.string.playlists_dislike).forEach { onAllNodesWithContentDescription(s(it)).assertCountEquals(0) }
        listOf(CoreRes.string.item_menu_queue, CoreRes.string.item_menu_play_next, CoreRes.string.item_menu_later).forEach { onAllNodesWithText(s(it)).assertCountEquals(0) }
        onNodeWithText(s(CoreRes.string.item_mark_read)).assertExists()
    }

    @Test
    fun likeToggleFlipsWhenClicked() = runComposeUiTest {
        val item = PlayItem("test", "v", ContentType.VIDEO, "Title", "https://x/v", creatorName = "Chan")
        val graph = testGraph()
        setContent { TestHost(graph) { ItemMenu(true, {}, item, remember { testItemActions(graph).menuEvents() }) } }
        onNodeWithContentDescription(s(CoreRes.string.playlists_like)).assertIsEnabled()
        onNodeWithContentDescription(s(CoreRes.string.playlists_dislike)).assertIsEnabled()
        onNodeWithContentDescription(s(CoreRes.string.playlists_like)).assertIsOff().performClick()
        onNodeWithContentDescription(s(CoreRes.string.playlists_unlike)).assertIsOn()
    }
}
