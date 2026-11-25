package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.deferredTransaction
import androidx.room.useReaderConnection
import io.gitlab.marcosfariasdev.tyba.core.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** 2: creators (ADR 0027). 3: media links replace them (ADR 0071); format 2's creators are not read. 4: sections (ADR 0085), and Secrets in an encrypted file (ADR 0086). */
public const val BACKUP_VERSION: Int = 4
public const val AUTO_BACKUP_FOLDER: String = "device.autobackup.folder"
public const val AUTO_BACKUP_LAST: String = "device.autobackup.last"
public val AutoBackupFolderPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_FOLDER, PrefScope.DEVICE)
public val AutoBackupLastPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_LAST, PrefScope.DEVICE)

/** How often a due auto-backup runs (#172). */
public enum class AutoBackupInterval(public val millis: Long) {
    HOURS_6(6 * 3_600_000L), HOURS_12(12 * 3_600_000L), HOURS_24(24 * 3_600_000L), DAYS_2(48 * 3_600_000L), WEEK(7 * 24 * 3_600_000L),
}
public val AutoBackupIntervalPref: Pref<AutoBackupInterval> = enumPref("device.autobackup.interval", PrefScope.DEVICE, AutoBackupInterval.HOURS_24)
public const val AUTO_BACKUP_KEEP_MAX: Int = 30
/** How many auto-backups stay in the folder; older ones are deleted after each successful write. */
public val AutoBackupKeepPref: Pref<Int> = Pref("device.autobackup.keep", PrefScope.DEVICE, 10, Int::toString) { it.toIntOrNull()?.takeIf { n -> n in 1..AUTO_BACKUP_KEEP_MAX } }
/** The sections an auto-backup holds; never Secrets, since an auto-backup is never encrypted (ADR 0086). */
public val AutoBackupSectionsPref: Pref<Set<BackupSection>> = Pref("device.autobackup.sections", PrefScope.DEVICE, DEFAULT_BACKUP_SECTIONS,
    { s -> s.sortedBy { it.ordinal }.joinToString(",") { it.name } }) { v ->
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

private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024

public open class BackupRejected(message: String) : Exception(message)

/** An encrypted backup that the password does not open: a wrong password, or a damaged file (ADR 0086). */
public class WrongBackupPassword : BackupRejected("Wrong password, or the file is damaged")

@Serializable internal data class BKey(val source: String, val creatorId: String)
@Serializable internal data class BSub(val source: String, val creatorId: String, val name: String, val url: String? = null, val avatar: String? = null, val addedAtMillis: Long = 0, val alwaysArchiveSinceMillis: Long? = null, val category: String? = null, val notify: Boolean = true, val notifyMode: String? = null, val kind: String? = null,
    // why: null = a backup from before #168 (or not known when it was made); restore keeps the local value then
    val uploadGapMillis: Long? = null, val description: String? = null, val tags: String? = null)
@Serializable internal data class BGroup(
    val name: String,
    val position: Int,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    val allChannels: Boolean = false,
    val members: List<BKey> = emptyList(),
    val autoCategory: String? = null,
    // why: a backup from before ADR 0033 holds a name-match group's terms here; it restores as a rule on Name
    val nameTerms: Set<String> = emptySet(),
    val ruleFields: Set<String> = emptySet(),
    val ruleText: String = "",
    val ruleRegex: Boolean = false,
    val banned: List<BKey> = emptyList(),
    // why: names, since ids are new on restore and user group names are unique (ADR 0042)
    val excludes: List<String> = emptyList(),
    /** The ticked media links (ADR 0071), indexes into [Backup.mediaLinks]. */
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
    /** Indexes into [Backup.folders]. */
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
)
@Serializable internal data class BUpdate(
    val source: String,
    val itemId: String,
    val creatorId: String,
    val creatorName: String,
    val type: ContentType,
    val title: String,
    val url: String,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
    val publishedAtMillis: Long? = null,
    val roundAtMillis: Long,
    val readAtMillis: Long? = null,
    @SerialName("episode") val entry: EntryRef? = null,
)
/** An installed extension, never its code (ADR 0085): restore installs it again from [repoUrl]; [domains] are the ones the user approved. */
@Serializable internal data class BExtension(val id: String, val repoUrl: String, val name: String, val version: String, val domains: List<String> = emptyList())
@Serializable internal data class BStored(val extensionId: String, val key: String, val value: String)
/**
 * The Secrets section, only ever in an encrypted file (ADR 0086). [proxyLogin] belongs to the proxy address [proxy] (its encoded setting) and is
 * restored only onto that address; [lock] holds the app lock's settings, its hashed secret and recovery code.
 */
@Serializable internal data class BSecrets(
    val proxy: String? = null,
    val proxyLogin: Map<String, String> = emptyMap(),
    val lock: Map<String, String> = emptyMap(),
    val extensionStore: List<BStored> = emptyList(),
)
/** A field of a section not in [sections] is empty. A null table is one an older file does not have; restore leaves it alone. */
@Serializable internal data class Backup(
    val version: Int,
    val createdAtMillis: Long,
    /** Null before format 4: see [held]. */
    val sections: Set<BackupSection>? = null,
    val subscriptions: List<BSub> = emptyList(),
    val groups: List<BGroup> = emptyList(),
    val repos: List<BRepo> = emptyList(),
    val grants: List<BGrant> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val history: List<BHistory> = emptyList(),
    val downloads: List<BDownload> = emptyList(),
    /** Null in backups made before playlists existed. */
    val playlists: List<BPlaylist>? = null,
    val partProgress: List<BPartProgress> = emptyList(),
    val folders: List<BFolder> = emptyList(),
    /** Null in backups made before watch sessions existed. */
    val watchSessions: List<BWatchSession>? = null,
    /** Null in backups made before bookmarks existed. */
    val bookmarks: List<BBookmark>? = null,
    /** Null in backups made before tracking lists existed (ADR 0070). */
    val tracked: List<BTracked>? = null,
    /** Null in backups made before own volumes existed (ADR 0088). */
    val customVolumes: List<BCustomVolume>? = null,
    /** Null in backups made before imports kept pending progress (ADR 0087). */
    val pendingProgress: List<BPending>? = null,
    /** Null in backups made before imports kept tracker records (ADR 0087). */
    val trackerRecords: List<BTrackerRecord>? = null,
    /** Media links; empty in backups before version 3. */
    val mediaLinks: List<BMediaLink> = emptyList(),
    /** External ids (ADR 0072); empty in backups made before them. */
    val externalIds: List<BExternalId> = emptyList(),
    val queue: List<BQueueItem>? = null,
    val updates: List<BUpdate>? = null,
    val extensions: List<BExtension>? = null,
    /** Null unless the file is encrypted and holds Secrets (ADR 0086). */
    val secrets: BSecrets? = null,
    val personalization: Map<String, String> = emptyMap(),
    val network: Map<String, String> = emptyMap(),
) {
    /** The sections this file holds; a file before format 4 holds all but Personalization and Network, and Playlists only once it has playlists. */
    val held: Set<BackupSection> get() = sections ?: buildSet {
        addAll(listOf(BackupSection.TITLES, BackupSection.HISTORY, BackupSection.EXTENSIONS, BackupSection.SETTINGS))
        if (playlists != null) add(BackupSection.PLAYLISTS)
    }
}

internal fun Subscription.toWire() = BSub(source = source, creatorId = creatorId, name = name, url = url, avatar = avatar, addedAtMillis = addedAtMillis, alwaysArchiveSinceMillis = alwaysArchiveSinceMillis, category = category, notify = notify != NotifyMode.NEVER, notifyMode = notify.name, kind = kind.name, uploadGapMillis = uploadGapMillis, description = description, tags = tags)
/** [local] is the same subscription on this device: what the backup lacks, or never carries (the last refresh), is kept from it. */
internal fun BSub.toEntity(local: Subscription? = null) = Subscription(source = source, creatorId = creatorId, name = name, url = url, avatar = avatar, addedAtMillis = addedAtMillis, alwaysArchiveSinceMillis = alwaysArchiveSinceMillis, category = category, notify = notifyMode?.let { n -> NotifyMode.entries.firstOrNull { it.name == n } } ?: if (notify) NotifyMode.DEFAULT else NotifyMode.NEVER, kind = SubscriptionKind.entries.firstOrNull { it.name == kind } ?: SubscriptionKind.CHANNEL,
    lastRefreshMillis = local?.lastRefreshMillis, lastError = local?.lastError,
    uploadGapMillis = uploadGapMillis ?: local?.uploadGapMillis, description = description ?: local?.description, tags = tags ?: local?.tags.orEmpty())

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
    durationSeconds = durationSeconds, positionMillis = positionMillis, note = note, createdAtMillis = createdAtMillis, entry = entry,
)
internal fun BBookmark.toEntity() = Bookmark(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, positionMillis = positionMillis, note = note, createdAtMillis = createdAtMillis, entry = entry,
)

