package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Converters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlacedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SmartExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.categoryGroupId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.derivedPlaylistId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.newRowId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** ... 4: sections (ADR 0008), and Secrets in an encrypted file (ADR 0008). 5: one entry per Backup table (ADR 0008); older files are not read. */
public const val BACKUP_VERSION: Int = 5
public const val AUTO_BACKUP_FOLDER: String = "device.autobackup.folder"
public const val AUTO_BACKUP_LAST: String = "device.autobackup.last"
public val AutoBackupFolderPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_FOLDER, PrefScope.DEVICE)
public val AutoBackupLastPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_LAST, PrefScope.DEVICE)

/** When an auto-backup last tried and failed. */
internal val AutoBackupTriedPref: Pref<String?> = optionalStringPref("device.autobackup.tried", PrefScope.DEVICE)

/** How often a due auto-backup runs (#172). */
public enum class AutoBackupInterval(public val millis: Long) {
    HOURS_6(6 * 3_600_000L),
    HOURS_12(12 * 3_600_000L),
    HOURS_24(24 * 3_600_000L),
    DAYS_2(48 * 3_600_000L),
    WEEK(7 * 24 * 3_600_000L),
}
public val AutoBackupIntervalPref: Pref<AutoBackupInterval> = enumPref("device.autobackup.interval", PrefScope.DEVICE, AutoBackupInterval.HOURS_24)
public const val AUTO_BACKUP_KEEP_MAX: Int = 30

/** How many auto-backups stay in the folder; older ones are deleted after each successful write. */
public val AutoBackupKeepPref: Pref<Int> = Pref("device.autobackup.keep", PrefScope.DEVICE, 10, Int::toString) { it.toIntOrNull()?.takeIf { n -> n in 1..AUTO_BACKUP_KEEP_MAX } }

/** The sections an auto-backup holds; never Secrets, since an auto-backup is never encrypted (ADR 0008). */
public val AutoBackupSectionsPref: Pref<Set<BackupSection>> = Pref(
    "device.autobackup.sections",
    PrefScope.DEVICE,
    DEFAULT_BACKUP_SECTIONS,
    { s -> s.sortedBy { it.ordinal }.joinToString(",") { it.name } },
) { v ->
    v.split(',').mapNotNull { n -> BackupSection.entries.firstOrNull { it.name == n } }.toSet().minus(BackupSection.SECRETS).ifEmpty { null }
}

/** The folder auto-backups go to, as the platform reaches it. */
public interface AutoBackupFolder {
    /** Writes the file [name] with [bytes]. */
    public suspend fun write(name: String, bytes: ByteArray)

    /** The names of the files in the folder. */
    public suspend fun list(): List<String>

    /** Deletes the file [name]. */
    public suspend fun delete(name: String)
}

public open class BackupRejected(message: String, cause: Throwable? = null) : Exception(message, cause)

/** An encrypted backup that the password does not open: a wrong password, or a damaged file (ADR 0008). */
public class WrongBackupPassword(cause: Throwable? = null) : BackupRejected("Wrong password, or the file is damaged", cause)

@Serializable internal data class BKey(val source: String, val creatorId: String)

@Serializable internal data class BSub(
    val source: String,
    val creatorId: String,
    val name: String,
    val url: String? = null,
    val avatar: String? = null,
    val addedAtMillis: Long = 0,
    val alwaysArchiveSinceMillis: Long? = null,
    val category: String? = null,
    val notify: Boolean = true,
    val notifyMode: String? = null,
    val kind: String? = null,
    // why: null = a backup from before #168 (or not known when it was made); restore keeps the local value then
    val uploadGapMillis: Long? = null,
    /** The dominant content type of the subscription's feed items; null for a backup from before it was stored or one not walked. */
    val family: String? = null,
    val description: String? = null,
    val tags: String? = null,
    // why: a backup from before the setting counts as on, whatever this device has
    val showInInbox: Boolean = true,
    val showInUpcoming: Boolean = true,
)

