package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.extension.RestoreRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.compareRepos
import io.gitlab.marcosfariasdev.tyba.core.extension.restoreTrust
import io.gitlab.marcosfariasdev.tyba.core.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** 2: linked creators (ADR 0027). */
public const val BACKUP_VERSION: Int = 2
public const val AUTO_BACKUP_FOLDER: String = "device.autobackup.folder"
public const val AUTO_BACKUP_LAST: String = "device.autobackup.last"
public val AutoBackupFolderPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_FOLDER, PrefScope.DEVICE)
public val AutoBackupLastPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_LAST, PrefScope.DEVICE)
public const val AUTO_BACKUP_INTERVAL_MILLIS: Long = 24 * 60 * 60 * 1000L

private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024

public class BackupRejected(message: String) : Exception(message)

@Serializable internal data class BKey(val source: String, val creatorId: String)
@Serializable internal data class BSub(val source: String, val creatorId: String, val name: String, val url: String? = null, val avatar: String? = null, val addedAtMillis: Long = 0, val alwaysArchiveSinceMillis: Long? = null, val category: String? = null, val notify: Boolean = true)
@Serializable internal data class BGroup(
    val name: String,
    val position: Int,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    val allChannels: Boolean = false,
    val members: List<BKey> = emptyList(),
    val autoCategory: String? = null,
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
    val detailJson: String? = null,
    val subtitlesJson: String? = null,
    val createdAtMillis: Long,
    val completedAtMillis: Long? = null,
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
/** [members] in link order; [avatar] the member whose avatar shows. */
@Serializable internal data class BCreator(val name: String, val avatar: BKey? = null, val createdAtMillis: Long = 0, val members: List<BKey> = emptyList())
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
    /** Linked creators; empty in backups before version 2. */
    val creators: List<BCreator> = emptyList(),
)

/** One backed-up table: [mapped] columns travel; [excluded] maps every other column to why it does not. Together they are every column of [table]. */
internal class TableMapping(val table: String, val mapped: Set<String>, val excluded: Map<String, String>)

internal val BACKED_UP: List<TableMapping> = listOf(
    TableMapping("subscriptions", setOf("source", "creatorId", "name", "url", "avatar", "addedAtMillis", "alwaysArchiveSinceMillis", "category", "notify"),
        mapOf("lastRefreshMillis" to "refresh state; the next refresh rebuilds it", "lastError" to "refresh state; the next refresh rebuilds it", "uploadGapMillis" to "derived from the feed; the next refresh rebuilds it")),
    TableMapping("user_groups", setOf("name", "position", "types", "sources", "allChannels", "autoCategory"),
        mapOf("id" to "the restore inserts new ids")),
    TableMapping("group_members", setOf("source", "creatorId"),
        mapOf("groupId" to "travels inside BGroup.members; re-linked to the restored group's id, members without a backed-up subscription are dropped")),
    TableMapping("repos", setOf("url", "publicKey"),
        mapOf("addedAtMillis" to "set to the backup's createdAtMillis on restore; local repos are not exported")),
    TableMapping("grants", setOf("extensionId", "domain"), emptyMap()),
    TableMapping("settings", setOf("key", "value"), emptyMap()), // rows: device-only keys stay on the device, both directions
    TableMapping("history", setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "positionMillis", "durationMillis", "lastWatchedAtMillis", "finished", "partId", "partIndex", "partCount", "partsKind"), emptyMap()),
    TableMapping("part_progress", setOf("source", "itemId", "partId", "positionMillis", "durationMillis", "finished", "updatedAtMillis"), emptyMap()),
    TableMapping("watch_sessions", setOf("source", "itemId", "type", "title", "creatorId", "creatorName", "startedAtMillis", "endedAtMillis", "watchedMillis"), emptyMap()),
    TableMapping("bookmarks", setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "durationSeconds", "positionMillis", "note", "createdAtMillis"),
        mapOf("id" to "the restore inserts new ids")),
    TableMapping("downloads",
        setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "durationSeconds", "kind", "audioOnly", "height", "pinned", "path", "sizeBytes", "detailJson", "subtitlesJson", "createdAtMillis", "completedAtMillis"),
        mapOf(
            "status" to "derived on restore: DONE when the file exists, else MISSING",
            "downloadedBytes" to "transfer progress", "totalBytes" to "transfer progress",
            "attempts" to "retry state of this device", "retryAtMillis" to "retry state of this device", "error" to "retry state of this device",
        )),
    TableMapping("playlists", setOf("name", "builtin", "createdAtMillis", "remoteSource", "remoteId", "syncedAtMillis", "remoteCreatorId", "remoteCreatorName", "remoteCreatorAvatar", "rules"),
        mapOf("id" to "the restore inserts new ids")),
    TableMapping("linked_creators", setOf("name", "avatarSource", "avatarCreatorId", "createdAtMillis"), mapOf("id" to "the restore inserts new ids")),
    TableMapping("linked_members", setOf("source", "creatorId"),
        mapOf("linkId" to "travels inside BCreator.members; re-linked to the restored creator", "position" to "the order of BCreator.members")),
    TableMapping("playlist_folders", setOf("name", "createdAtMillis"), mapOf("id" to "the restore inserts new ids")),
    TableMapping("playlist_folder_members", emptySet(),
        mapOf("folderId" to "travels as BPlaylist.folders, indexes into Backup.folders", "playlistId" to "travels inside BPlaylist")),
    TableMapping("smart_exclusions", setOf("source", "itemId"), mapOf("playlistId" to "travels inside BPlaylist.excluded")),
    TableMapping("playlist_items", setOf("source", "itemId", "type", "title", "url", "creatorId", "creatorName", "thumbnail", "durationSeconds", "position", "addedAtMillis"),
        mapOf("playlistId" to "re-linked to the restored playlist")),
)

