package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import kotlinx.serialization.PolymorphicSerializer
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals

class PushedRoutesTest : UiTest() {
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

    @Test fun everyPushedRouteIsInTheRegistry() {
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

    @Test fun placePagesAreNamedByTheirPlace() {
        val named = placePages.map(::screenName)
        assertEquals(listOf("feed", "feed", "feed", "library", "browse", "settings", "settings", "settings"), named)
    }

    @Test fun selectingADestinationPopsEveryPushedRoute() {
        for (route in samples()) {
            val stack = NavState()
            val nav = Navigator(stack, Overlays())
            nav.openSubscriptions()
            nav.openChannel(ChannelRoute("s", "c"))
            stack.push(route)
            nav.select(Destination.Feed)
            assertEquals(listOf<NavKey>(FeedRoute), stack.shown, "select left ${route::class.simpleName} on the stack")
        }
    }

    @Test fun everyRouteSurvivesTheSavedBackStack() {
        val serializer = NavBackStackSerializer(PolymorphicSerializer(NavKey::class))
        val stack = NavBackStack<NavKey>(*(placePages + samples()).toTypedArray())
        val saved = encodeToSavedState(serializer, stack, navStackConfiguration)
        assertEquals(stack.toList(), decodeFromSavedState(serializer, saved, navStackConfiguration).toList())
    }

    private val placePages = listOf(FeedRoute, SubscriptionsRoute, GroupsRoute, LibraryRoute, BrowseRoute, SettingsRoute, FailedSubscriptionsRoute, TunnelInfoRoute)
}
