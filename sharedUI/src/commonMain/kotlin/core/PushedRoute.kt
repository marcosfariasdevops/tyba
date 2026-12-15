package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.navigation3.runtime.NavKey
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import kotlin.reflect.KClass

/** A page pushed over a top-level place, which the [Navigator] pops when another destination is selected. */
// why: not sealed, a sealed interface takes subtypes from its own package only and each route lives in its feature package (ADR 0002); PushedRoutesTest lists them
// why: public, as the routes of the pages a ViewModel is made for are, so the platform modules' Koin checks can name them as parameters
interface PushedRoute : NavKey

/** One [PushedRoute] type: its class, its [serializer] for the saved back stack ([navKeys]) and the [name] diagnostics record for its page. */
internal class PushedKind<T : PushedRoute>(val type: KClass<T>, val name: String, val serializer: KSerializer<T>)

/** [name] is what diagnostics record for the page: the route's name, never its ids. */
private inline fun <reified T : PushedRoute> kind(name: String) = PushedKind(T::class, name, serializer<T>())

/** The one list of pushed routes: a new [PushedRoute] needs an entry here, and `PushedRoutesTest` fails until it has one. */
internal val pushedKinds: List<PushedKind<*>> = listOf(kind<ChannelRoute>("channel"), kind<SeriesRoute>("series"), kind<MediaLinkRoute>("mediaLink"), kind<RemotePlaylistRoute>("remotePlaylist"), kind<TagRoute>("tag"), kind<BrowseSourceRoute>("browseSource"), kind<BrowseSectionRoute>("browseSection"), kind<BrowseResultsRoute>("browseResults"))
