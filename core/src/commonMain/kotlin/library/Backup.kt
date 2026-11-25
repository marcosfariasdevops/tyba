package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.deferredTransaction
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.extension.RestoreRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.compareRepos
import io.gitlab.marcosfariasdev.tyba.core.extension.restoreTrust
import io.gitlab.marcosfariasdev.tyba.core.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** 2: creators (ADR 0027). 3: media links replace them (ADR 0071); format 2's creators are not read. */
public const val BACKUP_VERSION: Int = 3
public const val AUTO_BACKUP_FOLDER: String = "device.autobackup.folder"
public const val AUTO_BACKUP_LAST: String = "device.autobackup.last"
public val AutoBackupFolderPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_FOLDER, PrefScope.DEVICE)
public val AutoBackupLastPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_LAST, PrefScope.DEVICE)
public const val AUTO_BACKUP_INTERVAL_MILLIS: Long = 24 * 60 * 60 * 1000L

private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024

public class BackupRejected(message: String) : Exception(message)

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
@Serializable internal data class Backup(
    val version: Int,
    val createdAtMillis: Long,
    val subscriptions: List<BSub>,
    val groups: List<BGroup>,
    val repos: List<BRepo>,
    val grants: List<BGrant>,
    val settings: Map<String, String>,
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
    /** Media links; empty in backups before version 3. */
    val mediaLinks: List<BMediaLink> = emptyList(),
    /** External ids (ADR 0072); empty in backups made before them. */
    val externalIds: List<BExternalId> = emptyList(),
)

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

/** The library as a gzip backup; throws [BackupRejected] when it is larger than a restore accepts. */
public suspend fun Library.exportBackup(): ByteArray = encodeBackup(readBackup(), MAX_BACKUP_BYTES)

// why: one read transaction, so a sync batch between the table reads cannot break the cross-references or mix states
private suspend fun Library.readBackup(): Backup = db.useReaderConnection { tx -> tx.deferredTransaction { readBackupTables() } }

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
    return Backup(
        version = BACKUP_VERSION,
        createdAtMillis = clock(),
        subscriptions = db.subscriptions().list().map { it.toWire() },
        groups = groups.map { it.toWire(members[it.id].orEmpty(), bans[it.id].orEmpty(), excludes[it.id].orEmpty(), groupLinks[it.id].orEmpty().sorted()) },
        repos = db.extensions().listRepos().filter { !it.isLocal }.map { it.toWire() },
        grants = db.extensions().listGrants().map { it.toWire() },
        settings = db.settings().list().filter { PrefScope.of(it.key) == PrefScope.SYNCED }.associate { it.key to it.value },
        history = db.history().list().map { it.toWire() },
        downloads = db.downloads().list().map { it.toWire() },
        playlists = db.playlists().list().map { it.toWire(entries[it.id].orEmpty(), playlistFolders[it.id].orEmpty().sorted(), excluded[it.id].orEmpty()) },
        partProgress = db.partProgress().list().map { it.toWire() },
        folders = folders.map { BFolder(it.name, it.createdAtMillis) },
        watchSessions = db.watchSessions().list().map { it.toWire() },
        bookmarks = db.bookmarks().list().map { it.toWire() },
        tracked = db.tracked().list().map { it.toWire() },
        mediaLinks = mediaLinksToWire(links, db.mediaLinks().listMembers()),
        externalIds = db.externalIds().list().map { BExternalId(it.localKey, it.scheme, it.id, it.origin, it.confirmed) },
    )
}

internal fun encodeBackup(backup: Backup, maxBytes: Int): ByteArray {
    val bytes = json.encodeToString(Backup.serializer(), backup).encodeToByteArray()
    if (bytes.size > maxBytes) throw BackupRejected("Backup is too large")
    val out = ByteArrayOutputStream()
    GZIPOutputStream(out).use { it.write(bytes) }
    return out.toByteArray()
}

