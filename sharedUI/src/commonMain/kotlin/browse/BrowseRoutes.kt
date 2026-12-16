package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import io.gitlab.marcosfariasdev.tyba.sharedui.core.PushedRoute
import kotlinx.serialization.Serializable

/** One source's page over Browse (docs/library.md): its pinned sections as shelves, the rest as chips. [source] is the source key. */
@Serializable
internal data class BrowseSourceRoute(val source: String) : PushedRoute

/** One section's page over Browse: its paged grid, with a pin action. */
@Serializable
internal data class BrowseSectionRoute(val source: String, val section: String) : PushedRoute

/** "See all N" of a search: the full results of [query] in one source. */
@Serializable
internal data class BrowseResultsRoute(val source: String, val query: String) : PushedRoute
