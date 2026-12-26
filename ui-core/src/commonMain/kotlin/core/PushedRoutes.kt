package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import kotlinx.serialization.Serializable

/** One source's page over Browse (docs/library.md): one of its sections at a time as a paged grid, picked from chips. [source] is the source key. */
@Serializable
data class BrowseSourceRoute(val source: String) : PushedRoute

/** One section's page over Browse: its paged grid, with a pin action. */
@Serializable
data class BrowseSectionRoute(val source: String, val section: String) : PushedRoute

/** "See all N" of a search: the full results of [query] in one source. */
@Serializable
data class BrowseResultsRoute(val source: String, val query: String) : PushedRoute

/** The media of all the channels chosen in [source] as one list, narrowed to [filter] at first. */
@Serializable
data class JointMediaRoute(val source: String, val filter: MediaFilter) : PushedRoute

/** A channel's page, pushed over a top-level destination: [source] and [creatorId] name it, [name] and [avatar] show while it loads. */
@Serializable
data class ChannelRoute(val source: String, val creatorId: String, val name: String? = null, val avatar: String? = null) : PushedRoute

/** A media link's page (ADR 0006). */
@Serializable
data class MediaLinkRoute(val id: Long, val name: String? = null) : PushedRoute

@Serializable
data class RemotePlaylistRoute(
    val source: String,
    val playlistId: String,
    val title: String,
    val thumbnail: String? = null,
    val itemCount: Long = -1L,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val creatorAvatar: String? = null,
) : PushedRoute

/** A series page (ADR 0019); [title] and [poster] fill the header while the series loads. */
@Serializable
data class SeriesRoute(val source: String, val seriesId: String, val title: String? = null, val poster: String? = null) : PushedRoute

/** The works a source lists under one of its tags (docs/library.md). */
@Serializable
data class TagRoute(val source: String, val tagId: String, val name: String) : PushedRoute
