package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavStack
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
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

/** [NavStack] over a list, with `NavController`'s save and restore of top-level destinations. */
internal class ListStack(start: String = Routes.FEED) : NavStack {
    private class Entry(val route: Any, val id: Int)
    private var ids = 0
    private val entries = mutableListOf(Entry(start, ids++))
    private val saved = mutableMapOf<Any, List<Entry>>()
    var onNavigate: (Any) -> Unit = {}

    val routes: List<Any> get() = entries.map { it.route }
    override val top: Any? get() = entries.lastOrNull()?.route
    override val topId: Any? get() = entries.lastOrNull()?.id

    override fun navigate(route: Any, singleTop: Boolean) {
        onNavigate(route)
        if (!(singleTop && top == route)) entries += Entry(route, ids++)
    }

    override fun pop() {
        if (entries.size > 1) entries.removeAt(entries.lastIndex)
    }

    override fun popTo(route: String) {
        while (top != route) pop()
    }

    override fun switchTo(route: String) {
        val above = entries.drop(1)
        // why: NavController also files the saved pages under the start destination, the one popUpTo keeps
        if (above.isNotEmpty()) {
            above.forEach { saved[it.route] = above }
            saved.getOrPut(entries.first().route) { above }
        }
        entries.retainAll { it === entries.first() }
        val restored = saved.remove(route)?.also { pages -> saved.values.removeAll { it === pages } }
        when {
            restored != null -> entries += restored
            top != route -> entries += Entry(route, ids++)
        }
    }
}

class NavigatorTest {
    private val stack = ListStack()
    private val player = PlayerSheet()
    private val reader = TestReader()
    private val nav = Navigator(stack, Overlays(player, reader))
    private val channel = ChannelRoute("src", "c1", "Channel")

    private val listeners = mutableListOf<Job>()

    private fun reselections() = mutableListOf<String>().also { heard ->
        listeners += CoroutineScope(UnconfinedTestDispatcher()).launch(start = CoroutineStart.UNDISPATCHED) { nav.reselected.collect { heard += it } }
    }

    @AfterTest fun stopListening() = listeners.forEach { it.cancel() }

    @Test fun selectingTheFeedFromAChannelOpenedFromTheFeedPopsToTheFeedRoot() {
        nav.openSubscriptions()
        nav.openChannel(channel)
        nav.openMediaLink(MediaLinkRoute(1, "Alice"))
        nav.select(Destination.Feed)
        assertEquals(listOf<Any>(Routes.FEED), stack.routes)
    }

    @Test fun reselectingADestinationPopsToItsRoot() {
        nav.openSubscriptions()
        nav.openGroups()
        nav.select(Destination.Feed)
        assertEquals(listOf<Any>(Routes.FEED), stack.routes)
    }

    @Test fun reselectingADestinationAtItsRootAsksItToScrollUp() {
        val heard = reselections()
        nav.select(Destination.Library)
        assertEquals(emptyList(), heard)
        nav.select(Destination.Library)
        assertEquals(listOf(Routes.LIBRARY), heard)
    }

    @Test fun switchingDestinationsKeepsEachOnesPagesButDropsChannels() {
        nav.openSubscriptions()
        nav.select(Destination.Library)
        assertEquals(listOf<Any>(Routes.FEED, Routes.LIBRARY), stack.routes)
        assertEquals(Destination.Library, nav.lastDestination)
        nav.openChannel(channel)
        nav.select(Destination.Feed)
        assertEquals(listOf<Any>(Routes.FEED, Routes.SUBSCRIPTIONS), stack.routes)
        nav.select(Destination.Library)
        assertEquals(listOf<Any>(Routes.FEED, Routes.LIBRARY), stack.routes)
    }

    @Test fun settingsIsANavigationDestination() {
        nav.select(Destination.Library)
        nav.openSettings()
        assertEquals(listOf<Any>(Routes.FEED, Routes.SETTINGS), stack.routes)
        assertFalse(Destination.entries.any(nav::highlighted))
    }

    @Test fun leavingSettingsThroughTheNavBarDropsIt() {
        nav.select(Destination.Library)
        nav.openSettings()
        nav.select(Destination.Library)
        assertEquals(listOf<Any>(Routes.FEED, Routes.LIBRARY), stack.routes)
        assertFalse(nav.inSettings)
    }

    @Test fun tunnelInfoIsASettingsPageAndBackReturnsToSettings() {
        nav.openSettings()
        nav.openTunnelInfo()
        assertEquals(Routes.TUNNEL_INFO, stack.top)
        assertTrue(nav.inSettings)
        nav.back()
        assertEquals(Routes.SETTINGS, stack.top)
    }

    @Test fun leavingTunnelInfoThroughTheNavBarShapesTheStackLikeFailedSubscriptions() {
        nav.openSettings()
        nav.openFailedSubscriptions()
        nav.select(Destination.Library)
        val expected = stack.routes
        nav.select(Destination.Feed)
        nav.openSettings()
        nav.openTunnelInfo()
        nav.select(Destination.Library)
        assertEquals(expected, stack.routes)
    }

    @Test fun settingsKeepsTheDestinationItWasOpenedFrom() {
        nav.select(Destination.Library)
        nav.openSettings()
        assertEquals(listOf<Any>(Routes.FEED, Routes.SETTINGS), stack.routes)
        assertFalse(Destination.entries.any(nav::highlighted))
        assertEquals(Destination.Library, nav.lastDestination)
        nav.selectSettings()
        assertEquals(listOf<Any>(Routes.FEED, Routes.SETTINGS), stack.routes)
        nav.select(Destination.Library)
        assertEquals(listOf<Any>(Routes.FEED, Routes.LIBRARY), stack.routes)
        assertTrue(nav.highlighted(Destination.Library))
    }

    @Test fun settingsReopensTheSectionItWasLeftOn() {
        nav.openSettings(SettingsCategory.WATCHING)
        assertEquals(SettingsSection.QUALITY, nav.settingsSection)
        nav.settingsSection = SettingsSection.GESTURES
        nav.back()
        nav.selectSettings()
        assertEquals(SettingsSection.GESTURES, nav.settingsSection)
        nav.openSettings(SettingsCategory.LIBRARY)
        assertEquals(SettingsSection.SUBSCRIPTIONS, nav.settingsSection)
        nav.openSettings(SettingsSection.UPDATES_SMART)
        assertEquals(SettingsSection.UPDATES_SMART, nav.settingsSection)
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
        assertEquals(listOf<Any>(Routes.FEED), stack.routes)
    }

    @Test fun mouseBackPopsAndForwardReopens() {
        nav.openChannel(channel)
        nav.mouseBack(nav::back)
        assertEquals(listOf<Any>(Routes.FEED), stack.routes)
        nav.mouseForward()
        assertEquals(listOf<Any>(Routes.FEED, channel), stack.routes)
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
        assertEquals(listOf<Any>(Routes.FEED, Routes.SUBSCRIPTIONS), stack.routes)
    }

    @Test fun searchingSelectsBrowseUnlessAlreadyThere() {
        val heard = reselections()
        nav.showSearch()
        nav.showSearch()
        assertEquals(Routes.BROWSE, stack.top)
        assertEquals(emptyList(), heard)
    }
}
