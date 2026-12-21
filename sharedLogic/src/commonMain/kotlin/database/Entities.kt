package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.hasDuration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

public const val RSS_SOURCE: String = "rss"
public const val YOUTUBE_SOURCE: String = "youtube"

public data class SubKey(val source: String, val creatorId: String)

/** What a subscription follows (ADR 0019): a channel's uploads, or a series' latest section. For [SERIES], [Subscription.creatorId] is the series id. */
public enum class SubscriptionKind { CHANNEL, SERIES }

@Entity(tableName = "subscriptions", primaryKeys = ["source", "creatorId"])
public data class Subscription(
    val source: String,
    val creatorId: String,
    val name: String,
    val url: String? = null,
    val avatar: String? = null,
    val addedAtMillis: Long = 0,
    val lastRefreshMillis: Long? = null,
    val lastError: String? = null,
    /** When "always archive" was set (grill §5); null = off. */
    val alwaysArchiveSinceMillis: Long? = null,
    /** The channel's category (most common among its newest items), set once by auto-grouping (AutoCategory.kt); null = not looked at yet, "" = none. */
    val category: String? = null,
    /** The median gap between the channel's known uploads ([io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.uploadCadence]), kept for the feed's frequency filter; null under 3 known uploads. */
    val uploadGapMillis: Long? = null,
    /** The content type most of its feed items have ([ContentType.name]), which picks the frequency buckets; null before a round writes it or without items. */
    val family: String? = null,
    /** Whether this channel's new uploads notify: follow [io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref], always, or never; stored as 0, 1 and 2 (the old muted/on flag was 0 and 1). */
    @ColumnInfo(defaultValue = "1") val notify: NotifyMode = NotifyMode.DEFAULT,
    /** The channel's description on its source, for group rules (docs/library.md); null = not fetched yet, "" = it has none. */
    val description: String? = null,
    /** The source's tags for the channel (Creator.tags), for group rules, one per line ([tagList]). */
    @ColumnInfo(defaultValue = "") val tags: String = "",
    @ColumnInfo(defaultValue = "'CHANNEL'") val kind: SubscriptionKind = SubscriptionKind.CHANNEL,
    /** Whether the Inbox shows this follow's pending entries (docs/library.md); they are recorded either way, and [notify] does not change it. */
    @ColumnInfo(defaultValue = "1") val showInInbox: Boolean = true,
)

public val Subscription.key: SubKey get() = SubKey(source, creatorId)

/** [Subscription.tags] as a list. */
public val Subscription.tagList: List<String> get() = tags.split('\n').filter { it.isNotBlank() }

/** How [Subscription.tags] stores [tags]: one per line, blank ones and line breaks inside a tag dropped. */
internal fun tagsText(tags: List<String>): String = tags.map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.joinToString("\n")

@Entity(tableName = "user_groups")
public data class Group(
    @PrimaryKey(autoGenerate = true) val id: Long = newRowId(),
    val name: String,
    val position: Int,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    val allChannels: Boolean = false,
    /** The source category this group collects when auto-grouping is on; it survives a rename. */
    val autoCategory: String? = null,
    /** The fields [rule] matches; empty: no rule (docs/library.md). */
    @ColumnInfo(defaultValue = "") val ruleFields: Set<RuleField> = emptySet(),
    /** Comma-separated terms, or one regex when [ruleRegex]; blank: no rule. */
    @ColumnInfo(defaultValue = "") val ruleText: String = "",
    @ColumnInfo(defaultValue = "0") val ruleRegex: Boolean = false,
)

/** A category belongs to the app: its members come from the source, and the user can only hide it, copy it or take channels out. */
public val Group.isCategory: Boolean get() = autoCategory != null

