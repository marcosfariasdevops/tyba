package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlin.test.Test

/** Desktop only: on Robolectric a long press on a comment's text selects the text and opens no menu (docs/testing.md). */
@OptIn(ExperimentalTestApi::class)
class CommentTextLongPressTest {
    @Test fun aLongPressOnTheTextOpensTheMenu() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val scope = rememberCoroutineScope()
                val threads = remember { CommentThreads(scope) { Page(listOf(Comment("tl", "Timeline\n0:00 Intro\n1:00 Middle\n2:00 End"))) } }
                val page = rememberScrollState()
                Column(Modifier.height(600.dp).verticalScroll(page)) {
                    CommentsBelow(threads, PlayItem("s", "v", ContentType.VIDEO, "t", "u"), {}, page, CommentLinks(testLinkEvents(graph), testItemActions(graph).menuEvents(), {}))
                }
            }
        }
        waitUntil { runCatching { onNodeWithText("0:00 Intro", substring = true).assertExists() }.isSuccess }
        onNodeWithText("0:00 Intro", substring = true).performTouchInput { longClick() }
        onNodeWithText("Use as chapters (3)").assertExists()
    }
}
