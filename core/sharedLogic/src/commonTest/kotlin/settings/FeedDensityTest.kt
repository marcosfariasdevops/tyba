package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FEED_MAX_GRID
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FEED_MAX_LIST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.densityState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.feedColumns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.maxColumns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.maxColumnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.minColumnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.parseFeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedDensityTest {
    private fun grid(n: Int) = FeedDensity(columns = n)
    private fun list(n: Int) = FeedDensity(list = true, columns = n)

    @Test
    fun autoFitsCardsToTheWidth() {
        assertEquals(1, feedColumns(FeedDensity.AUTO, 411))
        assertEquals(2, feedColumns(FeedDensity.AUTO, 600))
        assertEquals(5, feedColumns(FeedDensity.AUTO, 1360))
        assertEquals(1, feedColumns(FeedDensity.AUTO, 0))
        assertEquals(FEED_MAX_GRID, feedColumns(FeedDensity.AUTO, 4000))
    }

    @Test
    fun autoListAddsAColumnPer480dpUpToThree() {
        assertEquals(1, feedColumns(FeedDensity.LIST, 411))
        assertEquals(2, feedColumns(FeedDensity.LIST, 1000))
        assertEquals(3, feedColumns(FeedDensity.LIST, 4000))
    }

    @Test
    fun aFixedCountNeverGoesPastTheComfortableMaximum() {
        assertEquals(2, feedColumns(grid(4), 411))
        assertEquals(4, feedColumns(grid(4), 1360))
        assertEquals(1, feedColumns(grid(1), 1360))
        assertEquals(1, feedColumns(grid(3), 100))
        assertEquals(1, feedColumns(list(3), 411))
        assertEquals(3, feedColumns(list(3), 1360))
        assertEquals(FEED_MAX_LIST, feedColumns(list(9), 4000))
    }

    @Test
    fun maxColumnsFollowsTheWidth() {
        assertEquals(2, maxColumns(false, 411))
        assertEquals(6, maxColumns(false, 1360))
        assertEquals(1, maxColumns(true, 411))
        assertEquals(3, maxColumns(true, 1360))
    }

    @Test
    fun aPhoneGridFitsTwoColumns() {
        assertEquals(2, maxColumns(false, 360))
        assertEquals(2, maxColumns(false, 300))
        assertEquals(1, maxColumns(false, 299))
        assertEquals(1, maxColumns(false, 100))
        assertEquals(2, maxColumns(false, 411))
        assertEquals(6, maxColumns(false, 1360))
    }

    @Test
    fun aPhoneKeepsAChosenSecondColumn() {
        assertEquals(2, feedColumns(grid(2), 360))
        assertEquals(2, feedColumns(grid(4), 360))
        assertEquals(1, feedColumns(grid(1), 360))
        assertEquals(1, feedColumns(grid(3), 100))
    }

    @Test
    fun everyScreenFitsTwoColumnsOnAPhone() {
        for (screen in LayoutScreen.entries.filterNot { it.rowCard }) assertTrue(screen.maxColumnsFor(false, 360) >= 2, screen.name)
    }

    @Test
    fun aPhoneListStaysOneColumn() {
        assertEquals(1, maxColumns(true, 360))
        assertEquals(1, maxColumns(true, 411))
    }

    @Test
    fun roundTripsAndReadsTheOldNames() {
        listOf(FeedDensity.AUTO, FeedDensity.LIST, grid(3), list(2)).forEach { assertEquals(it, parseFeedDensity(it.encode())) }
        assertEquals(FeedDensity.LIST, parseFeedDensity("LIST"))
        assertEquals(grid(4), parseFeedDensity("FOUR"))
        assertEquals(FeedDensity.AUTO, parseFeedDensity(null))
        assertEquals(FeedDensity.AUTO, parseFeedDensity("nonsense"))
        assertEquals(FeedDensity.AUTO, parseFeedDensity("GRID:0"))
        assertEquals(FeedDensity.LIST, parseFeedDensity(null, FeedDensity.LIST))
    }

    @Test
    fun everyScreenHasItsOwnDeviceKey() {
        val keys = LayoutScreen.entries.map { it.setting }
        assertTrue(keys.all { it.startsWith("device.") })
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(FeedDensity.LIST, LayoutScreen.PLAYLIST.default)
    }

    @Test
    fun channelAndRemotePlaylistFollowBrowseUntilSet() = runTest {
        val lib = testGraph()
        for (screen in listOf(LayoutScreen.CHANNEL, LayoutScreen.REMOTE_PLAYLIST)) {
            lib.prefs.set(LayoutScreen.BROWSE.pref, FeedDensity.LIST)
            assertEquals(FeedDensity.LIST, lib.prefs.density(screen).first())
            lib.prefs.set(screen.pref, FeedDensity.AUTO)
            lib.prefs.set(LayoutScreen.BROWSE.pref, grid(3))
            assertEquals(FeedDensity.AUTO, lib.prefs.density(screen).first())
            assertEquals(grid(3), lib.prefs.density(LayoutScreen.BROWSE).first())
        }
    }

    @Test
    fun perScreenCardSizes() {
        assertEquals(1, LayoutScreen.SUBSCRIPTIONS.columnsFor(FeedDensity.AUTO, 411))
        assertEquals(4, LayoutScreen.PLAYLISTS.columnsFor(FeedDensity.AUTO, 1360))
        assertEquals(5, LayoutScreen.PLAYLISTS.maxColumnsFor(false, 1360))
        for (d in listOf(FeedDensity.AUTO, FeedDensity.LIST, grid(4))) for (w in listOf(0, 411, 1360)) assertEquals(feedColumns(d, w), LayoutScreen.FEED.columnsFor(d, w))
    }

    @Test
    fun aCardThatIsARowTakesAsManyColumnsAsItsTextFits() {
        fun columns(w: Int, density: FeedDensity = FeedDensity.AUTO) = LayoutScreen.SUBSCRIPTIONS.columnsFor(density, w)
        assertEquals(listOf(1, 1, 2, 3, 4), listOf(0, 374, 640, 1144, 1464).map { columns(it) })
        assertEquals(1, columns(374, grid(6)))
        assertEquals(4, columns(1144, grid(6)))
        assertEquals(1, LayoutScreen.SUBSCRIPTIONS.maxColumnsFor(false, 374))
        assertEquals(feedColumns(FeedDensity.LIST, 1144), columns(1144, FeedDensity.LIST))
    }

    @Test
    fun aCompactWindowFitsTwoCardsAcrossAPhone() {
        assertEquals(2, feedColumns(FeedDensity.AUTO, 411, compactWindow = true))
        assertEquals(2, feedColumns(FeedDensity.AUTO, 360, compactWindow = true))
        assertEquals(3, feedColumns(FeedDensity.AUTO, 599, compactWindow = true))
        assertEquals(1, feedColumns(FeedDensity.LIST, 411, compactWindow = true))
        assertEquals(1, feedColumns(grid(1), 411, compactWindow = true))
        assertEquals(2, LayoutScreen.PLAYLISTS.columnsFor(FeedDensity.AUTO, 411, compactWindow = true))
        // why: a follow's card holds its name beside its avatar, so a phone fits one
        assertEquals(1, LayoutScreen.SUBSCRIPTIONS.columnsFor(FeedDensity.AUTO, 411, compactWindow = true))
    }

    @Test
    fun densityStateStartsFromTheStoredLayout() = runTest {
        val lib = testGraph()
        lib.prefs.set(LayoutScreen.FEED.pref, grid(3))
        lib.prefs.set(LayoutScreen.BROWSE.pref, FeedDensity.LIST)
        lib.prefs.densityState(LayoutScreen.FEED).first { it == grid(3) }
        assertEquals(grid(3), lib.prefs.densityState(LayoutScreen.FEED).value)
        assertEquals(FeedDensity.LIST, lib.prefs.densityState(LayoutScreen.CHANNEL).value)
        assertEquals(LayoutScreen.HISTORY.default, lib.prefs.densityState(LayoutScreen.HISTORY).value)
    }

    @Test
    fun theComicsFeedHasItsOwnGridOfNarrowCovers() {
        assertEquals("device.feed.comics.density", LayoutScreen.FEED_COMICS.setting)
        assertEquals(FeedDensity.AUTO, LayoutScreen.FEED_COMICS.default)
        assertEquals(null, LayoutScreen.FEED_COMICS.fallback)
        assertTrue(LayoutScreen.FEED_COMICS.columnsFor(FeedDensity.AUTO, 1300) > LayoutScreen.FEED.columnsFor(FeedDensity.AUTO, 1300))
        assertEquals(2, LayoutScreen.FEED_COMICS.columnsFor(FeedDensity.AUTO, 411, compactWindow = true))
    }

    @Test
    fun searchResultsDefaultToAList() {
        assertEquals(FeedDensity.LIST, LayoutScreen.SEARCH.default)
        assertEquals(null, LayoutScreen.SEARCH.fallback)
    }

    @Test
    fun theLibrarysCoversAreOneSizeOnEveryWindow() {
        assertEquals("device.library.density", LayoutScreen.LIBRARY.setting)
        assertEquals(FeedDensity.AUTO, LayoutScreen.LIBRARY.default)
        for (phone in listOf(360, 390, 411, 430)) assertEquals(2, LayoutScreen.LIBRARY.columnsFor(FeedDensity.AUTO, phone, compactWindow = true), "$phone")
        val widths = listOf(408 to 2, 496 to 2, 596 to 3, 748 to 4, 848 to 4, 934 to 5, 1008 to 5, 1488 to 8, 2128 to 11)
        assertEquals(widths.map { it.second }, widths.map { LayoutScreen.LIBRARY.columnsFor(FeedDensity.AUTO, it.first) })
    }

    @Test
    fun theLibrarysGridHasTwoToTwelveColumns() {
        fun columns(density: FeedDensity, w: Int) = LayoutScreen.LIBRARY.columnsFor(density, w)
        assertEquals(listOf(2, 3, 8, 12), listOf(0, 411, 1008, 4000).map { LayoutScreen.LIBRARY.maxColumnsFor(false, it) })
        assertEquals(2, LayoutScreen.LIBRARY.minColumnsFor(list = false))
        assertEquals(listOf(2, 2, 12), listOf(columns(FeedDensity.AUTO, 0), columns(grid(1), 1008), columns(grid(20), 4000)))
        // why: one row across is what a phone's list is
        assertEquals(1, LayoutScreen.LIBRARY.minColumnsFor(list = true))
        assertEquals(1, columns(FeedDensity.LIST, 411))
        assertEquals(1, LayoutScreen.FEED.minColumnsFor(list = false))
    }

    @Test
    fun theLibrarysVideosFollowPlaylistContentsUntilSet() = runTest {
        val lib = testGraph()
        assertEquals(FeedDensity.LIST, lib.prefs.density(LayoutScreen.LIBRARY_VIDEOS).first())
        lib.prefs.set(LayoutScreen.PLAYLIST.pref, grid(3))
        assertEquals(grid(3), lib.prefs.density(LayoutScreen.LIBRARY_VIDEOS).first())
        lib.prefs.set(LayoutScreen.LIBRARY_VIDEOS.pref, FeedDensity.LIST)
        assertEquals(FeedDensity.LIST, lib.prefs.density(LayoutScreen.LIBRARY_VIDEOS).first())
        assertEquals(grid(3), lib.prefs.density(LayoutScreen.PLAYLIST).first())
    }
}