internal fun PendingProgress.toWire() = BPending(source, seriesId, chapterUrl, number, title, finished, page, addedAtMillis)
internal fun BPending.toEntity() = PendingProgress(source, seriesId, chapterUrl, number, title, finished, page, addedAtMillis)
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
    partId = partId, partIndex = partIndex, partCount = partCount, partsKind = partsKind, deviceId = deviceId, deviceName = deviceName, entry = entry,
)
internal fun BHistory.toEntity() = HistoryEntry(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    positionMillis = positionMillis, durationMillis = durationMillis, lastWatchedAtMillis = lastWatchedAtMillis, finished = finished,
    partId = partId, partIndex = partIndex, partCount = partCount, partsKind = partsKind, deviceId = deviceId, deviceName = deviceName, entry = entry,
)

internal fun PartProgress.toWire() = BPartProgress(source = source, itemId = itemId, partId = partId, positionMillis = positionMillis, durationMillis = durationMillis, finished = finished, updatedAtMillis = updatedAtMillis)
internal fun BPartProgress.toEntity() = PartProgress(source = source, itemId = itemId, partId = partId, positionMillis = positionMillis, durationMillis = durationMillis, finished = finished, updatedAtMillis = updatedAtMillis)

internal fun DownloadEntry.toWire() = BDownload(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, kind = kind, audioOnly = audioOnly, height = height, pinned = pinned, path = path, sizeBytes = sizeBytes,
    pagesDone = pagesDone, pageCount = pageCount, detailJson = detailJson, subtitlesJson = subtitlesJson, createdAtMillis = createdAtMillis, completedAtMillis = completedAtMillis, entry = entry,
)
internal fun BDownload.toEntity(status: DownloadStatus) = DownloadEntry(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, kind = kind, status = status, audioOnly = audioOnly, height = height, pinned = pinned, path = path, sizeBytes = sizeBytes,
    pagesDone = pagesDone, pageCount = pageCount, detailJson = detailJson, subtitlesJson = subtitlesJson, createdAtMillis = createdAtMillis, completedAtMillis = completedAtMillis, entry = entry,
)

