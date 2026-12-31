package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The player's page composes again on every tick of the position; the comments under it must not. Desktop only: the tracer is global to the process. */
@OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)
class CommentsStayComposedTest {
    private class CommentTracer : CompositionTracer {
        val list = AtomicInteger()
        val comments = AtomicInteger()

        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if (".CommentsBelow (" in info) list.incrementAndGet()
            if (".CommentView (" in info) comments.incrementAndGet()
        }

        override fun traceEventEnd() = Unit

        override fun isTraceInProgress(): Boolean = true
    }

    @Test fun aTickOfThePositionComposesNoCommentAgainAndASeekReachesTheNewestCallback() = runComposeUiTest {
        val graph = testGraph()
        val feed = Page(listOf(Comment("a", "love 1:30 so much"), Comment("b", "0:00 Intro\n1:00 Middle\n2:00 End")))
        val item = PlayItem("s", "v", ContentType.VIDEO, "t", "u")
        val seeks = mutableListOf<Pair<Int, Long>>()
        var tick by mutableIntStateOf(0)
        val tracer = CommentTracer()
        Composer.setTracer(tracer)
        try {
            setContent {
                TestHost(graph) {
                    val scope = rememberCoroutineScope()
                    val threads = remember { CommentThreads(scope) { feed } }
                    val links = remember { CommentLinks(testLinkEvents(graph), testItemActions(graph).menuEvents(), {}) }
                    val page = rememberScrollState()
                    val now = tick
                    Column(Modifier.height(600.dp).verticalScroll(page)) {
                        CommentsBelow(threads, item, { seeks += now to it }, page, links, onUseChapters = { _, _ -> seeks += now to 0L })
                    }
                }
            }
            waitUntil { runCatching { onNodeWithText("love", substring = true).assertExists() }.isSuccess }
            waitForIdle()
            val before = tracer.comments.get()
            assertTrue(before >= 2, "the tracer sees the comments")
            val lists = tracer.list.get()
            repeat(3) {
                tick++
                waitForIdle()
            }
            assertTrue(tracer.list.get() >= lists + 3, "each tick reaches the list")
            assertEquals(before, tracer.comments.get())
        } finally {
            Composer.setTracer(null)
        }
        onNodeWithText("love", substring = true).performMouseInput { rightClick() }
        onNodeWithText("Jump to 1:30").performClick()
        onNodeWithText("Use 3 chapters").performClick()
        assertEquals(listOf(3 to 90_000L, 3 to 0L), seeks)
    }
}
