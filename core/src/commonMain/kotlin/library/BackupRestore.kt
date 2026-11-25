package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.core.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.core.extension.RestoreRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.compareRepos
import io.gitlab.marcosfariasdev.tyba.core.extension.install
import io.gitlab.marcosfariasdev.tyba.core.extension.previewRepo
import io.gitlab.marcosfariasdev.tyba.core.extension.restoreTrust
import io.gitlab.marcosfariasdev.tyba.core.extension.semver
import io.gitlab.marcosfariasdev.tyba.core.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockFailuresPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRetryAtPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyUserPref
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a backup holds and what a restore takes, picked by the user (ADR 0085). [SECRETS] only goes in an encrypted backup (ADR 0086). */
public enum class BackupSection { TITLES, HISTORY, PLAYLISTS, EXTENSIONS, SETTINGS, PERSONALIZATION, NETWORK, SECRETS }

/** What a backup holds unless the user picks otherwise: every section but Secrets (ADR 0086). */
public val DEFAULT_BACKUP_SECTIONS: Set<BackupSection> = BackupSection.entries.toSet() - BackupSection.SECRETS

internal val PROXY_KEY: String = ProxyPref.key
internal val PROXY_LOGIN_KEYS: Set<String> = setOf(ProxyUserPref.key, ProxyPasswordPref.key)

// why: not the failure count or the wait, which belong to the tries made on this device
internal val LOCK_KEYS: Set<String> = setOf(AppLockPref.key, LockTimeoutPref.key, LockSecretPref.key, LockSecretKindPref.key, LockRecoveryPref.key)

/** [MERGE] joins the backup with this device's data; [REPLACE] swaps each picked section for the backup's (ADR 0085). */
public enum class RestoreMode { MERGE, REPLACE }

// why: an allowlist, so a new device setting stays out of backups until someone decides it belongs to one
private val PERSONALIZATION_KEYS = listOf(
    "${DEVICE_PREFIX}theme.", "${DEVICE_PREFIX}ui.", "${DEVICE_PREFIX}gestures", "${DEVICE_PREFIX}language", "${DEVICE_PREFIX}library.start",
    "${DEVICE_PREFIX}player.anchor", "${DEVICE_PREFIX}player.panelWidth", "${DEVICE_PREFIX}player.keepAwake", "${DEVICE_PREFIX}player.systemBrightness",
    "${DEVICE_PREFIX}player.systemVolume", "${DEVICE_PREFIX}desktop.closeMinimizes",
)

/** The section a setting travels in: App settings for a synced one, Personalization or Network for some device ones, null for one never backed up (ADR 0085). */
public fun backupSectionOf(key: String): BackupSection? = if (PrefScope.of(key) == PrefScope.SYNCED) BackupSection.SETTINGS else deviceSection(key)

/** The section a device setting travels in, or null; null for a synced one too. */
internal fun deviceSection(key: String): BackupSection? = when {
    !key.startsWith(DEVICE_PREFIX) -> null
    key.endsWith(".density") || PERSONALIZATION_KEYS.any { key == it || key.startsWith(if (it.endsWith(".")) it else "$it.") } -> BackupSection.PERSONALIZATION
    key == "${DEVICE_PREFIX}net.proxy" || key.startsWith("${DEVICE_PREFIX}relay.") -> BackupSection.NETWORK
    else -> null
}

/** A read backup, checked, waiting for the user to pick the repos to trust and the [sections] to restore. */
public class RestorePreview internal constructor(internal val backup: Backup, public val repos: List<RestoreRepo>) {
    /** The sections the file holds. */
    public val sections: Set<BackupSection> get() = backup.held
    public val createdAtMillis: Long get() = backup.createdAtMillis
}

/** How the restore of one backed-up extension went: installed again, or why not. */
public data class ExtensionRestore(val id: String, val name: String, val installed: Boolean, val reason: String? = null)

public data class RestoreResult(val droppedGrants: Int, val extensions: List<ExtensionRestore> = emptyList())

/**
 * Reads and checks [bytes], decrypting them with [password] when [isEncryptedBackup], and compares its repos with the pinned ones. Writes nothing.
 * Throws [BackupRejected], for a wrong or missing password too.
 */
public suspend fun Library.previewRestore(bytes: ByteArray, password: String? = null): RestorePreview =
    withContext(Dispatchers.Default) { decode(bytes, password) }.let { RestorePreview(it, compareRepos(it.repos)) }

