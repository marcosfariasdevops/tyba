package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNames

/**
 * The version of the extension API this module describes, and the app speaks. A manifest's [Manifest.minApi] must have the same major
 * version and be at or below it; within a major version changes are additive only (ADR 0004).
 */
public const val API_VERSION: String = "2.8.0"

/**
 * An optional feature an extension or one of its sources declares ([Manifest.capabilities], [SourceSpec.capabilities]), so the host knows which
 * calls it may ask for: searching, feeds, channel pages, item details, playable streams, live content, skippable segments of other sources' items,
 * live chat, comments timed to the video, an audiobook's listening position and a hidden browser. A call the host can detect by itself, such as
 * `comments` or `series`, needs none.
 */
@Serializable
public enum class Capability {
    @SerialName("search")
    SEARCH,

    @SerialName("feed")
    FEED,

    @SerialName("creator")
    CREATOR,

    @SerialName("detail")
    DETAIL,

    @SerialName("streams")
    STREAMS,

    @SerialName("live")
    LIVE,

    @SerialName("segments")
    SEGMENTS,

    @SerialName("chat")
    CHAT,

    @SerialName("timed-comments")
    TIMED_COMMENTS,

    /** The source keeps the listening position of an audiobook and the host syncs it both ways through `progress` and `setProgress` (API 1.35.0, docs/library.md). */
    @SerialName("progress")
    PROGRESS,

    /** The extension may load allowlisted pages in a sandboxed host WebView for headless extraction or interactive sign-in (API 1.39.0, ADR 0003). */
    @SerialName("webview")
    WEBVIEW,
}

/**
 * What an extension declares about itself. [commentSorts] (API 1.21.0) lists the orders `comments` accepts as [CommentSort.id] values,
 * the default first; empty means the source's own order only. A [SourceSpec.commentSorts] overrides it, and unknown ids are ignored by the host.
 * [languages] (API 1.28.0): the language tags (BCP 47) the source publishes in; empty when it does not say.
 * [types] (API 1.31.0): the content types the source offers; empty when it does not say. A [SourceSpec.types] overrides it.
 * [origin]: optional, informative; older hosts ignore it, so it needs no minApi.
 * [webViewUrl] (API 1.39.0): optional starting URL for interactive WebView sessions; defaults to the extension's first allowed domain when null.
 * [audience]: the required default audience for the extension's sources.
 */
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
    /** Extensions with the same idSpace use the same item ids (e.g. two YouTube front ends), so the host shows one result per id. Null: the extension's own ids. */
    val idSpace: String? = null,
    val settings: List<SettingSpec> = emptyList(),
    val commentSorts: List<String> = emptyList(),
    // why: the bundle stays English; the host translates the texts it shows (section titles, categories, setting labels) by language tag, then by English text
    val strings: Map<String, Map<String, String>> = emptyMap(),
    val sources: List<SourceSpec> = emptyList(),
    val languages: List<String> = emptyList(),
    val types: List<ContentType> = emptyList(),
    @Serializable(with = LenientOriginSerializer::class)
    val origin: ExtensionOrigin? = null,
    val webViewUrl: String? = null,
    val audience: Audience,
)

/** Where a generated extension comes from (for example a port of a Mihon source): [name] is shown as "From [name]", [url] (http or https) is where to read or report the upstream code. The host reads nothing else from it. A blank [name] (a generator that emits other keys only) shows nothing, but never rejects the manifest. */
@Serializable
public data class ExtensionOrigin(val name: String = "", val url: String? = null)

/** Decodes an [ExtensionOrigin] and turns a malformed one into null, so a bad informative key never rejects a manifest or an index entry. */
public object LenientOriginSerializer : KSerializer<ExtensionOrigin?> {
    private val inner = ExtensionOrigin.serializer()
    override val descriptor: SerialDescriptor = inner.descriptor.nullable

    override fun deserialize(decoder: Decoder): ExtensionOrigin? {
        val json = decoder as? JsonDecoder ?: return inner.deserialize(decoder)
        val element = json.decodeJsonElement()
        return runCatching { json.json.decodeFromJsonElement(inner, element) }.getOrNull()
    }

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: ExtensionOrigin?) {
        if (value == null) encoder.encodeNull() else encoder.encodeSerializableValue(inner, value)
    }
}

/**
 * One of several sources an extension offers (API 1.14.0), shown by the host as its own entry in Browse, search and filters.
 * [id]: `[a-z][a-z0-9-]{0,31}`, unique in the manifest; the host passes it as the last argument of every call.
 * [name]: English; translated through [Manifest.strings]. [icon]: same rules as [Manifest.icon]; null or invalid uses the manifest's.
 * [capabilities]: a subset of the manifest's; empty means all of them.
 * [commentSorts] (API 1.21.0): like [Manifest.commentSorts] for this source; null uses the manifest's.
 * [languages] (API 1.28.0): like [Manifest.languages] for this source; null uses the manifest's.
 * [types] (API 1.31.0): like [Manifest.types] for this source; null uses the manifest's.
 * [audience]: this source's audience. Null uses [Manifest.audience].
 */
@Serializable
public data class SourceSpec(
    val id: String,
    val name: String,
    val icon: String? = null,
    val capabilities: Set<Capability> = emptySet(),
    val commentSorts: List<String>? = null,
    val languages: List<String>? = null,
    val types: List<ContentType>? = null,
    val audience: Audience? = null,
)

