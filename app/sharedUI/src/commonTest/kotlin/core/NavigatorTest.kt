package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.navigation3.runtime.NavKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The expanded flag of a player, for a [Navigator] under test. */
internal class PlayerSheet(var expanded: Boolean = false) : Overlay {
    override val isOpen get() = expanded
    override fun close() {
        expanded = false
    }
    override val reopenable get() = true
    override fun reopen() {
        expanded = true
    }
}

/** A full-screen overlay that cannot be brought back, like the comic reader. */
internal class TestReader(var open: Boolean = false) : Overlay {
    override val isOpen get() = open
    override fun close() {
        open = false
    }
}

class NavigatorTest {
    private val stack = NavState()
    private val player = PlayerSheet()
    private val reader = TestReader()
    private val nav = Navigator(stack, Overlays(player, reader))
    private val channel = ChannelRoute("src", "c1", "Channel")

    private val listeners = mutableListOf<Job>()

    private fun reselections() = mutableListOf<PlaceRoot>().also { heard ->
        listeners += CoroutineScope(UnconfinedTestDispatcher()).launch(start = CoroutineStart.UNDISPATCHED) { nav.reselected.collect { heard += it } }
    }

    @AfterTest fun stopListening() = listeners.forEach { it.cancel() }

    @Test fun selectingTheFeedFromAChannelOpenedFromTheFeedPopsToTheFeedRoot() {
        nav.openSubscriptions()
        nav.openChannel(channel)
        nav.openMediaLink(MediaLinkRoute(1, "Alice"))
        nav.select(Destination.Feed)
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
    }

    @Test fun aPagesNextReleaseOpensInUpcomingOnTheFeedsRoot() {
        nav.openSubscriptions()
        nav.openChannel(channel)
        nav.openUpcoming(SubKey("src", "c1"))
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
        assertEquals(SubKey("src", "c1"), nav.upcomingFocus)
    }

    @Test fun reselectingADestinationPopsToItsRoot() {
        nav.openSubscriptions()
        nav.openGroups()
        nav.select(Destination.Feed)
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
    }

    @Test fun reselectingADestinationAtItsRootAsksItToScrollUp() {
        val heard = reselections()
        nav.select(Destination.Library)
        assertEquals(emptyList(), heard)
        nav.select(Destination.Library)
        assertEquals(listOf<PlaceRoot>(LibraryRoute), heard)
    }

    @Test fun switchingDestinationsKeepsEachOnesPagesButDropsChannels() {
        nav.openSubscriptions()
        nav.select(Destination.Library)
        assertEquals(listOf<NavKey>(FeedRoute, SubscriptionsRoute, LibraryRoute), stack.shown)
        assertEquals(Destination.Library, nav.lastDestination)
        nav.openChannel(channel)
        nav.select(Destination.Feed)
        assertEquals(listOf<NavKey>(FeedRoute, SubscriptionsRoute), stack.shown)
        nav.select(Destination.Library)
        assertEquals(listOf<NavKey>(FeedRoute, SubscriptionsRoute, LibraryRoute), stack.shown)
    }

    @Test fun backFromADestinationsOwnPageShowsTheFeedAsItWasLeft() {
        nav.openSubscriptions()
        nav.select(Destination.Library)
        nav.back()
        assertEquals(listOf<NavKey>(FeedRoute, SubscriptionsRoute), stack.shown)
        assertTrue(nav.highlighted(Destination.Feed))
    }

    @Test fun aPageLeftForSettingsIsThereWhenItsDestinationIsSelectedAgain() {
        nav.select(Destination.Library)
        nav.openChannel(channel)
        nav.openSettings()
        nav.back()
        nav.select(Destination.Library)
        assertEquals(listOf<NavKey>(FeedRoute, LibraryRoute, channel), stack.shown)
    }

    @Test fun backToThePageTheFeedWasLeftOnForSettingsHighlightsTheFeed() {
        nav.openChannel(channel)
        nav.openSettings()
        nav.select(Destination.Library)
        nav.back()
        assertEquals(channel, stack.top)
        assertTrue(nav.highlighted(Destination.Feed))
        assertFalse(nav.highlighted(Destination.Library))
    }

    @Test fun leavingSettingsForThePageAPlaceWasLeftOnHighlightsThatPlace() {
        nav.openChannel(channel)
        nav.openSettings()
        nav.select(Destination.Library)
        nav.openSettings()
        nav.select(Destination.Feed)
        assertEquals(channel, stack.top)
        assertTrue(nav.highlighted(Destination.Feed))
        assertFalse(nav.highlighted(Destination.Library))
    }

