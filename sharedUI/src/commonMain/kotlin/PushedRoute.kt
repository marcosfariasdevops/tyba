package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

/** A page pushed over a top-level destination, which the [Navigator] pops when another destination is selected. */
// why: not sealed, a sealed interface takes subtypes from its own package only and each route lives in its feature package (ADR 0002); PushedRoutesTest lists them
internal interface PushedRoute

/** How the back stack's entry of one [PushedRoute] type is recognised and read back as its route object. */
internal class PushedKind<T : PushedRoute>(val type: KClass<T>, val name: String, private val matches: (NavDestination) -> Boolean, private val read: (NavBackStackEntry) -> T) {
    fun matches(destination: NavDestination): Boolean = matches.invoke(destination)
    fun routeOf(entry: NavBackStackEntry): T? = if (matches(entry.destination)) read(entry) else null
}

/** [name] is what diagnostics record for the page: the route's name, never its ids. */
private inline fun <reified T : PushedRoute> kind(name: String) = PushedKind(T::class, name, { it.hasRoute<T>() }, { it.toRoute<T>() })

/** The one list of pushed routes: a new [PushedRoute] needs an entry here, and `PushedRoutesTest` fails until it has one. */
internal val pushedKinds: List<PushedKind<*>> = listOf(kind<ChannelRoute>("channel"), kind<SeriesRoute>("series"), kind<MediaLinkRoute>("mediaLink"), kind<RemotePlaylistRoute>("remotePlaylist"), kind<TagRoute>("tag"), kind<BrowseSourceRoute>("browseSource"), kind<BrowseSectionRoute>("browseSection"), kind<BrowseResultsRoute>("browseResults"))

/** The page's name for diagnostics: a pushed kind's own name, else the top-level route's. Never carries an id or a title. */
internal fun screenName(destination: NavDestination?): String? = destination?.let { d -> pushedKinds.firstOrNull { it.matches(d) }?.name ?: d.route?.let(::topLevelScreenName) }

/** A top-level route's first segment, so `feed/subscriptions` is `feed`. */
internal fun topLevelScreenName(route: String): String = route.substringBefore('/').substringBefore('?')

/** One source's page over Browse (docs/library.md): its pinned sections as shelves, the rest as chips. [source] is the source key. */
@Serializable
internal data class BrowseSourceRoute(val source: String) : PushedRoute

/** One section's page over Browse: its paged grid, with a pin action. */
@Serializable
internal data class BrowseSectionRoute(val source: String, val section: String) : PushedRoute

/** "See all N" of a search: the full results of [query] in one source. */
@Serializable
internal data class BrowseResultsRoute(val source: String, val query: String) : PushedRoute