internal fun Playlist.toWire(entries: List<PlaylistEntry>, folders: List<Int> = emptyList(), excluded: List<SmartExclusion> = emptyList()) = BPlaylist(
    name = name, builtin = builtin, createdAtMillis = createdAtMillis, items = entries.map { it.toWire() },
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
    durationSeconds = durationSeconds, position = position, addedAtMillis = addedAtMillis, entry = entry,
)
internal fun BPlaylistItem.toEntity(playlistId: Long) = PlaylistEntry(
    playlistId = playlistId, source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, position = position, addedAtMillis = addedAtMillis, entry = entry,
)

internal fun QueueEntry.toWire() = BQueueItem(source, itemId, type, title, url, creatorId, creatorName, thumbnail, durationSeconds, current, entry)
internal fun BQueueItem.toEntity(position: Int, current: Boolean = this.current) =
    QueueEntry(position = position, source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail, durationSeconds = durationSeconds, current = current, entry = entry)
internal fun UpdateEntry.toWire() = BUpdate(source, itemId, creatorId, creatorName, type, title, url, thumbnail, durationSeconds, publishedAtMillis, roundAtMillis, readAtMillis, entry)
internal fun BUpdate.toEntity() = UpdateEntry(source, itemId, creatorId, creatorName, type, title, url, thumbnail, durationSeconds, publishedAtMillis, roundAtMillis, readAtMillis, entry)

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

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * The [sections] of the library as a gzip backup (ADR 0085), encrypted with [password] when one is given (ADR 0086). Secrets need a password.
 * Throws [BackupRejected] when it is larger than a restore accepts.
 */
public suspend fun Library.exportBackup(sections: Set<BackupSection> = DEFAULT_BACKUP_SECTIONS, password: String? = null): ByteArray = exportBackup(sections, password, DEFAULT_KDF)

internal suspend fun Library.exportBackup(sections: Set<BackupSection>, password: String?, kdf: KdfParams): ByteArray {
    require(password == null || password.length >= BACKUP_PASSWORD_MIN) { "a backup password has at least $BACKUP_PASSWORD_MIN characters" }
    require(BackupSection.SECRETS !in sections || password != null) { "secrets go only in an encrypted backup" }
    val gzip = encodeBackup(readBackup(sections), MAX_BACKUP_BYTES)
    return if (password == null) gzip else withContext(Dispatchers.Default) { encryptBackup(gzip, password, kdf) }
}

