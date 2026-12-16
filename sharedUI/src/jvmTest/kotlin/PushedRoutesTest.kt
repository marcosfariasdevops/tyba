package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PushedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pushedKinds
import io.gitlab.marcosfariasdev.tyba.sharedui.core.topLevelScreenName
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals

class PushedRoutesTest {
    // why: the marker is not sealed (each route lives in its feature package), so the registry test below compares the registry with this list
    private fun samples(): List<PushedRoute> = listOf(
        ChannelRoute("s", "c"),
        SeriesRoute("s", "id"),
        MediaLinkRoute(1),
        RemotePlaylistRoute("s", "p", "t"),
        TagRoute("s", "t", "Tag"),
        BrowseSourceRoute("s"),
        BrowseSectionRoute("s", "x"),
        BrowseResultsRoute("s", "q"),
    )

    @Test fun everyPushedRouteIsInTheRegistryThatTopReads() {
        val registered: Set<KClass<*>> = pushedKinds.map { it.type }.toSet()
        assertEquals(registered, samples().map { it::class }.toSet())
    }

    @Test fun diagnosticsNamesAreTheRouteNamesWithoutIds() {
        assertEquals(
            mapOf(
                "ChannelRoute" to "channel",
                "SeriesRoute" to "series",
                "MediaLinkRoute" to "mediaLink",
                "RemotePlaylistRoute" to "remotePlaylist",
                "TagRoute" to "tag",
                "BrowseSourceRoute" to "browseSource",
                "BrowseSectionRoute" to "browseSection",
                "BrowseResultsRoute" to "browseResults",
            ),
            pushedKinds.associate { it.type.simpleName.orEmpty() to it.name },
        )
    }

    @Test fun topLevelScreensAreNamedByTheirFirstSegment() {
        val named = listOf(Routes.FEED, Routes.SUBSCRIPTIONS, Routes.GROUPS, Routes.LIBRARY, Routes.BROWSE, Routes.SETTINGS, Routes.FAILED_SUBSCRIPTIONS, Routes.TUNNEL_INFO).map(::topLevelScreenName)
        assertEquals(listOf("feed", "feed", "feed", "library", "browse", "settings", "settings", "settings"), named)
    }

    @Test fun selectingADestinationPopsEveryPushedRoute() {
        for (route in samples()) {
            val stack = ListStack()
            val nav = Navigator(stack, Overlays())
            nav.openSubscriptions()
            nav.openChannel(ChannelRoute("s", "c"))
            stack.navigate(route)
            nav.select(Destination.Feed)
            assertEquals(listOf<Any>(Routes.FEED), stack.routes, "select left ${route::class.simpleName} on the stack")
        }
    }
}