@Serializable internal data class BGroup(
    val name: String,
    val position: Int,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    val allChannels: Boolean = false,
    val members: List<BKey> = emptyList(),
    val autoCategory: String? = null,
    // why: a backup from before docs/library.md holds a name-match group's terms here; it restores as a rule on Name
    val nameTerms: Set<String> = emptySet(),
    val ruleFields: Set<String> = emptySet(),
    val ruleText: String = "",
    val ruleRegex: Boolean = false,
    val banned: List<BKey> = emptyList(),
    // why: names, since ids are new on restore and user group names are unique (docs/library.md)
    val excludes: List<String> = emptyList(),
    /** The ticked media links (ADR 0006), indexes into the file's mediaLinks table. */
    val mediaLinks: List<Int> = emptyList(),
)

@Serializable internal data class BRepo(val url: String, val publicKey: String)

@Serializable internal data class BGrant(val extensionId: String, val domain: String)

@Serializable internal data class BHistory(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val thumbnail: String? = null,
    val positionMillis: Long = 0,
    val durationMillis: Long? = null,
    val lastWatchedAtMillis: Long,
    val finished: Boolean = false,
    val partId: String? = null,
    val partIndex: Int? = null,
    val partCount: Int? = null,
    val partsKind: String? = null,
    val deviceId: String? = null,
    val deviceName: String? = null,
    @SerialName("episode") val entry: EntryRef? = null,
    val thumbnails: List<SizedImage> = emptyList(),
    val contentRating: ContentRating? = null,
    /** The item's kind (API 1.24.0); optional so a backup from before it still decodes as MEDIA. */
    val kind: ItemKind = ItemKind.MEDIA,
)

@Serializable internal data class BPartProgress(
    val source: String,
    val itemId: String,
    val partId: String,
    val positionMillis: Long = 0,
    val durationMillis: Long? = null,
    val finished: Boolean = false,
    val updatedAtMillis: Long,
)

@Serializable internal data class BBookmark(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val positionMillis: Long,
    val note: String? = null,
    val createdAtMillis: Long,
    @SerialName("episode") val entry: EntryRef? = null,
    val thumbnails: List<SizedImage> = emptyList(),
    val contentRating: ContentRating? = null,
)

@Serializable internal data class BPending(
    val source: String,
    val seriesId: String,
    val chapterUrl: String,
    val number: Double? = null,
    val title: String = "",
    val finished: Boolean = false,
    val page: Int = 0,
    val addedAtMillis: Long,
    val section: Int? = null,
)

@Serializable internal data class BPendingWork(
    val id: String,
    val app: String,
    val type: ContentType,
    val title: String,
    val link: String? = null,
    val poster: String? = null,
    val externalIds: String = "",
    val status: String,
    val score: Int? = null,
    val progress: Int = 0,
    val total: Int? = null,
    val repeats: Int = 0,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String = "",
    val tags: String = "",
    val refused: String = "",
    val addedAtMillis: Long,
    val updatedAtMillis: Long,
)

@Serializable internal data class BTrackerRecord(
    val source: String,
    val seriesId: String,
    val service: String,
    val remoteId: String,
    val libraryId: Long? = null,
    val title: String = "",
    val url: String = "",
    val status: Int = 0,
    val score: Double = 0.0,
    val chaptersRead: Double = 0.0,
    val totalChapters: Int = 0,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val updatedAtMillis: Long = 0,
)

@Serializable internal data class BCustomVolume(
    val source: String,
    val seriesId: String,
    val id: String,
    val title: String,
    val position: Int,
    val fromNumber: Double? = null,
    val toNumber: Double? = null,
    val itemIds: List<String> = emptyList(),
    val updatedAtMillis: Long = 0,
)
internal fun CustomVolume.toWire() = BCustomVolume(source, seriesId, id, title, position, fromNumber, toNumber, itemIds, updatedAtMillis)
internal fun BCustomVolume.toEntity() = CustomVolume(source, seriesId, id, title, position, fromNumber, toNumber, itemIds, updatedAtMillis)