    @Test fun settingsIsANavigationDestination() {
        nav.select(Destination.Library)
        nav.openSettings()
        assertEquals(listOf<NavKey>(FeedRoute, SettingsRoute), stack.shown)
        assertFalse(Destination.entries.any(nav::highlighted))
    }

    @Test fun leavingSettingsThroughTheNavBarDropsIt() {
        nav.select(Destination.Library)
        nav.openSettings()
        nav.select(Destination.Library)
        assertEquals(listOf<NavKey>(FeedRoute, LibraryRoute), stack.shown)
        assertFalse(nav.inSettings)
    }

    @Test fun tunnelInfoIsASettingsPageAndBackReturnsToSettings() {
        nav.openSettings()
        nav.openTunnelInfo()
        assertEquals(TunnelInfoRoute, stack.top)
        assertTrue(nav.inSettings)
        nav.back()
        assertEquals(SettingsRoute, stack.top)
    }

    @Test fun leavingTunnelInfoThroughTheNavBarShapesTheStackLikeFailedSubscriptions() {
        nav.openSettings()
        nav.openFailedSubscriptions()
        nav.select(Destination.Library)
        val expected = stack.shown
        nav.select(Destination.Feed)
        nav.openSettings()
        nav.openTunnelInfo()
        nav.select(Destination.Library)
        assertEquals(expected, stack.shown)
    }

    @Test fun aPageOpenedOverSettingsKeepsSettingsHighlighted() {
        nav.openSettings()
        nav.openFailedSubscriptions()
        nav.openChannel(channel)
        assertTrue(nav.inSettings)
        Destination.entries.forEach { assertFalse(nav.highlighted(it)) }
        nav.select(Destination.Library)
        assertFalse(nav.inSettings)
        assertEquals(listOf<NavKey>(FeedRoute, LibraryRoute), stack.shown)
        assertEquals(listOf<NavKey>(SettingsRoute), stack.stack(SettingsRoute))
    }

    @Test fun settingsKeepsTheDestinationItWasOpenedFrom() {
        nav.select(Destination.Library)
        nav.openSettings()
        assertEquals(listOf<NavKey>(FeedRoute, SettingsRoute), stack.shown)
        assertFalse(Destination.entries.any(nav::highlighted))
        assertEquals(Destination.Library, nav.lastDestination)
        nav.selectSettings()
        assertEquals(listOf<NavKey>(FeedRoute, SettingsRoute), stack.shown)
        nav.select(Destination.Library)
        assertEquals(listOf<NavKey>(FeedRoute, LibraryRoute), stack.shown)
        assertTrue(nav.highlighted(Destination.Library))
    }

    @Test fun tappingSettingsAgainGoesBackToItsOwnPage() {
        nav.select(Destination.Library)
        nav.openSettings()
        nav.openFailedSubscriptions()
        nav.openChannel(channel)
        nav.selectSettings()
        assertEquals(listOf<NavKey>(SettingsRoute), stack.stack(SettingsRoute))
        assertTrue(nav.inSettings)
        assertEquals(Destination.Library, nav.lastDestination)
    }

    @Test fun settingsReopensTheSectionItWasLeftOn() {
        nav.openSettings(SettingsCategory.PLAYBACK)
        assertEquals(SettingsSection.QUALITY, nav.settingsSection)
        nav.settingsSection = SettingsSection.GESTURES
        nav.back()
        nav.selectSettings()
        assertEquals(SettingsSection.GESTURES, nav.settingsSection)
        nav.openSettings(SettingsCategory.LIBRARY)
        assertEquals(SettingsSection.FEED, nav.settingsSection)
        nav.openSettings(SettingsSection.UPDATES_SMART)
        assertEquals(SettingsSection.UPDATES_SMART, nav.settingsSection)
    }

    @Test fun telegramsPagesOpenOnceOverSettings() {
        nav.selectSettings()
        nav.openTelegram()
        nav.openTelegram()
        nav.openTelegramChannels()
        assertEquals(listOf<NavKey>(FeedRoute, SettingsRoute, TelegramAccountRoute, TelegramChannelsRoute), stack.shown)
    }