/** The audience of a source (required in manifests since API 2.0.0). Serialized lowercase (`general`, `mixed`, `adult`). */
@Serializable(with = AudienceSerializer::class)
public enum class Audience {
    /** The source hosts no adult works. */
    GENERAL,

    /** A general source that also hosts adult works, rated per item. */
    MIXED,

    /** The source hosts mostly adult works. */
    ADULT,
}

/** Writes an [Audience] as its lowercase name and reads it in any case; an unknown name reads as [Audience.ADULT]. */
public object AudienceSerializer : KSerializer<Audience> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Audience", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Audience): Unit = encoder.encodeString(value.name.lowercase())

    // why: an audience this host does not know must not slip past the user's limit
    override fun deserialize(decoder: Decoder): Audience = decoder.decodeString().let { s -> Audience.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: Audience.ADULT }
}

/**
 * How adult a work or an item is (API 1.28.0), from least to most: the four levels most catalogues use.
 * Serialized lowercase (`safe`, `suggestive`, `erotica`, `pornographic`).
 */
// why: a rating this host does not know must not slip past the user's limit, so an unknown one reads as the strictest
@Serializable(with = ContentRatingSerializer::class)
public enum class ContentRating { SAFE, SUGGESTIVE, EROTICA, PORNOGRAPHIC }

/** Writes a [ContentRating] as its lowercase name and reads it in any case; an unknown name reads as [ContentRating.PORNOGRAPHIC]. */
public object ContentRatingSerializer : KSerializer<ContentRating> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("ContentRating", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: ContentRating): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): ContentRating = decoder.decodeString().let { s -> ContentRating.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: ContentRating.PORNOGRAPHIC }
}

// why: type is text so a host skips a setting type it does not know instead of refusing a newer extension

/**
 * One user setting of the extension. The extension reads every type through `settings.get` and never writes it.
 * API 1.33.0 adds three types:
 * - `server`: an http(s) URL with an optional port and path. Only with `userDomains`. `settings.get` returns it normalised.
 *   Its host is allowed for the extension's requests, exactly for an IP literal or a single-label name.
 * - `text`: one plain line.
 * - `secret`: masked input. Stored on the device and only in encrypted backups (ADR 0008). It may not have a `default`.
 */
@Serializable
public data class SettingSpec(
    val key: String,
    val type: String,
    val title: String? = null,
    val hint: String? = null,
    val options: List<SettingOption> = emptyList(),
    val default: String? = null,
)

/** One choice of a [SETTING_CHOICE] setting: [value] is what `settings.get` returns, [title] what the user sees. */
@Serializable
public data class SettingOption(val value: String, val title: String)

/** [SettingSpec.type] of a country the user picks, or leaves automatic. */
public const val SETTING_REGION: String = "region"

/** [SettingSpec.type] of one pick among [SettingSpec.options]. */
public const val SETTING_CHOICE: String = "choice"

/** [SettingSpec.type] of a switch, whose value is `true` or `false` as text. */
public const val SETTING_TOGGLE: String = "toggle"

/** [SettingSpec.type] of the address of a server the user runs (API 1.33.0), see [SettingSpec]. */
public const val SETTING_SERVER: String = "server"

/** [SettingSpec.type] of one line of plain text (API 1.33.0). */
public const val SETTING_TEXT: String = "text"

/** [SettingSpec.type] of a masked value such as a password or token (API 1.33.0), see [SettingSpec]. */
public const val SETTING_SECRET: String = "secret"

/**
 * What an item is. [COMIC] (API 1.26.0, serialized `comic`) is a work made of page images: manga, manhwa, webtoons, comics. [BOOK] (API 1.34.0,
 * serialized `book`) is a work of reflowable text (docs/reader.md). [AUDIOBOOK] (API 1.35.0, serialized `audiobook`) is a book read aloud: its chapters are
 * the [Detail.parts], played as one continuous work (docs/library.md).
 */
// why: a newer extension's type must not fail a whole page on an older host, so an unknown one reads as VIDEO
@Serializable(with = ContentTypeSerializer::class)
public enum class ContentType { VIDEO, LIVE, PODCAST, MUSIC, COMIC, BOOK, AUDIOBOOK }

/** Writes a [ContentType] as its lowercase name and reads it in any case; an unknown name reads as [ContentType.VIDEO]. */
public object ContentTypeSerializer : KSerializer<ContentType> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("ContentType", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: ContentType): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): ContentType = decoder.decodeString().let { s -> ContentType.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: ContentType.VIDEO }
}

/** What kind of music release an [Item] is (API 2.1.0): a full album, an EP, a single or one track. Serialized lowercase (`album`, `ep`, `single`, `track`). */
// why: a newer extension's release kind must not fail a whole page on an older host, so an unknown one reads as TRACK
@Serializable(with = ReleaseKindSerializer::class)
public enum class ReleaseKind { ALBUM, EP, SINGLE, TRACK }

/** Writes a [ReleaseKind] as its lowercase name and reads it in any case; an unknown name reads as [ReleaseKind.TRACK]. */
public object ReleaseKindSerializer : KSerializer<ReleaseKind> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("ReleaseKind", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: ReleaseKind): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): ReleaseKind = decoder.decodeString().let { s -> ReleaseKind.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: ReleaseKind.TRACK }
}

