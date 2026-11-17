package io.gitlab.marcosfariasdev.tyba.core.library

import kotlin.test.Test
import kotlin.test.assertEquals

class FeedDensityTest {
    @Test
    fun autoFitsCardsToTheWidth() {
        assertEquals(1, feedColumns(FeedDensity.AUTO, 411))
        assertEquals(2, feedColumns(FeedDensity.AUTO, 600))
        assertEquals(5, feedColumns(FeedDensity.AUTO, 1360))
        assertEquals(1, feedColumns(FeedDensity.AUTO, 0))
    }

    @Test
    fun fixedCountIsClampedToTheMinimumCardWidth() {
        assertEquals(2, feedColumns(FeedDensity.TWO, 411))
        assertEquals(2, feedColumns(FeedDensity.FOUR, 411))
        assertEquals(4, feedColumns(FeedDensity.FOUR, 1360))
        assertEquals(1, feedColumns(FeedDensity.ONE, 1360))
        assertEquals(1, feedColumns(FeedDensity.THREE, 100))
        assertEquals(1, feedColumns(FeedDensity.LIST, 1360))
    }

    @Test
    fun parseFallsBackToTheDefault() {
        assertEquals(FeedDensity.LIST, parseFeedDensity("LIST"))
        assertEquals(FeedDensity.AUTO, parseFeedDensity(null))
        assertEquals(FeedDensity.AUTO, parseFeedDensity("nonsense"))
        assertEquals(FeedDensity.LIST, parseFeedDensity(null, LayoutScreen.DOWNLOADS.default))
    }
}
