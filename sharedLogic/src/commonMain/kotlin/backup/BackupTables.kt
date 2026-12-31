package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.useReaderConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolderMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SmartExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.downloadPathExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isExtensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.reinstallExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.restoreStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.restoreTrust
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.usesHiddenBrowser
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockFailuresPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRetryAtPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilmFactsKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.strictestFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.GROUP_FACET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.isSavedViewKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.withViewFacets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

internal val PROXY_KEY: String = ProxyPref.key
internal val PROXY_LOGIN_KEYS: Set<String> = setOf(ProxyUserPref.key, ProxyPasswordPref.key)

// why: not the failure count or the wait, which belong to the tries made on this device
internal val LOCK_KEYS: Set<String> = setOf(AppLockPref.key, LockTimeoutPref.key, LockSecretPref.key, LockSecretKindPref.key, LockRecoveryPref.key)

/** The [LOCK_KEYS] a device with this check exports and restores: where the system checks the owner, the app's PIN and recovery code open nothing. */
private val LockCheck.backedUpKeys: Set<String>
    get() = when (this) {
        LockCheck.SYSTEM -> LOCK_KEYS - setOf(LockSecretPref.key, LockSecretKindPref.key, LockRecoveryPref.key)
        LockCheck.SECRET -> LOCK_KEYS
    }

// why: an allowlist, so a new device setting stays out of backups until someone decides it belongs to one
private val PERSONALIZATION_KEYS = listOf(
    "${DEVICE_PREFIX}theme.", "${DEVICE_PREFIX}ui.", "${DEVICE_PREFIX}gestures", "${DEVICE_PREFIX}language", "${DEVICE_PREFIX}library.start",
    "${DEVICE_PREFIX}player.anchor", "${DEVICE_PREFIX}player.panelWidth", "${DEVICE_PREFIX}player.keepAwake", "${DEVICE_PREFIX}player.systemBrightness",
    "${DEVICE_PREFIX}player.systemVolume", "${DEVICE_PREFIX}desktop.closeMinimizes",
)

/**
 * The backup section a setting travels in (ADR 0008): Secrets for the proxy login, the app lock and extension secret settings (ADR 0003), Titles for what is kept of a film, App settings for any other synced key,
 * Personalization or Network for the device keys listed for them, null for one never backed up. Export and restore ask only this.
 */
public fun backupSectionOf(key: String): BackupSection? = when {
    key in PROXY_LOGIN_KEYS || key in LOCK_KEYS || key == TelegramKeyPref.key || isExtensionSecretKey(key) -> BackupSection.SECRETS
    isFilmFactsKey(key) -> BackupSection.TITLES
    PrefScope.of(key) == PrefScope.SYNCED -> BackupSection.SETTINGS
    !key.startsWith(DEVICE_PREFIX) -> null
    key.endsWith(".density") || PERSONALIZATION_KEYS.any { key == it || key.startsWith(if (it.endsWith(".")) it else "$it.") } -> BackupSection.PERSONALIZATION
    key == "${DEVICE_PREFIX}net.proxy" || key.startsWith("${DEVICE_PREFIX}relay.") -> BackupSection.NETWORK
    else -> null
}

/** How a restore joins a present table with this device's rows (ADR 0008). */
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

/** What the backup tables read and write: the database, the settings (whose secrets are sealed), the extensions a restore installs again and who opens this device's lock. */
internal class BackupStores(val db: TybaDatabase, val prefs: PrefStore, val extensions: ExtensionRepository, val lockCheck: LockCheck)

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

    /** This device's playlists by what matches one of the backup to them. */
    val playlistIds: MutableMap<String, Long> = mutableMapOf()

    /** Where the items of each backup playlist go, by index. */
    val playlists: MutableList<PlaylistTarget> = mutableListOf()
    var droppedGrants: Int = 0
    val extensions: MutableList<ExtensionRestore> = mutableListOf()

    /** Secrets this device could not seal again (ADR 0023), left as they were. */
    val skippedSecrets: MutableList<String> = mutableListOf()

    /** What waits for the restore's transaction to commit (reinstalls, the extension store), in table order. */
    val afterCommit: MutableList<suspend () -> Unit> = mutableListOf()
}

/** The playlist [id] of this device that a restore fills; [matched] when it was there before, so the items are added after its own. */
internal class PlaylistTarget(val id: Long, val matched: Boolean)

/** One reading of [table] in a restore. */
internal class TableReading(val table: String, val restore: suspend (BackupStores, TableReader, Boolean, RestoreRun) -> Unit)

/**
 * One table a backup carries (ADR 0008): its [name] in the file's `tables`, its [section], the Room tables it holds ([roomTables]), its export and
 * its restore. [replaceKeepsLocal]: a replace still keeps the local rows (downloads, repos, extensions). [replaceAbsent]: what a replace does when
 * the file has the section and not this table, as one made before it; null leaves the local rows.
 */
internal sealed class BackupTable(
    val name: String,
    val section: BackupSection,
    val roomTables: Set<String>,
    val rule: MergeRule,
    val replaceKeepsLocal: Boolean,
    val replaceAbsent: (suspend BackupStores.() -> Unit)? = null,
) {
    /** Runs inside the export's one read transaction. */
    abstract suspend fun export(lib: BackupStores, run: ExportRun, out: TableWriter)

    /** Decodes all of the table, so one that does not decode refuses the file; its value where the table is read whole, else null. */
    abstract suspend fun check(input: TableReader): Any?

    /** How a restore reads the table inside its one write transaction: once, unless a part of each row has to be known before the rest is read. */
    abstract val readings: List<TableReading>

    /** What a restore reads of the table after its transaction and [RestoreRun.afterCommit], when the extensions are installed again. */
    open val lastReadings: List<TableReading> get() = emptyList()
}

