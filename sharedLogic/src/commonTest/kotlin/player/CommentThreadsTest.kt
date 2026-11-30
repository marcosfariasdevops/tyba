package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentThreadsTest {
    private fun c(id: String, replies: String? = null) = Comment(id, "text $id", repliesCursor = replies)

    private val pages = mapOf<String?, Page<Comment>>(
        null to Page(listOf(c("a", "ra"), c("b")), "p2"),
        "p2" to Page(listOf(c("b"), c("c")), null),
        "ra" to Page(listOf(c("a.1")), "ra2"),
        "ra2" to Page(listOf(c("a.2")), null),
    )

    @Test fun withAutoloadOffEveryPageWaitsForTheButton() = runTest {
        val t = CommentThreads(backgroundScope, flowOf(false)) { pages.getValue(it) }
        runCurrent()
        assertEquals(ListEnd.BUTTON, t.end.value)
        t.nearEnd()
        runCurrent()
        assertEquals(0, t.state.value.threads.size)
        t.loadMore()
        runCurrent()
        assertEquals(2, t.state.value.threads.size)
        assertEquals(ListEnd.BUTTON, t.end.value)
        t.nearEnd()
        runCurrent()
        assertEquals(2, t.state.value.threads.size)
        t.loadMore()
        runCurrent()
        assertTrue(t.state.value.end)
        assertEquals(ListEnd.NONE, t.end.value)
    }

    @Test fun aBusySourcePausesAfterTheFirstPage() = runTest {
        val t = CommentThreads(backgroundScope, flowOf(true), { true }) { pages.getValue(it) }
        runCurrent()
        t.nearEnd()
        runCurrent()
        t.nearEnd()
        assertEquals(ListEnd.BUSY, t.end.value)
        assertEquals(2, t.state.value.threads.size)
    }

    @Test fun pagesUntilTheSourceHasNoCursorAndDropsRepeats() = runTest {
        val calls = mutableListOf<String?>()
        val t = CommentThreads(backgroundScope) {
            calls += it
            pages.getValue(it)
        }
        t.more()
        t.more()
        t.more()
        assertEquals(listOf("a", "b", "c"), t.state.value.threads.map { it.comment.id })
        assertTrue(t.state.value.end)
        assertEquals(listOf(null, "p2"), calls)
    }

    @Test fun repliesLoadOnceOnExpandAndPageOn() = runTest {
        var calls = 0
        val t = CommentThreads(backgroundScope) {
            calls++
            pages.getValue(it)
        }
        t.more()
        t.toggleReplies("a")
        assertEquals(listOf("a.1"), t.state.value.threads[0].replies.map { it.id })
        assertEquals("ra2", t.state.value.threads[0].repliesNext)
        t.moreReplies("a")
        assertEquals(listOf("a.1", "a.2"), t.state.value.threads[0].replies.map { it.id })
        t.toggleReplies("a")
        assertFalse(t.state.value.threads[0].expanded)
        t.toggleReplies("a")
        assertTrue(t.state.value.threads[0].expanded)
        assertEquals(3, calls)
    }

    @Test fun aFailedPageIsRetriedByTheNextCall() = runTest {
        var fail = true
        val t = CommentThreads(backgroundScope) { if (fail) error("offline") else pages.getValue(it) }
        t.more()
        assertTrue(t.state.value.failed)
        fail = false
        t.more()
        assertFalse(t.state.value.failed)
        assertEquals(2, t.state.value.threads.size)
    }

    @Test fun aRepeatedCursorEndsTheList() = runTest {
        val t = CommentThreads(backgroundScope) { Page(listOf(c("x$it")), "same") }
        t.more()
        t.more()
        t.more()
        assertEquals(2, t.state.value.threads.size)
        assertTrue(t.state.value.end)
    }
}