/** What [Detail.parts] are called (API 1.14.0): parts of one work, or episodes. Serialized lowercase (`parts`, `episodes`). */
// why: an unknown kind from a newer extension must not fail the detail on an older host
@Serializable(with = PartsKindSerializer::class)
public enum class PartsKind { PARTS, EPISODES }

/** Writes a [PartsKind] as its lowercase name and reads it in any case; an unknown name reads as [PartsKind.PARTS]. */
public object PartsKindSerializer : KSerializer<PartsKind> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("PartsKind", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: PartsKind): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): PartsKind = decoder.decodeString().let { s -> PartsKind.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: PartsKind.PARTS }
}

/** One part or episode of an item (API 1.14.0). [id] is what `streams(id)` and `timedComments(id, ...)` take. */
@Serializable
public data class Part(val id: String, val title: String, val durationSeconds: Long? = null, val thumbnail: String? = null)

/** One page of a list: [items] in the source's order, and [nextCursor], which the host passes back for the next page; null when this is the last one. */
@Serializable
public data class Page<T>(val items: List<T>, val nextCursor: String? = null)

/** Reads a content type that may be missing; an unknown name reads as null (not declared), so a newer extension's type never fails a section list. */
@OptIn(ExperimentalSerializationApi::class)
public object OptionalContentTypeSerializer : KSerializer<ContentType?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("OptionalContentType", PrimitiveKind.STRING).nullable
    override fun serialize(encoder: Encoder, value: ContentType?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value.name.lowercase())
    }
    override fun deserialize(decoder: Decoder): ContentType? {
        if (!decoder.decodeNotNullMark()) return decoder.decodeNull()
        return decoder.decodeString().let { s -> ContentType.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } }
    }
}

/**
 * A browsable feed an extension offers (API 1.5.0), e.g. Trending or Recent. [id] goes back to `feed(cursor, section)`.
 * [type] (API 1.31.0): what the section's items are; null (or an unknown name) when the source does not say, and the host infers it.
 */
@Serializable
public data class FeedSection(
    val id: String,
    val title: String,
    @Serializable(with = OptionalContentTypeSerializer::class) val type: ContentType? = null,
)

/** One size of an image (API 1.16.0). [width]/[height] in pixels when known. */
@Serializable
public data class SizedImage(val url: String, val width: Int? = null, val height: Int? = null)

/**
 * One distinct thumbnail variant of an item (API 1.38.0): a source's A/B-tested image, a service's alternative, or the user's own.
 * [images] are its resolutions ([SizedImage]); [label] names it when the source or service does.
 */
@Serializable
public data class ThumbnailVariant(
    val id: String,
    val images: List<SizedImage> = emptyList(),
    val label: String? = null,
)

/** The channel or author credited on an item, post, comment or playlist: [id] is what `creator(id)` takes, [name] is shown, [avatar] is an image URL. */
@Serializable
public data class CreatorRef(
    val id: String,
    val name: String,
    val avatar: String? = null,
    /** Sizes of [avatar] (API 1.16.0); the host picks one by the user's setting. Empty: [avatar] is used. */
    val avatars: List<SizedImage> = emptyList(),
)

/**
 * What a card stands for (API 1.24.0): something to play, a whole series whose page the host opens, or ([WORK], API 2.8.0) a whole work in one
 * item, such as a film, whose [Item.id] goes to `detail(id)` and `streams(id)` as any item's does.
 */
// why: a kind from a newer extension must not fail a whole page on an older host, so an unknown one reads as MEDIA
@Serializable(with = ItemKindSerializer::class)
public enum class ItemKind { MEDIA, SERIES, WORK }

/** Writes an [ItemKind] as its lowercase name and reads it in any case; an unknown name reads as [ItemKind.MEDIA]. */
public object ItemKindSerializer : KSerializer<ItemKind> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("ItemKind", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: ItemKind): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): ItemKind = decoder.decodeString().let { s -> ItemKind.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: ItemKind.MEDIA }
}

/**
 * Where an entry (an episode, a chapter, a track) sits in its series (API 1.25.0, `EpisodeRef` before). [seriesId] goes to `series(id)`,
 * [sectionId] to `section(seriesId, sectionId, cursor)`. [section] and [number] are what the source shows (S2 E5, Vol. 2 Ch. 5);
 * [number] is decimal for specials such as 12.5.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
public data class EntryRef(
    val seriesId: String,
    val seriesTitle: String,
    @JsonNames("seasonId") val sectionId: String? = null,
    @JsonNames("season") val section: Int? = null,
    val number: Double? = null,
)

/** One section of a [Series] (a season, a volume, an arc or a part; API 1.25.0, `Season` before). [id] goes to `section(seriesId, id, cursor)`. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
public data class Section(
    val id: String,
    val title: String,
    val number: Int? = null,
    @JsonNames("episodeCount") val entryCount: Int? = null,
    val thumbnail: String? = null,
)

/** What a [Series] calls its sections (API 1.25.0). */
public enum class SectionTerm(public val key: String) { SEASON("season"), VOLUME("volume"), ARC("arc"), PART("part") }

/** What a [Series] calls its entries (API 1.25.0). */
public enum class EntryTerm(public val key: String) { EPISODE("episode"), CHAPTER("chapter"), ISSUE("issue"), TRACK("track") }

