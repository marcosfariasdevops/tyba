package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

public const val API_VERSION: String = "1.1.0"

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
)

@Serializable
public enum class ContentType {
    @SerialName("video") VIDEO,
    @SerialName("live") LIVE,
    @SerialName("podcast") PODCAST,
}

@Serializable
public data class Page<T>(val items: List<T>, val nextCursor: String? = null)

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
)

@Serializable
public data class Creator(
    val id: String,
    val name: String,
    val url: String,
    val avatar: String? = null,
    val banner: String? = null,
    val description: String? = null,
    val subscribers: Long? = null,
)

@Serializable
public data class Chapter(val title: String, val startSeconds: Double)

@Serializable
public data class Detail(
    val item: Item,
    val description: String? = null,
    val views: Long? = null,
    val chapters: List<Chapter> = emptyList(),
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
