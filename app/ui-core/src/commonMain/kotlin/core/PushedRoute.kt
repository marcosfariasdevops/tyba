package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import kotlin.reflect.KClass

/** A page pushed over a top-level place, which the [Navigator] pops when another destination is selected. */
// why: not sealed; the routes live in core/PushedRoutes.kt so features navigate without importing each other, and PushedRoutesTest lists them
interface PushedRoute : NavKey

/** One [PushedRoute] type: its class, its [serializer] for the saved back stack ([navKeys]) and the [name] diagnostics record for its page. */
class PushedKind<T : PushedRoute>(val type: KClass<T>, val name: String, val serializer: KSerializer<T>)

/** [name] is what diagnostics record for the page: the route's name, never its ids. */
private inline fun <reified T : PushedRoute> kind(name: String) = PushedKind(T::class, name, serializer<T>())

/** The one list of pushed routes: a new [PushedRoute] needs an entry here and one in the list `PushedRoutesTest` compares it with. */
val pushedKinds: List<PushedKind<*>> = listOf(kind<ChannelRoute>("channel"), kind<SeriesRoute>("series"), kind<FilmRoute>("film"), kind<MediaLinkRoute>("mediaLink"), kind<RemotePlaylistRoute>("remotePlaylist"), kind<TagRoute>("tag"), kind<BrowseSourceRoute>("browseSource"), kind<BrowseSectionRoute>("browseSection"), kind<BrowseResultsRoute>("browseResults"), kind<JointMediaRoute>("jointMedia"))