/**
 * A series and its sections in order (API 1.25.0, `seasons` before), what `series(id)` returns. [ongoing]: null when the source does not say.
 * [sectionLabel] and [entryLabel] name the terms (`season`, `volume`, `arc`, `part` and `episode`, `chapter`, `issue`, `track`);
 * missing or unknown, the [type] decides, see [sectionTerm] and [entryTerm].
 * [readingMode] (API 1.26.0): the source's hint for a comic, one of `vertical`, `paged-ltr`, `paged-rtl`; unknown or missing, the host picks its default (see [resolvedReadingMode]).
 * [externalIds] (API 1.27.0): the work's ids in other catalogues, scheme to id; see [Creator.externalIds] for the known schemes.
 * [languages] (API 1.28.0): the language tags its entries come in, the original first when known. [contentRating] (API 1.28.0): null when the source does not rate it.
 * [tags] (API 1.30.0): the source's genres and tags with the ids its `tagged` takes; when given the host shows them instead of [genres].
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
public data class Series(
    val id: String,
    val title: String,
    val url: String,
    val poster: String? = null,
    val banner: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val ongoing: Boolean? = null,
    val creator: CreatorRef? = null,
    val type: ContentType = ContentType.VIDEO,
    @JsonNames("seasons") val sections: List<Section> = emptyList(),
    val sectionLabel: String? = null,
    val entryLabel: String? = null,
    val readingMode: String? = null,
    val externalIds: Map<String, String> = emptyMap(),
    val languages: List<String> = emptyList(),
    val contentRating: ContentRating? = null,
    val tags: List<Tag> = emptyList(),
    /** The title as the creator wrote it (API 2.2.0), set when [title] is a translation. */
    val originalTitle: String? = null,
    /** The BCP 47 tag of the series' own original title and description (API 2.2.0), independent of [languages]. */
    val originalLanguage: String? = null,
    /** The BCP 47 tag of [title] as sent by the source (API 2.2.0). */
    val textLanguage: String? = null,
    /** The description as the creator wrote it (API 2.2.0), when the source provides it. */
    val originalDescription: String? = null,
    /** The language tags the source can translate this series' text into (API 2.2.0), in source order. */
    val textLanguages: List<String> = emptyList(),
)

/** A genre or tag of a source (API 1.30.0): [id] is what `tagged(tagId, cursor)` takes, [name] what the host shows. */
@Serializable
public data class Tag(val id: String, val name: String)

/** How a comic's pages are laid out (API 1.26.0): one continuous column, or paged left to right or right to left. */
public enum class ReadingMode(public val key: String) {
    VERTICAL("vertical"),
    PAGED_LTR("paged-ltr"),
    PAGED_RTL("paged-rtl"),
    ;

    public companion object {
        /** The mode named [key], or null for a missing or unknown one so the host picks its default. */
        public fun of(key: String?): ReadingMode? = entries.firstOrNull { it.key == key }
    }
}

/** The source's reading mode hint for this series, or null when it gives none or one this API does not know. */
public fun Series.resolvedReadingMode(): ReadingMode? = ReadingMode.of(readingMode)

/** What a content type calls the sections of a series when the series names no term: part for music, volume for comics, books and audiobooks, season otherwise. */
public fun ContentType.defaultSectionTerm(): SectionTerm = when (this) {
    ContentType.MUSIC -> SectionTerm.PART
    ContentType.COMIC, ContentType.BOOK, ContentType.AUDIOBOOK -> SectionTerm.VOLUME
    else -> SectionTerm.SEASON
}

/** What a content type calls the entries of a series when the series names no term: track for music, chapter for comics, books and audiobooks, episode otherwise. */
public fun ContentType.defaultEntryTerm(): EntryTerm = when (this) {
    ContentType.MUSIC -> EntryTerm.TRACK
    ContentType.COMIC, ContentType.BOOK, ContentType.AUDIOBOOK -> EntryTerm.CHAPTER
    else -> EntryTerm.EPISODE
}

/** The term for this series' sections: [Series.sectionLabel] when known, else the content type's default. */
public fun Series.sectionTerm(): SectionTerm = SectionTerm.entries.firstOrNull { it.key == sectionLabel } ?: type.defaultSectionTerm()

/** The term for this series' entries: [Series.entryLabel] when known, else the content type's default. */
public fun Series.entryTerm(): EntryTerm = EntryTerm.entries.firstOrNull { it.key == entryLabel } ?: type.defaultEntryTerm()

/**
 * The counts a source shows for an item (API 1.29.0), e.g. a chapter's views on MangaDex. A null field is a count the source does not show.
 */
@Serializable
public data class ItemStats(
    val views: Long? = null,
    val likes: Long? = null,
    val comments: Long? = null,
)