/** Tables a backup leaves out entirely, with why. */
internal val NOT_BACKED_UP: Map<String, String> = mapOf(
    "feed_items" to "cache; the next refresh refetches",
    "channel_cache" to "cache",
    "item_categories" to "cache; refetched by categorizing",
    "extensions" to "code is reinstalled from the trusted repos",
    "extension_store" to "an extension's private state on this device",
    "queue" to "the play queue belongs to this device's session",
    "sync_log" to "device sync's change log; a restore is logged as new changes",
    "sync_state" to "this device's sync identity and clock",
    "sync_devices" to "the sync group; pairing rebuilds it",
    "sync_peers" to "how this device reaches the others",
)

internal fun Subscription.toWire() = BSub(source = source, creatorId = creatorId, name = name, url = url, avatar = avatar, addedAtMillis = addedAtMillis, alwaysArchiveSinceMillis = alwaysArchiveSinceMillis, category = category, notify = notify)
internal fun BSub.toEntity() = Subscription(source = source, creatorId = creatorId, name = name, url = url, avatar = avatar, addedAtMillis = addedAtMillis, alwaysArchiveSinceMillis = alwaysArchiveSinceMillis, category = category, notify = notify)

internal fun Group.toWire(members: List<GroupMember>) = BGroup(name = name, position = position, types = types, sources = sources, allChannels = allChannels, members = members.map { BKey(source = it.source, creatorId = it.creatorId) }, autoCategory = autoCategory)
internal fun BGroup.toEntity() = Group(id = autoCategory?.let(::categoryGroupId) ?: newRowId(), name = name, position = position, types = types, sources = sources, allChannels = allChannels, autoCategory = autoCategory)

internal fun Repo.toWire() = BRepo(url = url, publicKey = publicKey)
internal fun BRepo.toEntity(addedAtMillis: Long) = Repo(url = url, publicKey = publicKey, addedAtMillis = addedAtMillis)

internal fun Grant.toWire() = BGrant(extensionId = extensionId, domain = domain)
internal fun BGrant.toEntity() = Grant(extensionId = extensionId, domain = domain)

