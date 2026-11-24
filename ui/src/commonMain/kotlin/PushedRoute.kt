package io.gitlab.marcosfariasdev.tyba.ui

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import kotlin.reflect.KClass

/** A page pushed over a top-level destination, which the [Navigator] pops when another destination is selected. */
internal sealed interface PushedRoute

/** How the back stack's entry of one [PushedRoute] type is recognised and read back as its route object. */
internal class PushedKind<T : PushedRoute>(val type: KClass<T>, private val matches: (NavDestination) -> Boolean, private val read: (NavBackStackEntry) -> T) {
    fun routeOf(entry: NavBackStackEntry): T? = if (matches(entry.destination)) read(entry) else null
}

private inline fun <reified T : PushedRoute> kind() = PushedKind(T::class, { it.hasRoute<T>() }, { it.toRoute<T>() })

/** The one list of pushed routes: a new [PushedRoute] needs an entry here, and `PushedRoutesTest` fails until it has one. */
internal val pushedKinds: List<PushedKind<*>> = listOf(kind<ChannelRoute>(), kind<SeriesRoute>(), kind<MediaLinkRoute>(), kind<RemotePlaylistRoute>())
