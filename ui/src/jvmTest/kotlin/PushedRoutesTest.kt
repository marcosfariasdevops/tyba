package io.gitlab.marcosfariasdev.tyba.ui

import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals

class PushedRoutesTest {
    // why: an exhaustive `when` over the sealed marker, so a new PushedRoute stops this test compiling until it is listed
    private fun samples(): List<PushedRoute> = listOf(
        ChannelRoute("s", "c"), SeriesRoute("s", "id"), MediaLinkRoute(1), RemotePlaylistRoute("s", "p", "t"),
    ).onEach { r ->
        when (r) {
            is ChannelRoute, is SeriesRoute, is MediaLinkRoute, is RemotePlaylistRoute -> Unit
        }
    }

    @Test fun everyPushedRouteIsInTheRegistryThatTopReads() {
        val registered: Set<KClass<*>> = pushedKinds.map { it.type }.toSet()
        assertEquals(PushedRoute::class.java.permittedSubclasses.map { it.kotlin }.toSet(), registered)
        assertEquals(registered, samples().map { it::class }.toSet())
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