@Serializable internal data class BSeriesGrouping(
    val source: String,
    val seriesId: String,
    val blockSize: Int,
    val overSource: Boolean = false,
    val updatedAtMillis: Long = 0,
)
internal fun SeriesGrouping.toWire() = BSeriesGrouping(source, seriesId, blockSize, overSource, updatedAtMillis)
internal fun BSeriesGrouping.toEntity() = SeriesGrouping(source, seriesId, blockSize, overSource, updatedAtMillis)

@Serializable internal data class BWorkSource(
    val source: String,
    val seriesId: String,
    val homeSource: String,
    val homeSeriesId: String,
    val position: Int = 0,
    val name: String,
    val url: String = "",
    val poster: String? = null,
    val type: ContentType,
    val updatedAtMillis: Long = 0,
    val homeAtMillis: Long = 0,
)
internal fun WorkSource.toWire() = BWorkSource(source, seriesId, homeSource, homeSeriesId, position, name, url, poster, type, updatedAtMillis, homeAtMillis)
internal fun BWorkSource.toEntity() = WorkSource(source, seriesId, homeSource, homeSeriesId, position, name, url, poster, type, updatedAtMillis, homeAtMillis)

@Serializable internal data class BEntryPlace(
    val source: String,
    val itemId: String,
    val seriesId: String,
    val section: Int? = null,
    val number: Double? = null,
    val updatedAtMillis: Long = 0,
)
internal fun PlacedEntry.toWire() = BEntryPlace(source, itemId, seriesId, section, number, updatedAtMillis)
internal fun BEntryPlace.toEntity() = PlacedEntry(source, itemId, seriesId, section, number, updatedAtMillis)

@Serializable internal data class BTracked(
    val source: String,
    val seriesId: String,
    val type: ContentType,
    val title: String,
    val url: String = "",
    val poster: String? = null,
    val status: String,
    val score: Int? = null,
    val progress: Int = 0,
    val total: Int? = null,
    val ongoing: Boolean? = null,
    val repeats: Int = 0,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    val notes: String = "",
    val addedAtMillis: Long,
    val updatedAtMillis: Long,
    val tags: String = "",
)

@Serializable internal data class BWatchSession(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val watchedMillis: Long,
    val deviceId: String? = null,
    val deviceName: String? = null,
)

@Serializable internal data class BDownload(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val kind: DownloadKind,
    val audioOnly: Boolean = false,
    val height: Int? = null,
    val pinned: Boolean = false,
    val path: String? = null,
    val sizeBytes: Long = 0,
    val pagesDone: Int = 0,
    val pageCount: Int? = null,
    val detailJson: String? = null,
    val subtitlesJson: String? = null,
    val createdAtMillis: Long,
    val completedAtMillis: Long? = null,
    @SerialName("episode") val entry: EntryRef? = null,
    val thumbnails: List<SizedImage> = emptyList(),
    val contentRating: ContentRating? = null,
    /** The item's kind (API 1.24.0); optional so a backup from before it still decodes as MEDIA. */
    val itemKind: ItemKind = ItemKind.MEDIA,
)

@Serializable internal data class BPlaylistItem(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val position: Int,
    val addedAtMillis: Long,
    @SerialName("episode") val entry: EntryRef? = null,
    val thumbnails: List<SizedImage> = emptyList(),
    val contentRating: ContentRating? = null,
    /** The item's kind (API 1.24.0); optional so a backup from before it still decodes as MEDIA. */
    val kind: ItemKind = ItemKind.MEDIA,
)

@Serializable internal data class BPlaylist(
    val name: String,
    val builtin: BuiltinPlaylist? = null,
    val createdAtMillis: Long = 0,
    val items: List<BPlaylistItem> = emptyList(),
    val remoteSource: String? = null,
    val remoteId: String? = null,
    val syncedAtMillis: Long? = null,
    val remoteCreatorId: String? = null,
    val remoteCreatorName: String? = null,
    val remoteCreatorAvatar: String? = null,
    val rules: SmartRules? = null,
    /** Indexes into the file's folders table. */
    val folders: List<Int> = emptyList(),
    val excluded: List<BItemKey> = emptyList(),
)

@Serializable internal data class BItemKey(val source: String, val itemId: String)