/** A [BackupTable] held whole in memory, for one that stays small or whose rows need each other. [afterCommit] runs after the restore's transaction. */
internal class WholeTable<W>(
    name: String,
    section: BackupSection,
    private val serializer: KSerializer<W>,
    roomTables: Set<String>,
    rule: MergeRule,
    replaceKeepsLocal: Boolean = false,
    private val afterCommit: (suspend BackupStores.(W, Boolean, RestoreRun) -> Unit)? = null,
    private val export: suspend BackupStores.(ExportRun) -> W,
    private val restore: suspend BackupStores.(W, Boolean, RestoreRun) -> Unit,
) : BackupTable(name, section, roomTables, rule, replaceKeepsLocal) {
    override suspend fun export(lib: BackupStores, run: ExportRun, out: TableWriter) = out.whole(serializer, lib.export(run))

    override suspend fun check(input: TableReader): Any? = input.whole(serializer)

    override val readings: List<TableReading> = listOf(
        TableReading(name) { lib, input, replace, run ->
            val value = input.whole(serializer)
            lib.restore(value, replace, run)
            if (afterCommit != null) run.afterCommit += { afterCommit(lib, value, replace, run) }
        },
    )
}

/** A [BackupTable] that can have any number of rows: they go out and come in a chunk at a time, so it takes the memory of one chunk. */
internal class RowsTable<W>(
    name: String,
    section: BackupSection,
    private val wire: KSerializer<W>,
    roomTables: Set<String>,
    rule: MergeRule,
    replaceKeepsLocal: Boolean = false,
    replaceAbsent: (suspend BackupStores.() -> Unit)? = null,
    private val export: suspend BackupStores.(ExportRun) -> Flow<List<W>>,
    private val restore: suspend BackupStores.(Flow<List<W>>, Boolean, RestoreRun) -> Unit,
) : BackupTable(name, section, roomTables, rule, replaceKeepsLocal, replaceAbsent) {
    override suspend fun export(lib: BackupStores, run: ExportRun, out: TableWriter) = out.rows(wire, lib.export(run))

    override suspend fun check(input: TableReader): Any? {
        input.rows(wire).collect()
        return null
    }

    override val readings: List<TableReading> = listOf(TableReading(name) { lib, input, replace, run -> lib.restore(input.rows(wire), replace, run) })
}

/** A [BackupTable] whose rows each have any number of items ([shape]), which go out and come in a chunk at a time too. */
internal class ItemsTable<W, I>(
    name: String,
    section: BackupSection,
    private val shape: ItemRows<W, I>,
    roomTables: Set<String>,
    rule: MergeRule,
    private val export: suspend BackupStores.(ExportRun) -> Flow<Pair<W, Flow<List<I>>>>,
    restoreRow: suspend BackupStores.(W, RestoreRun) -> Unit,
    beforeRows: suspend BackupStores.(Boolean, RestoreRun) -> Unit,
    restoreItems: suspend BackupStores.(Int, List<I>, RestoreRun) -> Unit,
) : BackupTable(name, section, roomTables, rule, replaceKeepsLocal = false) {
    override suspend fun export(lib: BackupStores, run: ExportRun, out: TableWriter) = out.itemRows(shape, lib.export(run))

    override suspend fun check(input: TableReader): Any? {
        input.itemRows(shape, items = { _, _ -> }) { _, _ -> }
        return null
    }

    // why: the items come before some of the fields that say which local row they belong to, so all rows are restored before any item
    override val readings: List<TableReading> = listOf(
        TableReading(name) { lib, input, replace, run ->
            lib.beforeRows(replace, run)
            input.itemRows(shape, items = null) { _, row -> lib.restoreRow(row, run) }
        },
        TableReading(name) { lib, input, _, run -> input.itemRows(shape, items = { row, chunk -> lib.restoreItems(row, chunk, run) }) { _, _ -> } },
    )
}

/** A [BackupTable] that is one value with any number of items ([shape]), which a restore writes with [restoreItems] once the extensions are installed again. */
internal class LateItemsTable<W, I>(
    name: String,
    section: BackupSection,
    private val shape: ItemRows<W, I>,
    roomTables: Set<String>,
    rule: MergeRule,
    private val export: suspend BackupStores.() -> Pair<W, Flow<List<I>>>,
    restoreItems: suspend BackupStores.(Flow<List<I>>, Boolean) -> Unit,
    restore: suspend BackupStores.(W, RestoreRun) -> Unit,
) : BackupTable(name, section, roomTables, rule, replaceKeepsLocal = false) {
    override suspend fun export(lib: BackupStores, run: ExportRun, out: TableWriter) {
        val (value, items) = lib.export()
        out.itemRow(shape, value, items)
    }

    override suspend fun check(input: TableReader): Any? {
        input.itemRow(shape) { }
        return null
    }

    override val readings: List<TableReading> = listOf(TableReading(name) { lib, input, _, run -> lib.restore(input.itemRow(shape, items = null), run) })

    override val lastReadings: List<TableReading> = listOf(
        TableReading(name) { lib, input, replace, _ -> lib.restoreItems(flow { input.itemRow(shape) { emit(it) } }, replace) },
    )
}

/** The rows of the Room table [room] in the order they are stored, a chunk at a time; [page] reads those of a range of rowids. */
private fun <E> BackupStores.pages(room: String, page: suspend BackupStores.(first: Long, last: Long) -> List<E>): Flow<List<E>> = pagesOf({ lastRowId(db, room, it) }) { first, last -> page(first, last) }

/** The rows of ranges that follow each other: [end] is the last number of the range that starts at the one given, null when no row is left. */
private fun <E> pagesOf(end: suspend (first: Long) -> Long?, page: suspend (first: Long, last: Long) -> List<E>): Flow<List<E>> = flow {
    var first = Long.MIN_VALUE
    while (true) {
        val last = end(first) ?: break
        emit(page(first, last))
        if (last == Long.MAX_VALUE) break
        first = last + 1
    }
}