/**
 * One listed thing. API 1.24.0: [kind] [ItemKind.SERIES] makes it a series card whose [id] goes to `series(id)`; [entry] (API 1.25.0, `episode` before) is set when it is one entry of a series.
 * API 2.8.0: [kind] [ItemKind.WORK] makes it a whole work, such as a film, with an upright cover in [thumbnail] and its first release in [publishedAtMillis].
 * API 1.28.0: [language] is the language tag of the item's text or audio (a translated chapter: its translation's); [group] is who released this
 * version (a scanlation or fansub group), so one entry number can come several times; [contentRating] is null when the source does not rate it.
 * API 1.29.0: [stats] are the counts the source shows for the item; [unavailable] says why the source lists it but cannot open it (an empty string
 * means unavailable without a reason), and a null value means it can open. The host keeps an unavailable entry in the list, marks it and never opens it.
 * API 1.35.0: [narrators] are the people who read an audiobook aloud, shown next to its author ([creator]); empty when the source does not say.
 * API 1.37.0: [creators] are every channel the source credits (a collaboration video's co-authors), the primary [creator] among them; empty means use [creator].
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
public data class Item(
    val id: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creator: CreatorRef? = null,
    /** Every channel the source credits (API 1.37.0), the primary [creator] among them; empty means use [creator]. */
    val creators: List<CreatorRef> = emptyList(),
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    val membersOnly: Boolean = false,
    /** Sizes of [thumbnail] (API 1.16.0). Empty: [thumbnail] is used. */
    val thumbnails: List<SizedImage> = emptyList(),
    val short: Boolean = false,
    val kind: ItemKind = ItemKind.MEDIA,
    @JsonNames("episode") val entry: EntryRef? = null,
    val language: String? = null,
    val group: String? = null,
    val contentRating: ContentRating? = null,
    val stats: ItemStats? = null,
    val unavailable: String? = null,
    val narrators: List<String> = emptyList(),
    /** Every distinct thumbnail variant the source offers (API 1.38.0); empty means [thumbnail] and [thumbnails] are all there is. */
    val thumbnailVariants: List<ThumbnailVariant> = emptyList(),
    /** The title as the creator wrote it (API 2.1.0), set when [title] is a translation. */
    val originalTitle: String? = null,
    /** The BCP 47 tag of the original title and description (API 2.1.0). */
    val originalLanguage: String? = null,
    /** The BCP 47 tag of [title] as sent by the source (API 2.1.0). */
    val textLanguage: String? = null,
    /** The optional release kind for [ContentType.MUSIC] items, since API 2.1.0. */
    val releaseKind: ReleaseKind? = null,
)

/**
 * A tab of a channel's page ([Creator.tabs]). Videos come from `uploads`, shorts and live from `tabItems`, playlists from `playlists` and
 * community posts from `posts`.
 */
@Serializable
public enum class CreatorTab {
    @SerialName("videos")
    VIDEOS,

    @SerialName("shorts")
    SHORTS,

    @SerialName("live")
    LIVE,

    @SerialName("playlists")
    PLAYLISTS,

    @SerialName("community")
    COMMUNITY,
}

/**
 * A channel's header. [tags] (API 1.22.0): the source's own tags or keywords for the channel, as it shows them; empty when it has none.
 * [externalIds] (API 1.27.0): the channel's ids in other catalogues, scheme to id. Known schemes: `youtube`, `twitch`, `mal`, `anilist`,
 * `tmdb`, `tvdb`, `imdb`, `mangaupdates`, `isbn`, `wikidata`; the host reads them through [normalizedExternalIds].
 */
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
    val avatars: List<SizedImage> = emptyList(),
    val banners: List<SizedImage> = emptyList(),
    val tags: List<String> = emptyList(),
    val externalIds: Map<String, String> = emptyMap(),
)

private val schemePattern = Regex("[a-z0-9-]+")

/**
 * External ids as the host keeps them (API 1.27.0): schemes trimmed and lowercased, ids trimmed; a blank scheme or id, or a scheme
 * that is not `[a-z0-9-]+`, is dropped.
 */
public fun Map<String, String>.normalizedExternalIds(): Map<String, String> = buildMap {
    for ((scheme, id) in this@normalizedExternalIds) {
        val s = scheme.trim().lowercase()
        val i = id.trim()
        if (i.isNotEmpty() && schemePattern.matches(s)) put(s, i)
    }
}

/** A named point inside an item ([Detail.chapters]): [title] starts at [startSeconds] from the beginning. */
@Serializable
public data class Chapter(
    val title: String,
    val startSeconds: Double,
    /** Optional still for the chapter (API 1.4.0); the side panel falls back to the item's thumbnail. */
    val thumbnail: String? = null,
)

/** What `detail(id)` returns: the [item] itself and what its page shows about it. */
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
    /** The item's parts or episodes in play order (API 1.14.0). Non-empty: the host plays `streams(part.id)`, never `streams(item.id)`. */
    val parts: List<Part> = emptyList(),
    val partsKind: PartsKind = PartsKind.PARTS,
    /** Who reads an audiobook aloud (API 1.35.0); empty: the host shows [Item.narrators]. */
    val narrators: List<String> = emptyList(),
    /** The description as the creator wrote it (API 2.1.0), when the source provides it. */
    val originalDescription: String? = null,
    /** The language tags the source can translate this item's text into (API 2.1.0), in source order. */
    val textLanguages: List<String> = emptyList(),
    /** The year a work ([ItemKind.WORK]) came out (API 2.8.0). */
    val year: Int? = null,
    /** The names of a work's genres (API 2.8.0). */
    val genres: List<String> = emptyList(),
)

/** An item's or series' text in the requested language (API 2.1.0), returned by `localizedText(itemId, language)` or `localizedSeriesText(seriesId, language)` (API 2.2.0). */
@Serializable
public data class LocalizedText(
    /** The title in the requested language (API 2.1.0). */
    val title: String,
    /** The description in the requested language (API 2.1.0), if available. */
    val description: String? = null,
)