@Serializable internal data class BMemberKey(val source: String, val kind: SubscriptionKind, val refId: String)

@Serializable internal data class BMember(
    val source: String,
    val kind: SubscriptionKind,
    val refId: String,
    val name: String,
    val avatar: String? = null,
    val url: String? = null,
    val type: ContentType? = null,
)

/** [members] in position order; [avatar] the member whose avatar shows. */
@Serializable internal data class BMediaLink(
    val name: String,
    val createdAtMillis: Long = 0,
    val preferredSource: String? = null,
    val avatar: BMemberKey? = null,
    val members: List<BMember> = emptyList(),
)

@Serializable internal data class BExternalId(val localKey: String, val scheme: String, val id: String, val origin: ExternalIdOrigin, val confirmed: Boolean = false)

@Serializable internal data class BFolder(val name: String, val createdAtMillis: Long = 0)

@Serializable internal data class BQueueItem(
    val source: String,
    val itemId: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val creatorId: String? = null,
    val creatorName: String? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val current: Boolean = false,
    @SerialName("episode") val entry: EntryRef? = null,
    val thumbnails: List<SizedImage> = emptyList(),
    val contentRating: ContentRating? = null,
    /** The item's kind (API 1.24.0); optional so a backup from before it still decodes as MEDIA. */
    val kind: ItemKind = ItemKind.MEDIA,
)

@Serializable internal data class BFollowState(
    val source: String,
    val creatorId: String,
    val generation: Int = 0,
    val baselineComplete: Boolean = false,
    val baselineAtMillis: Long? = null,
)

@Serializable internal data class BInboxEvent(
    val source: String,
    val itemId: String,
    val creatorId: String,
    val creatorName: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val entryKey: String,
    val subSource: String,
    val subCreatorId: String,
    val generation: Int,
    val firstSeenAtMillis: Long,
    val discovery: InboxDiscovery = InboxDiscovery.LEGACY,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    @SerialName("episode") val entry: EntryRef? = null,
    val thumbnails: List<SizedImage> = emptyList(),
    val contentRating: ContentRating? = null,
    val kind: ItemKind = ItemKind.MEDIA,
    val ackAtMillis: Long? = null,
    val ackOrigin: InboxAckOrigin? = null,
)

/** An installed extension, never its code (ADR 0008): restore installs it again from [repoUrl]; [domains] and [hiddenBrowser] are what the user approved. */
@Serializable
internal data class BExtension(
    val id: String,
    val repoUrl: String,
    val name: String,
    val version: String,
    val domains: List<String> = emptyList(),
    /** Null in a backup made before it was written. */
    val hiddenBrowser: Boolean? = null,
)

@Serializable internal data class BStored(val extensionId: String, val key: String, val value: String)

internal fun Subscription.toWire() = BSub(source = source, creatorId = creatorId, name = name, url = url, avatar = avatar, addedAtMillis = addedAtMillis, alwaysArchiveSinceMillis = alwaysArchiveSinceMillis, category = category, notify = notify != NotifyMode.NEVER, notifyMode = notify.name, kind = kind.name, uploadGapMillis = uploadGapMillis, family = family, description = description, tags = tags, showInInbox = showInInbox, showInUpcoming = showInUpcoming)

/** [local] is the same subscription on this device: what the backup lacks, or never carries (the last refresh), is kept from it. */
internal fun BSub.toEntity(local: Subscription? = null) = Subscription(
    source = source, creatorId = creatorId, name = name, url = url, avatar = avatar, addedAtMillis = addedAtMillis, alwaysArchiveSinceMillis = alwaysArchiveSinceMillis, category = category, notify = notifyMode?.let { n -> NotifyMode.entries.firstOrNull { it.name == n } } ?: if (notify) NotifyMode.DEFAULT else NotifyMode.NEVER, kind = SubscriptionKind.entries.firstOrNull { it.name == kind } ?: SubscriptionKind.CHANNEL,
    lastRefreshMillis = local?.lastRefreshMillis, lastError = local?.lastError,
    uploadGapMillis = uploadGapMillis ?: local?.uploadGapMillis, family = family ?: local?.family, description = description ?: local?.description, tags = tags ?: local?.tags.orEmpty(),
    showInInbox = showInInbox, showInUpcoming = showInUpcoming, ongoing = local?.ongoing,
)