/** The rowid that ends the chunk of [table] that starts at [first]; null when no row is left. */
private suspend fun lastRowId(db: TybaDatabase, table: String, first: Long): Long? = db.useReaderConnection { c ->
    c.usePrepared("SELECT MAX(rowid) FROM (SELECT rowid FROM $table WHERE rowid >= ? ORDER BY rowid LIMIT $BACKUP_CHUNK_ROWS)") { st ->
        st.bindLong(1, first)
        if (st.step() && !st.isNull(0)) st.getLong(0) else null
    }
}

/**
 * A table of rows matched by [key]: [MergeRule.NEWER] by [time] or [MergeRule.UNION]; replace deletes every local row first, unless
 * [replaceKeepsLocal], when a replace merges. [among] is the local rows that may have the key of one of those given; a table leaves it out when
 * [write] itself keeps a stored row. [replaceEmptiesAbsent]: a replace deletes the local rows of a table the file lacks too. Of two rows of a file with one key, the rule picks as between the file and this device.
 */
internal fun <E, W, K> rowTable(
    name: String,
    section: BackupSection,
    room: String,
    wire: KSerializer<W>,
    rule: MergeRule,
    page: suspend BackupStores.(first: Long, last: Long) -> List<E>,
    toWire: (E) -> W,
    toEntity: (W, RestoreRun) -> E,
    key: (E) -> K,
    time: ((E) -> Long)?,
    deleteAll: suspend BackupStores.() -> Unit,
    write: suspend BackupStores.(List<E>) -> Unit,
    among: suspend BackupStores.(List<E>) -> List<E> = { emptyList() },
    replaceKeepsLocal: Boolean = false,
    replaceEmptiesAbsent: Boolean = false,
): BackupTable = RowsTable(name, section, wire, setOf(room), rule, replaceKeepsLocal, deleteAll.takeIf { replaceEmptiesAbsent }, export = { pages(room, page).map { rows -> rows.map(toWire) } }) { rows, replace, run ->
    if (replace && !replaceKeepsLocal) deleteAll()
    rows.collect { chunk ->
        val restored = chunk.map { toEntity(it, run) }.groupingBy(key).reduce { _, kept, e -> if (time != null && time(e) > time(kept)) e else kept }
        val local = among(restored.values.toList()).associateBy(key)
        write(restored.filter { (k, e) -> local[k].let { it == null || (time != null && time(e) > time(it)) } }.values.toList())
    }
}

/** What [read] gives for the ids of each source among [this], so a chunk's rows are looked up by their key's index. */
private suspend fun <E, R> List<E>.bySource(source: (E) -> String, id: (E) -> String, read: suspend (source: String, ids: List<String>) -> List<R>): List<R> = groupBy(source, id).flatMap { (s, ids) -> read(s, ids.distinct()) }

/** The repos and grants of the Extensions section (ADR 0008). */
@Serializable internal data class BTrust(val repos: List<BRepo> = emptyList(), val grants: List<BGrant> = emptyList())

/**
 * The tables a backup carries, in export and restore order: a table that refers to another comes after it (groups after media links and
 * subscriptions, playlists after folders). A new table is one entry here plus its `Tables.kt` row (ADR 0008).
 */