private fun decode(bytes: ByteArray): Backup {
    val text = try {
        GZIPInputStream(bytes.inputStream()).use { input ->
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
    return backup
}

/** A read backup, checked, waiting for the user to pick the repos to trust. */
public class RestorePreview internal constructor(internal val backup: Backup, public val repos: List<RestoreRepo>)

public data class RestoreResult(val droppedGrants: Int)

/** Reads and checks [bytes] (throws [BackupRejected]) and compares its repos with the pinned ones. Writes nothing. */
public suspend fun Library.previewRestore(bytes: ByteArray): RestorePreview = decode(bytes).let { RestorePreview(it, compareRepos(it.repos)) }

/** [previewRestore] then [restoreBackup] with the default picks (tests, scripts). */
public suspend fun Library.restoreBackup(bytes: ByteArray): RestoreResult = restoreBackup(previewRestore(bytes))

/** Replaces subscriptions, groups, media links, external ids, grants, watch history, watch sessions, bookmarks, playlists and synced settings with the backup's; repos: only the [trusted] ones are added (a different key replaces the pinned one); grants: only those an installed extension accepts, or that wait for an extension not installed yet; downloads are merged; a restored download without its file is MISSING; a backup without playlists, watch sessions or bookmarks (older) keeps the local ones (and the playlists' folders); a subscription keeps its local upload gap, description and tags when the backup lacks them, and always its last refresh (ADR 0083). Nothing is touched if the backup is invalid. */
public suspend fun Library.restoreBackup(preview: RestorePreview, trusted: Set<String> = preview.repos.filter { it.trustedByDefault }.map { it.url }.toSet()): RestoreResult {
    val b = preview.backup
    var dropped = 0
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val present = b.subscriptions.map { SubKey(it.source, it.creatorId) }.toSet()
            // why: deleting every subscription would cascade away the whole feed; only the ones the backup lacks go
            val localSubs = db.subscriptions().list().associateBy { it.key }
            localSubs.values.filter { it.key !in present }.forEach { db.subscriptions().delete(it.source, it.creatorId) }
            db.groups().deleteAll()
            b.subscriptions.forEach { db.subscriptions().upsert(it.toEntity(localSubs[SubKey(it.source, it.creatorId)])) }
            val restored = mutableListOf<Pair<Long, BGroup>>()
            for (g in b.groups) {
                val id = db.groups().insert(g.toEntity())
                restored += id to g
                db.groups().addMembers(g.members.filter { SubKey(it.source, it.creatorId) in present }.map { GroupMember(groupId = id, source = it.source, creatorId = it.creatorId) })
                db.groups().addBans(g.banned.filter { SubKey(it.source, it.creatorId) in present }.map { GroupBan(groupId = id, source = it.source, creatorId = it.creatorId) })
            }
            val byName = restored.filter { (_, g) -> g.autoCategory == null }.associate { (id, g) -> g.name.lowercase() to id }
            for ((id, g) in restored) {
                db.groups().addExclusions(g.excludes.mapNotNull { byName[it.lowercase()] }.filter { it != id }.distinct().map { GroupExclusion(id, it) })
            }
            db.mediaLinks().deleteAll()
            val linkIds = arrayOfNulls<Long>(b.mediaLinks.size)
            for ((index, l) in b.mediaLinks.withIndex()) {
                // why: members need no subscription (ADR 0071), but a link keeps each member once and needs two of them
                val members = l.members.distinctBy { Triple(it.source, it.kind, it.refId) }
                if (members.size < 2) continue
                val id = db.mediaLinks().insert(
                    MediaLink(name = l.name, avatarSource = l.avatar?.source, avatarKind = l.avatar?.kind, avatarRefId = l.avatar?.refId, createdAtMillis = l.createdAtMillis, preferredSource = l.preferredSource),
                )
                db.mediaLinks().addMembers(members.mapIndexed { i, m -> MediaLinkMember(id, m.source, m.kind, m.refId, m.name, m.avatar, m.url, m.type, i) })
                linkIds[index] = id
            }
            for ((id, g) in restored) {
                if (g.allChannels || g.autoCategory != null) continue
                db.groups().addMediaLinks(g.mediaLinks.mapNotNull { linkIds.getOrNull(it) }.distinct().map { GroupMediaLink(id, it) })
            }
            db.externalIds().deleteAll()
            db.externalIds().putAll(b.externalIds.map { ExternalId(it.localKey, it.scheme, it.id, it.origin, it.confirmed, b.createdAtMillis) })
            dropped = restoreTrust(db.extensions(), b.repos, b.grants, trusted, b.createdAtMillis)
            db.settings().deleteSynced()
            for ((k, v) in b.settings) if (PrefScope.of(k) == PrefScope.SYNCED) db.settings().put(Setting(k, v))
            db.history().deleteAll()
            db.history().insertAll(b.history.map { it.toEntity() })
            db.partProgress().deleteAll()
            db.partProgress().insertAll(b.partProgress.map { it.toEntity() })
            if (b.watchSessions != null) {
                db.watchSessions().deleteAll()
                db.watchSessions().insertAll(b.watchSessions.map { it.toEntity() })
            }
            if (b.bookmarks != null) {
                db.bookmarks().deleteAll()
                db.bookmarks().insertAll(b.bookmarks.map { it.toEntity() })
            }
            if (b.tracked != null) {
                db.tracked().deleteAll()
                db.tracked().insertAll(b.tracked.map { it.toEntity() })
            }
            val local = db.downloads().list().map { it.source to it.itemId }.toSet()
            db.downloads().insertAll(b.downloads.filter { (it.source to it.itemId) !in local }.map {
                it.toEntity(if (it.path != null && java.io.File(it.path).exists()) DownloadStatus.DONE else DownloadStatus.MISSING)
            })
            if (b.playlists != null) {
                db.playlists().deleteAll()
                db.playlists().deleteAllFolders()
                val folderIds = b.folders.map { db.playlists().insertFolder(PlaylistFolder(name = it.name, createdAtMillis = it.createdAtMillis)) }
                for (p in b.playlists) {
                    val id = db.playlists().insert(p.toEntity())
                    db.playlists().insertEntries(p.items.map { it.toEntity(playlistId = id) })
                    db.playlists().insertFolderMembers(p.folders.mapNotNull { folderIds.getOrNull(it) }.map { PlaylistFolderMember(it, id) })
                    db.playlists().insertExclusions(p.excluded.map { SmartExclusion(id, it.source, it.itemId) })
                }
            }
        }
    }
    ensureBuiltins()
    return RestoreResult(dropped)
}

private val fileStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

public fun backupFileName(nowMillis: Long): String =
    "tyba-backup-${fileStamp.format(Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()))}.json.gz"

// shortcut: one timestamped file per run and old files are never pruned, add pruning when users report clutter.
public suspend fun Library.autoBackupIfDue(write: suspend (fileName: String, bytes: ByteArray) -> Unit): Boolean {
    if (prefValue(AutoBackupFolderPref) == null) return false
    val last = prefValue(AutoBackupLastPref)?.toLongOrNull()
    if (last != null && clock() - last < AUTO_BACKUP_INTERVAL_MILLIS) return false
    write(backupFileName(clock()), exportBackup())
    set(AutoBackupLastPref, clock().toString())
    return true
}
