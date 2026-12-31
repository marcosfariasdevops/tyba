package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TYPING_PAUSE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedPagerTest {
    private fun rows(n: Int) = (0 until n).map { FeedItem("rss", "i$it", "c", "C", ContentType.VIDEO, "t$it", "u$it") }

    @Test fun aFullPageGrowsTheLimitAndAFilterStartsOver() = runTest {
        val asked = mutableListOf<Int>()
        val pager = FeedPager(backgroundScope, { _, _, limit ->
            asked += limit
            flowOf(rows(limit))
        })
        pager.setFilter(FeedFilter())
        runCurrent()
        assertEquals(ListEnd.AUTO, pager.end.value)
        pager.nearEnd()
        runCurrent()
        assertEquals(listOf(FEED_PAGE, 2 * FEED_PAGE), asked)
        pager.setFilter(FeedFilter(groupId = 1))
        runCurrent()
        assertEquals(FEED_PAGE, pager.limit)
    }

    @Test fun aPausedPagerKeepsItsItemsAndStopsReadingUntilResumed() = runTest {
        var reads = 0
        val table = MutableStateFlow(rows(3))
        val pager = FeedPager(backgroundScope, { _, _, _ ->
            table.map {
                reads++
                it
            }
        })
        pager.setFilter(FeedFilter())
        runCurrent()
        pager.pause()
        runCurrent()
        val before = reads
        table.value = rows(4)
        runCurrent()
        assertEquals(before, reads)
        assertEquals(3, pager.items.value?.size)
        pager.resume()
        runCurrent()
        assertEquals(4, pager.items.value?.size)
    }

    @Test fun aShortFeedHasNoMoreAndNeverWaitsOnABusySource() = runTest {
        val pager = FeedPager(backgroundScope, { _, _, _ -> flowOf(rows(3)) })
        pager.setFilter(FeedFilter())
        runCurrent()
        assertEquals(ListEnd.NONE, pager.end.value)
    }

    @Test fun newerItemsAboveGrowTheLimitInsteadOfPushingShownOnesOut() = runTest {
        fun at(id: String, t: Long) = FeedItem("rss", id, "c", "C", ContentType.VIDEO, id, id, publishedAtMillis = t)
        val table = MutableStateFlow((1..5).map { at("old$it", 10L - it) })
        val pager = FeedPager(backgroundScope, { _, _, limit -> table.map { it.sortedWith(newestFirst).take(limit) } }, limit = 3)
        pager.setFilter(FeedFilter())
        runCurrent()
        val shown = pager.items.value.orEmpty().map { it.itemId }
        assertEquals(listOf("old1", "old2", "old3"), shown)
        table.value += listOf(at("new1", 20), at("new2", 21))
        runCurrent()
        assertEquals(listOf("new2", "new1") + shown, pager.items.value.orEmpty().map { it.itemId })
        assertEquals(5, pager.limit)
    }

    @Test fun anotherTextStartsOverAtOnePage() = runTest {
        val asked = mutableListOf<String>()
        val pager = FeedPager(backgroundScope, { _, text, limit ->
            asked += text
            flowOf(rows(limit))
        })
        pager.setFilter(FeedFilter())
        runCurrent()
        pager.nearEnd()
        runCurrent()
        pager.setFilter(FeedFilter(), "cats")
        advanceTimeBy(TYPING_PAUSE_MILLIS + 1)
        assertEquals(FEED_PAGE, pager.limit)
        assertEquals("cats", asked.last())
    }

    @Test fun aWordTypedAtOnceIsReadOnceWhileAPickAndAnEmptiedTextReadAtOnce() = runTest {
        val asked = mutableListOf<Pair<Long?, String>>()
        val pager = FeedPager(backgroundScope, { filter, text, limit ->
            asked += filter.groupId to text
            flowOf(rows(limit))
        })
        pager.setFilter(FeedFilter())
        runCurrent()
        for (typed in listOf("c", "ca", "cat")) {
            pager.setFilter(FeedFilter(), typed)
            runCurrent()
        }
        assertEquals(listOf<Pair<Long?, String>>(null to ""), asked)
        advanceTimeBy(TYPING_PAUSE_MILLIS + 1)
        pager.setFilter(FeedFilter(groupId = 1), "cat")
        runCurrent()
        pager.setFilter(FeedFilter(groupId = 1))
        runCurrent()
        assertEquals(listOf(null to "", null to "cat", 1L to "cat", 1L to ""), asked)
    }

    @Test fun aRestoredTextIsReadAtOnce() = runTest {
        val asked = mutableListOf<String>()
        val pager = FeedPager(backgroundScope, { _, text, limit ->
            asked += text
            flowOf(rows(limit))
        })
        pager.setFilter(FeedFilter(), "cats")
        runCurrent()
        assertEquals(listOf("cats"), asked)
    }
}
