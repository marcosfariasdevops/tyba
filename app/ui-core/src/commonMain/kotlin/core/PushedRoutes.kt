package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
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

/**
 * A film's page (docs/library.md). What the card knew of the film draws the page while its source is asked, and also when the source does not answer. [marked]
 * is the source's own mark of a whole work ([ItemKind.WORK]), which a film the user saved can lack.
 */
@Serializable
data class FilmRoute(
    val source: String,
    val itemId: String,
    val title: String,
    val url: String,
    val poster: String? = null,
    val durationSeconds: Long? = null,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val sourceId: String? = null,
    val rating: ContentRating? = null,
    val marked: Boolean = false,
) : PushedRoute {
    /** The film as the card knew it. */
    fun item(): PlayItem = PlayItem(
        source, itemId, ContentType.VIDEO, title, url, creatorId, creatorName, poster, durationSeconds,
        sourceId = sourceId, kind = if (marked) ItemKind.WORK else ItemKind.MEDIA, contentRating = rating,
    )
}

/** The page of this film. */
fun PlayItem.filmRoute(): FilmRoute = FilmRoute(source, itemId, title, url, thumbnail, durationSeconds, creatorId, creatorName, sourceId, contentRating, marked = kind == ItemKind.WORK)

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