/** [previewRestore] then [restoreBackup] with the default picks (tests, scripts). */
public suspend fun Library.restoreBackup(bytes: ByteArray, mode: RestoreMode = RestoreMode.MERGE): RestoreResult = restoreBackup(previewRestore(bytes), mode = mode)

/**
 * Restores the [sections] the file holds, by [mode] (ADR 0085); other sections, and tables an older file lacks, are not touched. Repos: only the
 * [trusted] ones are added (a different key replaces the pinned one). Grants: only those an installed extension accepts, or that wait for an extension
 * not installed yet. Extensions are then installed again from their trusted repos, and their stored values follow. Downloads are merged; one without its
 * file is MISSING. A subscription keeps its last refresh, and its local upload gap, description and tags when the backup lacks them (ADR 0083).
 * Nothing is touched if the backup is invalid.
 */
public suspend fun Library.restoreBackup(
    preview: RestorePreview,
    trusted: Set<String> = preview.repos.filter { it.trustedByDefault }.map { it.url }.toSet(),
    sections: Set<BackupSection> = preview.sections,
    mode: RestoreMode = RestoreMode.MERGE,
): RestoreResult {
    val b = preview.backup
    val pick = sections intersect b.held
    val replace = mode == RestoreMode.REPLACE
    var dropped = 0
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            if (BackupSection.TITLES in pick) restoreTitles(b, replace)
            if (BackupSection.HISTORY in pick) restoreHistory(b, replace)
            if (BackupSection.PLAYLISTS in pick) restorePlaylists(b, replace)
            if (BackupSection.EXTENSIONS in pick) dropped = restoreTrust(db.extensions(), b.repos, b.grants, trusted, b.createdAtMillis, replace)
            if (BackupSection.SETTINGS in pick) {
                if (replace) db.settings().deleteSynced()
                for ((k, v) in b.settings) if (PrefScope.of(k) == PrefScope.SYNCED) db.settings().put(Setting(k, v))
            }
            for (section in listOf(BackupSection.PERSONALIZATION, BackupSection.NETWORK)) {
                if (section !in pick) continue
                if (replace) db.settings().list().filter { deviceSection(it.key) == section }.forEach { db.settings().delete(it.key) }
                // why: a backup is untrusted input, so only keys of this section are written, never the app lock or the sync identity
                val values = if (section == BackupSection.PERSONALIZATION) b.personalization else b.network
                for ((k, v) in values) if (deviceSection(k) == section) db.settings().put(Setting(k, v))
            }
            if (BackupSection.SECRETS in pick) b.secrets?.let { restoreSecrets(it) }
        }
    }
    ensureBuiltins()
    val extensions = if (BackupSection.EXTENSIONS in pick) reinstallExtensions(b) else emptyList()
    if (BackupSection.SECRETS in pick) restoreStore(b.secrets?.extensionStore.orEmpty(), replace)
    return RestoreResult(dropped, extensions)
}

private suspend fun Library.restoreTitles(b: Backup, replace: Boolean) {
    val localSubs = db.subscriptions().list().associateBy { it.key }
    val backupKeys = b.subscriptions.map { SubKey(it.source, it.creatorId) }.toSet()
    if (replace) {
        // why: deleting every subscription would cascade away the whole feed; only the ones the backup lacks go
        localSubs.values.filter { it.key !in backupKeys }.forEach { db.subscriptions().delete(it.source, it.creatorId) }
        db.groups().deleteAll()
        db.mediaLinks().deleteAll()
        db.externalIds().deleteAll()
    }
    for (s in b.subscriptions) {
        val local = localSubs[SubKey(s.source, s.creatorId)]
        val restored = s.toEntity(local)
        db.subscriptions().upsert(if (replace || local == null) restored else local.filledFrom(restored))
    }
    val present = if (replace) backupKeys else backupKeys + localSubs.keys
    val linkIds = restoreMediaLinks(b.mediaLinks, replace)
    restoreGroups(b.groups, present, linkIds, replace)
    val localIds = if (replace) emptySet() else db.externalIds().list().map { it.localKey to it.scheme }.toSet()
    db.externalIds().putAll(b.externalIds.filter { (it.localKey to it.scheme) !in localIds }.map { ExternalId(it.localKey, it.scheme, it.id, it.origin, it.confirmed, b.createdAtMillis) })
    if (b.tracked != null) {
        if (replace) db.tracked().deleteAll()
        val local = db.tracked().list().associateBy { it.source to it.seriesId }
        db.tracked().insertAll(b.tracked.map { it.toEntity() }.filter { w -> local[w.source to w.seriesId].let { it == null || w.updatedAtMillis > it.updatedAtMillis } })
    }
    if (b.customVolumes != null) {
        if (replace) db.customVolumes().deleteAll()
        db.customVolumes().upsertAll(b.customVolumes.map { it.toEntity() })
    }
    if (b.pendingProgress != null) {
        if (replace) db.pendingProgress().deleteAll()
        db.pendingProgress().insertIgnore(b.pendingProgress.map { it.toEntity() })
    }
    if (b.trackerRecords != null) {
        if (replace) db.trackerRecords().deleteAll()
        val local = db.trackerRecords().list().associateBy { Triple(it.source, it.seriesId, it.service) }
        db.trackerRecords().upsertAll(b.trackerRecords.map { it.toEntity() }.filter { r -> local[Triple(r.source, r.seriesId, r.service)].let { it == null || r.updatedAtMillis > it.updatedAtMillis } })
    }
}