internal object BackupTables {
    val all: List<BackupTable> = listOf(
        subscriptions(), followStates(), mediaLinks(), groups(),
        rowTable(
            "externalIds", BackupSection.TITLES, "external_ids", BExternalId.serializer(), MergeRule.UNION,
            page = { first, last -> db.externalIds().page(first, last) }, toWire = { BExternalId(it.localKey, it.scheme, it.id, it.origin, it.confirmed) },
            toEntity = { w, run -> ExternalId(w.localKey, w.scheme, w.id, w.origin, w.confirmed, run.createdAtMillis) },
            key = { it.localKey to it.scheme }, time = null, deleteAll = { db.externalIds().deleteAll() }, write = { db.externalIds().insertIgnore(it) },
        ),
        rowTable(
            "tracked", BackupSection.TITLES, "tracked", BTracked.serializer(), MergeRule.NEWER,
            page = { first, last -> db.tracked().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { it.source to it.seriesId }, time = { it.updatedAtMillis }, deleteAll = { db.tracked().deleteAll() }, write = { db.tracked().insertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.seriesId }) { source, ids -> db.tracked().among(source, ids) } },
        ),
        // why: a join left over when Titles is swapped for an older backup would hide one of its titles in another work (ADR 0030)
        rowTable(
            "workSources", BackupSection.TITLES, "work_sources", BWorkSource.serializer(), MergeRule.NEWER,
            page = { first, last -> db.workSources().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { it.source to it.seriesId }, time = { it.updatedAtMillis }, deleteAll = { db.workSources().deleteAll() }, write = { db.workSources().upsertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.seriesId }) { source, ids -> db.workSources().among(source, ids) } }, replaceEmptiesAbsent = true,
        ),
        rowTable(
            "entryPlaces", BackupSection.TITLES, "entry_places", BEntryPlace.serializer(), MergeRule.NEWER,
            page = { first, last -> db.entryPlaces().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { it.source to it.itemId }, time = { it.updatedAtMillis }, deleteAll = { db.entryPlaces().deleteAll() }, write = { db.entryPlaces().upsertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.itemId }) { source, ids -> db.entryPlaces().among(source, ids) } }, replaceEmptiesAbsent = true,
        ),
        films(),
        rowTable(
            "customVolumes", BackupSection.TITLES, "custom_volumes", BCustomVolume.serializer(), MergeRule.NEWER,
            page = { first, last -> db.customVolumes().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { Triple(it.source, it.seriesId, it.id) }, time = { it.updatedAtMillis }, deleteAll = { db.customVolumes().deleteAll() }, write = { db.customVolumes().upsertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.seriesId }) { source, ids -> db.customVolumes().among(source, ids) } },
        ),
        rowTable(
            "seriesGrouping", BackupSection.TITLES, "series_grouping", BSeriesGrouping.serializer(), MergeRule.NEWER,
            page = { first, last -> db.seriesGrouping().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { it.source to it.seriesId }, time = { it.updatedAtMillis }, deleteAll = { db.seriesGrouping().deleteAll() }, write = { db.seriesGrouping().upsertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.seriesId }) { source, ids -> db.seriesGrouping().among(source, ids) } },
        ),
        rowTable(
            "pendingProgress", BackupSection.TITLES, "pending_progress", BPending.serializer(), MergeRule.UNION,
            page = { first, last -> db.pendingProgress().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { Triple(it.source, it.seriesId, it.chapterUrl) }, time = null, deleteAll = { db.pendingProgress().deleteAll() }, write = { db.pendingProgress().insertIgnore(it) },
        ),
        rowTable(
            "pendingWorks", BackupSection.TITLES, "pending_works", BPendingWork.serializer(), MergeRule.NEWER,
            page = { first, last -> db.pendingWorks().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { it.id }, time = { it.updatedAtMillis }, deleteAll = { db.pendingWorks().deleteAll() }, write = { db.pendingWorks().upsertAll(it) },
            among = { rows -> rows.map { it.id }.chunked(SAVEPOINT_ROWS).flatMap { db.pendingWorks().among(it) } }, replaceEmptiesAbsent = true,
        ),
        rowTable(
            "trackerRecords", BackupSection.TITLES, "tracker_records", BTrackerRecord.serializer(), MergeRule.NEWER,
            page = { first, last -> db.trackerRecords().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { Triple(it.source, it.seriesId, it.service) }, time = { it.updatedAtMillis }, deleteAll = { db.trackerRecords().deleteAll() }, write = { db.trackerRecords().upsertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.seriesId }) { source, ids -> db.trackerRecords().among(source, ids) } },
        ),
        rowTable(
            "history", BackupSection.HISTORY, "history", BHistory.serializer(), MergeRule.NEWER,
            page = { first, last -> db.history().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { it.source to it.itemId }, time = { it.lastWatchedAtMillis }, deleteAll = { db.history().deleteAll() }, write = { db.history().insertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.itemId }) { source, ids -> db.history().among(source, ids) } },
        ),
        rowTable(
            "partProgress", BackupSection.HISTORY, "part_progress", BPartProgress.serializer(), MergeRule.NEWER,
            page = { first, last -> db.partProgress().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { Triple(it.source, it.itemId, it.partId) }, time = { it.updatedAtMillis }, deleteAll = { db.partProgress().deleteAll() }, write = { db.partProgress().insertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.itemId }) { source, ids -> db.partProgress().among(source, ids) } },
        ),
        rowTable(
            "watchSessions", BackupSection.HISTORY, "watch_sessions", BWatchSession.serializer(), MergeRule.UNION,
            page = { first, last -> db.watchSessions().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { Triple(it.source, it.itemId, it.startedAtMillis) }, time = null, deleteAll = { db.watchSessions().deleteAll() }, write = { db.watchSessions().insertAll(it) },
        ),
        inboxEvents(),
        rowTable(
            "downloads", BackupSection.HISTORY, "downloads", BDownload.serializer(), MergeRule.UNION,
            page = { first, last -> db.downloads().page(first, last) }, toWire = { it.toWire() },
            toEntity = { w, _ -> w.toEntity(if (!w.path.isNullOrEmpty() && downloadPathExists(w.path)) DownloadStatus.DONE else DownloadStatus.MISSING) },
            key = { it.source to it.itemId }, time = null, deleteAll = {}, write = { db.downloads().insertAll(it) }, replaceKeepsLocal = true,
        ),
        folders(), playlists(),
        rowTable(
            "bookmarks", BackupSection.PLAYLISTS, "bookmarks", BBookmark.serializer(), MergeRule.UNION,
            page = { first, last -> db.bookmarks().page(first, last) }, toWire = { it.toWire() }, toEntity = { w, _ -> w.toEntity() },
            key = { Triple(it.source, it.itemId, it.positionMillis) }, time = null, deleteAll = { db.bookmarks().deleteAll() }, write = { db.bookmarks().insertAll(it) },
            among = { rows -> rows.bySource({ it.source }, { it.itemId }) { source, ids -> db.bookmarks().among(source, ids) } },
        ),
        rowTable(
            "bookHighlights", BackupSection.PLAYLISTS, "book_highlights", BookHighlight.serializer(), MergeRule.UNION,
            page = { first, last -> db.bookHighlights().page(first, last) }, toWire = { it }, toEntity = { row, _ -> row },
            key = { it.id }, time = null, deleteAll = { db.bookHighlights().deleteAll() }, write = { db.bookHighlights().insertAll(it) },
        ),
        queue(), trust(), extensions(),
        settingsTable("settings", BackupSection.SETTINGS), settingsTable("personalization", BackupSection.PERSONALIZATION), settingsTable("network", BackupSection.NETWORK),
        secrets(),
    )
}

/** This subscription with the fields it lacks taken from [other] (the same channel in a backup). */
private fun Subscription.filledFrom(other: Subscription) = copy(
    url = url ?: other.url,
    avatar = avatar ?: other.avatar,
    category = category ?: other.category,
    alwaysArchiveSinceMillis = alwaysArchiveSinceMillis ?: other.alwaysArchiveSinceMillis,
    uploadGapMillis = uploadGapMillis ?: other.uploadGapMillis,
    family = family ?: other.family,
    description = description ?: other.description,
    tags = tags.ifEmpty { other.tags },
)