internal fun Group.toWire(members: List<GroupMember>, bans: List<GroupBan> = emptyList(), excludes: List<String> = emptyList(), mediaLinks: List<Int> = emptyList()) = BGroup(
    name = name, position = position, types = types, sources = sources, allChannels = allChannels, members = members.map { BKey(source = it.source, creatorId = it.creatorId) },
    autoCategory = autoCategory, ruleFields = ruleFields.map { it.name }.toSet(), ruleText = ruleText, ruleRegex = ruleRegex, banned = bans.map { BKey(source = it.source, creatorId = it.creatorId) },
    excludes = excludes, mediaLinks = mediaLinks,
)
internal fun BGroup.toEntity(): Group {
    val legacy = ruleText.isEmpty() && nameTerms.isNotEmpty()
    return Group(
        id = autoCategory?.let(::categoryGroupId) ?: newRowId(), name = name, position = position, types = types, sources = sources, allChannels = allChannels, autoCategory = autoCategory,
        ruleFields = if (legacy) setOf(RuleField.NAME) else Converters().toFields(ruleFields.joinToString(",")),
        ruleText = if (legacy) nameTerms.joinToString(", ") else ruleText,
        ruleRegex = !legacy && ruleRegex,
    )
}

internal fun Repo.toWire() = BRepo(url = url, publicKey = publicKey)
internal fun BRepo.toEntity(addedAtMillis: Long) = Repo(url = url, publicKey = publicKey, addedAtMillis = addedAtMillis)

internal fun Grant.toWire() = BGrant(extensionId = extensionId, domain = domain)
internal fun BGrant.toEntity() = Grant(extensionId = extensionId, domain = domain)

internal fun Bookmark.toWire() = BBookmark(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, positionMillis = positionMillis, note = note, createdAtMillis = createdAtMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating,
)
internal fun BBookmark.toEntity() = Bookmark(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, positionMillis = positionMillis, note = note, createdAtMillis = createdAtMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating,
)

internal fun PendingProgress.toWire() = BPending(source, seriesId, chapterUrl, number, title, finished, page, addedAtMillis, section)
internal fun BPending.toEntity() = PendingProgress(source, seriesId, chapterUrl, number, title, finished, page, addedAtMillis, section)

internal fun PendingWork.toWire() = BPendingWork(
    id, app, type, title, link, poster, externalIds, status.name, score, progress, total, repeats, startedOn, finishedOn, notes, tags, refused, addedAtMillis, updatedAtMillis,
)
internal fun BPendingWork.toEntity() = PendingWork(
    id, app, type, title, link, poster, externalIds, Converters().toTrackStatus(status), score, progress, total, repeats, startedOn, finishedOn, notes, tags, refused, addedAtMillis, updatedAtMillis,
)
internal fun TrackerRecord.toWire() = BTrackerRecord(source, seriesId, service, remoteId, libraryId, title, url, status, score, chaptersRead, totalChapters, startedOn, finishedOn, updatedAtMillis)
internal fun BTrackerRecord.toEntity() = TrackerRecord(source, seriesId, service, remoteId, libraryId, title, url, status, score, chaptersRead, totalChapters, startedOn, finishedOn, updatedAtMillis)

internal fun TrackedWork.toWire() = BTracked(
    source, seriesId, type, title, url, poster, status.name, score, progress, total, ongoing, repeats, startedOn, finishedOn, notes, addedAtMillis, updatedAtMillis, tags,
)
internal fun BTracked.toEntity() = TrackedWork(
    source, seriesId, type, title, url, poster, Converters().toTrackStatus(status), score, progress, total, ongoing, repeats, startedOn, finishedOn, notes, addedAtMillis, updatedAtMillis, tags,
)