/** This subscription with the fields it lacks taken from [other] (the same channel in a backup). */
private fun Subscription.filledFrom(other: Subscription) = copy(
    url = url ?: other.url, avatar = avatar ?: other.avatar, category = category ?: other.category,
    alwaysArchiveSinceMillis = alwaysArchiveSinceMillis ?: other.alwaysArchiveSinceMillis, uploadGapMillis = uploadGapMillis ?: other.uploadGapMillis,
    description = description ?: other.description, tags = tags.ifEmpty { other.tags },
)

/** The id of each backup media link on this device, by index; null for one not restored. A merge matches by name, ignoring case. */
private suspend fun Library.restoreMediaLinks(links: List<BMediaLink>, replace: Boolean): List<Long?> {
    val byName = if (replace) mutableMapOf() else db.mediaLinks().list().associateBy({ it.name.lowercase() }, { it.id }).toMutableMap()
    return links.map { l ->
        // why: members need no subscription (ADR 0071), but a link keeps each member once and needs two of them
        val members = l.members.distinctBy { Triple(it.source, it.kind, it.refId) }
        val match = byName[l.name.lowercase()]
        if (match != null) {
            val have = db.mediaLinks().members(match)
            val keys = have.map { Triple(it.source, it.kind, it.refId) }.toSet()
            val start = (have.maxOfOrNull { it.position } ?: -1) + 1
            db.mediaLinks().addMembers(members.filter { Triple(it.source, it.kind, it.refId) !in keys }.mapIndexed { i, m -> MediaLinkMember(match, m.source, m.kind, m.refId, m.name, m.avatar, m.url, m.type, start + i) })
            return@map match
        }
        if (members.size < 2) return@map null
        val id = db.mediaLinks().insert(
            MediaLink(name = l.name, avatarSource = l.avatar?.source, avatarKind = l.avatar?.kind, avatarRefId = l.avatar?.refId, createdAtMillis = l.createdAtMillis, preferredSource = l.preferredSource),
        )
        db.mediaLinks().addMembers(members.mapIndexed { i, m -> MediaLinkMember(id, m.source, m.kind, m.refId, m.name, m.avatar, m.url, m.type, i) })
        byName[l.name.lowercase()] = id
        id
    }
}

private fun groupMatchKey(autoCategory: String?, name: String) = autoCategory?.let { "category:$it" } ?: "name:${name.lowercase()}"

/** Groups, their members and bans (only for subscriptions in [present]), left-out groups and media links. A merge matches by auto category, else name. */
private suspend fun Library.restoreGroups(groups: List<BGroup>, present: Set<SubKey>, linkIds: List<Long?>, replace: Boolean) {
    val local = if (replace) emptyList() else db.groups().list()
    val byKey = local.associateBy({ groupMatchKey(it.autoCategory, it.name) }, { it.id }).toMutableMap()
    // why: new groups go after the local ones in the backup's own order, so a merge into an empty library keeps the positions
    val base = if (replace) 0 else db.groups().nextPosition()
    val restored = mutableListOf<Pair<Long, BGroup>>()
    for (g in groups) {
        val key = groupMatchKey(g.autoCategory, g.name)
        val id = byKey[key] ?: db.groups().insert(g.toEntity().let { it.copy(position = base + it.position) }).also { byKey[key] = it }
        restored += id to g
        db.groups().addMembers(g.members.filter { SubKey(it.source, it.creatorId) in present }.map { GroupMember(groupId = id, source = it.source, creatorId = it.creatorId) })
        db.groups().addBans(g.banned.filter { SubKey(it.source, it.creatorId) in present }.map { GroupBan(groupId = id, source = it.source, creatorId = it.creatorId) })
    }
    val byName = byKey.filterKeys { it.startsWith("name:") }.mapKeys { it.key.removePrefix("name:") }
    for ((id, g) in restored) {
        db.groups().addExclusions(g.excludes.mapNotNull { byName[it.lowercase()] }.filter { it != id }.distinct().map { GroupExclusion(id, it) })
        if (g.allChannels || g.autoCategory != null) continue
        db.groups().addMediaLinks(g.mediaLinks.mapNotNull { linkIds.getOrNull(it) }.distinct().map { GroupMediaLink(id, it) })
    }
}

