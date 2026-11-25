package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyUserPref
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer

internal val PROXY_KEY: String = ProxyPref.key
internal val PROXY_LOGIN_KEYS: Set<String> = setOf(ProxyUserPref.key, ProxyPasswordPref.key)

// why: not the failure count or the wait, which belong to the tries made on this device
internal val LOCK_KEYS: Set<String> = setOf(AppLockPref.key, LockTimeoutPref.key, LockSecretPref.key, LockSecretKindPref.key, LockRecoveryPref.key)

// why: an allowlist, so a new device setting stays out of backups until someone decides it belongs to one
private val PERSONALIZATION_KEYS = listOf(
    "${DEVICE_PREFIX}theme.", "${DEVICE_PREFIX}ui.", "${DEVICE_PREFIX}gestures", "${DEVICE_PREFIX}language", "${DEVICE_PREFIX}library.start",
    "${DEVICE_PREFIX}player.anchor", "${DEVICE_PREFIX}player.panelWidth", "${DEVICE_PREFIX}player.keepAwake", "${DEVICE_PREFIX}player.systemBrightness",
    "${DEVICE_PREFIX}player.systemVolume", "${DEVICE_PREFIX}desktop.closeMinimizes",
)

/**
 * The backup section a setting travels in (ADR 0085, 0086): Secrets for the proxy login and the app lock, App settings for a synced key,
 * Personalization or Network for the device keys listed for them, null for one never backed up. Export and restore ask only this.
 */
public fun backupSectionOf(key: String): BackupSection? = when {
    key in PROXY_LOGIN_KEYS || key in LOCK_KEYS -> BackupSection.SECRETS
    PrefScope.of(key) == PrefScope.SYNCED -> BackupSection.SETTINGS
    !key.startsWith(DEVICE_PREFIX) -> null
    key.endsWith(".density") || PERSONALIZATION_KEYS.any { key == it || key.startsWith(if (it.endsWith(".")) it else "$it.") } -> BackupSection.PERSONALIZATION
    key == "${DEVICE_PREFIX}net.proxy" || key.startsWith("${DEVICE_PREFIX}relay.") -> BackupSection.NETWORK
    else -> null
}

/** How a restore joins a present table with this device's rows (ADR 0085, 0090). */
internal enum class MergeRule {
    /** The row with the newer update time wins, by key. */
    NEWER,
    /** The union, by key; a key on both keeps the local row. */
    UNION,
    /** Rows are matched (by name, category, built-in...) and a match gets the union of its children; the local fields stay. */
    MATCH,
    /** The backup's rows are added after the local ones. */
    APPEND,
    /** The backup's values win for the keys it holds; other keys stay. */
    BACKUP_WINS,
}

/** What an export carries from one table to the next (indexes other tables refer to). */
internal class ExportRun {
    /** media_links id -> index in the mediaLinks table, set by that table. */
    var mediaLinkIndex: Map<Long, Int> = emptyMap()
    /** playlist_folders id -> index in the folders table. */
    var folderIndex: Map<Long, Int> = emptyMap()
}

/** What a restore carries from one table to the next, and what it reports. */
internal class RestoreRun(val createdAtMillis: Long, val trusted: Set<String>) {
    /** Subscriptions present after the subscriptions table; null when the file has none, then groups use the local ones. */
    var present: Set<SubKey>? = null
    /** This device's id of each backup media link, by index; null for one not restored. */
    var mediaLinkIds: List<Long?> = emptyList()
    /** This device's id of each backup folder, by index. */
    var folderIds: List<Long> = emptyList()
    var droppedGrants: Int = 0
    val extensions: MutableList<ExtensionRestore> = mutableListOf()
}

/**
 * One table a backup carries (ADR 0090): its [name] in the file's `tables`, its [section], its wire shape [serializer], the Room tables it
 * holds ([roomTables]), its export and its restore. [replaceKeepsLocal]: a replace still keeps the local rows (downloads, repos, extensions).
 */
internal abstract class BackupTable<W>(
    val name: String, val section: BackupSection, val serializer: KSerializer<W>, val roomTables: Set<String>, val rule: MergeRule,
    val replaceKeepsLocal: Boolean = false,
) {
    abstract suspend fun export(lib: Library, run: ExportRun): W
    /** Runs inside the restore's one write transaction. */
    abstract suspend fun restore(lib: Library, value: W, replace: Boolean, run: RestoreRun)
    /** Runs after that transaction commits (reinstalls, the extension store). */
    open suspend fun afterCommit(lib: Library, value: W, replace: Boolean, run: RestoreRun) {}
}

/** A [BackupTable] made of three functions, so a module is one call. */
internal fun <W> backupTable(
    name: String, section: BackupSection, serializer: KSerializer<W>, roomTables: Set<String>, rule: MergeRule, replaceKeepsLocal: Boolean = false,
    afterCommit: (suspend Library.(W, Boolean, RestoreRun) -> Unit)? = null,
    export: suspend Library.(ExportRun) -> W,
    restore: suspend Library.(W, Boolean, RestoreRun) -> Unit,
): BackupTable<W> = object : BackupTable<W>(name, section, serializer, roomTables, rule, replaceKeepsLocal) {
    override suspend fun export(lib: Library, run: ExportRun): W = lib.export(run)
    override suspend fun restore(lib: Library, value: W, replace: Boolean, run: RestoreRun) = lib.restore(value, replace, run)
    override suspend fun afterCommit(lib: Library, value: W, replace: Boolean, run: RestoreRun) { afterCommit?.invoke(lib, value, replace, run) }
}

/**
 * A table of rows matched by [key]: [MergeRule.NEWER] by [time] or [MergeRule.UNION]; replace deletes every local row first, unless
 * [replaceKeepsLocal], when a replace merges.
 */
internal fun <E, W, K> rowTable(
    name: String, section: BackupSection, room: String, wire: KSerializer<W>, rule: MergeRule,
    list: suspend Library.() -> List<E>, toWire: (E) -> W, toEntity: (W, RestoreRun) -> E, key: (E) -> K, time: ((E) -> Long)?,
    deleteAll: suspend Library.() -> Unit, write: suspend Library.(List<E>) -> Unit, replaceKeepsLocal: Boolean = false,
): BackupTable<List<W>> = backupTable(name, section, ListSerializer(wire), setOf(room), rule, replaceKeepsLocal, export = { list().map(toWire) }) { value, replace, run ->
    val entities = value.map { toEntity(it, run) }.distinctBy(key)
    if (replace && !replaceKeepsLocal) {
        deleteAll()
        write(entities)
    } else {
        val local = list().associateBy(key)
        write(entities.filter { e -> local[key(e)].let { it == null || (rule == MergeRule.NEWER && time!!(e) > time(it)) } })
    }
}
