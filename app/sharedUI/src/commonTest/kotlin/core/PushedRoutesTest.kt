package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import kotlinx.serialization.PolymorphicSerializer
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals

class PushedRoutesTest : UiTest() {
    // why: the marker is not sealed (the routes live in PushedRoutes.kt), so the registry test below compares the registry with this list
    private fun samples(): List<PushedRoute> = listOf(
        ChannelRoute("s", "c"),
        SeriesRoute("s", "id"),
        FilmRoute("s", "id", "Film", "https://f.test/id"),
        MediaLinkRoute(1),
        RemotePlaylistRoute("s", "p", "t"),
        TagRoute("s", "t", "Tag"),
        BrowseSourceRoute("s"),
        BrowseSectionRoute("s", "x"),
        BrowseResultsRoute("s", "q"),
        JointMediaRoute("s", MediaFilter.VIDEOS),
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
                "FilmRoute" to "film",
                "MediaLinkRoute" to "mediaLink",
                "RemotePlaylistRoute" to "remotePlaylist",
                "TagRoute" to "tag",
                "BrowseSourceRoute" to "browseSource",
                "BrowseSectionRoute" to "browseSection",
                "BrowseResultsRoute" to "browseResults",
                "JointMediaRoute" to "jointMedia",
            ),
            pushedKinds.associate { it.type.simpleName.orEmpty() to it.name },
        )
    }

    @Test fun aFilmsRouteKeepsWhatItsCardKnew() {
        val film = PlayItem("s", "id", ContentType.VIDEO, "Film", "https://f.test/id", "c", "Studio", "https://f.test/id.jpg", 6_720, sourceId = "home", kind = ItemKind.WORK, contentRating = ContentRating.EROTICA)
        assertEquals(film, film.filmRoute().item())
        val saved = film.copy(kind = ItemKind.MEDIA)
        assertEquals(saved, saved.filmRoute().item(), "a film the user saved is not one its source marked")
    }

    @Test fun placePagesAreNamedByTheirPlace() {
        val named = placePages.map(::screenName)
        assertEquals(listOf("feed", "feed", "feed", "library", "browse", "settings", "settings", "settings", "settings", "settings", "settings", "settings", "settings"), named)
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

    private val placePages = listOf(FeedRoute, SubscriptionsRoute, GroupsRoute, LibraryRoute, BrowseRoute, SettingsRoute, FailedSubscriptionsRoute, TunnelInfoRoute, TrackerKeyRoute(TrackerService.MAL), TelegramAccountRoute, TelegramChannelsRoute, TranslationHistoryRoute(), TranslationHistoryRoute("t1"))
}