/**
 * Where the source last saw the listening of an audiobook (API 1.35.0), what `progress(itemId)` returns: the chapter ([partId], a [Part.id]) and the
 * position in it, when that was, and the chapters heard to the end. [updatedAtMillis] is the source's own write time of this progress, epoch
 * milliseconds on the source's clock, and must change whenever the progress does. Since that clock may differ from the device's, the host compares
 * it with its own time only the first time a device reads a book; after that it resumes from the source's place when [updatedAtMillis] differs from
 * the one it last read, unless the place is the echo of its own last `setProgress`.
 */
@Serializable
public data class ListeningProgress(
    val partId: String? = null,
    val positionSeconds: Double = 0.0,
    val updatedAtMillis: Long = 0,
    val finishedPartIds: List<String> = emptyList(),
)

/** One page image of a chapter (API 1.26.0). [width]/[height] in pixels when known, so the host can lay out before the image loads. */
@Serializable
public data class PageImage(
    val url: String,
    val width: Int? = null,
    val height: Int? = null,
    /** Optional declarative image reconstruction (API 2.4.0). */
    val descramble: PageDescramble? = null,
)

/** Reconstructs a page on a [width] by [height] pixel canvas. An empty [rects] list keeps the decoded pixels in place. */
@Serializable
public data class PageDescramble(
    val width: Int,
    val height: Int,
    val rects: List<DescrambleRect> = emptyList(),
    /** Repeating byte mask applied before decode, as hex (optional `hex:` prefix) or standard padded `base64:`. */
    val xorKey: String? = null,
)

/** Copies a tile of [sw] by [sh] original pixels from ([sx], [sy]) to ([dx], [dy]) without scaling. */
@Serializable
public data class DescrambleRect(val sx: Int, val sy: Int, val sw: Int, val sh: Int, val dx: Int, val dy: Int)

/** What `pages(itemId)` returns (API 1.26.0): a chapter's [images] in reading order, and [headers] sent with every image request of that chapter. */
@Serializable
public data class Pages(val images: List<PageImage>, val headers: Map<String, String> = emptyMap())

/**
 * What `book(itemId)` returns (API 1.34.0), exactly one of two shapes: [epub], an http(s) URL of an EPUB file holding the whole entry, or
 * [html], the entry's text as an HTML or XHTML fragment whose relative links and images resolve against [baseUrl]. [headers] go with the
 * EPUB request and every image request of the entry.
 */
@Serializable
public data class BookContent(val epub: String? = null, val html: String? = null, val baseUrl: String? = null, val headers: Map<String, String> = emptyMap())

/**
 * How a [Stream] is delivered: one file with picture and sound (`progressive`), an HLS or DASH manifest, or a file holding only the picture
 * (`video-only`) or only the sound (`audio-only`).
 */
@Serializable
public enum class StreamKind {
    @SerialName("progressive")
    PROGRESSIVE,

    @SerialName("hls")
    HLS,

    @SerialName("dash")
    DASH,

    @SerialName("video-only")
    VIDEO_ONLY,

    @SerialName("audio-only")
    AUDIO_ONLY,
}

/**
 * One way to play an item: [url] of the given [kind], with what the source knows to choose between variants: the picture's [height] in pixels,
 * the [bitrate] in bits per second, the [mimeType] and the [language] tag of the audio.
 */
@Serializable
public data class Stream(
    val url: String,
    val kind: StreamKind,
    val mimeType: String? = null,
    val height: Int? = null,
    val bitrate: Long? = null,
    val language: String? = null,
    /** Audio track name as the source shows it, e.g. "English (original)" (API 1.13.0). */
    val label: String? = null,
    /** The source's original audio, as opposed to a dub (API 1.13.0). */
    val original: Boolean = false,
)

/**
 * [translateUrl] (API 1.13.0): this track machine-translated into any of [Streams.translations],
 * with `{lang}` standing for the target language tag.
 */
@Serializable
public data class Subtitle(
    val url: String,
    val language: String,
    val label: String? = null,
    val auto: Boolean = false,
    val translateUrl: String? = null,
    /** The file's format (API 1.14.0): one of SUBTITLE_FORMATS or another name; null: the host works it out from the URL and the content. */
    val format: String? = null,
)

/** The names of [Subtitle.format] the host knows: WebVTT, SubRip, ASS/SSA, TTML and Bilibili's BCC. */
public val SUBTITLE_FORMATS: List<String> = listOf("vtt", "srt", "ass", "ttml", "bcc")

/**
 * What the player will do with the streams it asks for (API 2.6.0), read by a script as the `playback` global while `streams` runs. A hint: the answer still
 * holds every variant, since a change of quality asks for nothing. [maxHeight] is the tallest picture that will play (null: the tallest there is),
 * [audioLanguage] and [subtitleLanguages] are what the user wants most first, and [failedUrls] are the addresses of this item that did not play.
 */
@Serializable
public data class PlaybackHint(
    val maxHeight: Int? = null,
    val audioLanguage: String? = null,
    val subtitleLanguages: List<String> = emptyList(),
    val failedUrls: List<String> = emptyList(),
)