@Entity(
    tableName = "group_members",
    primaryKeys = ["groupId", "source", "creatorId"],
    foreignKeys = [
        ForeignKey(Group::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("source", "creatorId")],
)
public data class GroupMember(val groupId: Long, val source: String, val creatorId: String)

/** A channel taken out of a user group: it stays out even when the group's rule matches it or it was added (docs/library.md). */
@Entity(
    tableName = "group_bans",
    primaryKeys = ["groupId", "source", "creatorId"],
    foreignKeys = [
        ForeignKey(Group::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("source", "creatorId")],
)
public data class GroupBan(val groupId: Long, val source: String, val creatorId: String)

/** A rule group leaving out the channels of another user group (docs/library.md). */
@Entity(
    tableName = "group_exclusions",
    primaryKeys = ["groupId", "excludedGroupId"],
    foreignKeys = [
        ForeignKey(Group::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Group::class, ["id"], ["excludedGroupId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("excludedGroupId")],
)
public data class GroupExclusion(val groupId: Long, val excludedGroupId: Long)

@Entity(
    tableName = "feed_items",
    primaryKeys = ["source", "itemId"],
    foreignKeys = [ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE)],
    indices = [
        Index("source", "creatorId", "type", "publishedAtMillis", "fetchedAtMillis"), Index("publishedAtMillis"), Index("firstSeenAtMillis"),
        Index(value = ["publishedAtMillis", "fetchedAtMillis", "source", "itemId"], orders = [Index.Order.DESC, Index.Order.DESC, Index.Order.ASC, Index.Order.ASC]),
    ],
)
public data class FeedItem(
    override val source: String,
    override val itemId: String,
    override val creatorId: String,
    override val creatorName: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    val fetchedAtMillis: Long = 0,
    /** When this device or a peer first stored the item; stable across refreshes. */
    @ColumnInfo(defaultValue = "0") val firstSeenAtMillis: Long = 0,
    @ColumnInfo(defaultValue = "0") override val membersOnly: Boolean = false,
    @ColumnInfo(defaultValue = "0") val short: Boolean = false,
    /** Podcasting 2.0 `podcast:chapters` URL (docs/library.md); RSS items only. */
    val chaptersUrl: String? = null,
    /** Podcasting 2.0 `podcast:transcript` entries, encoded by [io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.encodeTranscripts]; RSS items only. */
    val transcripts: String? = null,
    /** Which entry of which series this item is (API 1.24.0); null for anything else. */
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** Every channel the item credits (API 1.37.0); stored so a feed card can offer the choice without fetching the detail. */
    @ColumnInfo(defaultValue = "[]") override val creators: List<CreatorRef> = emptyList(),
    /** Every distinct thumbnail variant (API 1.38.0), beside the resolutions of the single [thumbnail]. */
    @ColumnInfo(defaultValue = "[]") override val thumbnailVariants: List<ThumbnailVariant> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
    /** The optional release kind supplied by the extension for a music item (API 2.1.0). */
    val releaseKind: ReleaseKind? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); rows from before database 55 read as [ItemKind.MEDIA]. */
    @ColumnInfo(defaultValue = "'MEDIA'") val kind: ItemKind = ItemKind.MEDIA,
) : ItemRow {
    override val itemKind: ItemKind get() = kind
}

/**
 * One upload in Settings-independent "Updates" (Library): it notified, or would have under the notification rules.
 * A snapshot of the item, so it stays after the feed forgets it; [roundAtMillis] is when the refresh round saw it, [readAtMillis] null while unread.
 */
@Entity(tableName = "updates", primaryKeys = ["source", "itemId"], indices = [Index("roundAtMillis")])
public data class UpdateEntry(
    override val source: String,
    override val itemId: String,
    override val creatorId: String,
    override val creatorName: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    val roundAtMillis: Long,
    val readAtMillis: Long? = null,
    /** Which entry of which series this item is (API 1.24.0); null for anything else. */
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); rows from before database 55 read as [ItemKind.MEDIA]. */
    @ColumnInfo(defaultValue = "'MEDIA'") val kind: ItemKind = ItemKind.MEDIA,
) : ItemRow {
    override val itemKind: ItemKind get() = kind
}

/** How a follow's first successful refresh was established and which epoch its events belong to. The row outlives an unfollow, so the generation is never lost. */
@Entity(tableName = "follow_states", primaryKeys = ["source", "creatorId"])
public data class FollowState(
    val source: String,
    val creatorId: String,
    /** The follow epoch: unfollow and refollow increment it, events of an older generation are ignored. */
    @ColumnInfo(defaultValue = "0") val generation: Int = 0,
    /** True once the first successful refresh after the follow stored the catalogue. */
    @ColumnInfo(defaultValue = "0") val baselineComplete: Boolean = false,
    /** When the baseline completed; null until [baselineComplete]. */
    val baselineAtMillis: Long? = null,
)

/** How an [InboxEvent] was discovered: with a publish date, without one after the baseline, or copied from the legacy updates table. */
public enum class InboxDiscovery { DATED, UNDATED, LEGACY }

/** How an [InboxEvent] was acknowledged: by opening it, marking it seen, consuming it, a peer's ack, the legacy read state, or an undo. */
public enum class InboxAckOrigin { OPEN, MARK_SEEN, CONSUMED, PEER, LEGACY, UNDONE }

/**
 * One pending publication in the new Inbox (docs/library.md): a snapshot of its display fields plus the logical-entry key,
 * follow, generation and acknowledgement state. It lives separately from [UpdateEntry] until the legacy table is removed.
 */
@Entity(
    tableName = "inbox_events",
    primaryKeys = ["source", "itemId"],
    indices = [Index("ackAtMillis", "subSource", "subCreatorId"), Index("entryKey")],
)
public data class InboxEvent(
    override val source: String,
    override val itemId: String,
    override val creatorId: String,
    override val creatorName: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    override val contentRating: ContentRating? = null,
    @ColumnInfo(defaultValue = "'MEDIA'") val kind: ItemKind = ItemKind.MEDIA,
    /** Logical-entry key: equivalent copies of one chapter or one linked item share it. */
    val entryKey: String,
    /** The follow this event came from. */
    val subSource: String,
    val subCreatorId: String,
    /** The follow generation this event was recorded under. */
    val generation: Int,
    val firstSeenAtMillis: Long,
    val discovery: InboxDiscovery,
    val ackAtMillis: Long? = null,
    val ackOrigin: InboxAckOrigin? = null,
) : ItemRow {
    override val itemKind: ItemKind get() = kind
}

/** Last-seen channel data, shown instantly on the next open and then refreshed (grill Q6). [key]: "creator" or "tab:<CreatorTab serial name>"; [json]: the encoded value (see channels/Channel.kt). */
@Entity(tableName = "channel_cache", primaryKeys = ["source", "creatorId", "key"])
public data class ChannelCacheEntry(val source: String, val creatorId: String, val key: String, val json: String, val fetchedAtMillis: Long)

/** The source's category of one item, kept apart from feed_items because a refresh rewrites those rows; "" = the source has none. */
@Entity(tableName = "item_categories", primaryKeys = ["source", "itemId"])
public data class ItemCategory(val source: String, val itemId: String, val category: String)

@Entity(tableName = "repos")
public data class Repo(@PrimaryKey val url: String, val publicKey: String, val addedAtMillis: Long = 0)

@Entity(
    tableName = "extensions",
    foreignKeys = [ForeignKey(Repo::class, ["url"], ["repoUrl"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("repoUrl")],
)
public data class InstalledExtension(
    @PrimaryKey val id: String,
    val repoUrl: String,
    val name: String,
    val version: String,
    val manifest: String,
    val code: String,
    val signature: String,
    val installedAtMillis: Long = 0,
)

@Entity(tableName = "grants", primaryKeys = ["extensionId", "domain"])
public data class Grant(val extensionId: String, val domain: String)

@Entity(
    tableName = "extension_store",
    primaryKeys = ["extensionId", "key"],
    foreignKeys = [ForeignKey(InstalledExtension::class, ["id"], ["extensionId"], onDelete = ForeignKey.CASCADE)],
)
public data class StoredValue(val extensionId: String, val key: String, val value: String)

@Entity(tableName = "settings")
public data class Setting(@PrimaryKey val key: String, val value: String)

@Entity(tableName = "history", primaryKeys = ["source", "itemId"], indices = [Index("lastWatchedAtMillis")])
public data class HistoryEntry(
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    val positionMillis: Long = 0,
    val durationMillis: Long? = null,
    val lastWatchedAtMillis: Long,
    val finished: Boolean = false,
    /** The part last watched, for items with parts or episodes; [positionMillis] and [durationMillis] are that part's. */
    val partId: String? = null,
    val partIndex: Int? = null,
    val partCount: Int? = null,
    /** "parts" or "episodes". */
    val partsKind: String? = null,
    /** The device that wrote this row last (docs/sync.md): its sync id and its name then; null for rows from before database 24. */
    val deviceId: String? = null,
    val deviceName: String? = null,
    /** The series, section and number when the item is an entry (API 1.24.0); null otherwise. */
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); rows from before database 55 read as [ItemKind.MEDIA]. */
    @ColumnInfo(defaultValue = "'MEDIA'") val kind: ItemKind = ItemKind.MEDIA,
) : ItemRow {
    override val itemKind: ItemKind get() = kind

    /** For a comic chapter (API 1.26.0, docs/reader.md): the page last seen, 0-based; [positionMillis] holds it, never a time. */
    val pageIndex: Int get() = positionMillis.toInt()

    /** For a book entry (docs/reader.md): the text offset last read; [positionMillis] holds it, never a time. */
    val textOffset: Int get() = positionMillis.toInt()

    /** For a book entry (docs/reader.md): the length of the entry's text; [durationMillis] holds it, never a time. */
    val textLength: Int? get() = durationMillis?.toInt()

    // why: a comic's row holds its page count where the duration goes (docs/reader.md), which is no length to show on a card
    override val durationSeconds: Long? get() = durationMillis?.takeIf { type.hasDuration }?.let { it / 1000 }

    /** For a comic chapter: how many pages it has, null when unknown; [durationMillis] holds it. */
    val pageCount: Int? get() = durationMillis?.toInt()
}

@Entity(tableName = "part_progress", primaryKeys = ["source", "itemId", "partId"])
public data class PartProgress(
    val source: String,
    val itemId: String,
    val partId: String,
    val positionMillis: Long = 0,
    val durationMillis: Long? = null,
    val finished: Boolean = false,
    val updatedAtMillis: Long,
)

@Entity(tableName = "queue", indices = [Index("position")])
public data class QueueEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val position: Int,
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    // why: the queue pointer is at most one row, so rows before it are played and rows after it are up next
    @ColumnInfo(defaultValue = "0") val current: Boolean = false,
    /** Which entry of which series this item is (API 1.24.0); null for anything else. */
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); rows from before database 55 read as [ItemKind.MEDIA]. */
    @ColumnInfo(defaultValue = "'MEDIA'") val kind: ItemKind = ItemKind.MEDIA,
) : ItemRow {
    override val itemKind: ItemKind get() = kind
}

public enum class BuiltinPlaylist { LIKED, DISLIKED, WATCH_LATER }

/** [builtin] null = a user playlist; built-ins are created on first read and cannot be renamed or deleted. */
@Entity(tableName = "playlists", indices = [Index("builtin", unique = true), Index("remoteSource", "remoteId", unique = true)])
public data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = newRowId(),
    val name: String,
    val builtin: BuiltinPlaylist? = null,
    val createdAtMillis: Long = 0,
    val remoteSource: String? = null,
    val remoteId: String? = null,
    val syncedAtMillis: Long? = null,
    /** The channel a synced playlist belongs to, from the source; null for local playlists and when the source did not say. */
    val remoteCreatorId: String? = null,
    val remoteCreatorName: String? = null,
    val remoteCreatorAvatar: String? = null,
    /** Non-null: a smart playlist that collects feed items matching these rules (docs/library.md). */
    val rules: SmartRules? = null,
) {
    val synced: Boolean get() = remoteSource != null
    val smart: Boolean get() = rules != null
}

