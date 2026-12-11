package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BookSpreadTest {
    @Test fun bookSpreadsFollowsFlowAndWindow() {
        assertFalse(bookSpreads(BookFlow.SCROLL, PagesPerScreen.TWO, expanded = true, landscape = true))
        assertFalse(bookSpreads(BookFlow.PAGED, PagesPerScreen.ONE, expanded = true, landscape = true))
        assertTrue(bookSpreads(BookFlow.PAGED, PagesPerScreen.TWO, expanded = false, landscape = false))
        assertFalse(bookSpreads(BookFlow.PAGED, PagesPerScreen.AUTO, expanded = false, landscape = false))
        assertTrue(bookSpreads(BookFlow.PAGED, PagesPerScreen.AUTO, expanded = true, landscape = false))
        assertTrue(bookSpreads(BookFlow.PAGED, PagesPerScreen.AUTO, expanded = false, landscape = true))
    }

    @Test fun spreadScreensPairPagesInReadingOrder() {
        assertEquals(emptyList(), bookSpreadScreens(0, spread = true, rtl = false))
        assertEquals(
            listOf(BookScreen(0, null, 0, 0), BookScreen(1, null, 1, 1), BookScreen(2, null, 2, 2)),
            bookSpreadScreens(3, spread = false, rtl = false),
        )
        assertEquals(
            listOf(BookScreen(0, 1, 0, 1), BookScreen(2, 3, 2, 3)),
            bookSpreadScreens(4, spread = true, rtl = false),
        )
        assertEquals(
            listOf(BookScreen(0, 1, 0, 1), BookScreen(2, null, 2, 2)),
            bookSpreadScreens(3, spread = true, rtl = false),
        )
        assertEquals(
            listOf(BookScreen(1, 0, 0, 1), BookScreen(null, 2, 2, 2)),
            bookSpreadScreens(3, spread = true, rtl = true),
        )
    }

    @Test fun screenOfPageFindsTheHoldingSpread() {
        val screens = bookSpreadScreens(5, spread = true, rtl = false)
        assertEquals(0, screens.screenOfPage(-1))
        assertEquals(0, screens.screenOfPage(0))
        assertEquals(0, screens.screenOfPage(1))
        assertEquals(1, screens.screenOfPage(2))
        assertEquals(1, screens.screenOfPage(3))
        assertEquals(2, screens.screenOfPage(4))
        assertEquals(2, screens.screenOfPage(99))
        assertEquals(0, emptyList<BookScreen>().screenOfPage(3))
    }

    @Test fun cycleAndSizeStepClampAtBounds() {
        assertEquals(PagesPerScreen.TWO, cyclePagesPerScreen(PagesPerScreen.AUTO))
        assertEquals(PagesPerScreen.ONE, cyclePagesPerScreen(PagesPerScreen.TWO))
        assertEquals(PagesPerScreen.AUTO, cyclePagesPerScreen(PagesPerScreen.ONE))

        assertEquals(BOOK_TEXT_SIZE_MIN, stepBookTextSize(BOOK_TEXT_SIZE_MIN, -2))
        assertEquals(20, stepBookTextSize(18, 2))
        assertEquals(BOOK_TEXT_SIZE_MAX, stepBookTextSize(BOOK_TEXT_SIZE_MAX, 4))
    }
}