// why: one read transaction, so a sync batch between the table reads cannot break the cross-references or mix states
private suspend fun Library.readBackup(sections: Set<BackupSection>): Backup = db.useReaderConnection { tx -> tx.deferredTransaction { readBackupTables().only(sections) } }

/** [all] with the fields of the sections not in [sections] emptied. */
private fun Backup.only(sections: Set<BackupSection>): Backup {
    val t = BackupSection.TITLES in sections
    val h = BackupSection.HISTORY in sections
    val p = BackupSection.PLAYLISTS in sections
    val e = BackupSection.EXTENSIONS in sections
    return copy(
        sections = sections,
        subscriptions = if (t) subscriptions else emptyList(), groups = if (t) groups else emptyList(), mediaLinks = if (t) mediaLinks else emptyList(),
        externalIds = if (t) externalIds else emptyList(), tracked = if (t) tracked else null, customVolumes = if (t) customVolumes else null,
        pendingProgress = if (t) pendingProgress else null, trackerRecords = if (t) trackerRecords else null,
        history = if (h) history else emptyList(), partProgress = if (h) partProgress else emptyList(), watchSessions = if (h) watchSessions else null,
        updates = if (h) updates else null, downloads = if (h) downloads else emptyList(),
        playlists = if (p) playlists else null, folders = if (p) folders else emptyList(), bookmarks = if (p) bookmarks else null, queue = if (p) queue else null,
        repos = if (e) repos else emptyList(), grants = if (e) grants else emptyList(), extensions = if (e) extensions else null,
        secrets = if (BackupSection.SECRETS in sections) secrets else null,
        settings = if (BackupSection.SETTINGS in sections) settings else emptyMap(),
        personalization = if (BackupSection.PERSONALIZATION in sections) personalization else emptyMap(),
        network = if (BackupSection.NETWORK in sections) network else emptyMap(),
    )
}

private suspend fun Library.readBackupTables(): Backup {
    val members = db.groups().listMembers().groupBy { it.groupId }
    val bans = db.groups().listBans().groupBy { it.groupId }
    val groups = db.groups().list()
    val groupNames = groups.associate { it.id to it.name }
    val excludes = db.groups().listExclusions().groupBy({ it.groupId }, { groupNames.getValue(it.excludedGroupId) })
    val links = db.mediaLinks().list()
    val linkIndex = links.withIndex().associate { (i, l) -> l.id to i }
    val groupLinks = db.groups().listMediaLinks().groupBy({ it.groupId }, { linkIndex.getValue(it.linkId) })
    val entries = db.playlists().listEntries().groupBy { it.playlistId }
    val folders = db.playlists().listFolders()
    val folderIndex = folders.withIndex().associate { (i, f) -> f.id to i }
    val playlistFolders = db.playlists().listFolderMembers().groupBy({ it.playlistId }, { folderIndex.getValue(it.folderId) })
    val excluded = db.playlists().listExclusions().groupBy { it.playlistId }
    val settings = db.settings().list()
    fun device(section: BackupSection) = settings.filter { backupSectionOf(it.key) == section }.associate { it.key to it.value }
    val extensions = db.extensions().list().filter { !it.isLocal }
    val signed = extensions.map { it.id }.toSet()
    return Backup(
        version = BACKUP_VERSION,
        createdAtMillis = clock(),
        subscriptions = db.subscriptions().list().map { it.toWire() },
        groups = groups.map { it.toWire(members[it.id].orEmpty(), bans[it.id].orEmpty(), excludes[it.id].orEmpty(), groupLinks[it.id].orEmpty().sorted()) },
        repos = db.extensions().listRepos().filter { !it.isLocal }.map { it.toWire() },
        grants = db.extensions().listGrants().map { it.toWire() },
        settings = settings.filter { PrefScope.of(it.key) == PrefScope.SYNCED }.associate { it.key to it.value },
        history = db.history().list().map { it.toWire() },
        downloads = db.downloads().list().map { it.toWire() },
        playlists = db.playlists().list().map { it.toWire(entries[it.id].orEmpty(), playlistFolders[it.id].orEmpty().sorted(), excluded[it.id].orEmpty()) },
        partProgress = db.partProgress().list().map { it.toWire() },
        folders = folders.map { BFolder(it.name, it.createdAtMillis) },
        watchSessions = db.watchSessions().list().map { it.toWire() },
        bookmarks = db.bookmarks().list().map { it.toWire() },
        tracked = db.tracked().list().map { it.toWire() },
        customVolumes = db.customVolumes().listAll().map { it.toWire() },
        pendingProgress = db.pendingProgress().list().map { it.toWire() },
        trackerRecords = db.trackerRecords().list().map { it.toWire() },
        mediaLinks = mediaLinksToWire(links, db.mediaLinks().listMembers()),
        externalIds = db.externalIds().list().map { BExternalId(it.localKey, it.scheme, it.id, it.origin, it.confirmed) },
        queue = db.queue().list().map { it.toWire() },
        updates = db.updates().list().map { it.toWire() },
        extensions = extensions.map { BExtension(it.id, it.repoUrl, it.name, it.version, runCatching { it.parsedManifest().domains }.getOrDefault(emptyList())) },
        secrets = BSecrets(
            proxy = settings.firstOrNull { it.key == PROXY_KEY }?.value,
            proxyLogin = settings.filter { it.key in PROXY_LOGIN_KEYS }.associate { it.key to it.value },
            lock = settings.filter { it.key in LOCK_KEYS }.associate { it.key to it.value },
            extensionStore = db.extensions().listStore().filter { it.extensionId in signed }.map { BStored(it.extensionId, it.key, it.value) },
        ),
        personalization = device(BackupSection.PERSONALIZATION),
        network = device(BackupSection.NETWORK),
    )
}