private fun subscriptions() = RowsTable(
    "subscriptions",
    BackupSection.TITLES,
    BSub.serializer(),
    setOf("subscriptions"),
    MergeRule.MATCH,
    export = { pages("subscriptions") { first, last -> db.subscriptions().page(first, last) }.map { rows -> rows.map { it.toWire() } } },
) { rows, replace, run ->
    val localKeys = db.subscriptions().keys()
    val backupKeys = mutableSetOf<SubKey>()
    rows.collect { chunk ->
        val local = chunk.bySource({ it.source }, { it.creatorId }) { source, ids -> db.subscriptions().among(source, ids) }.associateBy { it.key }
        for (s in chunk) {
            val mine = local[SubKey(s.source, s.creatorId)]
            val restored = s.toEntity(mine)
            db.subscriptions().upsert(if (replace || mine == null) restored else mine.filledFrom(restored))
            backupKeys += restored.key
        }
    }
    // why: deleting every subscription would cascade away the whole feed; only the ones the backup lacks go
    if (replace) {
        localKeys.filter { it !in backupKeys }.forEach {
            db.subscriptions().delete(it.source, it.creatorId)
            // why: a backup without inbox events leaves that table alone, and a follow that is gone has nothing pending; what was read stays as history
            db.inbox().deletePending(it.source, it.creatorId)
        }
    }
    run.present = if (replace) backupKeys else backupKeys + localKeys
}

private typealias MediaLinkMemberKey = Triple<String, SubscriptionKind, String>

/** A merge matches a media link to a local one by name, ignoring case, and a shared member; a replace never matches. */
private fun mediaLinks() = RowsTable(
    "mediaLinks",
    BackupSection.TITLES,
    BMediaLink.serializer(),
    setOf("media_links", "media_link_members"),
    MergeRule.MATCH,
    export = { run ->
        val links = db.mediaLinks().list()
        run.mediaLinkIndex = links.withIndex().associate { (i, l) -> l.id to i }
        val members = db.mediaLinks().listMembers().groupBy { it.linkId }
        links.chunked(BACKUP_CHUNK_ROWS).asFlow().map { chunk -> mediaLinksToWire(chunk, chunk.flatMap { members[it.id].orEmpty() }) }
    },
) { rows, replace, run ->
    if (replace) db.mediaLinks().deleteAll()
    val localMembers = if (replace) emptyMap() else db.mediaLinks().listMembers().groupBy({ it.linkId }, { MediaLinkMemberKey(it.source, it.kind, it.refId) })
    val byName = if (replace) emptyMap() else db.mediaLinks().list().groupBy({ it.name.lowercase() }, { it.id })
    val ids = mutableListOf<Long?>()
    run.mediaLinkIds = ids
    rows.collect { chunk ->
        for (l in chunk) {
            // why: members need no subscription (ADR 0006), but a link keeps each member once and needs two of them
            val members = l.members.distinctBy { it.key }
            val wanted = members.map { it.key }.toSet()
            val match = byName[l.name.lowercase()].orEmpty().firstOrNull { id -> localMembers[id].orEmpty().any { it in wanted } }
            ids += if (match != null) match.also { addMediaLinkMembers(it, members) } else insertMediaLink(l, members)
        }
    }
}

private val BMember.key get() = MediaLinkMemberKey(source, kind, refId)

private fun BMember.toEntity(link: Long, position: Int) = MediaLinkMember(link, source, kind, refId, name, avatar, url, type, position)

/** Adds the [members] that the media link [id] lacks after its own. */
private suspend fun BackupStores.addMediaLinkMembers(id: Long, members: List<BMember>) {
    val have = db.mediaLinks().members(id)
    val keys = have.map { MediaLinkMemberKey(it.source, it.kind, it.refId) }.toSet()
    val start = (have.maxOfOrNull { it.position } ?: -1) + 1
    db.mediaLinks().addMembers(members.filter { it.key !in keys }.mapIndexed { i, m -> m.toEntity(id, start + i) })
}

/** The id of the new media link [l]; null with fewer than two [members], when none is made. */
private suspend fun BackupStores.insertMediaLink(l: BMediaLink, members: List<BMember>): Long? {
    if (members.size < 2) return null
    val id = db.mediaLinks().insert(
        MediaLink(name = l.name, avatarSource = l.avatar?.source, avatarKind = l.avatar?.kind, avatarRefId = l.avatar?.refId, createdAtMillis = l.createdAtMillis, preferredSource = l.preferredSource),
    )
    db.mediaLinks().addMembers(members.mapIndexed { i, m -> m.toEntity(id, i) })
    return id
}

private fun groupMatchKey(autoCategory: String?, name: String) = autoCategory?.let { "category:$it" } ?: "name:${name.lowercase()}"