private suspend fun Library.restoreHistory(b: Backup, replace: Boolean) {
    if (replace) {
        db.history().deleteAll()
        db.partProgress().deleteAll()
    }
    val history = if (replace) emptyMap() else db.history().list().associateBy { it.source to it.itemId }
    db.history().insertAll(b.history.map { it.toEntity() }.filter { h -> history[h.source to h.itemId].let { it == null || h.lastWatchedAtMillis > it.lastWatchedAtMillis } })
    val parts = if (replace) emptyMap() else db.partProgress().list().associateBy { Triple(it.source, it.itemId, it.partId) }
    db.partProgress().insertAll(b.partProgress.map { it.toEntity() }.filter { p -> parts[Triple(p.source, p.itemId, p.partId)].let { it == null || p.updatedAtMillis > it.updatedAtMillis } })
    if (b.watchSessions != null) {
        if (replace) db.watchSessions().deleteAll()
        val have = db.watchSessions().list().map { Triple(it.source, it.itemId, it.startedAtMillis) }.toSet()
        db.watchSessions().insertAll(b.watchSessions.map { it.toEntity() }.filter { Triple(it.source, it.itemId, it.startedAtMillis) !in have })
    }
    if (b.updates != null) {
        if (replace) db.updates().deleteAll()
        val have = db.updates().list().associateBy { it.source to it.itemId }
        // why: a mark read on either device stays read
        db.updates().upsertAll(b.updates.map { u -> have[u.source to u.itemId]?.let { it.copy(readAtMillis = it.readAtMillis ?: u.readAtMillis) } ?: u.toEntity() })
    }
    val local = db.downloads().list().map { it.source to it.itemId }.toSet()
    db.downloads().insertAll(b.downloads.filter { (it.source to it.itemId) !in local }.map {
        it.toEntity(if (it.path != null && java.io.File(it.path).exists()) DownloadStatus.DONE else DownloadStatus.MISSING)
    })
}

/** Built-in, then source playlist, then (for the user's own) name, ignoring case. */
private fun playlistMatchKey(builtin: String?, remoteSource: String?, remoteId: String?, name: String) = when {
    builtin != null -> "builtin:$builtin"
    remoteSource != null && remoteId != null -> "remote:$remoteSource|$remoteId"
    else -> "name:${name.lowercase()}"
}