internal fun WatchSession.toWire() = BWatchSession(
    source = source, itemId = itemId, type = type, title = title, creatorId = creatorId, creatorName = creatorName,
    startedAtMillis = startedAtMillis, endedAtMillis = endedAtMillis, watchedMillis = watchedMillis, deviceId = deviceId, deviceName = deviceName,
)
internal fun BWatchSession.toEntity() = WatchSession(
    source = source, itemId = itemId, type = type, title = title, creatorId = creatorId, creatorName = creatorName,
    startedAtMillis = startedAtMillis, endedAtMillis = endedAtMillis, watchedMillis = watchedMillis, deviceId = deviceId, deviceName = deviceName,
)

internal fun HistoryEntry.toWire() = BHistory(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    positionMillis = positionMillis, durationMillis = durationMillis, lastWatchedAtMillis = lastWatchedAtMillis, finished = finished,
    partId = partId, partIndex = partIndex, partCount = partCount, partsKind = partsKind, deviceId = deviceId, deviceName = deviceName, entry = entry, thumbnails = thumbnails, contentRating = contentRating, kind = kind,
)
internal fun BHistory.toEntity() = HistoryEntry(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    positionMillis = positionMillis, durationMillis = durationMillis, lastWatchedAtMillis = lastWatchedAtMillis, finished = finished,
    partId = partId, partIndex = partIndex, partCount = partCount, partsKind = partsKind, deviceId = deviceId, deviceName = deviceName, entry = entry, thumbnails = thumbnails, contentRating = contentRating, kind = kind,
)

internal fun PartProgress.toWire() = BPartProgress(source = source, itemId = itemId, partId = partId, positionMillis = positionMillis, durationMillis = durationMillis, finished = finished, updatedAtMillis = updatedAtMillis)
internal fun BPartProgress.toEntity() = PartProgress(source = source, itemId = itemId, partId = partId, positionMillis = positionMillis, durationMillis = durationMillis, finished = finished, updatedAtMillis = updatedAtMillis)

internal fun DownloadEntry.toWire() = BDownload(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, kind = kind, audioOnly = audioOnly, height = height, pinned = pinned, path = path, sizeBytes = sizeBytes,
    pagesDone = pagesDone, pageCount = pageCount, detailJson = detailJson, subtitlesJson = subtitlesJson, createdAtMillis = createdAtMillis, completedAtMillis = completedAtMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating, itemKind = itemKind,
)
internal fun BDownload.toEntity(status: DownloadStatus) = DownloadEntry(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, kind = kind, status = status, audioOnly = audioOnly, height = height, pinned = pinned, path = path, sizeBytes = sizeBytes,
    pagesDone = pagesDone, pageCount = pageCount, detailJson = detailJson, subtitlesJson = subtitlesJson, createdAtMillis = createdAtMillis, completedAtMillis = completedAtMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating, itemKind = itemKind,
)

/** The playlist without its items, which a backup reads a page at a time. */
internal fun Playlist.toWire(folders: List<Int> = emptyList(), excluded: List<SmartExclusion> = emptyList()) = BPlaylist(
    name = name, builtin = builtin, createdAtMillis = createdAtMillis,
    remoteSource = remoteSource, remoteId = remoteId, syncedAtMillis = syncedAtMillis,
    remoteCreatorId = remoteCreatorId, remoteCreatorName = remoteCreatorName, remoteCreatorAvatar = remoteCreatorAvatar,
    rules = rules, folders = folders, excluded = excluded.map { BItemKey(it.source, it.itemId) },
)
internal fun BPlaylist.toEntity() = Playlist(
    id = derivedPlaylistId(builtin, remoteSource, remoteId) ?: newRowId(),
    name = name, builtin = builtin, createdAtMillis = createdAtMillis, remoteSource = remoteSource, remoteId = remoteId, syncedAtMillis = syncedAtMillis,
    remoteCreatorId = remoteCreatorId, remoteCreatorName = remoteCreatorName, remoteCreatorAvatar = remoteCreatorAvatar, rules = rules,
)

