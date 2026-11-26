package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CommentOrderTest {
    private fun t(id: String, likes: Long? = null, at: Long? = null, pinned: Boolean = false, hearted: Boolean = false) =
        CommentThread(Comment(id, id, publishedAtMillis = at, likes = likes, pinned = pinned, hearted = hearted))

    private fun ids(l: List<CommentThread>) = l.map { it.comment.id }
    private val both = listOf(CommentSort.TOP, CommentSort.NEWEST)

    @Test fun sourceSortPicksMatchingOrder() {
        assertEquals(CommentSort.TOP, sourceSortFor(CommentOrder.LIKED, both))
        assertEquals(CommentSort.NEWEST, sourceSortFor(CommentOrder.RECENT, both))
        assertEquals(CommentSort.TOP, sourceSortFor(CommentOrder.HEARTED, both))
    }

    @Test fun sourceSortFallsBackToFirstOffered() {
        assertEquals(CommentSort.NEWEST, sourceSortFor(CommentOrder.LIKED, listOf(CommentSort.NEWEST)))
        assertEquals(CommentSort.TOP, sourceSortFor(CommentOrder.RECENT, listOf(CommentSort.TOP)))
        assertEquals(CommentSort.NEWEST, sourceSortFor(CommentOrder.HEARTED, listOf(CommentSort.NEWEST)))
        assertNull(sourceSortFor(CommentOrder.LIKED, emptyList()))
    }

    @Test fun likedKeepsSourceOrderWhenTopOffered() {
        val l = listOf(t("a", 1), t("b", 9), t("c", 5))
        assertEquals(listOf("a", "b", "c"), ids(orderThreads(l, CommentOrder.LIKED, both)))
    }

    @Test fun likedSortsLocallyWithoutTop() {
        val l = listOf(t("a", 1), t("n"), t("b", 9), t("c", 9), t("d", 5))
        assertEquals(listOf("b", "c", "d", "a", "n"), ids(orderThreads(l, CommentOrder.LIKED, listOf(CommentSort.NEWEST))))
        assertEquals(listOf("b", "c", "d", "a", "n"), ids(orderThreads(l, CommentOrder.LIKED, emptyList())))
    }

    @Test fun recentKeepsSourceOrderWhenNewestOffered() {
        val l = listOf(t("a", at = 1), t("b", at = 9))
        assertEquals(listOf("a", "b"), ids(orderThreads(l, CommentOrder.RECENT, both)))
    }

    @Test fun recentSortsLocallyWithoutNewest() {
        val l = listOf(t("a", at = 1), t("n"), t("b", at = 9), t("c", at = 9))
        assertEquals(listOf("b", "c", "a", "n"), ids(orderThreads(l, CommentOrder.RECENT, listOf(CommentSort.TOP))))
    }

    @Test fun pinnedStayFirst() {
        val l = listOf(t("a", 1), t("p", 0, pinned = true), t("b", 9))
        assertEquals(listOf("p", "b", "a"), ids(orderThreads(l, CommentOrder.LIKED, emptyList())))
        assertEquals(listOf("p", "a", "b"), ids(orderThreads(l, CommentOrder.LIKED, both)))
        val r = listOf(t("a", at = 1), t("b", at = 9), t("p", at = 0, pinned = true))
        assertEquals(listOf("p", "b", "a"), ids(orderThreads(r, CommentOrder.RECENT, emptyList())))
    }

    @Test fun heartedKeepsOnlyHeartedInOrder() {
        val l = listOf(t("a", hearted = true), t("b"), t("p", pinned = true, hearted = true), t("c", hearted = true), t("q", pinned = true))
        assertEquals(listOf("p", "a", "c"), ids(orderThreads(l, CommentOrder.HEARTED, both)))
    }

    @Test fun orderPrefRoundTrips() {
        assertEquals("hearted", CommentOrderPref.encode(CommentOrder.HEARTED))
        assertEquals(CommentOrder.LIKED, CommentOrderPref.default)
        assertNull(CommentOrderPref.decode("bogus"))
        assertEquals(CommentOrder.RECENT, CommentOrderPref.decode("recent"))
    }
}