    @Test fun theHistoryOfTranslationsOpensOverThePageThatLeadsToIt() {
        nav.openChannel(channel)
        player.expanded = true
        nav.openTranslationHistory("t1")
        nav.openTranslationHistory("t1")
        assertFalse(player.expanded)
        assertEquals(listOf<NavKey>(FeedRoute, channel, TranslationHistoryRoute("t1")), stack.shown)
        nav.back()
        assertEquals(channel, stack.top)
    }

    @Test fun aLinkToASectionShowsItOverAPageOfSettings() {
        nav.openSettings()
        nav.openTranslationHistory()
        nav.openSettings(SettingsSection.AI)
        assertEquals(SettingsRoute, stack.top)
        assertEquals(SettingsSection.AI, nav.settingsSection)
    }

    @Test fun openingAPageCollapsesThePlayerButSelectingADestinationDoesNot() {
        player.expanded = true
        nav.select(Destination.Library)
        assertTrue(player.expanded)
        nav.openChannel(channel)
        assertFalse(player.expanded)
        player.expanded = true
        nav.showFeed()
        assertFalse(player.expanded)
    }

    @Test fun openingAPageClosesTheReaderToo() {
        reader.open = true
        nav.openChannel(channel)
        assertFalse(reader.open)
    }

    @Test fun mouseBackFromTheReaderClosesItAndForwardHasNothingToReopen() {
        reader.open = true
        nav.mouseBack { reader.open = false }
        nav.mouseForward()
        assertFalse(reader.open)
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
    }

    @Test fun mouseBackPopsAndForwardReopens() {
        nav.openChannel(channel)
        nav.mouseBack(nav::back)
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
        nav.mouseForward()
        assertEquals(listOf<NavKey>(FeedRoute, channel), stack.shown)
    }

    @Test fun mouseBackFromADestinationsOwnPageAndForwardReturnsToIt() {
        nav.select(Destination.Library)
        nav.mouseBack(nav::back)
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
        nav.mouseForward()
        assertEquals(listOf<NavKey>(FeedRoute, LibraryRoute), stack.shown)
        assertTrue(nav.highlighted(Destination.Library))
    }

    @Test fun mouseBackCollapsesThePlayerAndForwardExpandsIt() {
        player.expanded = true
        nav.mouseBack { player.expanded = false }
        nav.mouseForward()
        assertTrue(player.expanded)
    }

    @Test fun mouseForwardDoesNothingOnceSomethingElseOpened() {
        nav.openChannel(channel)
        nav.mouseBack(nav::back)
        nav.openSubscriptions()
        nav.mouseForward()
        assertEquals(listOf<NavKey>(FeedRoute, SubscriptionsRoute), stack.shown)
    }

    @Test fun searchingSelectsBrowseUnlessAlreadyThere() {
        val heard = reselections()
        nav.showSearch()
        nav.showSearch()
        assertEquals(BrowseRoute, stack.top)
        assertEquals(emptyList(), heard)
    }

    @Test fun searchingLeavesThePageOfASource() {
        nav.showBrowseSource("a")
        nav.select(Destination.Feed)
        nav.showSearch()
        assertEquals(BrowseRoute, stack.top)
    }

    @Test fun searchingDropsThePagesPushedOverThePlaceItLeaves() {
        nav.openChannel(channel)
        nav.showSearch()
        nav.back()
        assertEquals(listOf<NavKey>(FeedRoute), stack.shown)
    }

    @Test fun searchingFromASettingsPageLeavesSettingsAtItsRoot() {
        nav.openSettings()
        nav.openTunnelInfo()
        nav.showSearch()
        nav.openSettings()
        assertEquals(SettingsRoute, stack.top)
    }

    @Test fun aSourcePickedFromTheListTakesThePlaceOfTheOneThatShows() {
        nav.showBrowseSource("a")
        nav.openBrowseSection(BrowseSectionRoute("a", "s1"))
        nav.showBrowseSource("b")
        assertEquals(listOf<NavKey>(BrowseRoute, BrowseSourceRoute("b")), stack.stack(BrowseRoute))
        assertTrue(nav.highlighted(Destination.Browse))
        nav.back()
        assertEquals(BrowseRoute, stack.top)
    }

    @Test fun theSourceThatShowsStaysWhenItIsPickedAgain() {
        nav.showBrowseSource("a")
        val moves = stack.moves
        nav.showBrowseSource("a")
        assertEquals(moves, stack.moves)
        nav.showBrowseSource(null)
        assertEquals(listOf<NavKey>(BrowseRoute), stack.stack(BrowseRoute))
    }
}