/** A tag over playlists: a playlist can be in any number of folders (docs/library.md). */
@Entity(tableName = "playlist_folders")
public data class PlaylistFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = newRowId(),
    val name: String,
    val createdAtMillis: Long = 0,
)

@Entity(
    tableName = "playlist_folder_members",
    primaryKeys = ["folderId", "playlistId"],
    foreignKeys = [
        ForeignKey(PlaylistFolder::class, ["id"], ["folderId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Playlist::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("playlistId")],
)
public data class PlaylistFolderMember(val folderId: Long, val playlistId: Long)

/** An item by its source and the source's id. */
public data class ItemKey(val source: String, val itemId: String)

/** An item the user removed from a smart playlist, so the rules never collect it again. */
@Entity(
    tableName = "smart_exclusions",
    primaryKeys = ["playlistId", "source", "itemId"],
    foreignKeys = [ForeignKey(Playlist::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
)
public data class SmartExclusion(val playlistId: Long, val source: String, val itemId: String)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "source", "itemId"],
    foreignKeys = [ForeignKey(Playlist::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("playlistId", "position"), Index("source", "itemId")],
)
public data class PlaylistEntry(
    val playlistId: Long,
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    val position: Int,
    val addedAtMillis: Long,
    /** Which entry of which series this item is (API 1.24.0); null for anything else. */
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); rows from before database 55 read as [ItemKind.MEDIA]. */
    @ColumnInfo(defaultValue = "'MEDIA'") val kind: ItemKind = ItemKind.MEDIA,
) : ItemRow {
    override val itemKind: ItemKind get() = kind
}

public enum class DownloadKind { MANUAL, ARCHIVE }

/** QUEUED -> RUNNING -> DONE; PAUSED and FAILED wait for the user; MISSING = the row survived (backup restore) but the file did not. */
public enum class DownloadStatus { QUEUED, RUNNING, PAUSED, DONE, FAILED, MISSING }

@Entity(tableName = "downloads", primaryKeys = ["source", "itemId"])
public data class DownloadEntry(
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    val kind: DownloadKind,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val audioOnly: Boolean = false,
    /** Video height cap to fetch; null = best available. */
    val height: Int? = null,
    val pinned: Boolean = false,
    /** Absolute path of the finished file; null until DONE. */
    val path: String? = null,
    val sizeBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val totalBytes: Long? = null,
    @ColumnInfo(defaultValue = "0") val pagesDone: Int = 0,
    val pageCount: Int? = null,
    /** Failed attempts so far (retries use backoff). */
    val attempts: Int = 0,
    val retryAtMillis: Long = 0,
    val error: String? = null,
    /** extensionapi.Detail as JSON (title, description, chapters); see download/Metadata.kt. */
    val detailJson: String? = null,
    /** Sidecar subtitles as JSON List<extensionapi.Subtitle> whose url is a local path. */
    val subtitlesJson: String? = null,
    val createdAtMillis: Long,
    val completedAtMillis: Long? = null,
    /** Which entry of which series this item is (API 1.24.0); null for anything else. */
    @ColumnInfo(name = "episode") override val entry: EntryRef? = null,
    @ColumnInfo(defaultValue = "[]") override val thumbnails: List<SizedImage> = emptyList(),
    /** The item's age rating when the source gave one (docs/library.md); the lists apply the limit and SFW mode to it. */
    override val contentRating: ContentRating? = null,
    /** [ItemKind.SERIES] for a card standing for a whole series (API 1.24.0); [DownloadEntry.kind] is the download kind, so this column is `itemKind`; rows from before database 55 read as [ItemKind.MEDIA]. */
    @ColumnInfo(defaultValue = "'MEDIA'") override val itemKind: ItemKind = ItemKind.MEDIA,
) : ItemRow

public class Converters {
    @TypeConverter public fun fromNotify(v: NotifyMode): Int = v.code

    // why: a code from a newer version reads as the default, not a crash
    @TypeConverter public fun toNotify(v: Int): NotifyMode = NotifyMode.entries.firstOrNull { it.code == v } ?: NotifyMode.DEFAULT

    @TypeConverter public fun fromTypes(v: Set<ContentType>): String = v.joinToString(",") { it.name }

    @TypeConverter public fun toTypes(v: String): Set<ContentType> = v.split(',').filter { it.isNotEmpty() }.map { ContentType.valueOf(it) }.toSet()

    @TypeConverter public fun fromStrings(v: Set<String>): String = v.joinToString(",")

    @TypeConverter public fun toStrings(v: String): Set<String> = v.split(',').filter { it.isNotEmpty() }.toSet()

    @TypeConverter public fun fromFields(v: Set<RuleField>): String = v.joinToString(",") { it.name }

    // why: a field this version does not know (written by a newer one) is dropped, not a crash
    @TypeConverter public fun toFields(v: String): Set<RuleField> = v.split(',').mapNotNull { n -> RuleField.entries.firstOrNull { it.name == n } }.toSet()

    @TypeConverter public fun fromRating(v: ContentRating?): String? = v?.name?.lowercase()

    // why: a rating this version does not know reads as the strictest, as in the extension API
    @TypeConverter public fun toRating(v: String?): ContentRating? = v?.let { s -> ContentRating.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: ContentRating.PORNOGRAPHIC }

    @TypeConverter public fun fromReleaseKind(v: ReleaseKind?): String? = v?.name?.lowercase()

    // why: a release kind this version does not know reads as a track, as in the extension API
    @TypeConverter public fun toReleaseKind(v: String?): ReleaseKind? = v?.let { s -> ReleaseKind.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: ReleaseKind.TRACK }

    @TypeConverter public fun fromItemKind(v: ItemKind): String = v.name

    // why: ItemKind grows with the extension API and sync copies the raw text, so a kind from a newer peer reads as MEDIA, not a crash
    @TypeConverter public fun toItemKind(v: String): ItemKind = ItemKind.entries.firstOrNull { it.name.equals(v, ignoreCase = true) } ?: ItemKind.MEDIA

    @TypeConverter public fun fromKind(v: SubscriptionKind): String = v.name

    // why: a kind from a newer version reads as a channel, not a crash
    @TypeConverter public fun toKind(v: String): SubscriptionKind = SubscriptionKind.entries.firstOrNull { it.name == v } ?: SubscriptionKind.CHANNEL

    @TypeConverter public fun fromTextVariantKind(v: TextVariantKind): String = when (v) {
        TextVariantKind.ITEM -> "item"
        TextVariantKind.SERIES -> "series"
    }

    // why: a kind from a newer version reads as an item, not a crash
    @TypeConverter public fun toTextVariantKind(v: String): TextVariantKind = if (v.equals("series", ignoreCase = true)) TextVariantKind.SERIES else TextVariantKind.ITEM

    @TypeConverter public fun fromTrackStatus(v: TrackStatus): String = v.name

    // why: a status from a newer version reads as In progress, not a crash
    @TypeConverter public fun toTrackStatus(v: String): TrackStatus = TrackStatus.entries.firstOrNull { it.name == v } ?: TrackStatus.CURRENT

    @TypeConverter public fun fromEntry(v: EntryRef?): String? = v?.let { rulesJson.encodeToString(EntryRef.serializer(), it) }

    // why: a row whose JSON no longer reads is just not an entry
    @TypeConverter public fun toEntry(v: String?): EntryRef? = v?.let { runCatching { rulesJson.decodeFromString(EntryRef.serializer(), it) }.getOrNull() }

    @TypeConverter public fun fromIds(v: List<String>): String = rulesJson.encodeToString(ListSerializer(String.serializer()), v)

    // why: a row whose JSON no longer reads has no moved chapters
    @TypeConverter public fun toIds(v: String): List<String> = runCatching { rulesJson.decodeFromString(ListSerializer(String.serializer()), v) }.getOrDefault(emptyList())

    @TypeConverter public fun fromSizes(v: List<SizedImage>): String = rulesJson.encodeToString(ListSerializer(SizedImage.serializer()), v)

    // why: a row whose JSON no longer reads keeps its single thumbnail
    @TypeConverter public fun toSizes(v: String): List<SizedImage> = runCatching { rulesJson.decodeFromString(ListSerializer(SizedImage.serializer()), v) }.getOrDefault(emptyList())

    @TypeConverter public fun fromCreators(v: List<CreatorRef>): String = rulesJson.encodeToString(ListSerializer(CreatorRef.serializer()), v)

    // why: a row whose JSON no longer reads keeps its single creator
    @TypeConverter public fun toCreators(v: String): List<CreatorRef> = runCatching { rulesJson.decodeFromString(ListSerializer(CreatorRef.serializer()), v) }.getOrDefault(emptyList())

    @TypeConverter public fun fromThumbnailVariants(v: List<ThumbnailVariant>): String = rulesJson.encodeToString(ListSerializer(ThumbnailVariant.serializer()), v)

    // why: a row whose JSON no longer reads keeps its single thumbnail
    @TypeConverter public fun toThumbnailVariants(v: String): List<ThumbnailVariant> = runCatching { rulesJson.decodeFromString(ListSerializer(ThumbnailVariant.serializer()), v) }.getOrDefault(emptyList())

    @TypeConverter public fun fromRules(v: SmartRules?): String? = v?.let { rulesJson.encodeToString(SmartRules.serializer(), it) }

    @TypeConverter public fun toRules(v: String?): SmartRules? = v?.let { rulesJson.decodeFromString(SmartRules.serializer(), it) }

    @TypeConverter public fun fromInboxDiscovery(v: InboxDiscovery): String = v.name

    // why: a discovery from a newer version reads as legacy, not a crash
    @TypeConverter public fun toInboxDiscovery(v: String): InboxDiscovery = InboxDiscovery.entries.firstOrNull { it.name == v } ?: InboxDiscovery.LEGACY

    @TypeConverter public fun fromInboxAckOrigin(v: InboxAckOrigin?): String? = v?.name

    @TypeConverter public fun toInboxAckOrigin(v: String?): InboxAckOrigin? = v?.let { s -> InboxAckOrigin.entries.firstOrNull { it.name == s } }
}

private val rulesJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
