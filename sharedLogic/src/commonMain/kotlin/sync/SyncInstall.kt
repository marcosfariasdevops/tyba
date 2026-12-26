package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/** One prepared statement at a time, on the open callback's connection or on the store's writer connection. */
internal interface SyncSql {
    suspend fun <R> prepared(sql: String, block: (SQLiteStatement) -> R): R
}

/** [SyncSql] over a connection of Room's pool. */
internal fun PooledConnection.syncSql(): SyncSql = object : SyncSql {
    override suspend fun <R> prepared(sql: String, block: (SQLiteStatement) -> R): R = usePrepared(sql, block)
}

/** [SyncSql] over a raw connection, as the open callback gets it. */
internal fun SQLiteConnection.syncSql(): SyncSql = object : SyncSql {
    override suspend fun <R> prepared(sql: String, block: (SQLiteStatement) -> R): R = prepare(sql).use(block)
}

private suspend fun SyncSql.exec(sql: String) {
    prepared(sql) { it.step() }
}

private suspend fun SyncSql.texts(sql: String, vararg args: String): List<List<String?>> = prepared(sql) { st ->
    args.forEachIndexed { i, a -> st.bindText(i + 1, a) }
    buildList {
        while (st.step()) add((0 until st.getColumnCount()).map { if (st.isNull(it)) null else st.getText(it) })
    }
}

internal suspend fun SyncSql.columns(table: String): Columns = prepared("PRAGMA table_info(${quoted(table)})") { st ->
    val all = mutableListOf<String>()
    val pk = mutableListOf<Pair<Int, String>>()
    while (st.step()) {
        val name = st.getText(1)
        all += name
        st.getLong(5).toInt().takeIf { it > 0 }?.let { pk += it to name }
    }
    check(all.isNotEmpty()) { "No table $table" }
    Columns(all, pk.sortedBy { it.first }.map { it.second }.ifEmpty { listOf("rowid") })
}

private val logJson = Json { ignoreUnknownKeys = true }

/**
 * Gives every synced table current triggers (ADR 0007). A table whose triggers were missing or stale (a migration rebuilt it
 * or changed its columns, or the trigger format changed) has its log reconciled with its rows first; then rows with no entry are seeded.
 * Needs the row of `sync_state`; the caller holds a write transaction.
 */
internal suspend fun installSync(sql: SyncSql) {
    for (t in Tables.synced) {
        val cols = sql.columns(t.name)
        val tag = triggerTag(t.name, cols)
        val wanted = listOf("i", "m", "u", "d").map { tag + "_" + it }.toSet()
        val names = sql.texts("SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE ?1 ESCAPE '\\'", triggerPrefix(t.name).replace("_", "\\_") + "%")
            .mapNotNull { it[0] }
        (names - wanted).forEach { sql.exec("DROP TRIGGER IF EXISTS ${quoted(it)}") }
        if (!names.containsAll(wanted)) {
            triggerSql(t, cols).forEach { sql.exec(it) }
            reconcile(sql, t, cols)
        }
        val base = seqBase(sql)
        sql.prepared(seedSql(t, cols)) { st ->
            st.bindLong(1, base)
            st.step()
        }
    }
    // why: once for all tables, since MAX(ts) scans the whole log; the seeding above numbers from the log's own MAX(seq), so it needs no lastSeq between tables
    sql.exec("UPDATE sync_state SET lastSeq = MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) WHERE id = 0")
    // why: rows seeded at their own time can be later than the clock, and the next local edit must be stamped after them
    sql.exec("UPDATE sync_state SET clock = MAX(clock, (SELECT COALESCE(MAX(ts), 0) FROM sync_log)) WHERE id = 0")
}

private suspend fun seqBase(sql: SyncSql): Long = sql.prepared("SELECT $SEQ_BASE") { st ->
    st.step()
    st.getLong(0)
}

/**
 * Brings the log of [t] in line with its rows after writes nobody logged. A live entry whose row only lacks keys (or has keys the table
 * no longer has) gets the current row and a new number, timestamp kept; an edited one also gets a new timestamp. A tombstone whose row
 * is back becomes live, and a live entry whose row is gone becomes a tombstone, both with a new timestamp.
 */
