package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedPagerTest {
    private fun rows(n: Int) = (0 until n).map { FeedItem("rss", "i$it", "c", "C", ContentType.VIDEO, "t$it", "u$it") }

    @Test fun aFullPageGrowsTheLimitAndAFilterStartsOver() = runTest {
        val asked = mutableListOf<Int>()
        val pager = FeedPager(backgroundScope, { _, limit -> asked += limit; flowOf(rows(limit)) })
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

    @Test fun aShortFeedHasNoMoreAndNeverWaitsOnABusySource() = runTest {
        val pager = FeedPager(backgroundScope, { _, _ -> flowOf(rows(3)) })
        pager.setFilter(FeedFilter())
        runCurrent()
        assertEquals(ListEnd.NONE, pager.end.value)
    }
}
