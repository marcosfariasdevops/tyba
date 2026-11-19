package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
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

public const val BACKUP_VERSION: Int = 1
public const val AUTO_BACKUP_FOLDER: String = "device.autobackup.folder"
public const val AUTO_BACKUP_LAST: String = "device.autobackup.last"
public val AutoBackupFolderPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_FOLDER)
public val AutoBackupLastPref: Pref<String?> = optionalStringPref(AUTO_BACKUP_LAST)
public const val AUTO_BACKUP_INTERVAL_MILLIS: Long = 24 * 60 * 60 * 1000L

private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024

public class BackupRejected(message: String) : Exception(message)

@Serializable internal data class BKey(val source: String, val creatorId: String)
@Serializable internal data class BSub(val source: String, val creatorId: String, val name: String, val url: String? = null, val avatar: String? = null, val addedAtMillis: Long = 0, val alwaysArchiveSinceMillis: Long? = null, val category: String? = null)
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
)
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
)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

public suspend fun Library.exportBackup(): ByteArray {
    val members = db.groups().listMembers().groupBy { it.groupId }
    val entries = db.playlists().listEntries().groupBy { it.playlistId }
    val backup = Backup(
        BACKUP_VERSION,
        clock(),
        db.subscriptions().list().map { BSub(it.source, it.creatorId, it.name, it.url, it.avatar, it.addedAtMillis, it.alwaysArchiveSinceMillis, it.category) },
        db.groups().list().map { g ->
            BGroup(g.name, g.position, g.types, g.sources, g.allChannels, members[g.id].orEmpty().map { BKey(it.source, it.creatorId) }, g.autoCategory)
        },
        db.extensions().listRepos().filter { !it.isLocal }.map { BRepo(it.url, it.publicKey) },
        db.extensions().listGrants().map { BGrant(it.extensionId, it.domain) },
        db.settings().list().filter { !it.key.startsWith("device.") }.associate { it.key to it.value },
        db.history().list().map { BHistory(it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.positionMillis, it.durationMillis, it.lastWatchedAtMillis, it.finished, it.partId, it.partIndex, it.partCount, it.partsKind) },
        db.downloads().list().map { BDownload(it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.durationSeconds, it.kind, it.audioOnly, it.height, it.pinned, it.path, it.sizeBytes, it.detailJson, it.subtitlesJson, it.createdAtMillis, it.completedAtMillis) },
        db.playlists().list().map { p ->
            BPlaylist(p.name, p.builtin, p.createdAtMillis, entries[p.id].orEmpty().map {
                BPlaylistItem(it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.durationSeconds, it.position, it.addedAtMillis)
            }, p.remoteSource, p.remoteId, p.syncedAtMillis, p.remoteCreatorId, p.remoteCreatorName, p.remoteCreatorAvatar)
        },
        db.partProgress().list().map { BPartProgress(it.source, it.itemId, it.partId, it.positionMillis, it.durationMillis, it.finished, it.updatedAtMillis) },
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

/** Replaces subscriptions, groups, grants, watch history, playlists and synced settings with the backup's; repos are merged; downloads are merged; a restored download without its file is MISSING; a backup without playlists (older) keeps the local ones. Nothing is touched if the backup is invalid. */
public suspend fun Library.restoreBackup(bytes: ByteArray) {
    val b = decode(bytes)
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.subscriptions().deleteAll()
            db.groups().deleteAll()
            db.subscriptions().insertIgnore(b.subscriptions.map { Subscription(it.source, it.creatorId, it.name, it.url, it.avatar, it.addedAtMillis, alwaysArchiveSinceMillis = it.alwaysArchiveSinceMillis, category = it.category) })
            val present = b.subscriptions.map { SubKey(it.source, it.creatorId) }.toSet()
            for (g in b.groups) {
                val id = db.groups().insert(Group(name = g.name, position = g.position, types = g.types, sources = g.sources, allChannels = g.allChannels, autoCategory = g.autoCategory))
                db.groups().addMembers(g.members.filter { SubKey(it.source, it.creatorId) in present }.map { GroupMember(id, it.source, it.creatorId) })
            }
            db.extensions().deleteAllGrants()
            db.extensions().addGrants(b.grants.map { Grant(it.extensionId, it.domain) })
            db.extensions().insertRepos(b.repos.map { Repo(it.url, it.publicKey, b.createdAtMillis) })
            db.settings().deleteSynced()
            for ((k, v) in b.settings) if (!k.startsWith("device.")) db.settings().put(Setting(k, v))
            db.history().deleteAll()
            db.history().insertAll(b.history.map { HistoryEntry(it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.positionMillis, it.durationMillis, it.lastWatchedAtMillis, it.finished, it.partId, it.partIndex, it.partCount, it.partsKind) })
            db.partProgress().deleteAll()
            db.partProgress().insertAll(b.partProgress.map { PartProgress(it.source, it.itemId, it.partId, it.positionMillis, it.durationMillis, it.finished, it.updatedAtMillis) })
            val local = db.downloads().list().map { it.source to it.itemId }.toSet()
            db.downloads().insertAll(b.downloads.filter { (it.source to it.itemId) !in local }.map {
                DownloadEntry(
                    it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.durationSeconds, it.kind,
                    if (it.path != null && java.io.File(it.path).exists()) DownloadStatus.DONE else DownloadStatus.MISSING,
                    it.audioOnly, it.height, it.pinned, it.path, it.sizeBytes, detailJson = it.detailJson, subtitlesJson = it.subtitlesJson,
                    createdAtMillis = it.createdAtMillis, completedAtMillis = it.completedAtMillis,
                )
            })
            if (b.playlists != null) {
                db.playlists().deleteAll()
                for (p in b.playlists) {
                    val id = db.playlists().insert(Playlist(name = p.name, builtin = p.builtin, createdAtMillis = p.createdAtMillis, remoteSource = p.remoteSource, remoteId = p.remoteId, syncedAtMillis = p.syncedAtMillis, remoteCreatorId = p.remoteCreatorId, remoteCreatorName = p.remoteCreatorName, remoteCreatorAvatar = p.remoteCreatorAvatar))
                    db.playlists().insertEntries(p.items.map {
                        PlaylistEntry(id, it.source, it.itemId, it.type, it.title, it.url, it.creatorId, it.creatorName, it.thumbnail, it.durationSeconds, it.position, it.addedAtMillis)
                    })
                }
            }
        }
    }
    ensureBuiltins()
}

private val fileStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

public fun backupFileName(nowMillis: Long): String =
    "tyba-backup-${fileStamp.format(Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()))}.json.gz"

// shortcut: one timestamped file per run and old files are never pruned, add pruning when users report clutter.
public suspend fun Library.autoBackupIfDue(write: suspend (fileName: String, bytes: ByteArray) -> Unit): Boolean {
    if (db.settings().get(AUTO_BACKUP_FOLDER) == null) return false
    val last = db.settings().get(AUTO_BACKUP_LAST)?.toLongOrNull()
    if (last != null && clock() - last < AUTO_BACKUP_INTERVAL_MILLIS) return false
    write(backupFileName(clock()), exportBackup())
    db.settings().put(Setting(AUTO_BACKUP_LAST, clock().toString()))
    return true
}