private suspend fun Library.restorePlaylists(b: Backup, replace: Boolean) {
    if (b.playlists != null) {
        if (replace) {
            db.playlists().deleteAll()
            db.playlists().deleteAllFolders()
        }
        val folderByName = if (replace) mutableMapOf() else db.playlists().listFolders().associateBy({ it.name.lowercase() }, { it.id }).toMutableMap()
        val folderIds = b.folders.map { f -> folderByName.getOrPut(f.name.lowercase()) { db.playlists().insertFolder(PlaylistFolder(name = f.name, createdAtMillis = f.createdAtMillis)) } }
        val local = if (replace) mutableMapOf() else db.playlists().list().associateBy({ playlistMatchKey(it.builtin?.name, it.remoteSource, it.remoteId, it.name) }, { it.id }).toMutableMap()
        for (p in b.playlists) {
            val entity = p.toEntity()
            val key = playlistMatchKey(entity.builtin?.name, entity.remoteSource, entity.remoteId, entity.name)
            val match = local[key]
            val id = match ?: db.playlists().insert(entity).also { local[key] = it }
            val have = if (match == null) emptySet() else db.playlists().entries(id).map { it.source to it.itemId }.toSet()
            val start = if (match == null) 0 else (db.playlists().maxPosition(id) ?: -1) + 1
            val items = p.items.filter { (it.source to it.itemId) !in have }.sortedBy { it.position }
            db.playlists().insertEntries(items.mapIndexed { i, item -> item.toEntity(playlistId = id).let { if (match == null) it else it.copy(position = start + i) } })
            db.playlists().insertFolderMembers(p.folders.mapNotNull { folderIds.getOrNull(it) }.map { PlaylistFolderMember(it, id) })
            db.playlists().insertExclusions(p.excluded.map { SmartExclusion(id, it.source, it.itemId) })
        }
    }
    if (b.bookmarks != null) {
        if (replace) db.bookmarks().deleteAll()
        val have = db.bookmarks().list().map { Triple(it.source, it.itemId, it.positionMillis) }.toSet()
        db.bookmarks().insertAll(b.bookmarks.map { it.toEntity() }.filter { Triple(it.source, it.itemId, it.positionMillis) !in have }.distinctBy { Triple(it.source, it.itemId, it.positionMillis) })
    }
    if (b.queue != null) {
        if (replace) db.queue().deleteAll()
        val local = db.queue().list()
        val have = local.map { it.source to it.itemId }.toSet()
        val hasCurrent = local.any { it.current }
        val start = (local.maxOfOrNull { it.position } ?: -1) + 1
        b.queue.filter { (it.source to it.itemId) !in have }.distinctBy { it.source to it.itemId }.forEachIndexed { i, q ->
            db.queue().insert(q.toEntity(start + i, current = q.current && !hasCurrent))
        }
    }
}

/**
 * The backup's values win for the keys it holds, in merge and replace alike, so a restore never turns the lock off or drops a login. The proxy login
 * only goes onto the proxy address it was made for; the lock's secret starts with no failed tries.
 */
private suspend fun Library.restoreSecrets(s: BSecrets) {
    if (s.proxy != null && db.settings().get(PROXY_KEY) == s.proxy) {
        for ((k, v) in s.proxyLogin) if (k in PROXY_LOGIN_KEYS) db.settings().put(Setting(k, v))
    }
    for ((k, v) in s.lock) if (k in LOCK_KEYS) db.settings().put(Setting(k, v))
    if (LockSecretPref.key in s.lock) {
        db.settings().delete(LockFailuresPref.key)
        db.settings().delete(LockRetryAtPref.key)
    }
}

/**
 * Installs again every backed-up extension that is not installed, from its repo when that repo is pinned here (trusted in the preview), with the
 * domains approved on the device that made the backup.
 */
private suspend fun Library.reinstallExtensions(b: Backup): List<ExtensionRestore> {
    val outcomes = mutableListOf<ExtensionRestore>()
    for (e in b.extensions.orEmpty().distinctBy { it.id }) {
        if (db.extensions().installed(e.id) != null) continue
        outcomes += runCatching {
            if (db.extensions().repo(e.repoUrl) == null) return@runCatching ExtensionRestore(e.id, e.name, false, "repo not trusted")
            val repo = previewRepo(e.repoUrl)
            if (repo.key != KeyCheck.Trusted) return@runCatching ExtensionRestore(e.id, e.name, false, "repo key changed")
            val entry = repo.index.extensions.filter { it.id == e.id }.maxWithOrNull(compareBy({ semver(it.version).first }, { semver(it.version).second }, { semver(it.version).third }))
                ?: return@runCatching ExtensionRestore(e.id, e.name, false, "no longer in its repo")
            when (val r = install(e.repoUrl, entry, e.domains.toSet())) {
                InstallResult.Installed -> ExtensionRestore(e.id, e.name, true)
                is InstallResult.NeedsApproval -> ExtensionRestore(e.id, e.name, false, "needs new domains: ${r.domains.sorted().joinToString()}")
            }
        }.getOrElse { ExtensionRestore(e.id, e.name, false, it.message ?: it::class.simpleName) }
    }
    return outcomes
}

/** The stored values of installed extensions (ADR 0086): on a merge only the keys this device lacks. */
private suspend fun Library.restoreStore(values: List<BStored>, replace: Boolean) {
    val store = values.groupBy { it.extensionId }
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            for ((id, values) in store) {
                if (db.extensions().installed(id) == null) continue
                if (replace) db.extensions().deleteStoreOf(id)
                val have = db.extensions().storeOf(id).map { it.key }.toSet()
                values.filter { it.key !in have }.forEach { db.extensions().putStore(StoredValue(id, it.key, it.value)) }
            }
        }
    }
}