/**
 * What `streams(id)` returns: every variant in [streams] and the [subtitles]. [playerHeaders] are sent with the media requests; [live] marks a
 * broadcast in progress.
 */
@Serializable
public data class Streams(
    val streams: List<Stream>,
    val subtitles: List<Subtitle> = emptyList(),
    /** Language tags a [Subtitle.translateUrl] can produce (API 1.13.0). */
    val translations: List<String> = emptyList(),
    val playerHeaders: Map<String, String> = emptyMap(),
    val live: Boolean = false,
)

/**
 * Why a [Segment] can be skipped: paid promotion, opening, ending, the creator's own promotion, a reminder to like or subscribe, a preview,
 * filler, or a recap.
 */
@Serializable
public enum class SegmentCategory {
    @SerialName("sponsor")
    SPONSOR,

    @SerialName("intro")
    INTRO,

    @SerialName("outro")
    OUTRO,

    @SerialName("selfpromo")
    SELFPROMO,

    @SerialName("interaction")
    INTERACTION,

    @SerialName("preview")
    PREVIEW,

    @SerialName("filler")
    FILLER,

    /** A recap of earlier episodes (API 1.32.0). */
    @SerialName("recap")
    RECAP,
}

/** A part of an item from [startSeconds] to [endSeconds] that may be skipped, from the `segments` call of an extension with [Capability.SEGMENTS]. */
@Serializable
public data class Segment(val startSeconds: Double, val endSeconds: Double, val category: SegmentCategory)

/**
 * Where the host opens the chat socket (API 1.9.0): a `wss://` URL on an allowed host, and text frames to send right after connecting.
 * Exactly one of [url] or [unavailable]: [unavailable] is a reason shown in the chat tab when chat is declared but switched off; no socket is opened.
 */
@Serializable
public data class ChatEndpoint(
    val url: String? = null,
    val send: List<String> = emptyList(),
    val unavailable: String? = null,
    /** API 1.14.0: every received frame reaches chatParse base64-encoded, and every `send`/`reply` entry is base64 sent as a binary frame. */
    val binary: Boolean = false,
)

/** A user badge (moderator, subscriber, ...). [image]: a URL the host loads like a thumbnail; null shows [name] as a small label. */
@Serializable
public data class ChatBadge(val name: String, val image: String? = null)

/** An emote inside a chat message: [name] is its text, [image] the URL of its picture. */
@Serializable
public data class ChatEmote(val name: String, val image: String)

/** One run of a message: exactly one of [text] or [emote] is set. */
@Serializable
public data class ChatPart(val text: String? = null, val emote: ChatEmote? = null)

/** [color]: the author's colour as `#RRGGBB`, null for the host's default. */
@Serializable
public data class ChatMessage(
    val id: String,
    val author: String,
    val color: String? = null,
    val badges: List<ChatBadge> = emptyList(),
    val parts: List<ChatPart> = emptyList(),
    val timeMillis: Long,
)

/** What `chatParse(frames)` returns: the messages in those frames, and text frames to send back (e.g. an IRC PONG). */
@Serializable
public data class ChatBatch(val messages: List<ChatMessage> = emptyList(), val reply: List<String> = emptyList())

/** A playlist as listed: [id] is what `playlist(id, cursor)` takes, [url] its page, [itemCount] how many entries the source says it has. */
@Serializable
public data class PlaylistRef(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val itemCount: Long? = null,
    val creator: CreatorRef? = null,
    /** Up to the first few item thumbnails, for the playlist's mosaic (API 1.15.0). Empty: the host fetches the first page itself. */
    val thumbnails: List<String> = emptyList(),
)

/** What a URL names (API 1.17.0). */
// why: a kind from a newer extension must not fail the call on an older host; OTHER is a claim the host cannot open, so it treats the link as unclaimed
@Serializable(with = UrlKindSerializer::class)
public enum class UrlKind { ITEM, CREATOR, PLAYLIST, SERIES, OTHER }

/** Writes a [UrlKind] as its lowercase name and reads it in any case; an unknown name reads as [UrlKind.OTHER]. */
public object UrlKindSerializer : KSerializer<UrlKind> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("UrlKind", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: UrlKind): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): UrlKind = decoder.decodeString().let { s -> UrlKind.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: UrlKind.OTHER }
}

/**
 * The answer of `resolveUrl(url)` (API 1.17.0) and `resolveHandle(handle)` (API 1.36.0, docs/library.md): the item, creator, playlist or series (API 1.24.0) a link or `@handle` names.
 * [id] is what `detail`/`streams`, `creator` or `playlist` take for that [kind]. [timeSeconds]: a start time the link carries (`t=`), items only.
 */
@Serializable
public data class UrlTarget(val kind: UrlKind, val id: String, val timeSeconds: Double? = null)

/** One answer of a [Poll]: its [text], an optional [image], and [votePercent] from 0 to 100, null when the source hides results. */
@Serializable
public data class PollChoice(val text: String, val votePercent: Double? = null, val image: String? = null)

/** A poll in a community [Post]; [totalVotes] is null when the source does not show it. */
@Serializable
public data class Poll(val choices: List<PollChoice>, val totalVotes: Long? = null)