/** Groups, their members and bans (only for subscriptions the restore has), left-out groups and media links. A merge matches by auto category, else name. */
private fun groups() = RowsTable(
    "groups",
    BackupSection.TITLES,
    BGroup.serializer(),
    setOf("user_groups", "group_members", "group_bans", "group_exclusions", "group_media_links"),
    MergeRule.MATCH,
    export = { run ->
        val members = db.groups().listMembers().groupBy { it.groupId }
        val bans = db.groups().listBans().groupBy { it.groupId }
        val groups = db.groups().list()
        val groupNames = groups.associate { it.id to it.name }
        val excludes = db.groups().listExclusions().groupBy({ it.groupId }, { groupNames.getValue(it.excludedGroupId) })
        val groupLinks = db.groups().listMediaLinks().groupBy({ it.groupId }, { run.mediaLinkIndex.getValue(it.linkId) })
        groups.chunked(BACKUP_CHUNK_ROWS).asFlow().map { chunk -> chunk.map { it.toWire(members[it.id].orEmpty(), bans[it.id].orEmpty(), excludes[it.id].orEmpty(), groupLinks[it.id].orEmpty().sorted()) } }
    },
) { rows, replace, run ->
    if (replace) db.groups().deleteAll()
    val present = run.present ?: db.subscriptions().keys().toSet()
    val linkIds = run.mediaLinkIds
    val local = if (replace) emptyList() else db.groups().list()
    val byKey = local.associateBy({ groupMatchKey(it.autoCategory, it.name) }, { it.id }).toMutableMap()
    // why: new groups go after the local ones in the backup's own order, so a merge into an empty library keeps the positions
    val base = if (replace) 0 else db.groups().nextPosition()
    val excludes = mutableListOf<Pair<Long, List<String>>>()
    rows.collect { chunk ->
        for (g in chunk) {
            val key = groupMatchKey(g.autoCategory, g.name)
            val id = byKey[key] ?: db.groups().insert(g.toEntity().let { it.copy(position = base + it.position) }).also { byKey[key] = it }
            if (g.excludes.isNotEmpty()) excludes += id to g.excludes
            db.groups().addMembers(g.members.filter { SubKey(it.source, it.creatorId) in present }.map { GroupMember(groupId = id, source = it.source, creatorId = it.creatorId) })
            db.groups().addBans(g.banned.filter { SubKey(it.source, it.creatorId) in present }.map { GroupBan(groupId = id, source = it.source, creatorId = it.creatorId) })
            if (g.allChannels || g.autoCategory != null) continue
            db.groups().addMediaLinks(g.mediaLinks.mapNotNull { linkIds.getOrNull(it) }.distinct().map { GroupMediaLink(id, it) })
        }
    }
    // why: a group can leave out one that comes after it, so all of them are here first
    val byName = byKey.filterKeys { it.startsWith("name:") }.mapKeys { it.key.removePrefix("name:") }
    for ((id, names) in excludes) db.groups().addExclusions(names.mapNotNull { byName[it.lowercase()] }.filter { it != id }.distinct().map { GroupExclusion(id, it) })
}

private fun followStates() = RowsTable(
    "followStates",
    BackupSection.TITLES,
    BFollowState.serializer(),
    setOf("follow_states"),
    MergeRule.UNION,
    export = { pages("follow_states") { first, last -> db.followStates().page(first, last) }.map { rows -> rows.map { it.toWire() } } },
) { rows, replace, _ ->
    val local = db.followStates().list().associateBy { SubKey(it.source, it.creatorId) }
    val withFeed = db.feed().subscriptionsWithFeed().mapTo(HashSet()) { SubKey(it.source, it.creatorId) }
    if (replace) db.followStates().deleteAll()
    val seen = mutableSetOf<SubKey>()
    rows.collect { chunk ->
        val restored = chunk.map { it.toEntity() }.filter { seen.add(SubKey(it.source, it.creatorId)) }.map { state ->
            val key = SubKey(state.source, state.creatorId)
            val have = local[key]
            val generation = maxOf(state.generation, have?.generation ?: Int.MIN_VALUE)
            if (have != null && have.generation == generation && have.baselineComplete && key in withFeed) {
                have
            } else {
                // why: a backup has no feed rows, so a completed baseline in it could not tell the restored catalogue from new discoveries
                state.copy(generation = generation, baselineComplete = false, baselineAtMillis = null)
            }
        }
        db.followStates().upsertAll(restored)
    }
}

private fun inboxEvents() = RowsTable(
    "inboxEvents",
    BackupSection.HISTORY,
    BInboxEvent.serializer(),
    setOf("inbox_events"),
    MergeRule.UNION,
    export = { pages("inbox_events") { first, last -> db.inbox().page(first, last) }.map { rows -> rows.map { it.toWire() } } },
) { rows, replace, _ ->
    val follows = db.followStates().list().associateBy({ it.source to it.creatorId }, { it.generation })
    if (replace) db.inbox().deleteAll()
    rows.collect { chunk ->
        val restored = chunk.map { it.toEntity() }.filterNot { event ->
            // why: pending events of an older follow generation must not reappear; acknowledged rows stay as history until retention
            val generation = follows[event.subSource to event.subCreatorId]
            event.ackAtMillis == null && generation != null && event.generation < generation
        }
        val local = restored.bySource({ it.source }, { it.itemId }) { source, ids -> db.inbox().among(source, ids) }.associateBy { it.source to it.itemId }
        db.inbox().upsertAll(restored.filter { event -> local[event.source to event.itemId]?.let { event.replaces(it) } ?: true })
    }
}

/** Whether this event of a backup takes the place of [local], the same one on this device: an earlier acknowledgement does, unless the user undid it here. */
private fun InboxEvent.replaces(local: InboxEvent): Boolean {
    val at = ackAtMillis ?: return false
    val localAt = local.ackAtMillis ?: return local.ackOrigin != InboxAckOrigin.UNDONE
    return at < localAt
}

private fun folders() = RowsTable(
    "folders",
    BackupSection.PLAYLISTS,
    BFolder.serializer(),
    setOf("playlist_folders"),
    MergeRule.MATCH,
    export = { run ->
        val folders = db.playlists().listFolders()
        run.folderIndex = folders.withIndex().associate { (i, f) -> f.id to i }
        folders.chunked(BACKUP_CHUNK_ROWS).asFlow().map { chunk -> chunk.map { BFolder(it.name, it.createdAtMillis) } }
    },
) { rows, replace, run ->
    if (replace) db.playlists().deleteAllFolders()
    val folderByName = if (replace) mutableMapOf() else db.playlists().listFolders().associateBy({ it.name.lowercase() }, { it.id }).toMutableMap()
    val ids = mutableListOf<Long>()
    run.folderIds = ids
    rows.collect { chunk ->
        for (f in chunk) ids += folderByName.getOrPut(f.name.lowercase()) { db.playlists().insertFolder(PlaylistFolder(name = f.name, createdAtMillis = f.createdAtMillis)) }
    }
}