internal fun PlaylistEntry.toWire() = BPlaylistItem(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, position = position, addedAtMillis = addedAtMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating, kind = kind,
)
internal fun BPlaylistItem.toEntity(playlistId: Long) = PlaylistEntry(
    playlistId = playlistId, source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, position = position, addedAtMillis = addedAtMillis, entry = entry, thumbnails = thumbnails, contentRating = contentRating, kind = kind,
)

internal fun QueueEntry.toWire() = BQueueItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, current, entry, thumbnails, contentRating, kind)
internal fun BQueueItem.toEntity(position: Int, current: Boolean = this.current) = QueueEntry(position = position, source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail, durationSeconds = durationSeconds, current = current, entry = entry, thumbnails = thumbnails, contentRating = contentRating, kind = kind)

internal fun FollowState.toWire() = BFollowState(source = source, creatorId = creatorId, generation = generation, baselineComplete = baselineComplete, baselineAtMillis = baselineAtMillis)
internal fun BFollowState.toEntity() = FollowState(source = source, creatorId = creatorId, generation = generation, baselineComplete = baselineComplete, baselineAtMillis = baselineAtMillis)

internal fun InboxEvent.toWire() = BInboxEvent(
    source = source, itemId = itemId, creatorId = creatorId, creatorName = creatorName, type = type, title = title, url = url,
    entryKey = entryKey, subSource = subSource, subCreatorId = subCreatorId, generation = generation, firstSeenAtMillis = firstSeenAtMillis,
    discovery = discovery, thumbnail = thumbnail, durationSeconds = durationSeconds, publishedAtMillis = publishedAtMillis, entry = entry,
    thumbnails = thumbnails, contentRating = contentRating, kind = kind, ackAtMillis = ackAtMillis, ackOrigin = ackOrigin,
)
internal fun BInboxEvent.toEntity() = InboxEvent(
    source = source, itemId = itemId, creatorId = creatorId, creatorName = creatorName, type = type, title = title, url = url,
    entryKey = entryKey, subSource = subSource, subCreatorId = subCreatorId, generation = generation, firstSeenAtMillis = firstSeenAtMillis,
    discovery = discovery, thumbnail = thumbnail, durationSeconds = durationSeconds, publishedAtMillis = publishedAtMillis, entry = entry,
    thumbnails = thumbnails, contentRating = contentRating, kind = kind, ackAtMillis = ackAtMillis, ackOrigin = ackOrigin,
)

internal fun mediaLinksToWire(links: List<MediaLink>, members: List<MediaLinkMember>): List<BMediaLink> {
    val byLink = members.groupBy { it.linkId }
    return links.map { l ->
        BMediaLink(
            name = l.name,
            createdAtMillis = l.createdAtMillis,
            preferredSource = l.preferredSource,
            avatar = l.avatarKey?.let { BMemberKey(it.source, it.kind, it.refId) },
            members = byLink[l.id].orEmpty().sortedBy { it.position }.map { BMember(it.source, it.kind, it.refId, it.name, it.avatar, it.url, it.type) },
        )
    }
}

private val fileStamp = LocalDateTime.Format {
    year()
    char('-')
    monthNumber()
    char('-')
    day()
    char('-')
    hour()
    minute()
}

public fun backupFileName(nowMillis: Long): String = "tyba-backup-${Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(TimeZone.UTC).format(fileStamp)}Z.json.gz"

private val autoBackupName = Regex("""tyba-backup-(\d{4}-\d{2}-\d{2}-\d{4})(Z?)\.json\.gz""")

/** The files of [names] that [backupFileName] could have written and are older than the newest [keep]. */
internal fun backupsToPrune(names: List<String>, keep: Int, zone: TimeZone = systemTimeZone()): List<String> = // why: old names are local time and new ones UTC, so each is read as an instant before the newest are picked
    names.mapNotNull { name ->
        val m = autoBackupName.matchEntire(name) ?: return@mapNotNull null
        val stamp = LocalDateTime.parse(m.groupValues[1], fileStamp)
        name to (if (m.groupValues[2] == "Z") stamp.toInstant(TimeZone.UTC) else stamp.toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE))
    }.sortedWith(compareByDescending<Pair<String, Instant>> { it.second }.thenByDescending { it.first }).drop(keep).map { it.first }