private suspend fun reconcile(sql: SyncSql, t: SyncedTable, c: Columns) {
    val table = quoted(t.name)
    val joined = "FROM $table R JOIN sync_log L ON L.tbl = '${t.name}' AND L.pk = ${pkJson("R", c)}"
    val live = sql.texts("SELECT L.pk, L.row, ${rowJson("R", c)} $joined WHERE L.deleted = 0 AND L.row IS NOT ${rowJson("R", c)}${t.keepFor("R")}")
    for ((pk, logged, row) in live) {
        relog(sql, t.name, checkNotNull(pk), row, restamp = edited(logged, row))
    }
    val back = sql.texts("SELECT L.pk, ${rowJson("R", c)} $joined WHERE L.deleted = 1${t.keepFor("R")}")
    for ((pk, row) in back) relog(sql, t.name, checkNotNull(pk), row, restamp = true)
    val match = c.pk.withIndex().joinToString(" AND ") { (i, k) -> "R.${quoted(k)} = json_extract(L.pk, '$[$i]')" }
    val gone = sql.texts("SELECT L.pk FROM sync_log L WHERE L.tbl = '${t.name}' AND L.deleted = 0 AND NOT EXISTS (SELECT 1 FROM $table R WHERE $match)")
    for ((pk) in gone) relog(sql, t.name, checkNotNull(pk), null, restamp = true)
}

/** Whether some key in both rows has another value; a row that does not parse counts as edited. */
private fun edited(logged: String?, current: String?): Boolean {
    val a = logged?.let { runCatching { logJson.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return true
    val b: JsonObject = current?.let { runCatching { logJson.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return true
    return a.keys.any { it in b && a[it] != b[it] }
}

/** Gives the entry of [table] keyed [pk] a new number and [row] (null: a tombstone); [restamp] also gives it this device's next tick. */
private suspend fun relog(sql: SyncSql, table: String, pk: String, row: String?, restamp: Boolean) {
    if (restamp) sql.exec(TICK)
    sql.exec(NEXT_SEQ)
    val stamp = if (restamp) "ts = (SELECT clock FROM sync_state WHERE id = 0), device = (SELECT device FROM sync_state WHERE id = 0), " else ""
    sql.prepared("UPDATE sync_log SET $stamp deleted = ?3, row = ?4, seq = (SELECT lastSeq FROM sync_state WHERE id = 0) WHERE tbl = ?1 AND pk = ?2") { st ->
        st.bindText(1, table)
        st.bindText(2, pk)
        st.bindLong(3, if (row == null) 1 else 0)
        if (row == null) st.bindNull(4) else st.bindText(4, row)
        st.step()
    }
}

/** For the database's open callback: [installSync] in a savepoint when `sync_state` has its row, nothing otherwise. */
internal fun installSyncOnOpen(connection: SQLiteConnection) {
    val started = connection.prepare("SELECT 1 FROM sync_state WHERE id = 0").use { it.step() }
    if (!started) return
    connection.execSQL("SAVEPOINT sync_install")
    try {
        withoutSuspending { installSync(connection.syncSql()) }
        connection.execSQL("RELEASE sync_install")
    } catch (e: SQLiteException) {
        rollBackInstall(connection, e)
    } catch (e: IllegalStateException) {
        // why: columns() checks that each synced table exists
        rollBackInstall(connection, e)
    }
}

// why: the open callback is not suspending, and every statement on its raw connection runs blocking, so installSync never suspends there:
// it runs to its end on this thread, with no event loop and no thread left waiting; a suspension would be a bug, and fails as one
private fun <T> withoutSuspending(block: suspend () -> T): T {
    var result: Result<T>? = null
    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
    return checkNotNull(result) { "installSync suspended on the open callback's connection" }.getOrThrow()
}

/** Undoes a failed [installSyncOnOpen] and logs [e]; the open must not fail over it, since SyncStore.start installs again. */
private fun rollBackInstall(connection: SQLiteConnection, e: Exception) {
    connection.execSQL("ROLLBACK TO sync_install")
    connection.execSQL("RELEASE sync_install")
    CrashReports.error("sync-install", e)
}

/** Installs the sync triggers when the database opens, before any write, so a migration's rebuilt tables log from the first write (#361). */
internal object SyncOpenCallback : RoomDatabase.Callback() {
    override fun onOpen(connection: SQLiteConnection) = installSyncOnOpen(connection)
}