/** Built-in, then source playlist, then (for the user's own) name, ignoring case. */
private fun playlistMatchKey(builtin: String?, remoteSource: String?, remoteId: String?, name: String) = when {
    builtin != null -> "builtin:$builtin"
    remoteSource != null && remoteId != null -> "remote:$remoteSource|$remoteId"
    else -> "name:${name.lowercase()}"
}

private fun playlists() = ItemsTable(
    "playlists",
    BackupSection.PLAYLISTS,
    ItemRows(BPlaylist.serializer(), "items", BPlaylistItem.serializer()),
    setOf("playlists", "playlist_items", "playlist_folder_members", "smart_exclusions"),
    MergeRule.MATCH,
    export = { run ->
        val playlistFolders = db.playlists().listFolderMembers().groupBy({ it.playlistId }, { run.folderIndex.getValue(it.folderId) })
        val excluded = db.playlists().listExclusions().groupBy { it.playlistId }
        db.playlists().list().asFlow().map { p ->
            val items = pagesOf({ db.playlists().pageEnd(p.id, it, BACKUP_CHUNK_ROWS) }) { first, last -> db.playlists().page(p.id, first, last) }
            p.toWire(playlistFolders[p.id].orEmpty().sorted(), excluded[p.id].orEmpty()) to items.map { rows -> rows.map { it.toWire() } }
        }
    },
    beforeRows = { replace, run ->
        if (replace) db.playlists().deleteAll()
        db.playlists().list().associateByTo(run.playlistIds, { playlistMatchKey(it.builtin?.name, it.remoteSource, it.remoteId, it.name) }, { it.id })
    },
    restoreRow = { p, run ->
        val entity = p.toEntity()
        val key = playlistMatchKey(entity.builtin?.name, entity.remoteSource, entity.remoteId, entity.name)
        val match = run.playlistIds[key]
        val id = match ?: db.playlists().insert(entity).also { run.playlistIds[key] = it }
        run.playlists += PlaylistTarget(id, matched = match != null)
        db.playlists().insertFolderMembers(p.folders.mapNotNull { run.folderIds.getOrNull(it) }.map { PlaylistFolderMember(it, id) })
        db.playlists().insertExclusions(p.excluded.map { SmartExclusion(id, it.source, it.itemId) })
    },
    restoreItems = { row, items, run ->
        val target = run.playlists[row]
        val entries = items.map { it.toEntity(target.id) }
        db.playlists().insertEntries(if (target.matched) entriesAfterLocal(target.id, entries) else entries)
    },
)

/** The [entries] that the playlist [id] lacks, at the positions after its last one, in the order of the file. */
private suspend fun BackupStores.entriesAfterLocal(id: Long, entries: List<PlaylistEntry>): List<PlaylistEntry> {
    val have = entries.bySource({ it.source }, { it.itemId }) { source, ids -> db.playlists().among(id, source, ids) }.toSet()
    val start = (db.playlists().maxPosition(id) ?: -1) + 1
    return entries.filter { ItemKey(it.source, it.itemId) !in have }.mapIndexed { i, e -> e.copy(position = start + i) }
}

private fun queue() = RowsTable(
    "queue",
    BackupSection.PLAYLISTS,
    BQueueItem.serializer(),
    setOf("queue"),
    MergeRule.APPEND,
    export = { pagesOf({ db.queue().pageEnd(it, BACKUP_CHUNK_ROWS) }) { first, last -> db.queue().page(first, last) }.map { rows -> rows.map { it.toWire() } } },
) { rows, replace, _ ->
    if (replace) db.queue().deleteAll()
    val seen = db.queue().keys().toMutableSet()
    val hasCurrent = db.queue().hasCurrent()
    var next = (db.queue().maxPosition() ?: -1) + 1
    rows.collect { chunk ->
        for (q in chunk) {
            if (seen.add(ItemKey(q.source, q.itemId))) db.queue().insert(q.toEntity(next++, current = q.current && !hasCurrent))
        }
    }
}

/** Repos are only added; [restoreTrust] replaces the grants itself on a replace. */
private fun trust() = WholeTable(
    "trust",
    BackupSection.EXTENSIONS,
    BTrust.serializer(),
    setOf("repos", "grants"),
    MergeRule.MATCH,
    replaceKeepsLocal = true,
    export = { BTrust(db.extensions().listRepos().filter { !it.isLocal }.map { it.toWire() }, db.extensions().listGrants().map { it.toWire() }) },
) { value, replace, run ->
    run.droppedGrants += restoreTrust(db, value.repos, value.grants, run.trusted, run.createdAtMillis, replace)
}

private fun extensions() = WholeTable(
    "extensions",
    BackupSection.EXTENSIONS,
    ListSerializer(BExtension.serializer()),
    setOf("extensions"),
    MergeRule.UNION,
    replaceKeepsLocal = true,
    afterCommit = { value, _, run -> run.extensions += reinstallExtensions(db, extensions, value) },
    export = {
        db.extensions().list().filter { !it.isLocal }.map {
            val m = it.manifestOrNull()
            BExtension(it.id, it.repoUrl, it.name, it.version, m?.domains.orEmpty(), m?.usesHiddenBrowser)
        }
    },
) { _, _, _ -> }

/** The settings of one [section] by key: the backup's values win for the keys it holds, other keys stay. */
private fun settingsTable(name: String, section: BackupSection) = WholeTable(
    name,
    section,
    MapSerializer(String.serializer(), String.serializer()),
    setOf("settings"),
    MergeRule.BACKUP_WINS,
    export = { exportedSettings(section) },
) { value, replace, _ ->
    if (replace) db.settings().list().filter { backupSectionOf(it.key) == section }.forEach { db.settings().delete(it.key) }
    // why: a backup is untrusted input, so only keys of this section are written, never the app lock or the sync identity
    for ((k, v) in value) if (backupSectionOf(k) == section) db.settings().put(Setting(k, v))
}