internal fun Bookmark.toWire() = BBookmark(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, positionMillis = positionMillis, note = note, createdAtMillis = createdAtMillis,
)
internal fun BBookmark.toEntity() = Bookmark(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, positionMillis = positionMillis, note = note, createdAtMillis = createdAtMillis,
)

internal fun WatchSession.toWire() = BWatchSession(
    source = source, itemId = itemId, type = type, title = title, creatorId = creatorId, creatorName = creatorName,
    startedAtMillis = startedAtMillis, endedAtMillis = endedAtMillis, watchedMillis = watchedMillis,
)
internal fun BWatchSession.toEntity() = WatchSession(
    source = source, itemId = itemId, type = type, title = title, creatorId = creatorId, creatorName = creatorName,
    startedAtMillis = startedAtMillis, endedAtMillis = endedAtMillis, watchedMillis = watchedMillis,
)

internal fun HistoryEntry.toWire() = BHistory(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    positionMillis = positionMillis, durationMillis = durationMillis, lastWatchedAtMillis = lastWatchedAtMillis, finished = finished,
    partId = partId, partIndex = partIndex, partCount = partCount, partsKind = partsKind,
)
internal fun BHistory.toEntity() = HistoryEntry(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    positionMillis = positionMillis, durationMillis = durationMillis, lastWatchedAtMillis = lastWatchedAtMillis, finished = finished,
    partId = partId, partIndex = partIndex, partCount = partCount, partsKind = partsKind,
)

internal fun PartProgress.toWire() = BPartProgress(source = source, itemId = itemId, partId = partId, positionMillis = positionMillis, durationMillis = durationMillis, finished = finished, updatedAtMillis = updatedAtMillis)
internal fun BPartProgress.toEntity() = PartProgress(source = source, itemId = itemId, partId = partId, positionMillis = positionMillis, durationMillis = durationMillis, finished = finished, updatedAtMillis = updatedAtMillis)

internal fun DownloadEntry.toWire() = BDownload(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, kind = kind, audioOnly = audioOnly, height = height, pinned = pinned, path = path, sizeBytes = sizeBytes,
    detailJson = detailJson, subtitlesJson = subtitlesJson, createdAtMillis = createdAtMillis, completedAtMillis = completedAtMillis,
)
internal fun BDownload.toEntity(status: DownloadStatus) = DownloadEntry(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, kind = kind, status = status, audioOnly = audioOnly, height = height, pinned = pinned, path = path, sizeBytes = sizeBytes,
    detailJson = detailJson, subtitlesJson = subtitlesJson, createdAtMillis = createdAtMillis, completedAtMillis = completedAtMillis,
)

internal fun Playlist.toWire(entries: List<PlaylistEntry>, folders: List<Int> = emptyList(), excluded: List<SmartExclusion> = emptyList()) = BPlaylist(
    name = name, builtin = builtin, createdAtMillis = createdAtMillis, items = entries.map { it.toWire() },
    remoteSource = remoteSource, remoteId = remoteId, syncedAtMillis = syncedAtMillis,
    remoteCreatorId = remoteCreatorId, remoteCreatorName = remoteCreatorName, remoteCreatorAvatar = remoteCreatorAvatar,
    rules = rules, folders = folders, excluded = excluded.map { BItemKey(it.source, it.itemId) },
)
internal fun BPlaylist.toEntity() = Playlist(
    id = builtin?.let(::builtinPlaylistId) ?: remoteSource?.let { s -> remoteId?.let { remotePlaylistId(s, it) } } ?: newRowId(),
    name = name, builtin = builtin, createdAtMillis = createdAtMillis, remoteSource = remoteSource, remoteId = remoteId, syncedAtMillis = syncedAtMillis,
    remoteCreatorId = remoteCreatorId, remoteCreatorName = remoteCreatorName, remoteCreatorAvatar = remoteCreatorAvatar, rules = rules,
)

