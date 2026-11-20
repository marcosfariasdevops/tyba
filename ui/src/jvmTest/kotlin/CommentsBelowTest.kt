package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.ui.player.CommentsBelowList
import io.gitlab.marcosfariasdev.tyba.ui.player.PanelTab
import io.gitlab.marcosfariasdev.tyba.ui.player.panelTabs
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CommentsBelowTest {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "t", "u")

    private val pages = mapOf<String?, Page<Comment>>(
        null to Page(listOf(Comment("a", "first comment", CreatorRef("UC1", "@alice"), likes = 1200, replies = 2, repliesCursor = "ra", pinned = true)), "p2"),
        "p2" to Page(listOf(Comment("b", "second page comment", CreatorRef("UC2", "@owner"), byCreator = true))),
        "ra" to Page(listOf(Comment("a.1", "a reply", CreatorRef("UC3", "@carol")))),
    )

    @Test fun commentsTabOnlyWhenTheSourceHasThem() {
        assertEquals(listOf(PanelTab.CHAPTERS, PanelTab.COMMENTS, PanelTab.UP_NEXT), panelTabs(true, true, false, comments = true))
        assertEquals(listOf(PanelTab.CHAPTERS, PanelTab.UP_NEXT), panelTabs(true, true, false))
    }

    @Test fun pagesInAndExpandsReplies() = runComposeUiTest {
        val threads = CommentThreads { pages.getValue(it) }
        setContent { TestHost(testLibrary()) { CommentsBelowList(threads, item, {}, Modifier.height(600.dp)) } }
        waitUntil { runCatching { onNodeWithText("second page comment").assertExists() }.isSuccess }
        onNodeWithText("@alice").assertExists()
        onNodeWithText("Pinned").assertExists()
        onNodeWithText("1.2K", substring = true, useUnmergedTree = true).assertExists()
        onNodeWithText("Creator").assertExists()
        onNodeWithText("2 replies").performClick()
        waitUntil { runCatching { onNodeWithText("a reply").assertExists() }.isSuccess }
        onNodeWithText("Hide replies").performClick()
        waitForIdle()
        onNodeWithText("a reply").assertDoesNotExist()
    }

    @Test fun aFailedPageOffersRetry() = runComposeUiTest {
        var fail = true
        val threads = CommentThreads { if (fail) error("offline") else pages.getValue(it) }
        setContent { TestHost(testLibrary()) { CommentsBelowList(threads, item, {}, Modifier.height(600.dp)) } }
        waitUntil { runCatching { onNodeWithText("Comments could not be loaded").assertExists() }.isSuccess }
        fail = false
        onNodeWithText("Retry").performClick()
        waitUntil { runCatching { onNodeWithText("first comment").assertExists() }.isSuccess }
    }
}
