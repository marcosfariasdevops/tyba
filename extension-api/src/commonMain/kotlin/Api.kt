package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

public const val API_VERSION: String = "1.6.0"

@Serializable
public enum class Capability {
    @SerialName("search") SEARCH,
    @SerialName("feed") FEED,
    @SerialName("creator") CREATOR,
    @SerialName("detail") DETAIL,
    @SerialName("streams") STREAMS,
    @SerialName("live") LIVE,
    @SerialName("segments") SEGMENTS,
}

@Serializable
public data class Manifest(
    val id: String,
    val name: String,
    val version: String,
    val minApi: String,
    val domains: List<String>,
    val capabilities: Set<Capability>,
    val userDomains: Boolean = false,
    val segmentSources: List<String> = emptyList(),
    /** Optional source icon: a `data:image/png;base64,...` URI, square, at most 64 KiB decoded. Signed with the manifest; the host never fetches icons. */
    val icon: String? = null,
)

@Serializable
public enum class ContentType {
    @SerialName("video") VIDEO,
    @SerialName("live") LIVE,
    @SerialName("podcast") PODCAST,
    @SerialName("music") MUSIC,
}

@Serializable
public data class Page<T>(val items: List<T>, val nextCursor: String? = null)

/** A browsable feed an extension offers (API 1.5.0), e.g. Trending or Recent. [id] goes back to `feed(cursor, section)`. */
@Serializable
public data class FeedSection(val id: String, val title: String)

@Serializable
public data class CreatorRef(val id: String, val name: String, val avatar: String? = null)

@Serializable
public data class Item(
    val id: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creator: CreatorRef? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    val membersOnly: Boolean = false,
)

@Serializable
public enum class CreatorTab {
    @SerialName("videos") VIDEOS,
    @SerialName("shorts") SHORTS,
    @SerialName("live") LIVE,
    @SerialName("playlists") PLAYLISTS,
    @SerialName("community") COMMUNITY,
}

@Serializable
public data class Creator(
    val id: String,
    val name: String,
    val url: String,
    val avatar: String? = null,
    val banner: String? = null,
    val description: String? = null,
    val subscribers: Long? = null,
    /** Tabs this creator has content in, in display order. Empty (1.0/1.1 extensions): the host shows Videos only, from uploads(). */
    val tabs: List<CreatorTab> = emptyList(),
)

@Serializable
public data class Chapter(
    val title: String,
    val startSeconds: Double,
    /** Optional still for the chapter (API 1.4.0); the side panel falls back to the item's thumbnail. */
    val thumbnail: String? = null,
)

@Serializable
public data class Detail(
    val item: Item,
    val description: String? = null,
    val views: Long? = null,
    /** Like count (API 1.4.0); null when the source hides it. */
    val likes: Long? = null,
    /** The source's own category for the item, e.g. "Gaming" (API 1.6.0); null when it has none. */
    val category: String? = null,
    val chapters: List<Chapter> = emptyList(),
    /** Suggested items to watch next, in the source's order ("Up next" in the player). Empty when the source has none. */
    val related: List<Item> = emptyList(),
)

@Serializable
public enum class StreamKind {
    @SerialName("progressive") PROGRESSIVE,
    @SerialName("hls") HLS,
    @SerialName("dash") DASH,
    @SerialName("video-only") VIDEO_ONLY,
    @SerialName("audio-only") AUDIO_ONLY,
}

@Serializable
public data class Stream(
    val url: String,
    val kind: StreamKind,
    val mimeType: String? = null,
    val height: Int? = null,
    val bitrate: Long? = null,
    val language: String? = null,
)

@Serializable
public data class Subtitle(val url: String, val language: String, val label: String? = null, val auto: Boolean = false)

@Serializable
public data class Streams(
    val streams: List<Stream>,
    val subtitles: List<Subtitle> = emptyList(),
    val playerHeaders: Map<String, String> = emptyMap(),
    val live: Boolean = false,
)

@Serializable
public enum class SegmentCategory {
    @SerialName("sponsor") SPONSOR,
    @SerialName("intro") INTRO,
    @SerialName("outro") OUTRO,
    @SerialName("selfpromo") SELFPROMO,
    @SerialName("interaction") INTERACTION,
    @SerialName("preview") PREVIEW,
    @SerialName("filler") FILLER,
}

@Serializable
public data class Segment(val startSeconds: Double, val endSeconds: Double, val category: SegmentCategory)

@Serializable
public data class PlaylistRef(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val itemCount: Long? = null,
    val creator: CreatorRef? = null,
)

@Serializable
public data class PollChoice(val text: String, val votePercent: Double? = null, val image: String? = null)

@Serializable
public data class Poll(val choices: List<PollChoice>, val totalVotes: Long? = null)

/** A read-only community post. [video]: an embedded video, opened like any item. [votePercent] is 0..100, null when the source hides results. */
@Serializable
public data class Post(
    val id: String,
    val url: String,
    val creator: CreatorRef? = null,
    val text: String = "",
    val publishedAtMillis: Long? = null,
    val images: List<String> = emptyList(),
    val likes: Long? = null,
    val comments: Long? = null,
    val video: Item? = null,
    val poll: Poll? = null,
    val membersOnly: Boolean = false,
)