internal fun PlaylistEntry.toWire() = BPlaylistItem(
    source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, position = position, addedAtMillis = addedAtMillis,
)
internal fun BPlaylistItem.toEntity(playlistId: Long) = PlaylistEntry(
    playlistId = playlistId, source = source, itemId = itemId, type = type, title = title, url = url, creatorId = creatorId, creatorName = creatorName, thumbnail = thumbnail,
    durationSeconds = durationSeconds, position = position, addedAtMillis = addedAtMillis,
)

internal fun creatorsToWire(creators: List<LinkedCreator>, members: List<LinkedMember>): List<BCreator> {
    val byLink = members.groupBy { it.linkId }
    return creators.map { c ->
        BCreator(
            name = c.name,
            avatar = if (c.avatarSource != null && c.avatarCreatorId != null) BKey(c.avatarSource, c.avatarCreatorId) else null,
            createdAtMillis = c.createdAtMillis,
            members = byLink[c.id].orEmpty().sortedBy { it.position }.map { BKey(it.source, it.creatorId) },
        )
    }
}

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

public suspend fun Library.exportBackup(): ByteArray {
    val members = db.groups().listMembers().groupBy { it.groupId }
    val entries = db.playlists().listEntries().groupBy { it.playlistId }
    val folders = db.playlists().listFolders()
    val folderIndex = folders.withIndex().associate { (i, f) -> f.id to i }
    val playlistFolders = db.playlists().listFolderMembers().groupBy({ it.playlistId }, { folderIndex.getValue(it.folderId) })
    val excluded = db.playlists().listExclusions().groupBy { it.playlistId }
    val backup = Backup(
        version = BACKUP_VERSION,
        createdAtMillis = clock(),
        subscriptions = db.subscriptions().list().map { it.toWire() },
        groups = db.groups().list().map { it.toWire(members[it.id].orEmpty()) },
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
        creators = creatorsToWire(db.creators().list(), db.creators().listMembers()),
    )
    val out = ByteArrayOutputStream()
    GZIPOutputStream(out).use { it.write(json.encodeToString(Backup.serializer(), backup).encodeToByteArray()) }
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

/** Replaces subscriptions, groups, linked creators, grants, watch history, watch sessions, bookmarks, playlists and synced settings with the backup's; repos: only the [trusted] ones are added (a different key replaces the pinned one); grants: only those an installed extension accepts, or that wait for an extension not installed yet; downloads are merged; a restored download without its file is MISSING; a backup without playlists, watch sessions or bookmarks (older) keeps the local ones (and the playlists' folders). Nothing is touched if the backup is invalid. */
public suspend fun Library.restoreBackup(preview: RestorePreview, trusted: Set<String> = preview.repos.filter { it.trustedByDefault }.map { it.url }.toSet()): RestoreResult {
    val b = preview.backup
    var dropped = 0
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.subscriptions().deleteAll()
            db.groups().deleteAll()
            db.subscriptions().insertIgnore(b.subscriptions.map { it.toEntity() })
            val present = b.subscriptions.map { SubKey(it.source, it.creatorId) }.toSet()
            for (g in b.groups) {
                val id = db.groups().insert(g.toEntity())
                db.groups().addMembers(g.members.filter { SubKey(it.source, it.creatorId) in present }.map { GroupMember(groupId = id, source = it.source, creatorId = it.creatorId) })
            }
            db.creators().deleteAll()
            val linked = mutableSetOf<SubKey>()
            for (c in b.creators) {
                // why: a subscription is in at most one creator and a creator has one per source, so a member breaking either is dropped
                val keys = c.members.map { SubKey(it.source, it.creatorId) }.filter { it in present && it !in linked }.distinctBy { it.source }
                if (keys.size < 2) continue
                linked += keys
                val id = db.creators().insert(LinkedCreator(name = c.name, avatarSource = c.avatar?.source, avatarCreatorId = c.avatar?.creatorId, createdAtMillis = c.createdAtMillis))
                db.creators().putMembers(keys.mapIndexed { i, k -> LinkedMember(id, k.source, k.creatorId, i) })
            }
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