internal fun encodeBackup(backup: Backup, maxBytes: Int): ByteArray {
    val bytes = json.encodeToString(Backup.serializer(), backup).encodeToByteArray()
    if (bytes.size > maxBytes) throw BackupRejected("Backup is too large")
    val out = ByteArrayOutputStream()
    GZIPOutputStream(out).use { it.write(bytes) }
    return out.toByteArray()
}

/** Reads a backup file; an encrypted one needs its [password]. Secrets are dropped from a file that is not encrypted (ADR 0086). */
internal fun decode(bytes: ByteArray, password: String? = null): Backup {
    val encrypted = isEncryptedBackup(bytes)
    if (encrypted && password == null) throw BackupRejected("This backup is encrypted; enter its password")
    val gzip = if (encrypted) decryptBackup(bytes, password!!) else bytes
    val text = try {
        GZIPInputStream(gzip.inputStream()).use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (out.size() + n > MAX_BACKUP_BYTES) throw BackupRejected("Backup is too large")
                out.write(buf, 0, n)
            }
            out.toByteArray().decodeToString()
        }
    } catch (e: java.io.IOException) {
        throw BackupRejected("Not a gzip backup file")
    }
    val backup = try {
        json.decodeFromString(Backup.serializer(), text)
    } catch (e: kotlinx.serialization.SerializationException) {
        throw BackupRejected("Unreadable backup: ${e.message}")
    }
    if (backup.version < 1 || backup.version > BACKUP_VERSION) throw BackupRejected("Unsupported backup version ${backup.version}")
    // why: a backup is untrusted input, and one anyone can write must not set a lock secret or hand a proxy login to an address
    return if (encrypted) backup else backup.copy(sections = backup.sections?.minus(BackupSection.SECRETS), secrets = null)
}

private val fileStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

public fun backupFileName(nowMillis: Long): String =
    "tyba-backup-${fileStamp.format(Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()))}.json.gz"

private val autoBackupName = Regex("""tyba-backup-\d{4}-\d{2}-\d{2}-\d{4}\.json\.gz""")

/** The files of [names] that [backupFileName] could have written and are older than the newest [keep]. */
internal fun backupsToPrune(names: List<String>, keep: Int): List<String> =
    // why: the stamp is year-first and zero-padded, so name order is time order
    names.filter { autoBackupName.matches(it) }.sortedDescending().drop(keep)

/**
 * Writes a backup of the auto-backup sections into [folder] when one is set and the interval has passed, then deletes the copies beyond
 * [AutoBackupKeepPref]. Returns whether it wrote. A failed write leaves the last-backup time and every old copy alone; a failed prune does not undo the backup.
 */
public suspend fun Library.autoBackupIfDue(folder: AutoBackupFolder): Boolean {
    if (prefValue(AutoBackupFolderPref) == null) return false
    val last = prefValue(AutoBackupLastPref)?.toLongOrNull()
    if (last != null && clock() - last < prefValue(AutoBackupIntervalPref).millis) return false
    folder.write(backupFileName(clock()), exportBackup(prefValue(AutoBackupSectionsPref) - BackupSection.SECRETS))
    set(AutoBackupLastPref, clock().toString())
    // why: pruning comes after the write so a failed write never costs an old copy
    try {
        backupsToPrune(folder.list(), prefValue(AutoBackupKeepPref)).forEach { name ->
            try { folder.delete(name) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        }
    } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    return true
}