/** A read-only community post. [video]: an embedded video, opened like any item. [votePercent] is 0..100, null when the source hides results. */
@Serializable
public data class Post(
    val id: String,
    val url: String,
    val creator: CreatorRef? = null,
    /** Every channel the source credits (API 1.37.0), the primary [creator] among them; empty means use [creator]. */
    val creators: List<CreatorRef> = emptyList(),
    val text: String = "",
    val publishedAtMillis: Long? = null,
    val images: List<String> = emptyList(),
    val likes: Long? = null,
    val comments: Long? = null,
    val video: Item? = null,
    val poll: Poll? = null,
    val membersOnly: Boolean = false,
)

/** Where a [TimedComment] is drawn: scrolling across the video, or held at the top or bottom. Serialized lowercase. */
@Serializable(with = CommentPositionSerializer::class)
public enum class CommentPosition { SCROLL, TOP, BOTTOM }

/** Writes a [CommentPosition] as its lowercase name and reads it in any case; an unknown name reads as [CommentPosition.SCROLL]. */
public object CommentPositionSerializer : KSerializer<CommentPosition> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("CommentPosition", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: CommentPosition): Unit = encoder.encodeString(value.name.lowercase())
    override fun deserialize(decoder: Decoder): CommentPosition = decoder.decodeString().let { s -> CommentPosition.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: CommentPosition.SCROLL }
}

/** A comment shown at a point of the video (API 1.14.0). [color]: `#RRGGBB`, null for white. */
@Serializable
public data class TimedComment(
    val id: String,
    val text: String,
    val atSeconds: Double,
    val color: String? = null,
    val author: String? = null,
    val position: CommentPosition = CommentPosition.SCROLL,
)

/** What `timedComments(id, fromSeconds)` returns: comments with atSeconds in [fromSeconds, untilSeconds); [untilSeconds] null = to the end. */
@Serializable
public data class TimedComments(val comments: List<TimedComment> = emptyList(), val untilSeconds: Double? = null)

/**
 * An order of the comments below the video (API 1.21.0), advertised in [Manifest.commentSorts] and passed as the third argument of `comments`.
 * [id] is the wire text; [TOP] is the source's ranking (most liked or relevant first), [NEWEST] the latest first.
 */
public enum class CommentSort(public val id: String) {
    TOP("top"),
    NEWEST("newest"),
    ;

    public companion object {
        /** The sort named [id], or null for an id this API does not know. */
        public fun of(id: String): CommentSort? = entries.firstOrNull { it.id == id }
    }
}

/**
 * A comment below the video (API 1.18.0), from the optional `comments(id, cursor)` call.
 * [repliesCursor]: passed as `cursor` it returns this comment's replies; null when it has none.
 * [byCreator]: written by the video's own channel. Counts are null when the source hides them.
 */
@Serializable
public data class Comment(
    val id: String,
    val text: String,
    val author: CreatorRef? = null,
    val publishedAtMillis: Long? = null,
    val likes: Long? = null,
    val replies: Long? = null,
    val repliesCursor: String? = null,
    val pinned: Boolean = false,
    val byCreator: Boolean = false,
    val hearted: Boolean = false,
)

/**
 * Parameters passed to `webview.load(url, opts)` (API 1.39.0, ADR 0003).
 * Since API 2.3.0, [captureResponseBody] opts into bounded response bodies on matched intercepted requests,
 * exposed through [InterceptedRequest.responseBody].
 */
@Serializable
public data class WebViewRequest(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val waitForSelector: String? = null,
    val script: String? = null,
    val intercept: List<String> = emptyList(),
    val timeoutMillis: Long? = null,
    /** Capture bounded response bodies for matched SPA fetch/XHR responses (API 2.3.0); false by default. */
    val captureResponseBody: Boolean = false,
    /** Code run in the top frame before the page's own scripts, in the hidden browser only (API 2.7.0). */
    val initScript: String? = null,
)

/**
 * One sub-resource request observed by `webview.load` matching `intercept` (API 1.39.0, ADR 0003).
 * Since API 2.3.0, matched SPA fetch/XHR responses can add [responseStatus], a bounded [responseBody] when
 * [WebViewRequest.captureResponseBody] is set, and [responseBodyTruncated] when that body reached a host cap.
 */
@Serializable
public data class InterceptedRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    /** HTTP response status when observed (API 2.3.0). */
    val responseStatus: Int? = null,
    /** Bounded response body text captured only when [WebViewRequest.captureResponseBody] is set (API 2.3.0). */
    val responseBody: String? = null,
    /** True when [responseBody] was cut or dropped at a host response-body cap (API 2.3.0). */
    val responseBodyTruncated: Boolean = false,
    /** Response headers the page could read, captured with [WebViewRequest.captureResponseBody]; never set-cookie (API 2.7.0). */
    val responseHeaders: Map<String, String> = emptyMap(),
)

/** One HTTP cookie held in an extension's isolated WebView cookie jar (API 1.39.0, ADR 0003). */
@Serializable
public data class WebViewCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAtMillis: Long? = null,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
)

/** Result returned by `webview.load` (API 1.39.0, ADR 0003). */
@Serializable
public data class WebViewResult(
    val url: String,
    val html: String = "",
    val scriptResult: String? = null,
    val intercepted: List<InterceptedRequest> = emptyList(),
    val userAgent: String? = null,
    /** Why [WebViewRequest.script] threw or rejected, so [scriptResult] is null (API 2.7.0). */
    val scriptError: String? = null,
)