/** What is kept of the films among the tracked works, which their age rating is in: settings, but of the works' section, so a backup of the titles alone has them. */
private fun films() = WholeTable(
    "films",
    BackupSection.TITLES,
    MapSerializer(String.serializer(), String.serializer()),
    setOf("settings"),
    MergeRule.MATCH,
    export = { exportedSettings(BackupSection.TITLES) },
) { value, replace, _ ->
    val there = db.settings().list().filter { isFilmFactsKey(it.key) }.associate { it.key to it.value }
    if (replace) there.keys.forEach { db.settings().delete(it) }
    // why: as in settingsTable; and a merge may put back an older rating of a film, which must not show what the newer one hides
    for ((k, v) in value) if (isFilmFactsKey(k)) db.settings().put(Setting(k, strictestFacts(v, there[k].takeUnless { replace } ?: v)))
}

// why: a restored group has a new id, so a saved view finds it by name; the file gives the group's name of today, not the one it had when the view was saved
private suspend fun BackupStores.exportedSettings(section: BackupSection): Map<String, String> {
    val rows = db.settings().list().filter { backupSectionOf(it.key) == section }
    val groupNames = if (rows.any { isSavedViewKey(it.key) }) db.groups().list().associate { it.id.toString() to it.name } else emptyMap()
    return rows.associate { row ->
        row.key to if (isSavedViewKey(row.key)) row.value.withViewFacets(GROUP_FACET) { f -> groupNames[f.id]?.let { f.copy(name = it) } } else row.value
    }
}

/**
 * The Secrets section, only ever in an encrypted file (ADR 0008). [proxyLogin] belongs to the proxy address [proxy] (its encoded setting) and is
 * restored only onto that address; [lock] holds the app lock's settings and, from a device whose lock asks for them ([LockCheck]), its hashed secret and recovery code; [extensionSecrets] are the extensions' `secret` settings (ADR 0003);
 * [telegramKey] is the person's own API key, without the sign-in made with it (ADR 0029).
 */
@Serializable internal data class BSecrets(
    val proxy: String? = null,
    val proxyLogin: Map<String, String> = emptyMap(),
    val lock: Map<String, String> = emptyMap(),
    val extensionStore: List<BStored> = emptyList(),
    val extensionSecrets: Map<String, String> = emptyMap(),
    val telegramKey: String? = null,
)

/**
 * The backup's values win for the keys it holds, in merge and replace alike, so a restore never turns the lock off or drops a login. The proxy login
 * only goes onto the proxy address it was made for, and the Telegram key only where no account is connected; the lock comes back as fits
 * this device (ADR 0012), its secret with no failed tries. Stored values of installed extensions follow once the extensions are installed again (ADR 0008): on a merge only the keys this device lacks.
 */
private fun secrets() = LateItemsTable(
    "secrets",
    BackupSection.SECRETS,
    ItemRows(BSecrets.serializer(), "extensionStore", BStored.serializer()),
    setOf("settings", "extension_store"),
    MergeRule.BACKUP_WINS,
    restoreItems = { values, replace -> restoreStore(db, values, replace) },
    export = {
        // why: opened, since the file is sealed with its own password and goes to a device whose store has another key (ADR 0023)
        val settings = prefs.secrets.list()
        val signed = db.extensions().list().filter { !it.isLocal }.map { it.id }
        val secrets = BSecrets(
            proxy = settings.firstOrNull { it.key == PROXY_KEY }?.value,
            proxyLogin = settings.filter { it.key in PROXY_LOGIN_KEYS }.associate { it.key to it.value },
            lock = settings.filter { it.key in lockCheck.backedUpKeys }.associate { it.key to it.value },
            telegramKey = settings.firstOrNull { it.key == TelegramKeyPref.key }?.value,
            extensionSecrets = settings.filter { isExtensionSecretKey(it.key) }.associate { it.key to it.value },
        )
        secrets to signed.asFlow().map { id -> db.extensions().storeOf(id).map { BStored(it.extensionId, it.key, it.value) } }
    },
) { s, run ->
    if (s.proxy != null && db.settings().get(PROXY_KEY) == s.proxy) {
        for ((k, v) in s.proxyLogin) if (k in PROXY_LOGIN_KEYS) prefs.secrets.putRestored(k, v, run)
    }
    val lock = s.lock.filterKeys { it in lockCheck.backedUpKeys }
    for ((k, v) in lock) if (k != AppLockPref.key) db.settings().put(Setting(k, v))
    // why: read after the backup's own PIN is written; a lock with nothing to open it would show as on and never lock (AppLock.following)
    val opens = lockCheck == LockCheck.SYSTEM || db.settings().get(LockSecretPref.key) != null
    lock[AppLockPref.key]?.takeIf { opens }?.let { db.settings().put(Setting(AppLockPref.key, it)) }
    for ((k, v) in s.extensionSecrets) if (isExtensionSecretKey(k)) prefs.secrets.putRestored(k, v, run)
    // why: the session of this device works only with the key it was made with
    if (s.telegramKey != null && db.settings().get(TelegramSessionPref.key) == null) prefs.secrets.putRestored(TelegramKeyPref.key, s.telegramKey, run)
    if (LockSecretPref.key in lock) {
        db.settings().delete(LockFailuresPref.key)
        db.settings().delete(LockRetryAtPref.key)
    }
}

/** Writes a restored secret, or adds [key] to the skipped ones when it cannot be sealed again here, so the rest of the restore goes on. */
private suspend fun SecretSettings.putRestored(key: String, value: String, run: RestoreRun) {
    try {
        put(key, value)
    } catch (_: SecretVaultException) {
        run.skippedSecrets += key
    }
}
